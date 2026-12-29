-- 留言反馈（私信式，不公开展示）。游客提交时 user_id 为空，记录设备号与 IP 用于限流。
CREATE TABLE feedback (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id         BIGINT NULL,
  guest_device_id VARCHAR(128) NULL,
  ip              VARCHAR(64) NULL,
  type            VARCHAR(16) NOT NULL,
  content         VARCHAR(2000) NOT NULL,
  contact         VARCHAR(200) NULL,
  status          VARCHAR(16) NOT NULL DEFAULT 'NEW',
  admin_note      VARCHAR(2000) NULL,
  handled_by      BIGINT NULL,
  handled_at      DATETIME NULL,
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_feedback_user_time (user_id, id),
  KEY idx_feedback_status_time (status, created_at),
  KEY idx_feedback_device_time (guest_device_id, created_at),
  KEY idx_feedback_ip_time (ip, created_at),
  KEY idx_feedback_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 提交限流串行化用的锁行：提交事务先锁住 global 行，再统计当日条数并写入，避免并发下超出每日上限。
CREATE TABLE feedback_rate_lock (
  lock_key VARCHAR(32) PRIMARY KEY
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO feedback_rate_lock (lock_key) VALUES ('global');
