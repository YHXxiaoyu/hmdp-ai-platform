-- Phase 6：演示账号初始化密码
-- 明文密码：123456（BCrypt 哈希，$2a$10$...）
-- 只用于演示环境，生产环境不要预置弱密码。

UPDATE tb_user
SET password = '$2a$10$cQaZBpBSMjhOcaey5wpT/up2IL1a0f9ReamPsKfAscsCOo9CUk2ve'
WHERE phone IN ('13686869696', '13838411438', '13456789001');
