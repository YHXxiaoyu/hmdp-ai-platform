-- Phase 2：AI 生成任务（业务状态，Java 独占）
CREATE TABLE IF NOT EXISTS `ai_task` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`      BIGINT UNSIGNED NOT NULL COMMENT '发起用户',
  `skill_code`   VARCHAR(64)  NOT NULL COMMENT '技能编码',
  `biz_type`     VARCHAR(32)  NULL COMMENT 'blog / review / voucher',
  `biz_id`       BIGINT UNSIGNED NULL COMMENT '关联业务 id',
  `status`       TINYINT NOT NULL DEFAULT 0 COMMENT '0待处理 1处理中 2成功 3失败',
  `request_json` JSON NULL COMMENT '入参快照',
  `result_text`  MEDIUMTEXT NULL COMMENT '生成结果',
  `error_msg`    VARCHAR(512) NULL,
  `created_at`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_time` (`user_id`, `created_at`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
