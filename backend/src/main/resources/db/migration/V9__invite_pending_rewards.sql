-- 邀请奖励改为待发放：注册时记为 PENDING，被邀请人首次成功测算后结算。
ALTER TABLE invitations ADD COLUMN register_ip_bucket VARCHAR(80) NULL;
ALTER TABLE invitations ADD COLUMN settled_at DATETIME NULL;
CREATE INDEX idx_invitations_ip_code ON invitations (invite_code, register_ip_bucket, created_at);
CREATE INDEX idx_invitations_inviter_settled ON invitations (inviter_id, status, settled_at);

INSERT INTO site_configs (config_key, config_value) SELECT 'quota_invite_daily_cap', '5'
WHERE NOT EXISTS (SELECT 1 FROM site_configs WHERE config_key = 'quota_invite_daily_cap');
