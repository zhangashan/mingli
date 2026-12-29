-- 后台与用户站新增能力：礼品码、测算事件（报表）、账号注销标记、板块开关、联系作者二维码。
-- 每条语句保持简单，兼容测试用 H2（MySQL 模式）与 MySQL 8。

-- 账号注销：只打标记，不删除数据；手机号与注册设备的唯一约束继续生效，注销后不能用同一手机号/设备重新注册。
ALTER TABLE users ADD COLUMN cancelled TINYINT(1) NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN cancelled_at DATETIME NULL;
ALTER TABLE users ADD COLUMN cancel_reason VARCHAR(255) NULL;
ALTER TABLE users ADD COLUMN cancel_operator VARCHAR(64) NULL;

-- 礼品码。status 只存 ACTIVE / DISABLED；EXPIRED、EXHAUSTED 按有效期与已兑次数实时计算。
-- max_redemptions 为 NULL 表示不限总次数（仅通用码）。code 统一存大写。
CREATE TABLE gift_codes (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  code            VARCHAR(32) NOT NULL,
  type            VARCHAR(16) NOT NULL,
  grant_quota     INT NOT NULL,
  max_redemptions INT NULL,
  redeemed_count  INT NOT NULL DEFAULT 0,
  valid_from      DATETIME NULL,
  valid_to        DATETIME NULL,
  status          VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  remark          VARCHAR(255) NULL,
  created_by      BIGINT NULL,
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_gift_codes_code UNIQUE (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 兑换记录。唯一约束保证同一用户对同一礼品码只能兑换一次。
CREATE TABLE gift_code_redemptions (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  gift_code_id BIGINT NOT NULL,
  user_id      BIGINT NOT NULL,
  grant_quota  INT NOT NULL,
  redeemed_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_gift_redemption_user UNIQUE (gift_code_id, user_id),
  KEY idx_gift_redemption_time (redeemed_at),
  KEY idx_gift_redemption_user (user_id, redeemed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 测算事件，仅用于数据报表。只记录板块、调用者标识与时间，不保存任何出生信息或测算内容。
-- subject_type：USER / GUEST / ANON；subject_key：用户 ID、游客会话 ID 或匿名标识的 SHA-256。
CREATE TABLE reading_events (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  module       VARCHAR(16) NOT NULL,
  subject_type VARCHAR(8) NOT NULL,
  user_id      BIGINT NULL,
  subject_key  CHAR(64) NULL,
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_reading_events_time (created_at),
  KEY idx_reading_events_user_time (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 登录用户的活跃日（北京时间自然日），用于留存统计。每个用户每天最多一行。
CREATE TABLE user_activity_days (
  user_id       BIGINT NOT NULL,
  activity_date DATE NOT NULL,
  PRIMARY KEY (user_id, activity_date),
  KEY idx_user_activity_date (activity_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 板块开关，默认全部开启。
INSERT INTO site_configs (config_key, config_value) VALUES
('module_enabled_BAZI', 'true'),
('module_enabled_MEIHUA', 'true'),
('module_enabled_QIONGTONG', 'true'),
('module_enabled_LIUYAO', 'true'),
('module_enabled_XIAOLIUREN', 'true'),
('module_enabled_SANMING', 'true');
