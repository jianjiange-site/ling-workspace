package com.dating.user.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 头像 presign 结果。 */
@Data
@AllArgsConstructor
public class PresignResultVO {
    private String presignedUrl;
    private String objectKey;
}
