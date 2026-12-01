package com.hmdp.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * AI 生成任务（业务状态，Java 独占）。
 * Python 只负责执行，不持有任务状态。
 */
@Data
@TableName("ai_task")
public class AiTask implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String skillCode;
    private String bizType;
    private Long bizId;
    /** 0待处理 1处理中 2成功 3失败 */
    private Integer status;
    private String requestJson;
    private String resultText;
    private String errorMsg;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}