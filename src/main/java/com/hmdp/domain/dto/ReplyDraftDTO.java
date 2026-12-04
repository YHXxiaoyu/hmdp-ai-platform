package com.hmdp.domain.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * AI 回复草稿入参：给哪条评价生成回复。
 */
@Data
public class ReplyDraftDTO {

    @NotNull(message = "评价 id 不能为空")
    private Long commentId;
}
