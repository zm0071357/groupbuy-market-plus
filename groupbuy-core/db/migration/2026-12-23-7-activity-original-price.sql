-- 固定升级前商城活动沿用的目录原价。已有活动快照及空归属样例保持原值。
UPDATE sc_sku_activity AS mapping
JOIN sku ON sku.mall_id = mapping.mall_id
    AND sku.merchant_id = mapping.merchant_id
    AND sku.goods_id = mapping.goods_id
    AND sku.source = mapping.source
    AND sku.channel = mapping.channel
SET mapping.campaign_original_price = sku.original_price
WHERE mapping.mall_id <> '' AND mapping.campaign_original_price IS NULL;
