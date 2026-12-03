-- =============================================================
-- Phase 6：退款，支付单状态新增 refunded
--
-- 只更新注释，不改类型；varchar 本身已经能存。
-- =============================================================
ALTER TABLE `tb_payment`
  MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'pending'
  COMMENT 'pending / paid / closed / refunded';
