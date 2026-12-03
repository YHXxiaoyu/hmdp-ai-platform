-- =============================================================
-- Phase 7：AI 经营分析技能
--
-- 输入由 Java 汇总后传入：看板数字、订单统计、最近评价。
-- 输出严格 JSON，前端可以直接渲染成卡片。
-- 幂等：重复执行会更新 Prompt 和 Schema。
-- =============================================================

INSERT INTO ai_skill
  (code, name, description, system_prompt, user_template, output_schema, fallback_text, model, temperature, max_tokens)
VALUES
('shop_analysis',
 '经营分析',
 '根据店铺看板、订单和评价数据生成经营诊断',
 '你是一位餐饮行业经营分析师。根据给定的数据做诊断，结论要具体、可执行，不要空话。只输出 JSON，不要任何解释。',
 $t$店铺名称：${shopName}

今日预约：${todayBookings}
待确认预约：${pendingBookings}
待回复评价：${pendingReplies}
在售券：${activeVouchers}

订单统计（JSON，金额单位为分）：
${orderStats}

最近评价（JSON 数组）：
${comments}

请完成经营分析，只输出 JSON：
{
  "overview": "100 字以内的经营概况",
  "score": 0 到 100 的经营健康分,
  "sentiment": {"positive": 好评数, "neutral": 中评数, "negative": 差评数},
  "strengths": ["优势 1", "优势 2"],
  "risks": ["风险 1", "风险 2"],
  "suggestions": ["可执行建议 1", "可执行建议 2", "可执行建议 3"]
}$t$,
 '{"type":"object","required":["overview","score","sentiment","strengths","risks","suggestions"],"properties":{"overview":{"type":"string","maxLength":300},"score":{"type":"integer","minimum":0,"maximum":100},"sentiment":{"type":"object","required":["positive","neutral","negative"],"properties":{"positive":{"type":"integer"},"neutral":{"type":"integer"},"negative":{"type":"integer"}}},"strengths":{"type":"array","items":{"type":"string"}},"risks":{"type":"array","items":{"type":"string"}},"suggestions":{"type":"array","items":{"type":"string"}}}}'::jsonb,
 '当前经营数据整体平稳，建议优先处理待回复评价和待确认预约。',
 'default', 0.40, 1024)
ON CONFLICT (code) DO UPDATE SET
  name = EXCLUDED.name,
  description = EXCLUDED.description,
  system_prompt = EXCLUDED.system_prompt,
  user_template = EXCLUDED.user_template,
  output_schema = EXCLUDED.output_schema,
  fallback_text = EXCLUDED.fallback_text,
  model = EXCLUDED.model,
  temperature = EXCLUDED.temperature,
  max_tokens = EXCLUDED.max_tokens,
  updated_at = now();
