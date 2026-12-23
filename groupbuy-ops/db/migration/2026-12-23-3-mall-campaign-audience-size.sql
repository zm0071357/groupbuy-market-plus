-- 扩大大促规则存储空间，兼容已保存规则并支持包含更多人群标签的草稿和发布记录。
ALTER TABLE ops_campaign MODIFY COLUMN campaign_rules LONGTEXT NULL;
