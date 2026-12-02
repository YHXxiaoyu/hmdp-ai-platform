package com.hmdp.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CommentCreateDTO {

    @NotNull(message = "笔记id不能为空")
    private Long blogId;

    @NotBlank(message = "评价内容不能为空")
    @Size(max = 255, message = "评价内容最多 255 字")
    private String content;

    /** 一级评论填空；回复别人时填对方的评论 id */
    private Long parentId;

    /** 回复的评论 id，没回复就填空 */
    private Long answerId;
}