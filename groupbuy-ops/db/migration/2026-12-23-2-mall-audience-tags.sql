-- 商城登记拼团活动可选的人群标签，成员仍由商城服务返回。
CREATE TABLE ops_mall_audience_tag (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '分页排序主键',
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    tag_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '商城标签 ID',
    tag_name VARCHAR(128) NOT NULL COMMENT '标签展示名称',
    enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否允许新活动选择',
    available_to_shops TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否向商城旗下店铺开放',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ops_mall_audience_tag (mall_id, tag_id),
    KEY idx_ops_mall_audience_tag_page (mall_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
