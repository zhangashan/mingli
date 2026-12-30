-- 按用户开放内容类别：管理员为指定用户单独开放的内容类别。所有用户默认没有任何记录（即全部不开放）。
-- 某类别对某用户显示 = content_switches 中该类别未隐藏，且本表存在该用户该类别的记录。
CREATE TABLE user_content_grants (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id    BIGINT NOT NULL,
  category   VARCHAR(32) NOT NULL,
  granted_by VARCHAR(64) NULL,
  created_at DATETIME NOT NULL,
  CONSTRAINT uk_user_content_grants UNIQUE (user_id, category)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE INDEX idx_user_content_grants_category ON user_content_grants (category);
