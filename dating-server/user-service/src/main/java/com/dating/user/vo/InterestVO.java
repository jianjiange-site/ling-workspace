package com.dating.user.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 兴趣标签 VO（既作出参也作 ReplaceUserInterests 入参元素）。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InterestVO {
    /** 1 图片 / 2 文字（DB / proto 取值一致） */
    private int type;
    private String picKey;
    private String text;
    private int sortOrder;
}
