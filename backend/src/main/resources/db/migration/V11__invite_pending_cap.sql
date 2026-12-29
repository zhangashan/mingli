-- 顺延的待发邀请奖励累计上限（每个邀请人），默认 30。
INSERT INTO site_configs (config_key, config_value) SELECT 'quota_invite_pending_cap', '30'
WHERE NOT EXISTS (SELECT 1 FROM site_configs WHERE config_key = 'quota_invite_pending_cap');
