-- Phase 5.3：商家侧（店铺归属 / 预约 / 评价回复）
--
-- 执行一次即可（MySQL 不支持 ADD COLUMN IF NOT EXISTS）。
-- 在已有库上执行：mysql -h <host> -u hmdp -p hmdp < 04_merchant.sql

-- ---------------------------------------------------------------------------
-- 1. 店铺归属：谁经营这家店
-- ---------------------------------------------------------------------------
ALTER TABLE tb_shop
    ADD COLUMN owner_id BIGINT(20) UNSIGNED NULL COMMENT '商家用户id（tb_user.id）' AFTER id;

ALTER TABLE tb_shop
    ADD KEY idx_owner (owner_id);

-- 演示数据：把前 7 家店交给用户 1（手机号 13686869696）
UPDATE tb_shop SET owner_id = 1 WHERE id BETWEEN 1 AND 7;

-- ---------------------------------------------------------------------------
-- 2. 预约
-- ---------------------------------------------------------------------------
DROP TABLE IF EXISTS `tb_shop_booking`;
CREATE TABLE `tb_shop_booking` (
    `id`            bigint(20) UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `shop_id`       bigint(20) UNSIGNED NOT NULL COMMENT '店铺id',
    `user_id`       bigint(20) UNSIGNED NOT NULL COMMENT '预约用户id',
    `booking_date`  date                NOT NULL COMMENT '预约日期',
    `time_slot`     varchar(8)          NOT NULL COMMENT '预约时段，例如 18:00',
    `people`        int(4)              NOT NULL DEFAULT 1 COMMENT '就餐人数',
    `contact_name`  varchar(32)         NOT NULL COMMENT '联系人',
    `contact_phone` varchar(20)         NOT NULL COMMENT '联系电话',
    `remark`        varchar(255)        NULL DEFAULT NULL COMMENT '备注',
    `status`        tinyint(1)          NOT NULL DEFAULT 0 COMMENT '0待确认 1已确认 2已完成 3已取消 4已拒绝',
    `create_time`   timestamp           NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   timestamp           NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_shop_date` (`shop_id`, `booking_date`, `status`) USING BTREE,
    KEY `idx_user` (`user_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '店铺预约';

-- ---------------------------------------------------------------------------
-- 3. 商家回复评价
--    comment_id 唯一：一条评价最多回复一次，防止刷屏
-- ---------------------------------------------------------------------------
DROP TABLE IF EXISTS `tb_shop_reply`;
CREATE TABLE `tb_shop_reply` (
    `id`          bigint(20) UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `shop_id`     bigint(20) UNSIGNED NOT NULL COMMENT '店铺id',
    `comment_id`  bigint(20) UNSIGNED NOT NULL COMMENT '被回复的评价id（tb_blog_comments.id）',
    `merchant_id` bigint(20) UNSIGNED NOT NULL COMMENT '回复的商家用户id',
    `content`     varchar(500)        NOT NULL COMMENT '回复内容',
    `create_time` timestamp           NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` timestamp           NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_comment` (`comment_id`) USING BTREE,
    KEY `idx_shop` (`shop_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商家对评价的回复';

-- ---------------------------------------------------------------------------
-- 4. 演示数据：给店铺 1 的探店笔记（blog_id=5）造两条评价
-- ---------------------------------------------------------------------------
INSERT INTO tb_blog_comments (user_id, blog_id, parent_id, answer_id, content, liked, status)
VALUES (2, 5, 0, 0, '这家店周末去排队久吗？想带爸妈来。', 0, 0),
       (2, 5, 0, 0, '港式奶茶很正宗，下次还来！', 0, 0);
