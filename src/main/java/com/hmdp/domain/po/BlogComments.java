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
@TableName("tb_blog_comments")
public class BlogComments implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long blogId;

    /** 关联的1级评论id，一级评论为 0 */
    private Long parentId;

    /** 回复的评论id */
    private Long answerId;

    private String content;

    private Integer liked;

    /** 状态：false 正常，true 被举报/禁止查看 */
    private Boolean status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 展示用：评价人昵称 */
    @TableField(exist = false)
    private String name;

    /** 展示用：评价人头像 */
    @TableField(exist = false)
    private String icon;

    /** 展示用：商家回复 */
    @TableField(exist = false)
    private ShopReply reply;
}