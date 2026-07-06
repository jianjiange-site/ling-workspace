package com.dating.payment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.payment.constant.ErrorCode;
import com.dating.payment.entity.CoinAccount;
import com.dating.payment.entity.CoinLedger;
import com.dating.payment.exception.BizException;
import com.dating.payment.mapper.CoinAccountMapper;
import com.dating.payment.mapper.CoinLedgerMapper;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 金币模块（设计文档 §6）。
 * 余额 = balance(免费) + paid_balance(付费)，对外只看总额；扣减先免费后付费。
 * 乐观锁冲突重试；ConsumeCoins 支持幂等键（match SuperHi / im 聊天扣费防重发）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CoinService {

    private static final int MAX_RETRY = 3;

    private final CoinTxService     txService;
    private final CoinAccountMapper accountMapper;
    private final CoinLedgerMapper  ledgerMapper;

    // ── 查询 ──────────────────────────────────────────────────

    /** 余额快照（total = free + paid）。无账户视为 0。 */
    public Balance getCoins(long userId) {
        CoinAccount acc = accountMapper.selectById(userId);
        if (acc == null) return new Balance(0L, 0L);
        return new Balance(acc.getBalance(), acc.getPaidBalance());
    }

    /** 流水分页（created_at 倒序）。 */
    public List<CoinLedger> getLedger(long userId, int limit, int offset) {
        return ledgerMapper.selectList(new LambdaQueryWrapper<CoinLedger>()
                .eq(CoinLedger::getUserId, userId)
                .orderByDesc(CoinLedger::getCreatedAt)
                .last("LIMIT " + limit + " OFFSET " + offset));
    }

    // ── 加币 ──────────────────────────────────────────────────

    /** 加免费币。 */
    public long addCoins(long userId, long amount, String reason) {
        requirePositive(amount);
        CoinLedger l = withRetry(() -> txService.applyDelta(userId, amount, 0, "INCOME", reason, null));
        return l.getBalanceAfter() + l.getPaidBalanceAfter();
    }

    /** 加付费币（充值 / 发奖走这个）。 */
    public long addPaidCoins(long userId, long amount, String reason) {
        requirePositive(amount);
        CoinLedger l = withRetry(() -> txService.applyDelta(userId, 0, amount, "INCOME", reason, null));
        return l.getBalanceAfter() + l.getPaidBalanceAfter();
    }

    // ── 扣币 ──────────────────────────────────────────────────

    /**
     * 扣币：先扣免费再扣付费，总额不足抛 3001。idempotency_key 非空则幂等。
     */
    public ConsumeResult consumeCoins(long userId, long amount, String reason, String key) {
        requirePositive(amount);

        // 1. 幂等前查：命中直接回放上次结果
        CoinLedger existing = txService.findByKey(userId, key);
        if (existing != null) {
            log.debug("consumeCoins idempotent hit userId={} key={}", userId, key);
            return ConsumeResult.of(existing);
        }

        // 2. 正常扣减（先免费后付费）+ 写流水，乐观锁冲突重试
        try {
            CoinAccount acc = accountMapper.selectById(userId);
            long free = acc == null ? 0 : acc.getBalance();
            long paid = acc == null ? 0 : acc.getPaidBalance();
            if (free + paid < amount) throw BizException.of(ErrorCode.INSUFFICIENT_COINS);

            long freeTake = Math.min(free, amount);
            long paidTake = amount - freeTake;

            CoinLedger l = withRetry(() ->
                    txService.applyDelta(userId, -freeTake, -paidTake, "EXPENSE", reason, key));
            return ConsumeResult.of(l);
        } catch (DuplicateKeyException e) {
            // 3. 并发竞态：另一线程已用同 key 扣过 → 回滚本次，回放上次结果
            CoinLedger prior = txService.findByKey(userId, key);
            if (prior != null) return ConsumeResult.of(prior);
            throw BizException.of(ErrorCode.CONCURRENT_UPDATE);
        }
    }

    // ── helpers ───────────────────────────────────────────────

    private CoinLedger withRetry(java.util.function.Supplier<CoinLedger> op) {
        for (int i = 0; i < MAX_RETRY; i++) {
            try {
                return op.get();
            } catch (OptimisticLockingFailureException e) {
                log.debug("coin optimistic retry {}/{}", i + 1, MAX_RETRY);
            }
        }
        throw BizException.of(ErrorCode.CONCURRENT_UPDATE);
    }

    private static void requirePositive(long amount) {
        if (amount <= 0) throw BizException.of(ErrorCode.PARAM_MISSING);
    }

    @Value
    public static class Balance {
        long free;
        long paid;
        public long total() { return free + paid; }
    }

    @Value
    public static class ConsumeResult {
        long freeTaken;
        long paidTaken;
        long balanceAfter;   // 扣减后总额

        static ConsumeResult of(CoinLedger l) {
            // EXPENSE 时 amount / paid_amount 为负；taken 取相反数
            long freeTaken = Math.max(0, -l.getAmount());
            long paidTaken = Math.max(0, -l.getPaidAmount());
            long after = l.getBalanceAfter() + l.getPaidBalanceAfter();
            return new ConsumeResult(freeTaken, paidTaken, after);
        }
    }
}
