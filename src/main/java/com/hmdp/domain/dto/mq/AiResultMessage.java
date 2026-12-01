package com.hmdp.domain.dto.mq;

import lombok.Data;

import java.util.Map;

/**
 * Python 侧回传的 AI 处理结果，对应 ai.result.queue 的消息体。
 * 字段和 Python 的 AiResult 模型一一对应，改动时两边要同步。
 */
@Data
public class AiResultMessage {

    private String messageId;
    private Long taskId;
    private String skillCode;
    /** success / degraded / failed */
    private String status;
    /** 结构化结果（技能输出解析后的 JSON） */
    private Object content;
    /** 降级时的兜底文本；probe 的回显也放这里 */
    private String text;
    private Map<String, Integer> tokens;
    private Integer latencyMs;
    private Boolean degraded;
    private String error;
}