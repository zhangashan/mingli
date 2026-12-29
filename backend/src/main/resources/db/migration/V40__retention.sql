-- 留存功能：测算历史、收藏、个人笔记、每日签到。
-- 版本号使用分配给留存功能的 V40–V49 区间；语句保持简单，兼容测试用 H2（MySQL 模式）与 MySQL 8。

-- 测算历史：六个板块每次测算一条。record_id 指向八字 fortune_records（结果引用），记录被删除后置空，历史仍可凭快照打开。
CREATE TABLE reading_history (
  id               BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id          BIGINT NULL,
  guest_session_id BIGINT NULL,
  module           VARCHAR(16) NOT NULL,
  topic            VARCHAR(32) NULL,
  title            VARCHAR(120) NOT NULL,
  input_summary    VARCHAR(500) NULL,
  result_summary   VARCHAR(500) NULL,
  record_id        BIGINT NULL,
  input_json       LONGTEXT NULL,
  result_json      LONGTEXT NOT NULL,
  created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_reading_history_user (user_id, id),
  KEY idx_reading_history_guest (guest_session_id, id),
  KEY idx_reading_history_record (record_id),
  CONSTRAINT chk_reading_history_owner CHECK ((user_id IS NULL) <> (guest_session_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 收藏：某条结论（CONCLUSION）或某段古籍原文（CLASSIC）。content_hash 用于同一内容去重。
CREATE TABLE user_favorites (
  id               BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id          BIGINT NULL,
  guest_session_id BIGINT NULL,
  kind             VARCHAR(16) NOT NULL,
  module           VARCHAR(16) NULL,
  title            VARCHAR(200) NULL,
  content          TEXT NOT NULL,
  source_label     VARCHAR(200) NULL,
  ref_key          VARCHAR(128) NULL,
  history_id       BIGINT NULL,
  content_hash     CHAR(64) NOT NULL,
  created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_user_favorites_user (user_id, id),
  KEY idx_user_favorites_guest (guest_session_id, id),
  CONSTRAINT chk_user_favorites_owner CHECK ((user_id IS NULL) <> (guest_session_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 个人笔记：挂在一条测算历史（HISTORY）或一份命盘档案（PROFILE）上，纯文本，最多 2000 字。
CREATE TABLE user_notes (
  id               BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id          BIGINT NULL,
  guest_session_id BIGINT NULL,
  target_type      VARCHAR(16) NOT NULL,
  target_id        BIGINT NOT NULL,
  content          VARCHAR(2000) NOT NULL,
  created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_user_notes_user (user_id, id),
  KEY idx_user_notes_guest (guest_session_id, id),
  KEY idx_user_notes_target (target_type, target_id),
  CONSTRAINT chk_user_notes_owner CHECK ((user_id IS NULL) <> (guest_session_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 每日签到：仅登录用户；唯一约束保证同一用户同一天（北京时间）只能签到一次。
CREATE TABLE user_checkins (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id      BIGINT NOT NULL,
  checkin_date DATE NOT NULL,
  streak       INT NOT NULL DEFAULT 1,
  reward       INT NOT NULL DEFAULT 0,
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_user_checkins_user_date UNIQUE (user_id, checkin_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO site_configs (config_key, config_value) VALUES
('checkin_reward', '1'),
('checkin_enabled', 'true');
