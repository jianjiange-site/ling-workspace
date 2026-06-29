package com.dating.user.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/** user_interest：兴趣标签，全量替换语义。 */
@Data
@TableName("user_interest")
public class UserInterest {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 1 图片(pic_key) / 2 文字(text) */
    private Integer type;

    private String picKey;

    private String text;

    private Integer sortOrder;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;
}
