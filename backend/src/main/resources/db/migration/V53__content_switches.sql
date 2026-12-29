-- 内容显示控制：每个内容类别一个隐藏开关，默认关闭（内容照常显示）。
CREATE TABLE content_switches (
  category   VARCHAR(32) PRIMARY KEY,
  hidden     BOOLEAN NOT NULL DEFAULT FALSE,
  updated_by VARCHAR(64) NULL,
  updated_at DATETIME NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO content_switches (category) VALUES ('SHENSHA'), ('CHILD_SHA'), ('DEATH_DATE'), ('FEMALE_NEGATIVE'), ('KIN_HARM'), ('GAMBLING_FINANCE'), ('HEALTH'), ('FETAL_SEX'), ('MODERN_ANNOTATION'), ('DISASTER'), ('OTHER');
