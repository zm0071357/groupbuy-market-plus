-- 在多标签迁移后执行。扩宽标签列表和发布快照，避免大人群规则被截断。
ALTER TABLE activity
    MODIFY COLUMN required_audience_tag_ids LONGTEXT CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '商城活动所选人群标签 ID，以逗号分隔';

ALTER TABLE group_buy_shop_daily_publication
    MODIFY COLUMN publication_request LONGTEXT NULL COMMENT '已生效报价快照，用于幂等校验';

ALTER TABLE group_buy_campaign_product
    MODIFY COLUMN campaign_request LONGTEXT NULL COMMENT '用于幂等比较的已审大促报名意图';
