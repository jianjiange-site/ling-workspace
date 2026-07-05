package com.dating.mobilegateway.vo;

import lombok.Data;

/** 头像出参：承载对象存储 object_key，App 自拼 CDN URL（design §5.2 / user.proto 约定）。 */
@Data
public class AvatarVO {

    private String originalKey;
    private String minKey;
    private String midKey;
}
