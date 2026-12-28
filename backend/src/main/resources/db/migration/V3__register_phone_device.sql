-- 注册时填写手机号（用于找回密码），并限制一个设备只能注册一个账号。
-- 两列均可为空，已有账号不受影响；唯一约束允许多个 NULL。
-- 每条 ALTER 只做一个操作，保证测试用的 H2（MySQL 模式）与 MySQL 都能执行。
ALTER TABLE users ADD COLUMN phone VARCHAR(20) NULL;
ALTER TABLE users ADD COLUMN register_device_id VARCHAR(128) NULL;
ALTER TABLE users ADD CONSTRAINT uk_users_phone UNIQUE (phone);
ALTER TABLE users ADD CONSTRAINT uk_users_register_device_id UNIQUE (register_device_id);
