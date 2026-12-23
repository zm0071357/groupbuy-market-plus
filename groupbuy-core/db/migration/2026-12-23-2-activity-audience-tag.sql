-- 商城活动可固定引用一个参与人群标签，已有活动为空表示不限。
ALTER TABLE activity
    ADD COLUMN required_audience_tag_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '商城活动必需人群标签 ID，空表示不限';
