-- ID 不包含逗号，最多 20 个 64 字符 ID，另预留 19 个分隔符。
-- NULL 保留旧单标签列的语义，新规则使用排序后的 ID 和明确的匹配方式。
ALTER TABLE activity
    ADD COLUMN required_audience_tag_ids VARCHAR(1299) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '商城活动所选人群标签 ID，以逗号分隔',
    ADD COLUMN audience_tag_match_mode VARCHAR(3) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT 'ANY 命中任一标签，ALL 命中全部标签',
    ADD CONSTRAINT chk_activity_audience_tag_match_mode CHECK (audience_tag_match_mode IN ('ANY','ALL'));
