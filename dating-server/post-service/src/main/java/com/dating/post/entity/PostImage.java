package com.dating.post.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("post_images")
public class PostImage {

    private Long postId;

    /** 图片排序序号，范围 0..8 */
    private Integer sortOrder;

    /** 对象存储 key，格式 post-image/{uid}/{yyyymm}/{uuid}.{ext} */
    private String imageKey;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT)
    private OffsetDateTime createdAt;
}
