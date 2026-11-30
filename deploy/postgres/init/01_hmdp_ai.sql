-- =============================================================
-- hmdp_ai：AI 侧独立库（Python 独占，Java 不连）
-- 业务数据在 MySQL，这里只放会话相关、调用日志、技能配置。
-- =============================================================

-- 应用账号
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'hmdp_ai') THEN
    CREATE ROLE hmdp_ai LOGIN PASSWORD 'hmdp_ai123';
  END IF;
END
$$;

-- 独立库
SELECT 'CREATE DATABASE hmdp_ai OWNER hmdp_ai'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'hmdp_ai')\gexec

\connect hmdp_ai

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- -------------------------------------------------------------
-- AI 技能配置：Prompt / 输出 Schema 存库，可热更新
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ai_skill (
  code            VARCHAR(64)  PRIMARY KEY,
  name            VARCHAR(128) NOT NULL,
  description     TEXT,
  system_prompt   TEXT         NOT NULL,
  user_template   TEXT         NOT NULL,
  output_schema   JSONB,
  model           VARCHAR(64)  NOT NULL DEFAULT 'deepseek-v4-flash',
  temperature     NUMERIC(3,2) NOT NULL DEFAULT 0.70,
  max_tokens      INT          NOT NULL DEFAULT 1024,
  version         INT          NOT NULL DEFAULT 1,
  enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
  created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
COMMENT ON TABLE ai_skill IS 'AI 技能配置（Prompt / Schema 热更新）';

-- -------------------------------------------------------------
-- AI 调用日志：token / 延迟 / 状态，同时作为 MQ 幂等依据
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ai_call_log (
  id                BIGSERIAL PRIMARY KEY,
  message_id        VARCHAR(64) UNIQUE NOT NULL,
  skill_code        VARCHAR(64),
  user_id           BIGINT,
  session_id        VARCHAR(128),
  status            VARCHAR(16) NOT NULL,
  tokens_prompt     INT,
  tokens_completion INT,
  latency_ms        INT,
  cost              NUMERIC(10,6),
  error             TEXT,
  trace_id          VARCHAR(64),
  created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_call_log_skill_time ON ai_call_log (skill_code, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_call_log_user_time  ON ai_call_log (user_id, created_at DESC);
COMMENT ON TABLE ai_call_log IS 'AI 调用日志：token / 延迟 / 状态';

-- LangGraph checkpoint（checkpoints / checkpoint_blobs / checkpoint_writes）
-- 由 langgraph-checkpoint-postgres 的 PostgresSaver.setup() 自动创建，不要手写。

GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA public TO hmdp_ai;
GRANT ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public TO hmdp_ai;
