-- 运营后台：用户角色与状态、站点配置。
-- 每条 ALTER 只做一个操作，保证测试用的 H2（MySQL 模式）与 MySQL 8 都能执行。
ALTER TABLE users ADD COLUMN role VARCHAR(16) NOT NULL DEFAULT 'USER';
ALTER TABLE users ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE';

CREATE TABLE site_configs (
  config_key   VARCHAR(64) PRIMARY KEY,
  config_value TEXT,
  updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO site_configs (config_key, config_value) VALUES
('announcement_enabled', 'false'),
('announcement_text', ''),
('maintenance_mode', 'false'),
('maintenance_message', '系统正在维护中，请稍后再试。'),
('registration_enabled', 'true');
