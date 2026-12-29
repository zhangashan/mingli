-- 八字深度报告 PDF 导出：每份消耗次数，默认 1，后台可改。
INSERT INTO site_configs (config_key, config_value) VALUES ('report_pdf_cost', '1');

-- 已付费报告的免重复扣次凭证。只存调用者与报告指纹的 SHA-256，不存姓名、出生信息或 PDF 内容。
CREATE TABLE report_pdf_grants (
  owner_hash  CHAR(64) NOT NULL,
  fingerprint CHAR(64) NOT NULL,
  cost        INT NOT NULL DEFAULT 0,
  created_at  DATETIME NOT NULL,
  expires_at  DATETIME NOT NULL,
  PRIMARY KEY (owner_hash, fingerprint),
  KEY idx_report_pdf_grants_expires (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
