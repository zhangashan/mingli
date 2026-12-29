-- 测算历史预留合盘（HEPAN）：分别保存甲方、乙方的输入摘要，便于前端分两方展示。
-- 合盘的自动记录与重新打开时的双盘续看凭证，待与 feature/hepan 合并后接通。
ALTER TABLE reading_history ADD COLUMN party_a_summary VARCHAR(250) NULL;
ALTER TABLE reading_history ADD COLUMN party_b_summary VARCHAR(250) NULL;
