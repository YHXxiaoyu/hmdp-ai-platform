-- Phase 5.3 补充：店铺营业状态
--
-- 为什么用状态而不是物理删除：
--   券、预约、订单、评价都引用 shop_id，直接 DELETE 会把历史数据变成孤儿。
--   停业（status=2）只是不再对外展示，数据完整保留，还能重新上架。
--
-- 执行一次即可。

ALTER TABLE tb_shop
    ADD COLUMN status TINYINT(1) NOT NULL DEFAULT 1
        COMMENT '店铺状态：1营业 2停业' AFTER open_hours;

ALTER TABLE tb_shop
    ADD KEY idx_status (status);
