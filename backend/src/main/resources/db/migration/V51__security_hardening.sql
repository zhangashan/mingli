-- 安全加固（7ffbef6 复测）：收藏去重唯一约束、历史去重键与快照大小、邀请累计奖励上限。
-- 每条语句只做一个操作，兼容 H2（MySQL 模式）与 MySQL 8。

-- R-08：先清掉可能已存在的重复收藏（保留最早一条），再加唯一约束。NULL 不参与唯一判断。
DELETE FROM user_favorites WHERE id IN (
  SELECT id FROM (
    SELECT f.id FROM user_favorites f JOIN user_favorites o
      ON o.content_hash = f.content_hash AND o.id < f.id
     AND (o.user_id = f.user_id OR o.guest_session_id = f.guest_session_id)
  ) d
);
ALTER TABLE user_favorites ADD CONSTRAINT uk_user_favorites_user_hash UNIQUE (user_id, content_hash);
ALTER TABLE user_favorites ADD CONSTRAINT uk_user_favorites_guest_hash UNIQUE (guest_session_id, content_hash);

-- R-01：dedupe_key 用于免扣续看时复用已有历史；snapshot_bytes 用于限制每人历史总大小。
ALTER TABLE reading_history ADD COLUMN dedupe_key CHAR(64) NULL;
ALTER TABLE reading_history ADD COLUMN snapshot_bytes INT NOT NULL DEFAULT 0;
CREATE INDEX idx_reading_history_dedupe ON reading_history (dedupe_key);

-- R-03：每个邀请人累计最多获得的邀请奖励次数，默认 100。
INSERT INTO site_configs (config_key, config_value) SELECT 'quota_invite_total_cap', '100'
WHERE NOT EXISTS (SELECT 1 FROM site_configs WHERE config_key = 'quota_invite_total_cap');
