-- 免费测算次数、次数流水、游客每日用量与邀请关系。
-- 语句保持简单，兼容测试用 H2（MySQL 模式）与 MySQL 8。

INSERT INTO site_configs (config_key, config_value) VALUES
('quota_initial', '99'),
('quota_guest_daily', '3'),
('quota_invite_reward', '10');

-- 余额独立成表，只用条件 UPDATE 修改，避免 JPA 回写 users 时覆盖。
-- invite_code 在启动回填或首次读取时由 SecureRandom 生成。
CREATE TABLE user_quotas (
  user_id     BIGINT PRIMARY KEY,
  remaining   INT NOT NULL DEFAULT 0,
  invite_code VARCHAR(16) NULL,
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_user_quotas_invite_code UNIQUE (invite_code),
  CONSTRAINT chk_user_quotas_remaining CHECK (remaining >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE quota_ledger (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id       BIGINT NOT NULL,
  delta         INT NOT NULL,
  balance_after INT NOT NULL,
  reason        VARCHAR(32) NOT NULL,
  ref           VARCHAR(128) NULL,
  note          VARCHAR(255) NULL,
  operator_id   BIGINT NULL,
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_quota_ledger_user (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 游客按北京时间自然日计数；subject_type 为 DEVICE / IP，subject_hash 为 SHA-256。
CREATE TABLE guest_quota_usage (
  usage_date   DATE NOT NULL,
  subject_type VARCHAR(8) NOT NULL,
  subject_hash CHAR(64) NOT NULL,
  used_count   INT NOT NULL DEFAULT 0,
  PRIMARY KEY (usage_date, subject_type, subject_hash)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE invitations (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  inviter_id  BIGINT NOT NULL,
  invitee_id  BIGINT NOT NULL,
  invite_code VARCHAR(16) NOT NULL,
  status      VARCHAR(24) NOT NULL,
  reward      INT NOT NULL DEFAULT 0,
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_invitations_invitee UNIQUE (invitee_id),
  KEY idx_invitations_inviter (inviter_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 账号用过的设备（注册设备与登录后上报的设备）。后台解绑设备不清除此表。
CREATE TABLE user_devices (
  user_id    BIGINT NOT NULL,
  device_id  VARCHAR(128) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, device_id),
  KEY idx_user_devices_device (device_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 已发放过邀请奖励的设备 / 手机号摘要，同一标识只奖励一次。
CREATE TABLE invite_reward_marks (
  mark_type     VARCHAR(8) NOT NULL,
  mark_hash     CHAR(64) NOT NULL,
  invitation_id BIGINT NOT NULL,
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (mark_type, mark_hash)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 存量用户一次性发放当前默认次数（99）。
INSERT INTO user_quotas (user_id, remaining) SELECT id, 99 FROM users;
INSERT INTO quota_ledger (user_id, delta, balance_after, reason, ref, note)
  SELECT user_id, remaining, remaining, 'INITIAL_GRANT', 'migration:V6', '存量用户初始次数' FROM user_quotas;
INSERT INTO user_devices (user_id, device_id)
  SELECT id, register_device_id FROM users WHERE register_device_id IS NOT NULL;
