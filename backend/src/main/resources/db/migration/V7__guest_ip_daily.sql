-- 游客每日次数拆分为两个上限：设备按 quota_guest_daily（默认 3），出口 IP 按 quota_guest_ip_daily（默认 30）。
-- 同一运营商 / 办公网出口 IP 下的多个游客不再共用每设备 3 次的额度。
INSERT INTO site_configs (config_key, config_value) VALUES ('quota_guest_ip_daily', '30');
