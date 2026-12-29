-- 网站公告由单条升级为多条。旧的 site_configs.announcement_enabled / announcement_text 保留不删。
CREATE TABLE announcements (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  title        VARCHAR(255) NOT NULL,
  content      TEXT NOT NULL,
  type         VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
  pinned       TINYINT(1) NOT NULL DEFAULT 0,
  status       VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  start_at     DATETIME NULL,
  end_at       DATETIME NULL,
  created_by   BIGINT NULL,
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  published_at DATETIME NULL,
  KEY idx_announcements_public (status, pinned, published_at),
  KEY idx_announcements_status_type (status, type),
  KEY idx_announcements_window (start_at, end_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 旧公告正文不为空时迁成一条 NORMAL 公告；旧开关为关闭时迁为 OFFLINE，否则为 PUBLISHED。
INSERT INTO announcements (title, content, type, pinned, status, start_at, end_at, created_by, created_at, updated_at, published_at)
SELECT '网站公告',
       t.txt,
       'NORMAL',
       0,
       CASE WHEN LOWER(TRIM(COALESCE(e.enabled, 'false'))) = 'true' THEN 'PUBLISHED' ELSE 'OFFLINE' END,
       NULL,
       NULL,
       NULL,
       CURRENT_TIMESTAMP,
       CURRENT_TIMESTAMP,
       CASE WHEN LOWER(TRIM(COALESCE(e.enabled, 'false'))) = 'true' THEN CURRENT_TIMESTAMP ELSE NULL END
FROM (SELECT TRIM(config_value) AS txt FROM site_configs WHERE config_key = 'announcement_text') t
CROSS JOIN (SELECT MAX(config_value) AS enabled FROM site_configs WHERE config_key = 'announcement_enabled') e
WHERE t.txt IS NOT NULL AND t.txt <> '';
