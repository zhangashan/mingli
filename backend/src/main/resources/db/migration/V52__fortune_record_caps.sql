-- S-01：fortune_records 增加去重键（凭证指纹 + 专题参数）与存储字节数，用于限制每人记录总量。
ALTER TABLE fortune_records ADD COLUMN dedupe_key CHAR(64) NULL;
ALTER TABLE fortune_records ADD COLUMN stored_bytes INT NOT NULL DEFAULT 0;
UPDATE fortune_records SET stored_bytes = OCTET_LENGTH(input_json) + OCTET_LENGTH(chart_json) + OCTET_LENGTH(report_json);
CREATE INDEX idx_record_user_dedupe ON fortune_records (user_id, dedupe_key);
CREATE INDEX idx_record_guest_dedupe ON fortune_records (guest_session_id, dedupe_key);
