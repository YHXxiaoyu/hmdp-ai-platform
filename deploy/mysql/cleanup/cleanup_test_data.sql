-- =============================================================
-- 开发环境测试数据清理
--
-- 只用于本地 / 演示环境，不要在生产执行。
-- 建议先备份，再把日期条件改成你要清理的时间段。
-- =============================================================

-- 1. 已取消的秒杀测试订单（不影响库存，库存早就回补过了）
--    按日期截断，避免误删真实订单
DELETE FROM tb_voucher_order
WHERE status = 4
  AND create_time < '2026-12-01 00:00:00';

-- 2. 验收时创建的测试店铺及其关联数据
--    先删子表，再删主表，避免留下孤儿数据
DELETE FROM tb_shop_booking
WHERE shop_id IN (SELECT id FROM tb_shop WHERE name LIKE '验收测试%');

DELETE FROM tb_shop_reply
WHERE shop_id IN (SELECT id FROM tb_shop WHERE name LIKE '验收测试%');

-- 秒杀券的库存表要先删（按券标题关联）
DELETE sv FROM tb_seckill_voucher sv
JOIN tb_voucher v ON sv.voucher_id = v.id
WHERE v.title LIKE '验收测试%';

DELETE FROM tb_voucher
WHERE title LIKE '验收测试%';

DELETE FROM tb_blog_comments
WHERE content LIKE '验收测试%';

DELETE FROM tb_shop
WHERE name LIKE '验收测试%';

-- 3. Redis 里的测试库存 key 需要手动清理（SQL 管不到 Redis）
--    先查出被删掉的秒杀券 id，再执行：
--    redis-cli -h <host> -a <password> DEL seckill:stock:<voucherId>
--    以及测试用户产生的限购集合：
--    redis-cli -h <host> -a <password> --scan --pattern 'seckill:order:*' | \
--      xargs -r redis-cli -h <host> -a <password> DEL

-- 4. 可选：清空发件箱里的残留消息（确认没有在途订单后再做）
--    redis-cli -h <host> -a <password> DEL seckill:outbox seckill:outbox:dead
