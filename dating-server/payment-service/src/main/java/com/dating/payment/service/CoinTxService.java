package com.dating.payment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.payment.constant.ErrorCode;
import com.dating.payment.entity.CoinAccount;
import com.dating.payment.entity.CoinLedger;
import com.dating.payment.exception.BizException;
import com.dating.payment.mapper.CoinAccountMapper;
import com.dating.payment.mapper.CoinLedgerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 金币账户的原子事务操作（单表更新 + 流水，一个事务一次乐观锁尝试）。
 * 拆成独立 Bean 是为了让 @Transactional 生效（避免 CoinService 自调用不走代理）。
 *
 * 乐观锁冲突抛 {@link OptimisticLockingFailureException}，由 CoinService 重试；
 * 幂等键冲突抛 {@link DuplicateKeyException}，回滚本次扣减，由 CoinService 回放上次结果。
 */
@Service
@RequiredArgsConstructor
public class CoinTxService {

    private final CoinAccountMapper accountMapper;
    private final CoinLedgerMapper  ledgerMapper;

    /**
     * 对账户施加一次带符号的变动，并写入一条流水（同事务）。
     *
     * @param freeDelta 免费币变动（可正可负）
     * @param paidDelta 付费币变动（可正可负）
     * @param type      INCOME / EXPENSE
     * @param key       幂等键，可空
     * @return 写入的流水（含变动后余额快照）
     */
    @Transactional
    public CoinLedger applyDelta(long userId, long freeDelta, long paidDelta,
                                 String type, String reason, String key) {
        CoinAccount acc = ensureAndGet(userId);

        long newFree = acc.getBalance() + freeDelta;
        long newPaid = acc.getPaidBalance() + paidDelta;
        if (newFree < 0 || newPaid < 0) {
            throw BizException.of(ErrorCode.INSUFFICIENT_COINS);
        }
        acc.setBalance(newFree);
        acc.setPaidBalance(newPaid);
        int updated = accountMapper.updateById(acc);   // @Version：WHERE version=old
        if (updated != 1) {
            throw new OptimisticLockingFailureException("coin_accounts version conflict, userId=" + userId);
        }

        CoinLedger ledger = new CoinLedger();
        ledger.setUserId(userId);
        ledger.setType(type);
        ledger.setAmount(freeDelta);
        ledger.setBalanceAfter(newFree);
        ledger.setPaidAmount(paidDelta);
        ledger.setPaidBalanceAfter(newPaid);
        ledger.setReason(reason);
        ledger.setIdempotencyKey((key == null || key.isBlank()) ? null : key);
        ledgerMapper.insert(ledger);                    // 幂等键撞唯一索引 → DuplicateKeyException
        return ledger;
    }

    /** 取账户；不存在则建零账户（并发插入撞主键则回查）。 */
    private CoinAccount ensureAndGet(long userId) {
        CoinAccount acc = accountMapper.selectById(userId);
        if (acc != null) return acc;
        acc = new CoinAccount();
        acc.setUserId(userId);
        acc.setBalance(0L);
        acc.setPaidBalance(0L);
        acc.setVersion(0);
        try {
            accountMapper.insert(acc);
            return acc;
        } catch (DuplicateKeyException e) {
            return accountMapper.selectById(userId);
        }
    }

    /** 幂等回查：命中的历史流水。 */
    public CoinLedger findByKey(long userId, String key) {
        if (key == null || key.isBlank()) return null;
        return ledgerMapper.selectOne(new LambdaQueryWrapper<CoinLedger>()
                .eq(CoinLedger::getUserId, userId)
                .eq(CoinLedger::getIdempotencyKey, key)
                .last("LIMIT 1"));
    }
}
