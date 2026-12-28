-- 安全加固：JWT 版本号撤销机制与后台操作审计日志
-- 每条 ALTER 只做一个操作，兼容 H2（MySQL 模式）与 MySQL 8。
ALTER TABLE users ADD COLUMN token_version INT NOT NULL DEFAULT 0;

CREATE TABLE admin_audit_logs (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  admin_id    BIGINT        NOT NULL,
  action      VARCHAR(64)   NOT NULL,
  target_type VARCHAR(64)   NOT NULL,
  target_id   VARCHAR(128)  NULL,
  client_ip   VARCHAR(64)   NULL,
  detail      VARCHAR(1000) NULL,
  created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_admin_audit_admin_time (admin_id, created_at),
  INDEX idx_admin_audit_action_time (action, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
