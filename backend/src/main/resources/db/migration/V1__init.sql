CREATE TABLE users (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  username        VARCHAR(32)  NOT NULL UNIQUE,
  password_hash   VARCHAR(100) NOT NULL,
  nickname        VARCHAR(32)  NOT NULL,
  pref_true_solar TINYINT(1)   NOT NULL DEFAULT 0,
  pref_birthplace_code VARCHAR(12) NULL,
  pref_children_school VARCHAR(20) NOT NULL DEFAULT 'ZHENQUAN_GUANSHA',
  default_profile_id BIGINT NULL,
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE guest_sessions (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  guest_token  VARCHAR(64) NOT NULL UNIQUE,
  claimed_by_user_id BIGINT NULL,
  claimed_at   DATETIME NULL,
  expires_at   DATETIME NOT NULL,
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_seen_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_guest_claimed (claimed_by_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE bazi_profiles (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id         BIGINT NULL,
  guest_session_id BIGINT NULL,
  name            VARCHAR(32) NOT NULL,
  relation        VARCHAR(10) NOT NULL DEFAULT 'OTHER',
  gender          VARCHAR(6)  NOT NULL,             -- MALE / FEMALE
  calendar_type   VARCHAR(8)  NOT NULL,             -- SOLAR / LUNAR / PILLARS
  solar_date      DATE NULL,
  lunar_year      SMALLINT NULL,
  lunar_month     TINYINT NULL,
  lunar_day       TINYINT NULL,
  lunar_leap_month TINYINT(1) NOT NULL DEFAULT 0,
  birth_time      TIME NULL,
  hour_unknown    TINYINT(1) NOT NULL DEFAULT 0,
  input_pillars   VARCHAR(16) NULL,                 -- 直接输入八字，如 "戊寅 甲子 甲辰 甲戌"
  birth_year      SMALLINT NULL,
  true_solar_time TINYINT(1) NOT NULL DEFAULT 0,
  birthplace_code VARCHAR(12) NULL,
  birthplace_name VARCHAR(64) NULL,
  longitude       DECIMAL(6,2) NULL,
  children_school VARCHAR(20) NOT NULL DEFAULT 'ZHENQUAN_GUANSHA',
  year_pillar     CHAR(2) NOT NULL,
  month_pillar    CHAR(2) NOT NULL,
  day_pillar      CHAR(2) NOT NULL,
  hour_pillar     CHAR(2) NULL,                     -- 时辰不详为 NULL
  solar_datetime  DATETIME NULL,                    -- 换算后的公历北京时间
  chart_json      JSON NOT NULL,                    -- 排盘结果快照（Chart）
  is_default      TINYINT(1) NOT NULL DEFAULT 0,
  remark          VARCHAR(255) NULL,
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_profile_user (user_id),
  KEY idx_profile_guest (guest_session_id),
  CONSTRAINT chk_profile_owner CHECK ((user_id IS NULL) <> (guest_session_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE fortune_records (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id         BIGINT NULL,
  guest_session_id BIGINT NULL,
  profile_id      BIGINT NULL,                      -- 从档案发起时记录
  topic           VARCHAR(16) NOT NULL,             -- OVERALL / YEAR / MARRIAGE / ...
  target_year     SMALLINT NULL,
  children_school VARCHAR(20) NOT NULL DEFAULT 'ZHENQUAN_GUANSHA',
  gender          VARCHAR(6) NOT NULL,
  input_json      JSON NOT NULL,                    -- BirthInput + ChartOptions 原文
  pillars_text    VARCHAR(16) NOT NULL,
  chart_json      JSON NOT NULL,                    -- Chart 快照
  report_json     JSON NOT NULL,                    -- Report 快照（含 citations）
  summary_text    VARCHAR(500) NULL,
  rule_set_version VARCHAR(20) NOT NULL,
  favorite        TINYINT(1) NOT NULL DEFAULT 0,
  share_token     VARCHAR(64) NULL UNIQUE,
  share_show_birth TINYINT(1) NOT NULL DEFAULT 0,
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_record_user_time (user_id, created_at),
  KEY idx_record_guest (guest_session_id),
  KEY idx_record_profile (profile_id),
  CONSTRAINT chk_record_owner CHECK ((user_id IS NULL) <> (guest_session_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE birthplaces (
  code       VARCHAR(12) PRIMARY KEY,
  parent_code VARCHAR(12) NULL,
  name       VARCHAR(64) NOT NULL,
  longitude  DECIMAL(6,2) NULL,
  sort_order INT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
