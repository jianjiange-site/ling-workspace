package com.dating.user.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * user_info.custom_avatar JSONB 内容。只存对象存储 object_key，不存 URL（design §5.4）。
 * MVP 阶段三档同一个 originalKey，展示侧降级原图。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomAvatar {
    private String originalKey;
    private String minKey;
    private String midKey;
}
