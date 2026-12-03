-- =============================================================
-- Phase 6：站内信 + 支付单
--
-- 已有库手动执行一次；新建环境会按 01~06 顺序自动执行。
-- =============================================================

CREATE TABLE IF NOT EXISTS `tb_notice` (
  `id`          bigint(20)   NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`     bigint(20)   NOT NULL COMMENT '收件人',
  `type`        varchar(32)  NOT NULL COMMENT 'reply 评价回复 / booking 预约 / order 订单 / system 系统',
  `title`       varchar(120) NOT NULL COMMENT '标题',
  `content`     varchar(500) NOT NULL COMMENT '正文',
  `biz_type`    varchar(32)  DEFAULT NULL COMMENT '关联业务类型，前端据此跳转',
  `biz_id`      bigint(20)   DEFAULT NULL COMMENT '关联业务 id',
  `shop_id`     bigint(20)   DEFAULT NULL COMMENT '关联店铺',
  `is_read`     tinyint(1)   NOT NULL DEFAULT 0 COMMENT '0 未读 1 已读',
  `read_time`   datetime     DEFAULT NULL COMMENT '已读时间',
  `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_read` (`user_id`, `is_read`),
  KEY `idx_user_time` (`user_id`, `create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '站内信';

CREATE TABLE IF NOT EXISTS `tb_payment` (
  `id`                bigint(20)  NOT NULL AUTO_INCREMENT,
  `payment_no`        varchar(40) NOT NULL COMMENT '支付单号，渠道和用户都看这个',
  `order_id`          bigint(20)  NOT NULL COMMENT 'tb_voucher_order.id',
  `user_id`           bigint(20)  NOT NULL,
  `amount`            bigint(20)  NOT NULL COMMENT '支付金额，单位：分',
  `channel`           varchar(20) NOT NULL DEFAULT 'mock' COMMENT 'mock / wechat / alipay',
  `status`            varchar(20) NOT NULL DEFAULT 'pending' COMMENT 'pending / paid / closed',
  `provider_trade_no` varchar(64) DEFAULT NULL COMMENT '渠道流水号，对账用',
  `pay_time`          datetime    DEFAULT NULL,
  `create_time`       datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`       datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payment_no` (`payment_no`),
  KEY `idx_order` (`order_id`),
  KEY `idx_user` (`user_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '支付单';
