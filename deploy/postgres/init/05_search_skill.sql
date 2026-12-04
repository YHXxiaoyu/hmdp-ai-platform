-- =============================================================
-- 用户端 AI 自然语言搜索：把一句话解析成店铺筛选条件
--
-- Java 把搜索词和可选类型列表传给 Python，Python 只做意图解析，
-- 真正的查库由 Java 完成，模型不可用时降级为关键词搜索。
-- =============================================================

INSERT INTO ai_skill
  (code, name, description, system_prompt, user_template, output_schema, fallback_text, model, temperature, max_tokens)
VALUES
('search_parse',
 '搜索意图解析',
 '把自然语言搜索词解析成店铺筛选条件',
 '你是本地生活平台的搜索意图解析器。用户会用一句话描述想找的店，你要提取关键词、店铺类型、人均预算和最低评分。只输出 JSON，不要任何解释。',
 $t$搜索词：${query}

可选店铺类型（只能从这里选，没有合适的就留空）：
${typeNames}

请解析用户想找什么，只输出 JSON：
{
  "keyword": "用于匹配店名/商圈的核心词，可为空字符串",
  "typeName": "最匹配的店铺类型，没有就空字符串",
  "maxAvgPrice": 人均预算上限（元，整数），没提到就 null,
  "minScore": 最低评分（0-5 的一位小数），没提到就 null,
  "explain": "一句话复述你理解的需求，不超过 40 字"
}$t$,
 '{"type":"object","required":["keyword","typeName","explain"],"properties":{"keyword":{"type":"string","maxLength":20},"typeName":{"type":"string"},"maxAvgPrice":{"type":["integer","null"]},"minScore":{"type":["number","null"],"minimum":0,"maximum":5},"explain":{"type":"string","maxLength":60}}}'::jsonb,
 '已按关键词为你搜索相关店铺。',
 'default', 0.20, 256)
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
