-- =============================================================
-- 商家 AI 回复评价草稿
--
-- Java 传店铺名和评价内容，Python 生成一条可编辑的回复。
-- 只生成草稿，不直接发送；商家在后台确认后才发布。
-- 幂等：重复执行会更新 Prompt 和 Schema。
-- =============================================================

INSERT INTO ai_skill
  (code, name, description, system_prompt, user_template, output_schema, fallback_text, model, temperature, max_tokens)
VALUES
('reply_generate',
 '评价回复草稿',
 '根据顾客评价生成一条可直接使用的商家回复',
 '你是一家本地生活店铺的店长，擅长写真诚、口语化的回复。不要套话，不要承诺做不到的事。只输出 JSON，不要任何解释。',
 $t$店铺名称：${shopName}

顾客评价：${content}

请写一条商家回复：
- 60 字左右，语气自然，像真人回复
- 针对评价里的具体内容回应，不要空泛
- 如果评价偏负面，先道歉或解释，再给解决办法
- 不要出现“亲”“宝子”这类电商腔，也不要编造优惠信息

只输出 JSON：{"reply": "回复内容"}$t$,
 '{"type":"object","required":["reply"],"properties":{"reply":{"type":"string","maxLength":160}}}'::jsonb,
 '感谢您的评价，我们会继续关注并改进，期待您再次光临。',
 'default', 0.60, 256)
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
