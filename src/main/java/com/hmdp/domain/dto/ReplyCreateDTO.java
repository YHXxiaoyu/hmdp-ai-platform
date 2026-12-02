package com.hmdp.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ReplyCreateDTO {

    @NotNull(message = "评价id不能为空")
    private Long commentId;

    @NotBlank(message = "回复内容不能为空")
    @Size(max = 500, message = "回复内容最多 500 字")
    private String content;
}