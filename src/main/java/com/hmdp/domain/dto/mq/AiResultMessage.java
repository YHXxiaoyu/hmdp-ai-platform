package com.hmdp.domain.dto.mq;

import lombok.Data;

import java.util.Map;

/**
 * Python 侧回传的 AI 处理结果，对应 ai.result.queue 的消息体。
 *
 * 字段和 Python 的 AiResult 模型一一对应，改动时两边要同步。
 */
@Data
public class AiResultMessage {

    /** 和请求消息一一对应，用于幂等 */
    private String messageId;

    /** 对应的 ai_task.id（Phase 2 起才有值） */
    private Long taskId;

    /** 技能编码，例如 blog_generate */
    private String skillCode;

    /** success / failed */
    private String status;

    /** 生成结果文本 */
    private String content;

    /** token 消耗，key 为 prompt / completion */
    private Map<String, Integer> tokens;

    /** Python 侧处理耗时 */
    private Integer latencyMs;

    /** 失败原因 */
    private String error;
}