-- Phase 2：技能配置（幂等，可重复执行）
--
-- 模板占位符用 ${name}，不要用 {name}：
-- 提示词里经常带 JSON 示例（{"summary": "..."}），
-- 用 {} 会和 Python 的 str.format 冲突。

ALTER TABLE ai_skill ADD COLUMN IF NOT EXISTS fallback_text TEXT;

INSERT INTO ai_skill
  (code, name, description, system_prompt, user_template, output_schema, fallback_text, model, temperature, max_tokens)
VALUES
('blog_summary',
 '笔记摘要',
 '把一篇探店笔记压缩成一句话',
 '你是一位资深内容编辑，擅长用一句话概括探店笔记的核心信息。只输出 JSON，不要任何解释。',
 $t$笔记标题：${title}
笔记正文：${content}

请用一句话概括这篇笔记的核心信息（不超过 120 字），只输出 JSON：{"summary": "..."}$t$,
 '{"type":"object","required":["summary"],"properties":{"summary":{"type":"string","maxLength":120}}}'::jsonb,
 '这家店整体评价不错，环境和服务都值得一试。',
 'default', 0.30, 256),

('blog_generate',
 '探店笔记生成',
 '根据店铺和关键词生成一篇探店笔记',
 '你是一位小红书探店博主，擅长写口语化、有画面感的笔记。只输出 JSON，不要任何解释。',
 $t$店铺名称：${shop_name}
关键词：${keywords}
语气：${tone}

请写一篇小红书风格的探店笔记，只输出 JSON：{"title": "...", "content": "...", "tags": ["..."]}$t$,
 '{"type":"object","required":["title","content","tags"],"properties":{"title":{"type":"string","maxLength":40},"content":{"type":"string","minLength":50},"tags":{"type":"array","items":{"type":"string"},"minItems":1,"maxItems":5}}}'::jsonb,
 '这家店环境不错，招牌菜值得一试，适合朋友小聚。',
 'default', 0.80, 1024)
ON CONFLICT (code) DO NOTHING;
