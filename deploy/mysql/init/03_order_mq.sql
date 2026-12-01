-- Phase 4：秒杀订单迁 RabbitMQ
--
-- message_id 唯一索引 = 消费幂等的物理保证：
-- 同一条 MQ 消息无论被投递几次，最多只能落一笔订单。
-- 重复插入会抛 DuplicateKeyException，由监听器捕获后 ack（视作成功）。
--
-- 这个文件只需执行一次（MySQL 不支持 ADD COLUMN IF NOT EXISTS）。

ALTER TABLE tb_voucher_order
    ADD COLUMN message_id VARCHAR(64) NULL COMMENT 'MQ 消息 id，消费幂等用' AFTER voucher_id;

ALTER TABLE tb_voucher_order
    ADD UNIQUE KEY uk_message_id (message_id);

-- 查「某用户对某券是否已有有效订单」
ALTER TABLE tb_voucher_order
    ADD KEY idx_user_voucher (user_id, voucher_id);

-- 超时任务、支付都按状态过滤
ALTER TABLE tb_voucher_order
    ADD KEY idx_status_time (status, create_time);
