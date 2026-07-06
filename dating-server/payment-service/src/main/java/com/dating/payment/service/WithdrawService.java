package com.dating.payment.service;

import com.dating.payment.constant.ErrorCode;
import com.dating.payment.exception.BizException;
import org.springframework.stereotype.Service;

/**
 * 提现模块（设计文档 §8，⏳ 待实现）。
 * 表结构（user_wallets / user_wallet_entries / withdraw_records）已就位，业务后续补。
 *
 * 设计意图：
 *   Withdraw:    检查余额 → 冻结(balance→frozen) → 建 withdraw_records → 触发异步转账
 *   GetHistory:  分页查 user_wallet_entries
 *   BindAccount: 加密存储提现账户
 */
@Service
public class WithdrawService {

    public String withdraw(long userId, String amount, String channel, String channelAccount) {
        // TODO: 检查余额 → 冻结 → 建 withdraw_records → 异步转账
        throw BizException.of(ErrorCode.NOT_IMPLEMENTED);
    }

    public void getHistory(long userId, int pageSize, String pageToken) {
        // TODO: 分页查 user_wallet_entries
        throw BizException.of(ErrorCode.NOT_IMPLEMENTED);
    }
}
