package com.dating.mobilegateway.vo;

import lombok.Data;

/** 兴趣标签出参（design §5.2）。 */
@Data
public class InterestVO {

    /** 1 图片(picKey 有效) / 2 文字(text 有效) */
    private int type;
    private String picKey;
    private String text;
    private int sortOrder;
}
