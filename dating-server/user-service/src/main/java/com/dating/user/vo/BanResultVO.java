package com.dating.user.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 封禁查询结果（design §5.7）。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BanResultVO {
    private boolean banned;
    private String  reason;      // USER_BANNED / USER_SUSPENDED / OPERATIONAL_BANNED
    private long    bannedAtMs;
    private String  message;

    public static BanResultVO notBanned() {
        return new BanResultVO(false, "", 0L, "");
    }
}
