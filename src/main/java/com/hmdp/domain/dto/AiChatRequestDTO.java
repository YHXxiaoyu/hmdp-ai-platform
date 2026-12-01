package com.hmdp.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AiChatRequestDTO {

    /** 前端生成的会话标识，同一段对话保持不变 */
    @NotBlank(message = "threadId 不能为空")
    @Size(max = 64, message = "threadId 太长")
    private String threadId;

    @NotBlank(message = "消息不能为空")
    @Size(max = 1000, message = "消息太长")
    private String message;

    /** 用户当前正在看的店铺，没有就留空 */
    private Long shopId;
}