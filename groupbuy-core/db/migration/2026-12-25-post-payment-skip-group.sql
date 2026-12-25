-- 先应用商城及店铺归属、免拼账本和商城免拼规则迁移。执行与切换期间暂停交易及免拼配置写入。
ALTER TABLE group_buy_team
    ADD COLUMN tiered TINYINT(1) NULL COMMENT '开团时是否阶梯组队，NULL 为无法核实的历史组队';

-- 单档普通团同样可能有档位编号。只有活动映射与开团快照匹配时才给在途团补标记。
UPDATE group_buy_team t
JOIN sc_sku_activity m ON m.mall_id = t.mall_id AND m.merchant_id = t.merchant_id
    AND m.activity_id = t.activity_id AND m.goods_id = t.goods_id AND m.source = t.source AND m.channel = t.channel
SET t.tiered = COALESCE(JSON_LENGTH(m.tiers_json) > 1, FALSE)
WHERE t.mall_id <> '' AND t.status = 0
  AND ((t.tier_id IS NULL AND (m.tiers_json IS NULL OR JSON_LENGTH(m.tiers_json) = 0))
    OR (JSON_TYPE(m.tiers_json) = 'ARRAY' AND (JSON_LENGTH(m.tiers_json) > 1
        OR (JSON_LENGTH(m.tiers_json) = 1
          AND JSON_EXTRACT(m.tiers_json, '$[0].tierId') = t.tier_id
          AND JSON_EXTRACT(m.tiers_json, '$[0].targetCount') = t.target_count))));

-- 历史账户及订单账本保留。新商城账户按精确用户编号归集，空商城继续沿用原账户。
ALTER TABLE group_buy_skip_account
    ADD COLUMN mall_user_key VARBINARY(256) NOT NULL DEFAULT '' COMMENT '商城用户精确字节，历史账户留空',
    DROP PRIMARY KEY,
    ADD PRIMARY KEY (mall_id, merchant_id, user_id, source, channel, mall_user_key);

-- 从原有有效账本初始化新账户，保留既有累计、未释放占用和已用机会。已撤销和已释放记录无需入账。
INSERT INTO group_buy_skip_account
    (mall_id, merchant_id, user_id, source, channel, mall_user_key, earned_count, held_count, used_count)
SELECT mall_id, '', CONVERT(user_key USING utf8mb4), '', '', user_key,
       SUM(state = 'EARNED'), SUM(state = 'HELD'), SUM(state = 'USED')
FROM (
    SELECT mall_id, CAST(user_id AS BINARY) AS user_key, state
    FROM group_buy_skip_record
    WHERE mall_id <> '' AND state IN ('EARNED', 'HELD', 'USED')
) ledger
GROUP BY mall_id, user_key;

-- 新订单状态 4 表示成团结算完成，旧的已成团订单不重复入账。
-- 回滚前暂停交易，对账切换后的余额变化，并恢复旧应用可识别的订单状态。
-- UPDATE group_buy_team_order SET status = 1 WHERE status = 4;
