package com.hmdp.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_shop_reply")
public class ShopReply implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long shopId;

    /** 被回复的评价 id（tb_blog_comments.id） */
    private Long commentId;

    /** 回复的商家用户 id */
    private Long merchantId;

    private String content;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 展示用：被回复的评价内容，不落库 */
    @TableField(exist = false)
    private String commentContent;
}