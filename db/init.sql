-- MySQL 8 首次部署脚本，核心与开放平台使用共享库。
-- 仅在全新或已确认无表的目标库执行。已部署环境按 README 应用所需迁移。
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `groupbuy-market-plus`
    DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `groupbuy-market-plus`;

-- 核心服务基础表。字段与索引依据持久化对象、Mapper 和迁移前置条件。
CREATE TABLE activity (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    activity_id BIGINT NOT NULL COMMENT '活动编号，由活动运营管理迁移添加唯一约束',
    activity_name VARCHAR(128) NOT NULL COMMENT '拼团活动名称',
    discount_expr VARCHAR(255) NOT NULL DEFAULT '' COMMENT '折扣编号组合，空串表示没有普通优惠配置',
    group_type TINYINT NOT NULL COMMENT '0 自动成团，1 达到目标人数成团',
    take_limit_count INT NOT NULL COMMENT '每用户最多参与次数',
    target INT NOT NULL COMMENT '成团目标人数',
    valid_time INT NOT NULL COMMENT '组队有效期，单位为分钟',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0 创建，1 生效，2 过期，3 废弃',
    start_time DATETIME NOT NULL COMMENT '活动开始时间',
    end_time DATETIME NOT NULL COMMENT '活动结束时间',
    tag_id VARCHAR(64) NULL COMMENT '人群标签编号，未设置时不限定人群',
    tag_scope VARCHAR(32) NULL COMMENT '1 限制可见，2 限制参与，可组合',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拼团活动';

CREATE TABLE discount (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    discount_id INT NOT NULL COMMENT '优惠配置编号',
    discount_name VARCHAR(128) NOT NULL COMMENT '优惠名称',
    discount_desc VARCHAR(512) NULL COMMENT '优惠说明，未配置时为空',
    discount_type TINYINT NOT NULL COMMENT '0 基础优惠，1 人群优惠',
    market_plan VARCHAR(16) NOT NULL COMMENT 'ZJ、MJ、ZK、MZK 或 N',
    market_expr VARCHAR(255) NOT NULL COMMENT '按营销计划解释的优惠表达式',
    tag_id VARCHAR(64) NULL COMMENT '优惠适用的人群标签编号，未配置时为空',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_discount_id (discount_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动优惠配置';

CREATE TABLE sku (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    goods_id VARCHAR(64) NOT NULL COMMENT '内部商品号，支持接入商城的 32 字符商品号',
    goods_name VARCHAR(128) NOT NULL COMMENT '商品名称',
    source VARCHAR(32) NOT NULL COMMENT '业务来源标识',
    channel VARCHAR(32) NOT NULL COMMENT '业务渠道标识',
    original_price DECIMAL(12,2) NOT NULL COMMENT '商品原价，单位为元',
    enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '1 上架，0 下架',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sku_goods_id (goods_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拼团商品';

CREATE TABLE sc_sku_activity (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    goods_id VARCHAR(64) NOT NULL COMMENT '中台内部商品号',
    source VARCHAR(32) NOT NULL COMMENT '业务来源标识',
    channel VARCHAR(32) NOT NULL COMMENT '业务渠道标识',
    activity_id BIGINT NOT NULL COMMENT '拼团活动编号',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (id),
    KEY idx_sku_activity_id (activity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商品来源和渠道的活动映射';

CREATE TABLE crowd_tags (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    tag_id VARCHAR(64) NOT NULL COMMENT '人群标签编号',
    tag_name VARCHAR(128) NOT NULL COMMENT '人群标签名称',
    tag_desc VARCHAR(512) NULL COMMENT '人群标签说明，未配置时为空',
    statistics INT NOT NULL DEFAULT 0 COMMENT '标签覆盖用户数',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_crowd_tag_id (tag_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='人群标签';

CREATE TABLE crowd_tags_job (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    tag_id VARCHAR(64) NOT NULL COMMENT '人群标签编号',
    batch_id VARCHAR(64) NOT NULL COMMENT '标签任务批次编号',
    tag_type INT NOT NULL COMMENT '标签统计类型',
    tag_rule TEXT NOT NULL COMMENT '标签批次计算规则',
    start_time DATETIME NOT NULL COMMENT '统计窗口起点',
    end_time DATETIME NOT NULL COMMENT '统计窗口终点',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0 初始，1 执行计划，2 重置，3 完成',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_crowd_tag_batch (tag_id, batch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='人群标签批次任务';

CREATE TABLE crowd_tags_user (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    tag_id VARCHAR(64) NOT NULL COMMENT '人群标签编号',
    user_id VARCHAR(64) NOT NULL COMMENT '用户编号',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_crowd_tag_user (tag_id, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='人群标签成员';

CREATE TABLE group_buy_team (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    team_id VARCHAR(64) NOT NULL COMMENT '拼团组队编号',
    activity_id BIGINT NOT NULL COMMENT '拼团活动编号',
    goods_id VARCHAR(64) NOT NULL COMMENT '中台内部商品号',
    source VARCHAR(32) NOT NULL COMMENT '业务来源标识',
    channel VARCHAR(32) NOT NULL COMMENT '业务渠道标识',
    original_price DECIMAL(12,2) NOT NULL COMMENT '原价，单位为元',
    deduction_price DECIMAL(12,2) NOT NULL COMMENT '优惠金额，单位为元',
    pay_price DECIMAL(12,2) NOT NULL COMMENT '团员实付价，单位为元',
    target_count INT NOT NULL COMMENT '成团目标人数',
    complete_count INT NOT NULL DEFAULT 0 COMMENT '已完成支付的订单数',
    lock_count INT NOT NULL DEFAULT 0 COMMENT '已锁定的名额数',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0 拼单中，1 完成，2 失败，3 完成后有退单',
    start_time DATETIME NOT NULL COMMENT '组队开始时间',
    end_time DATETIME(3) NOT NULL COMMENT '组队售卖截止时间',
    payment_report_deadline DATETIME(3) NULL COMMENT '支付补报截止时间，进入补报阶段后固定',
    minimum_real_paid_count INT NULL COMMENT '开团时生效的最低真实付款人数，空值表示关闭',
    virtual_completed TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否曾虚拟成团',
    virtual_completed_count INT NOT NULL DEFAULT 0 COMMENT '虚拟成团时补足人数',
    virtual_completion_blocked TINYINT(1) NOT NULL DEFAULT 0 COMMENT '平台违规下架后禁止虚拟成团',
    notify_type VARCHAR(8) NOT NULL COMMENT 'HTTP 或 MQ',
    notify_url VARCHAR(2048) NULL COMMENT '成团 HTTP 回调地址，未配置时为空',
    notify_mq VARCHAR(255) NULL COMMENT '成团 MQ 回调路由键，未配置时为空',
    notify_exchange VARCHAR(255) NULL COMMENT '商城结果 MQ 交换机，历史任务及 HTTP 留空',
    refund_notify_mq VARCHAR(255) NULL COMMENT '退单 MQ 通知路由键，未配置时为空',
    header_refund_notify_url VARCHAR(2048) NULL COMMENT '团长退单 HTTP 回调地址，未配置时为空',
    header_refund_notify_mq VARCHAR(255) NULL COMMENT '团长退单 MQ 回调路由键，未配置时为空',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_group_buy_team_id (team_id),
    KEY idx_team_activity_goods_route (activity_id, goods_id, source, channel),
    KEY idx_team_expiry (status, end_time),
    KEY idx_team_payment_report (status, payment_report_deadline, end_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拼团组队';

CREATE TABLE group_buy_team_order (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    user_id VARCHAR(64) COLLATE utf8mb4_0900_bin NOT NULL COMMENT '下单用户编号，按原始标识比较',
    team_id VARCHAR(64) NOT NULL COMMENT '拼团组队编号',
    order_id VARCHAR(64) NOT NULL COMMENT '拼团订单编号',
    invite_user_id VARCHAR(64) NULL COMMENT '无邀请人时为空',
    activity_id BIGINT NOT NULL COMMENT '拼团活动编号',
    start_time DATETIME NOT NULL COMMENT '锁单时记录的有效期开始时间',
    end_time DATETIME NOT NULL COMMENT '锁单时记录的有效期截止时间',
    goods_id VARCHAR(64) NOT NULL COMMENT '中台内部商品号',
    source VARCHAR(32) NOT NULL COMMENT '业务来源标识',
    channel VARCHAR(32) NOT NULL COMMENT '业务渠道标识',
    original_price DECIMAL(12,2) NOT NULL COMMENT '原价，单位为元',
    deduction_price DECIMAL(12,2) NOT NULL COMMENT '优惠金额，单位为元',
    pay_price DECIMAL(12,2) NOT NULL COMMENT '锁定的实付价，单位为元',
    is_header TINYINT NOT NULL DEFAULT 0 COMMENT '0 团员，1 团长',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0 创建，1 支付完成，2 退单，3 超时关闭，4 成团结算完成',
    timeout_refund TINYINT NOT NULL DEFAULT 0 COMMENT '1 表示开放商城订单由组队超时处理',
    out_trade_no VARCHAR(64) COLLATE utf8mb4_bin NOT NULL COMMENT '外部交易单号，区分大小写',
    out_trade_no_pay_time DATETIME NULL COMMENT '支付确认时间，精确到秒',
    out_refund_no VARCHAR(64) NULL COMMENT '商城退款单号，退款结果未回写时为空',
    out_refund_no_complete_time DATETIME NULL COMMENT '商城退款完成时间，退款结果未回写时为空',
    biz_id VARCHAR(160) NOT NULL COMMENT '活动、用户、组队与角色组成的业务标识',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_group_buy_order_id (order_id),
    -- 商城订单号的唯一约束由交易归属迁移按商城建立。
    KEY idx_order_user_trade (user_id, out_trade_no),
    KEY idx_order_activity_user (activity_id, user_id, status),
    KEY idx_order_activity_goods_route (activity_id, goods_id, source, channel, status),
    KEY idx_order_team_status (team_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拼团订单';

CREATE TABLE notify_task (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    task_id VARCHAR(160) NOT NULL COMMENT '通知任务编号，兼容由组队号和订单号拼接的退款任务',
    activity_id BIGINT NOT NULL COMMENT '拼团活动编号',
    team_id VARCHAR(64) NOT NULL COMMENT '拼团组队编号',
    task_type TINYINT NOT NULL COMMENT '1 至 5 为原拼团任务，6 至 8 为接入商城任务',
    notify_type VARCHAR(8) NOT NULL COMMENT 'HTTP 或 MQ',
    notify_url VARCHAR(2048) NULL COMMENT '任务的 HTTP 回调地址，未单独保存时为空',
    notify_mq VARCHAR(255) NULL COMMENT '任务的 MQ 路由键，非 MQ 任务时为空',
    notify_exchange VARCHAR(255) NULL COMMENT '商城结果 MQ 交换机，历史任务及 HTTP 留空',
    notify_count INT NOT NULL DEFAULT 0 COMMENT '已执行通知次数',
    notify_status TINYINT NOT NULL DEFAULT 0 COMMENT '0 待通知，1 成功，2 待重试，3 失败',
    -- 商城通知重放比较原始字符串，保留 JSON 的键顺序和空白。
    parameter_json MEDIUMTEXT NOT NULL COMMENT '序列化后的通知负载',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_notify_task_id (task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拼团及商城通知任务';

CREATE TABLE invite (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    invite_user_id VARCHAR(64) COLLATE utf8mb4_0900_bin NOT NULL COMMENT '邀请人用户编号，按原始标识比较',
    team_id VARCHAR(64) NOT NULL COMMENT '拼团组队编号',
    invite_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL COMMENT '邀请码，区分大小写',
    invite_success_count INT NOT NULL DEFAULT 0 COMMENT '邀请码成功邀请人数',
    start_time DATETIME NOT NULL COMMENT '邀请码生效时间',
    end_time DATETIME NOT NULL COMMENT '邀请码有效期截止时间',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0 可用，1 不可用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_invite_id (invite_id),
    KEY idx_invite_team_user_status (team_id, invite_user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拼团邀请码';

-- groupbuy-core/db/migration/2026-11-18-tiered-group-buy.sql
-- 先加列再部署应用。历史活动映射和组队均保持 NULL，可继续普通拼团。
ALTER TABLE sc_sku_activity
    ADD COLUMN tiers_json JSON NULL COMMENT '自选拼团档位，按商品、来源和渠道配置';

-- 组队沿用 target_count、original_price 和 pay_price 保存开团时的人数、原价和团员价。
ALTER TABLE group_buy_team
    ADD COLUMN tier_id BIGINT NULL COMMENT '开团时选择的档位 ID，普通团为 NULL';

-- groupbuy-core/db/migration/2026-11-18-2-activity-admin.sql
-- 先执行 2026-11-18-tiered-group-buy.sql。添加唯一索引前按 README 核对历史数据。
ALTER TABLE activity
    ADD COLUMN opening_enabled TINYINT NULL COMMENT '运营活动是否允许开新团，旧活动为 NULL',
    ADD UNIQUE KEY uk_ops_activity_id (activity_id);

ALTER TABLE sc_sku_activity
    ADD UNIQUE KEY uk_ops_goods_route (goods_id, source, channel);

CREATE TABLE group_buy_activity_admin (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '草稿编号，发布后同时用作活动编号',
    activity_id BIGINT NULL COMMENT '发布后的业务活动编号',
    state VARCHAR(12) NOT NULL COMMENT 'DRAFT、PUBLISHED、OFFLINE',
    draft_json JSON NOT NULL COMMENT '活动草稿及档位配置',
    PRIMARY KEY (id)
) ENGINE=InnoDB AUTO_INCREMENT=1000000000 COMMENT='活动草稿及发布管理';

-- groupbuy-core/db/migration/2026-11-18-3-earned-skip-group.sql
-- 先执行档位与运营管理迁移。已有活动未配置免拼价，历史组队均为普通或档位团。
ALTER TABLE sc_sku_activity
    ADD COLUMN skip_group_price DECIMAL(12,2) NULL COMMENT '免拼实付价，NULL 表示禁用';

ALTER TABLE group_buy_team
    ADD COLUMN skip_group TINYINT NOT NULL DEFAULT 0 COMMENT '是否为免拼组队';

-- 机会按用户、来源和渠道累计，计数由订单事务原子更新。
CREATE TABLE group_buy_skip_account (
    user_id VARCHAR(64) NOT NULL COMMENT '用户编号',
    source VARCHAR(32) NOT NULL COMMENT '业务来源标识',
    channel VARCHAR(32) NOT NULL COMMENT '业务渠道标识',
    earned_count BIGINT NOT NULL DEFAULT 0 COMMENT '累计获得的免拼机会次数',
    held_count BIGINT NOT NULL DEFAULT 0 COMMENT '锁单暂占的免拼机会次数',
    used_count BIGINT NOT NULL DEFAULT 0 COMMENT '已使用的免拼机会次数',
    PRIMARY KEY (user_id, source, channel)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户免拼机会账户';

-- 旧订单不导入。订单号键约束防止同一订单重复累计或占用。
CREATE TABLE group_buy_skip_record (
    order_id VARCHAR(64) NOT NULL COMMENT '拼团订单编号',
    user_id VARCHAR(64) NOT NULL COMMENT '用户编号',
    source VARCHAR(32) NOT NULL COMMENT '业务来源标识',
    channel VARCHAR(32) NOT NULL COMMENT '业务渠道标识',
    state VARCHAR(12) NOT NULL COMMENT 'EARNED、REVOKED、HELD、USED、RELEASED',
    PRIMARY KEY (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='免拼机会订单账本';

-- groupbuy-core/db/migration/2026-11-18-4-old-brings-new.sql
-- 先执行档位、运营管理及免拼迁移。历史活动为空，继续按不限新老客的规则交易。
ALTER TABLE sc_sku_activity
    ADD COLUMN eligibility_shop_id VARCHAR(64) NULL COMMENT '老带新活动所属店铺，NULL 为不限新老客';

-- 开团后固定资格所属店铺；历史组队及普通组队默认不限。
ALTER TABLE group_buy_team
    ADD COLUMN eligibility_shop_id VARCHAR(64) NULL COMMENT '开团时保存的老带新店铺';

-- groupbuy-core/db/migration/2026-12-04-1-mall-access.sql
-- 凭证仅存 SHA-256 十六进制摘要。商城 ID 由接入登记确定，使用精确字符比较。
CREATE TABLE group_buy_mall (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '接入商城标识，区分大小写',
    name VARCHAR(100) NOT NULL COMMENT '接入商城名称',
    enabled TINYINT(1) NOT NULL COMMENT '0 停用，1 启用',
    callback_url VARCHAR(2048) NULL COMMENT '入驻联调地址，直接登记为空',
    mall_scope VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'EXTERNAL' COMMENT '商城归属 EXTERNAL 或 INTERNAL',
    owner_account_id BIGINT NULL COMMENT '内部平台首任开发者账号 ID，外部及历史商城可为空',
    notify_type VARCHAR(4) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'HTTP' COMMENT '新团通知通道 HTTP 或 MQ',
    trade_callback_url VARCHAR(2048) NULL COMMENT '新团 HTTPS 交易通知地址',
    mq_exchange VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '新增 MQ 组队的交换机',
    mq_routing_key VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '新增 MQ 组队的精确路由键',
    credential_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '商城接入凭证的 SHA-256 十六进制摘要',
    diagnostic_url VARCHAR(1024) NULL COMMENT '经批准的专用联调通知地址',
    webhook_revision INT NOT NULL DEFAULT 0 COMMENT '生成与启用均递增的操作版本',
    webhook_active_version INT NULL COMMENT '当前签名密钥生成时的版本',
    webhook_active VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '生效密文',
    webhook_pending VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '待启用密文',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最后更新时间',
    PRIMARY KEY (mall_id),
    UNIQUE KEY uk_group_buy_mall_credential_hash (credential_hash),
    KEY idx_group_buy_mall_scope_id (mall_scope, mall_id),
    KEY idx_group_buy_mall_scope_owner_id (mall_scope, owner_account_id, mall_id),
    UNIQUE KEY uk_group_buy_mall_mq_destination (mq_exchange, mq_routing_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT='接入商城及凭证配置';

-- groupbuy-core/db/migration/2026-12-26-1-webhook-key.sql
-- 仅记录操作元数据，不保留已替换的密钥。
CREATE TABLE group_buy_webhook_key_audit (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    revision INT NOT NULL,
    account_id BIGINT NOT NULL COMMENT '商城开发者账号',
    operation VARCHAR(16) NOT NULL COMMENT 'GENERATE 生成或替换待用密钥，ACTIVATE 启用',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (mall_id, revision)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- groupbuy-core/db/migration/2026-12-04-2-mall-activity-scope.sql
-- 在现有活动管理及档位迁移完成后执行。历史商品与活动使用空归属继续服务原商城。
-- 既有 goods_id 和商品路由唯一约束继续生效，开放商品使用中台内部商品号。
ALTER TABLE sku
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '接入商城标识',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识',
    ADD COLUMN external_goods_id VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL COMMENT '商城侧商品标识',
    ADD UNIQUE KEY uk_mall_merchant_goods (mall_id, merchant_id, external_goods_id),
    ADD KEY idx_mall_merchant_sku_page (mall_id, merchant_id, id);

ALTER TABLE group_buy_activity_admin
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '接入商城标识',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识',
    ADD KEY idx_mall_merchant_activity_page (mall_id, merchant_id, id);

ALTER TABLE activity
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '接入商城标识',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识';

ALTER TABLE sc_sku_activity
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '接入商城标识',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识';

-- groupbuy-core/db/migration/2026-12-04-3-mall-trade-scope.sql
-- 先执行商城接入和商品活动归属迁移。执行前用 SHOW CREATE TABLE 检查商品号列宽及索引。
-- 两张交易表的 goods_id 必须可保存 32 字符的内部商品号，out_trade_no 必须可保存 64 字符。
-- 订单原价、折扣及实付列保留原精度。
-- team_id 和 order_id 必须保持全局唯一，供内部组队、库存和消息关联使用。
-- 目标库若另有只按 out_trade_no 或 user_id + out_trade_no 的全局唯一索引，
-- 按真实索引名称另行调整，检查两家商城使用相同订单号都可成功插入。

ALTER TABLE group_buy_team
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '归属商城，空表示历史数据',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识',
    ADD KEY idx_team_mall_activity (mall_id, merchant_id, activity_id);

ALTER TABLE group_buy_team_order
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '归属商城，空表示历史数据',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识',
    ADD COLUMN external_goods_id VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL COMMENT '外部商品号锁单快照',
    ADD COLUMN requested_team_id VARCHAR(64) NULL COMMENT '锁单请求明确指定的组队',
    ADD COLUMN requested_invite_id VARCHAR(64) NULL COMMENT '锁单请求指定的邀请码',
    ADD COLUMN requested_tier_id BIGINT NULL COMMENT '锁单请求明确指定的档位',
    ADD COLUMN reported_paid_amount DECIMAL(14,2) NULL COMMENT '最近一次异常上报的实付金额，单位为元',
    ADD COLUMN reported_paid_at DATETIME(3) NULL COMMENT '最近一次异常上报的支付时间',
    ADD COLUMN mall_order_scope VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin
        GENERATED ALWAYS AS (NULLIF(mall_id, '')) STORED COMMENT '非空商城才约束订单号唯一',
    ADD UNIQUE KEY uk_mall_trade_no (mall_order_scope, out_trade_no),
    ADD KEY idx_mall_trade_lookup (mall_id, out_trade_no);

-- groupbuy-core/db/migration/2026-12-04-4-mall-trade-notifications.sql
-- 新商城通知使用独立事件号，旧通知的 mall_event_id 为空，继续按原任务类型补偿。
-- 执行前核查 task_id 至少可容纳 MALL_REFUND: 加现有 order_id 的最大长度。
ALTER TABLE notify_task
    ADD COLUMN mall_event_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '商城回调事件号',
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '回调归属商城',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '回调归属商家',
    ADD COLUMN mall_out_trade_no VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL COMMENT '商城关单或退款的外部订单号',
    ADD COLUMN refund_result_status VARCHAR(10) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '实际退款状态，空表示非退款',
    ADD COLUMN refund_result_no VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL COMMENT '商城返回的退款单号',
    ADD COLUMN refund_result_time DATETIME(3) NULL COMMENT '商城完成退款的时间',
    ADD UNIQUE KEY uk_notify_task_mall_event (mall_event_id),
    ADD KEY idx_notify_task_mall_page (mall_id, id),
    ADD KEY idx_notify_task_mall_pending (notify_status, task_type, id),
    ADD KEY idx_notify_task_mall_refund (mall_id, merchant_id, mall_out_trade_no);

-- groupbuy-core/db/migration/2026-12-24-mall-notify-dispatch.sql
ALTER TABLE notify_task
    ADD COLUMN next_notify_at DATETIME(3) NULL COMMENT '商城任务最早下次投递时间，NULL 表示没有退避时间',
    ADD KEY idx_notify_task_mall_dispatch (mall_id, notify_type, notify_status, task_type, next_notify_at, id);

-- groupbuy-ops/db/migration/2026-12-04-1-ops-system.sql
-- 建立运营管理表及系统权限，表中没有预设账号或密码。
CREATE TABLE ops_user (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    username VARCHAR(64) NOT NULL COMMENT '运营账号登录名',
    display_name VARCHAR(64) NOT NULL COMMENT '运营账号显示名称',
    password_hash VARCHAR(100) NOT NULL COMMENT '运营账号密码的 BCrypt 摘要',
    enabled BOOLEAN NOT NULL DEFAULT TRUE COMMENT '账号是否启用',
    auth_version BIGINT NOT NULL DEFAULT 0 COMMENT '账号状态、密码和角色变化时递增，用于撤销旧会话',
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '账号创建时间',
    updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '账号最后更新时间',
    PRIMARY KEY (id),
    CONSTRAINT uk_ops_user_username UNIQUE (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运营人员账号';

CREATE TABLE ops_role (
    code VARCHAR(32) NOT NULL COMMENT '角色编码',
    label VARCHAR(32) NOT NULL COMMENT '角色显示名称',
    PRIMARY KEY (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运营角色';

CREATE TABLE ops_permission (
    code VARCHAR(100) NOT NULL COMMENT '权限编码',
    parent_code VARCHAR(100) NULL COMMENT '父权限编码，根节点为空',
    label VARCHAR(64) NOT NULL COMMENT '权限显示名称',
    permission_kind VARCHAR(16) NOT NULL COMMENT 'DIRECTORY 目录，MENU 菜单，ACTION 操作',
    sort_order INT NOT NULL COMMENT '同层权限的显示顺序',
    PRIMARY KEY (code),
    CONSTRAINT fk_ops_permission_parent FOREIGN KEY (parent_code) REFERENCES ops_permission (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运营菜单及操作权限';

CREATE TABLE ops_user_role (
    user_id BIGINT NOT NULL COMMENT '运营账号主键',
    role_code VARCHAR(32) NOT NULL COMMENT '分配给账号的角色编码',
    PRIMARY KEY (user_id, role_code),
    KEY idx_ops_user_role_role (role_code, user_id),
    CONSTRAINT fk_ops_user_role_user FOREIGN KEY (user_id) REFERENCES ops_user (id),
    CONSTRAINT fk_ops_user_role_role FOREIGN KEY (role_code) REFERENCES ops_role (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运营账号角色关联';

CREATE TABLE ops_role_permission (
    role_code VARCHAR(32) NOT NULL COMMENT '获得授权的角色编码',
    permission_code VARCHAR(100) NOT NULL COMMENT '授予角色的权限编码',
    PRIMARY KEY (role_code, permission_code),
    CONSTRAINT fk_ops_role_permission_role FOREIGN KEY (role_code) REFERENCES ops_role (code),
    CONSTRAINT fk_ops_role_permission_permission FOREIGN KEY (permission_code) REFERENCES ops_permission (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运营角色权限关联';

CREATE TABLE ops_audit_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    actor_id BIGINT NOT NULL COMMENT '0 表示初始化或无法识别的登录身份',
    action VARCHAR(64) NOT NULL COMMENT '审计操作类型',
    target VARCHAR(128) NOT NULL COMMENT '操作对象标识',
    outcome VARCHAR(32) NOT NULL COMMENT '操作处理结果',
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '审计事件记录时间',
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运营操作审计日志';

CREATE TABLE ops_logout_task (
    task_id VARCHAR(64) NOT NULL COMMENT '会话令牌 SHA-256 去重标识',
    actor_id BIGINT NOT NULL COMMENT '请求退出的运营账号 ID',
    token_ciphertext VARBINARY(1024) NULL COMMENT 'AES-GCM 随机 nonce 与密文，完成后清除',
    next_attempt_at TIMESTAMP(3) NOT NULL COMMENT '后台可开始重试的时间',
    completed_at TIMESTAMP(3) NULL COMMENT '退出审计确认时间，空表示待执行',
    PRIMARY KEY (task_id),
    KEY idx_ops_logout_due (completed_at, next_attempt_at, task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运营会话退出补偿任务';

-- 超管角色行同时作为管理事务中的固定锁点，多实例共享同一行锁。
INSERT INTO ops_role (code, label) VALUES
    ('SUPER_ADMIN', '超级管理员'),
    ('DEVELOPER', '开发者'),
    ('OPERATOR', '运营'),
    ('INTERNAL_DEVELOPER', '内部开发者');

-- 超级管理员读取全量权限目录。其他角色随业务功能发布再初始化对应授权。
INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order) VALUES
    ('system', NULL, '系统管理', 'DIRECTORY', 10),
    ('system:user', 'system', '用户管理', 'MENU', 20),
    ('system:user:list', 'system:user', '查询用户', 'ACTION', 21),
    ('system:user:create', 'system:user', '创建用户', 'ACTION', 22),
    ('system:user:enable', 'system:user', '启用或停用用户', 'ACTION', 23),
    ('system:user:reset-password', 'system:user', '重置密码', 'ACTION', 24),
    ('system:user:assign-role', 'system:user', '分配角色', 'ACTION', 25),
    ('system:role', 'system', '角色管理', 'MENU', 30),
    ('system:role:list', 'system:role', '查询角色', 'ACTION', 31),
    ('system:audit', 'system', '审计日志', 'MENU', 40),
    ('system:audit:list', 'system:audit', '查询审计日志', 'ACTION', 41);

-- groupbuy-ops/db/migration/2026-12-04-2-ops-parameter-config.sql
-- 先执行系统管理迁移。启用的超级管理员自动获得全量权限。
INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order) VALUES
    ('config', NULL, '参数配置', 'DIRECTORY', 50),
    ('config:mall', 'config', '商城接入配置', 'MENU', 60),
    ('config:mall:list', 'config:mall', '查询已接入商城', 'ACTION', 61),
    ('config:mall:update', 'config:mall', '修改商城名称', 'ACTION', 62),
    ('config:mall:register', 'config:mall', '登记商城', 'ACTION', 63),
    ('config:mall:enable', 'config:mall', '启停商城接入', 'ACTION', 64),
    ('config:mall:rotate-credential', 'config:mall', '轮换商城凭证', 'ACTION', 65),
    ('platform:internal:access', 'config:mall', '访问内部平台', 'ACTION', 66),
    ('config:dcc', 'config', '全局 DCC', 'MENU', 70),
    ('config:dcc:list', 'config:dcc', '查询全局 DCC', 'ACTION', 71),
    ('config:dcc:update', 'config:dcc', '更新全局 DCC', 'ACTION', 72);

-- 开发者和运营均可维护商城资料，DCC 向两类角色开放查询。
INSERT INTO ops_role_permission (role_code, permission_code)
SELECT r.code, p.code
FROM ops_role r
CROSS JOIN ops_permission p
WHERE r.code IN ('DEVELOPER', 'OPERATOR')
  AND p.code IN ('config', 'config:mall', 'config:mall:list', 'config:mall:update', 'config:dcc', 'config:dcc:list');

-- 内部开发者只可进入内部平台并维护自己负责的商城。
INSERT INTO ops_role_permission (role_code, permission_code) VALUES
    ('INTERNAL_DEVELOPER', 'platform:internal:access'),
    ('INTERNAL_DEVELOPER', 'config:mall'),
    ('INTERNAL_DEVELOPER', 'config:mall:list'),
    ('INTERNAL_DEVELOPER', 'config:mall:update');

-- groupbuy-core/db/migration/2026-12-07-1-mall-onboarding.sql
-- 入驻申请标识随商城登记持久化。已有商城继续允许空值，避免把同商城标识误认作同一申请。
ALTER TABLE group_buy_mall
    ADD COLUMN onboarding_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '运营入驻申请登记标识',
    ADD UNIQUE KEY uk_group_buy_mall_onboarding (onboarding_id);

-- groupbuy-core/db/migration/2026-12-07-1-campaign-products.sql
-- 依赖 2026-12-04-2-mall-activity-scope.sql，先升级表结构再部署大促发布入口。
-- 既有普通团无需回填。回滚代码时保留此表，恢复大促发布能力后仍可按原报名编号重试。
CREATE TABLE group_buy_campaign_product (
    submission_id BIGINT NOT NULL COMMENT '运营平台商品报名编号',
    activity_id BIGINT DEFAULT NULL COMMENT '核心活动编号，未发布时为空',
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL COMMENT '活动归属商城',
    merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '活动归属店铺',
    is_offline TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已关闭，关闭后禁止重新发布',
    PRIMARY KEY (submission_id),
    UNIQUE KEY uk_campaign_product_activity (activity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台大促商品发布记录';

-- groupbuy-ops/db/migration/2026-12-07-1-mall-onboarding.sql
-- 商城申请与实际接入配置独立。申请人可补交同一申请，核心登记标识在补交时保持稳定。
CREATE TABLE ops_mall_application (
    id BIGINT NOT NULL AUTO_INCREMENT,
    registration_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    applicant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    name VARCHAR(100) NOT NULL,
    callback_url VARCHAR(2048) NOT NULL,
    contact_name VARCHAR(100) NOT NULL,
    contact_info VARCHAR(200) NOT NULL,
    status VARCHAR(20) NOT NULL,
    rejection_reason VARCHAR(500),
    commission_passed BOOLEAN NOT NULL DEFAULT FALSE,
    commission_note VARCHAR(500),
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ops_mall_application_registration (registration_id),
    UNIQUE KEY uk_ops_mall_application_applicant (mall_id, applicant_id),
    KEY idx_ops_mall_application_status_page (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- groupbuy-ops/db/migration/2026-12-07-2-platform-campaign.sql
-- 大促规则和商品提报独立保存。商品维度的活动继续由拼团核心管理。
CREATE TABLE ops_campaign (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(64) NOT NULL,
    registration_start TIMESTAMP(3) NOT NULL,
    registration_end TIMESTAMP(3) NOT NULL,
    start_time TIMESTAMP(3) NOT NULL,
    end_time TIMESTAMP(3) NOT NULL,
    target_count INT NOT NULL,
    valid_minutes INT NOT NULL,
    rules VARCHAR(2000) NOT NULL,
    status VARCHAR(16) NOT NULL
);

CREATE TABLE ops_campaign_mall (
    campaign_id BIGINT NOT NULL,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (campaign_id, mall_id),
    KEY idx_ops_campaign_mall (mall_id, campaign_id)
);

CREATE TABLE ops_campaign_submission (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    campaign_id BIGINT NOT NULL,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    goods_id VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    member_price DECIMAL(12,2) NOT NULL,
    submitter_id VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    reason VARCHAR(500),
    activity_id BIGINT,
    retry_after TIMESTAMP(3),
    UNIQUE KEY uk_ops_campaign_product (campaign_id, mall_id, merchant_id, goods_id),
    KEY idx_ops_submission_status (status, retry_after, id),
    KEY idx_ops_submission_campaign (campaign_id, id),
    KEY idx_ops_submission_scope (mall_id, merchant_id, goods_id, campaign_id)
);

-- 报价审批按具体商品串行，行锁只覆盖审核事务。
CREATE TABLE ops_campaign_product_lock (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    goods_id VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    PRIMARY KEY (mall_id, merchant_id, goods_id)
);

-- groupbuy-ops/db/migration/2026-12-07-3-ops-platform-permissions.sql
INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order) VALUES
    ('workbench', NULL, '工作台', 'DIRECTORY', 75),
    ('workbench:dashboard', 'workbench', '运营概览', 'MENU', 76),
    ('onboarding', NULL, '商城接入', 'DIRECTORY', 80),
    ('onboarding:application', 'onboarding', '入驻申请', 'MENU', 81),
    ('onboarding:application:list', 'onboarding:application', '查看入驻申请', 'ACTION', 82),
    ('onboarding:application:review', 'onboarding:application', '审核入驻申请', 'ACTION', 83),
    ('onboarding:application:commission', 'onboarding:application', '开通商城', 'ACTION', 84),
    ('campaign', NULL, '活动运营', 'DIRECTORY', 90),
    ('campaign:activity', 'campaign', '平台大促', 'MENU', 91),
    ('campaign:list', 'campaign:activity', '查看平台大促', 'ACTION', 92),
    ('campaign:write', 'campaign:activity', '配置与发布平台大促', 'ACTION', 93),
    ('campaign:submission', 'campaign', '商品报名审核', 'MENU', 94),
    ('campaign:review', 'campaign:submission', '审核报名商品', 'ACTION', 95);

UPDATE ops_permission SET parent_code = 'onboarding', label = '已接入商城' WHERE code = 'config:mall';

INSERT INTO ops_role_permission (role_code, permission_code)
SELECT 'OPERATOR', code FROM ops_permission WHERE code IN
    ('workbench', 'workbench:dashboard', 'onboarding', 'onboarding:application', 'onboarding:application:list', 'onboarding:application:review',
     'campaign', 'campaign:activity', 'campaign:list', 'campaign:write', 'campaign:submission', 'campaign:review');

INSERT INTO ops_role_permission (role_code, permission_code) VALUES ('DEVELOPER', 'onboarding');

-- groupbuy-ops/db/migration/2026-12-08-1-mall-onboarding-restore.sql
-- 在历史入驻表及审计表之后执行，原申请编号、商城编号与核心登记标识保留。
ALTER TABLE ops_mall_application
    MODIFY COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin;
-- 历史申请人标识保留在独立来源，避免与新商家账号碰撞。
ALTER TABLE ops_mall_application
    ADD COLUMN applicant_source VARCHAR(16) NOT NULL DEFAULT 'LEGACY';
ALTER TABLE ops_mall_application
    ADD COLUMN submission_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin;
ALTER TABLE ops_mall_application
    ADD COLUMN submission_fingerprint CHAR(64) CHARACTER SET ascii COLLATE ascii_bin;
ALTER TABLE ops_mall_application
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ops_mall_application
    ADD COLUMN callback_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ops_mall_application
    ADD COLUMN commission_callback_version BIGINT DEFAULT NULL;
ALTER TABLE ops_mall_application
    ADD COLUMN opening_callback_version BIGINT DEFAULT NULL;
ALTER TABLE ops_mall_application
    ADD CONSTRAINT uk_ops_mall_application_submission UNIQUE (applicant_source, applicant_id, submission_key);
CREATE INDEX idx_ops_mall_application_owner_page ON ops_mall_application (applicant_source, applicant_id, id);

-- 历史联调沿用当前地址。已有开通开始或结果不明的记录时，后续失败也无法确认更早的登记结果。
UPDATE ops_mall_application SET commission_callback_version = 0
WHERE commission_note IS NOT NULL OR commission_passed = TRUE;
UPDATE ops_mall_application a SET opening_callback_version = 0
WHERE a.status = 'PENDING_OPEN' AND a.commission_passed = TRUE
  AND EXISTS (SELECT 1 FROM ops_audit_log h
              WHERE h.action = 'OPEN_MALL_APPLICATION' AND h.target = CONCAT('', a.id)
                AND h.outcome IN ('STARTED', 'UNKNOWN'));

CREATE TABLE ops_mall_application_review (
    application_id BIGINT NOT NULL,
    application_version BIGINT NOT NULL,
    reviewer_id BIGINT,
    decision VARCHAR(20) NOT NULL,
    reason VARCHAR(500),
    reviewed_at DATETIME(3) NOT NULL,
    PRIMARY KEY (application_id, application_version),
    CONSTRAINT fk_ops_mall_application_review FOREIGN KEY (application_id) REFERENCES ops_mall_application (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 保存尚可追溯的历史驳回原因。更早的审核动作仍可通过运营审计查询。
INSERT INTO ops_mall_application_review
    (application_id, application_version, reviewer_id, decision, reason, reviewed_at)
SELECT a.id, a.version,
       (SELECT h.actor_id FROM ops_audit_log h
        WHERE h.action = 'REJECT_MALL_APPLICATION' AND h.target = CONCAT('', a.id) AND h.outcome = 'SUCCESS'
        ORDER BY h.id DESC LIMIT 1), 'REJECTED', a.rejection_reason, a.updated_at
FROM ops_mall_application a WHERE a.status = 'REJECTED';

-- groupbuy-ops/db/migration/legacy-merchant/2026-12-08-1-merchant-account.sql
-- 在团一团共享 MySQL 8 库执行。商城开发者与商家账号均由商家服务管理。
CREATE TABLE IF NOT EXISTS merchant_account (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '商家平台账号 ID',
    email VARCHAR(254) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '保留别名的规范化邮箱',
    password_hash VARCHAR(72) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '带盐的 BCrypt 密码哈希',
    role VARCHAR(32) NOT NULL COMMENT 'MALL_DEVELOPER 商城开发者，MERCHANT 商城发放的商家账号',
    enabled BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否允许登录和使用会话',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_merchant_account_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='团一团商家平台账号';

-- groupbuy-ops/db/migration/legacy-merchant/2026-12-08-2-onboarding-submission.sql
-- 在商家平台数据库执行。商家后端为同一页面提交保存唯一的运营幂等键。
CREATE TABLE merchant_onboarding_submission (
    applicant_id BIGINT UNSIGNED NOT NULL COMMENT '商家平台申请人账号 ID',
    submission_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '同一次页面提交的标识',
    idempotency_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '商家后端生成的运营幂等键',
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (applicant_id, submission_id),
    UNIQUE KEY uk_merchant_onboarding_idempotency (idempotency_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- groupbuy-ops/db/migration/2026-12-09-1-platform-login-identity.sql
-- 团一团共享 MySQL 8。账户密码、状态和权限继续由各自账户表持有。
CREATE TABLE IF NOT EXISTS platform_login_identity (
    account_type VARCHAR(16) NOT NULL COMMENT 'OPERATOR 运营账号或 MERCHANT 商家账号',
    account_id BIGINT NOT NULL COMMENT '账号在所属空间的编号',
    username VARCHAR(64) NOT NULL COMMENT '唯一登录名，商家账号保留前导零',
    verified_email VARCHAR(254) NULL COMMENT '已验证的规范化邮箱，未绑定时为空',
    PRIMARY KEY (account_type, account_id),
    CONSTRAINT uk_platform_login_username UNIQUE (username),
    CONSTRAINT uk_platform_login_email UNIQUE (verified_email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='开放平台唯一登录标识';

-- groupbuy-ops/db/migration/2026-12-10-1-shop-onboarding.sql
-- 在 2026-12-07-3 运营权限迁移后执行。新增商铺经营关系及申请审核，历史商城申请不迁移。
CREATE TABLE ops_shop_account (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    external_shop_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    shop_name VARCHAR(120) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_ops_shop_account_mall_shop UNIQUE (mall_id, external_shop_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

CREATE TABLE ops_shop_application (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    external_shop_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    submission_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    submission_fingerprint CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    shop_name VARCHAR(120) NOT NULL,
    phone VARCHAR(32) NOT NULL,
    email VARCHAR(254) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING_REVIEW',
    version BIGINT NOT NULL DEFAULT 0,
    rejection_reason VARCHAR(500),
    shop_account_id BIGINT,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_ops_shop_application_mall_shop UNIQUE (mall_id, external_shop_id),
    CONSTRAINT uk_ops_shop_application_submission UNIQUE (mall_id, submission_key),
    CONSTRAINT uk_ops_shop_application_account UNIQUE (shop_account_id),
    CONSTRAINT fk_ops_shop_application_account FOREIGN KEY (shop_account_id) REFERENCES ops_shop_account (id),
    KEY idx_ops_shop_application_status_id (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

CREATE TABLE ops_shop_application_review (
    application_id BIGINT NOT NULL,
    application_version BIGINT NOT NULL,
    reviewer_id BIGINT NOT NULL,
    decision VARCHAR(20) NOT NULL,
    reason VARCHAR(500),
    reviewed_at DATETIME(3) NOT NULL,
    PRIMARY KEY (application_id, application_version),
    CONSTRAINT fk_ops_shop_application_review FOREIGN KEY (application_id) REFERENCES ops_shop_application (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order) VALUES
    ('onboarding:shop-application', 'onboarding', '商铺入驻审核', 'MENU', 85),
    ('onboarding:shop-application:list', 'onboarding:shop-application', '查看商铺申请', 'ACTION', 86),
    ('onboarding:shop-application:review', 'onboarding:shop-application', '审核商铺申请', 'ACTION', 87);

INSERT INTO ops_role_permission (role_code, permission_code) VALUES
    ('OPERATOR', 'onboarding:shop-application'),
    ('OPERATOR', 'onboarding:shop-application:list'),
    ('OPERATOR', 'onboarding:shop-application:review');

-- groupbuy-ops/db/migration/2026-12-10-2-shop-contact-activation.sql
-- 在商铺入驻表迁移后执行。新联系人开户时预留邮箱，首次设置密码前禁止普通登录。
ALTER TABLE merchant_account
    MODIFY COLUMN password_hash VARCHAR(72) CHARACTER SET ascii COLLATE ascii_bin NULL
        COMMENT 'BCrypt 密码哈希，待激活联系人为空';

ALTER TABLE platform_login_identity
    ADD COLUMN pending_email VARCHAR(254) NULL COMMENT '开户时预留的规范化邮箱',
    ADD COLUMN claimed_email VARCHAR(254) GENERATED ALWAYS AS (COALESCE(verified_email, pending_email)) STORED
        COMMENT '横跨待激活和已验证状态的全局唯一邮箱',
    ADD CONSTRAINT uk_platform_login_claimed_email UNIQUE (claimed_email),
    ADD CONSTRAINT ck_platform_login_pending_email CHECK (
        pending_email IS NULL OR (account_type = 'MERCHANT' AND verified_email IS NULL)
    );

CREATE TABLE IF NOT EXISTS ops_shop_membership (
    shop_account_id BIGINT NOT NULL COMMENT '平台商铺经营账号 ID',
    merchant_account_id BIGINT UNSIGNED NOT NULL COMMENT '外部联系人登录账号 ID',
    status VARCHAR(32) NOT NULL COMMENT '待激活、待确认、有效或已撤销',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (shop_account_id, merchant_account_id),
    KEY idx_ops_shop_membership_owner (merchant_account_id, status, shop_account_id),
    CONSTRAINT fk_ops_shop_membership_shop FOREIGN KEY (shop_account_id) REFERENCES ops_shop_account (id),
    CONSTRAINT fk_ops_shop_membership_merchant FOREIGN KEY (merchant_account_id) REFERENCES merchant_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='开放平台商铺授权';

-- groupbuy-ops/db/migration/2026-12-10-3-shop-onboarding-notification.sql
-- 审核事务内创建，与已开户记录一起提交。邮件和商城回调独立重试。
CREATE TABLE ops_shop_notification (
    id BIGINT NOT NULL AUTO_INCREMENT,
    event_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    application_id BIGINT NOT NULL,
    application_version BIGINT NOT NULL,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    external_shop_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    shop_account_id BIGINT NULL,
    shop_name VARCHAR(120) NOT NULL,
    email VARCHAR(254) CHARACTER SET ascii COLLATE ascii_bin NULL,
    result VARCHAR(24) NOT NULL,
    rejection_reason VARCHAR(500) NULL,
    channel VARCHAR(16) NOT NULL,
    delivery_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(3) NOT NULL,
    lease_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
    lease_until DATETIME(3) NULL,
    occurred_at DATETIME(3) NOT NULL,
    finished_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_shop_notice_review (application_id, application_version, channel),
    UNIQUE KEY uk_shop_notice_event (event_id, channel),
    KEY idx_shop_notice_retry (delivery_status, next_attempt_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商铺审核结果通知任务';

-- groupbuy-ops/db/migration/2026-12-14-2-mall-campaign-workflow.sql
-- 复用历史报名主键，避免新旧核心活动登记编号冲突。
ALTER TABLE ops_campaign
    MODIFY COLUMN name VARCHAR(100) NOT NULL,
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN campaign_rules TEXT NULL,
    ADD INDEX idx_ops_campaign_mall_period (mall_id, status, start_time, end_time);

ALTER TABLE ops_campaign_submission
    MODIFY COLUMN goods_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    MODIFY COLUMN member_price DECIMAL(12,2) NULL,
    ADD COLUMN shop_account_id BIGINT NULL,
    ADD COLUMN offer_json TEXT NULL,
    ADD COLUMN needs_offline TINYINT(1) NOT NULL DEFAULT 0,
    ADD INDEX idx_ops_submission_offline (needs_offline, retry_after, id);

CREATE TABLE ops_mall_campaign_guard (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY
) ENGINE=InnoDB;

CREATE TABLE ops_mall_campaign_grant (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    account_id BIGINT NOT NULL,
    can_publish TINYINT(1) NOT NULL,
    can_review TINYINT(1) NOT NULL,
    PRIMARY KEY (mall_id, account_id),
    KEY idx_ops_mall_campaign_grant_account (account_id, mall_id)
) ENGINE=InnoDB;

-- groupbuy-core/db/migration/2026-12-14-4-campaign-publication.sql
-- 大促报价固定在首次生效时的单件原价，普通活动保持空值。
ALTER TABLE sc_sku_activity
    ADD COLUMN campaign_original_price DECIMAL(12, 2) NULL COMMENT '大促首次生效时的单件原价';

ALTER TABLE group_buy_campaign_product
    ADD COLUMN campaign_request TEXT NULL COMMENT '用于幂等比较的已审大促报名意图';

-- 旧账本记录使用空商城和店铺，保持原有份额与历史订单关联。
ALTER TABLE group_buy_skip_account
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '',
    DROP PRIMARY KEY,
    ADD PRIMARY KEY (mall_id, merchant_id, user_id, source, channel);

ALTER TABLE group_buy_skip_record
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '';

-- 支付补报动态配置的生效历史。
CREATE TABLE group_buy_payment_window_config (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    effective_at DATETIME(3) NOT NULL COMMENT '配置生效时间',
    window_seconds INT NOT NULL COMMENT '支付补报窗口长度，单位为秒',
    KEY idx_payment_window_effective (effective_at, id)
) ENGINE=InnoDB;

-- groupbuy-ops/db/migration/2026-12-19-1-developer-mall-application.sql
-- 在商城入驻恢复迁移之后执行。原状态、商城编号及历史商铺审核回调原样保留。
ALTER TABLE ops_mall_application
    MODIFY COLUMN callback_url VARCHAR(2048) NULL;
ALTER TABLE ops_mall_application
    ADD COLUMN legal_entity VARCHAR(200) NULL;
ALTER TABLE ops_mall_application
    ADD COLUMN website VARCHAR(2048) NULL;

-- groupbuy-ops/db/migration/2026-12-19-2-developer-mall-membership.sql
-- 商城开发者工作区。每商城一条负责人记录，每商城、账号一条成员关系。
CREATE TABLE ops_developer_mall (
    service_config_revision BIGINT NOT NULL DEFAULT 0 COMMENT '商城服务配置版本',
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    mall_name VARCHAR(100) NOT NULL,
    owner_account_id BIGINT UNSIGNED NOT NULL,
    PRIMARY KEY (mall_id),
    CONSTRAINT fk_developer_mall_owner FOREIGN KEY (owner_account_id) REFERENCES merchant_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ops_developer_mall_member (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    account_id BIGINT UNSIGNED NOT NULL,
    permissions VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '逗号分隔的开发者权限码，空串为普通成员',
    PRIMARY KEY (id),
    CONSTRAINT uk_developer_mall_account UNIQUE (mall_id, account_id),
    KEY idx_developer_member_account_page (account_id, id),
    KEY idx_developer_member_mall_page (mall_id, id),
    CONSTRAINT fk_developer_member_mall FOREIGN KEY (mall_id) REFERENCES ops_developer_mall (mall_id),
    CONSTRAINT fk_developer_member_account FOREIGN KEY (account_id) REFERENCES merchant_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ops_developer_mall_invitation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    email VARCHAR(254) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    permissions VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    expires_at DATETIME(3) NOT NULL COMMENT '邀请失效时刻，从创建起 72 小时',
    issued_by BIGINT UNSIGNED NOT NULL,
    accepted_by BIGINT UNSIGNED NULL,
    status VARCHAR(16) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_developer_invite_email_page (email, status, id),
    KEY idx_developer_invite_mall_page (mall_id, id),
    KEY idx_developer_invite_pending (mall_id, email, status, id),
    CONSTRAINT fk_developer_invitation_mall FOREIGN KEY (mall_id) REFERENCES ops_developer_mall (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ops_developer_mall_transfer (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    transfer_type VARCHAR(16) NOT NULL COMMENT 'NORMAL 正常交接或 RECOVERY 申诉交接',
    status VARCHAR(24) NOT NULL,
    from_account_id BIGINT UNSIGNED NOT NULL,
    to_account_id BIGINT UNSIGNED NOT NULL,
    evidence VARCHAR(1000) NULL COMMENT '商城归属证明说明或材料编号，仅申诉使用',
    reviewer_id BIGINT NULL,
    review_note VARCHAR(500) NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_developer_transfer_mall (mall_id, transfer_type, status, id),
    KEY idx_developer_transfer_recipient (to_account_id, id),
    KEY idx_developer_transfer_review (transfer_type, status, id),
    CONSTRAINT fk_developer_transfer_mall FOREIGN KEY (mall_id) REFERENCES ops_developer_mall (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 通过原页面提交幂等映射识别可信的历史商城申请人。存在多位候选人时保留人工核验。
INSERT INTO ops_developer_mall (mall_id, mall_name, owner_account_id)
SELECT a.mall_id, MIN(a.name), MIN(m.id)
FROM ops_mall_application a
JOIN merchant_onboarding_submission s ON s.idempotency_key = a.submission_key
     AND CONCAT('', s.applicant_id) = a.applicant_id
JOIN merchant_account m ON m.id = s.applicant_id AND m.role = 'MALL_DEVELOPER'
JOIN platform_login_identity p ON p.account_type = 'MERCHANT' AND p.account_id = m.id AND p.verified_email IS NOT NULL
WHERE a.status = 'OPENED' AND a.applicant_source = 'MERCHANT' AND a.mall_id IS NOT NULL
GROUP BY a.mall_id HAVING COUNT(DISTINCT m.id) = 1;

INSERT INTO ops_developer_mall_member (mall_id, account_id, permissions)
SELECT mall_id, owner_account_id, '' FROM ops_developer_mall;

-- groupbuy-ops/db/migration/2026-12-19-3-developer-mall-credential-issuance.sql
-- 预留字段与成员变更使用同一商城行锁，数据库仅记录尝试标识和失效时间。
ALTER TABLE ops_developer_mall
    ADD COLUMN credential_issuance_attempt_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL
        COMMENT '当前凭证签发尝试标识';
ALTER TABLE ops_developer_mall
    ADD COLUMN credential_issuance_expires_at DATETIME(3) NULL COMMENT '凭证签发预留失效时间';

-- groupbuy-ops/db/migration/2026-12-21-1-shop-sso-association.sql
-- 单店首次接入。旧逻辑的账号及申请表独立保留，本表按新入口成功进入的事实建立关联。
CREATE TABLE ops_shop_sso_association (
    merchant_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团核心店铺编号',
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    external_shop_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号，区分大小写',
    first_access_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '首次成功进入时间',
    PRIMARY KEY (merchant_id),
    CONSTRAINT uk_ops_shop_sso_mall_shop UNIQUE (mall_id, external_shop_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商铺单点登录首次接入关系';

-- groupbuy-ops/db/migration/2026-12-21-2-shop-authorization-configuration.sql
-- 核验地址由商城开发者维护，网络目标由部署配置限制，凭证只保存密文。
CREATE TABLE ops_shop_authorization_configuration (
    mall_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    verification_url VARCHAR(1024) NOT NULL COMMENT '登记的商城授权核验 HTTPS 地址',
    credential_ciphertext VARBINARY(640) NOT NULL COMMENT '绑定商城及核验地址的服务凭证密文',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后变更时间',
    PRIMARY KEY (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- groupbuy-core/db/migration/2026-12-21-1-shop-workspace-query.sql
-- 首批商铺工作区按商城、商铺及活动主键倒序分页。
-- 执行前确认已完成商城活动归属迁移。
ALTER TABLE activity
    ADD KEY idx_shop_workspace_activity_page (mall_id, merchant_id, id);

-- groupbuy-ops/db/migration/2026-12-21-3-mall-sku-service.sql
-- 每个商城一份独立商品服务配置，出站地址与凭证在同一次写入中更新。
CREATE TABLE ops_mall_sku_service (
    mall_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    search_url VARCHAR(1024) NOT NULL COMMENT '商城 SKU 搜索 HTTPS 地址',
    verify_url VARCHAR(1024) NOT NULL COMMENT '商城 SKU 批量复核 HTTPS 地址',
    credential_ciphertext VARBINARY(640) NOT NULL COMMENT '绑定商城及两个商品服务地址的凭证密文',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后变更时间',
    PRIMARY KEY (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- groupbuy-ops/db/migration/2026-12-21-4-shop-daily-activities.sql
-- 店铺日常拼团按现有单店关联隔离，配置和最终价与发布版本在同一行提交。
CREATE TABLE ops_shop_daily_activity (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '日常活动幂等编号',
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    merchant_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    external_shop_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
    version BIGINT NOT NULL COMMENT '配置和状态并发版本',
    status VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    sku_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    goods_name VARCHAR(256) NOT NULL,
    original_price DECIMAL(10,2) NOT NULL COMMENT '最后一次成功保存时商城原价，元',
    spec_json JSON NOT NULL COMMENT '一个 SKU 的完整配置和最终价',
    start_at DATETIME(3) NOT NULL,
    end_at DATETIME(3) NOT NULL,
    publication_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '核心排期发布幂等键',
    activity_id VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '核心活动编号',
    reason VARCHAR(256) NULL COMMENT '可公开的最新处理结果',
    next_attempt_at DATETIME(3) NULL COMMENT '开场、结束或重试时间；处理中用作领取租期',
    PRIMARY KEY (id),
    KEY idx_shop_daily_scope (mall_id, merchant_id, start_at, id),
    KEY idx_shop_daily_period (mall_id, merchant_id, sku_id, start_at, end_at),
    KEY idx_shop_daily_due (next_attempt_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='店铺日常拼团排期';

-- groupbuy-core/db/migration/2026-12-21-2-shop-daily-publication.sql
-- 应用前确认已部署商城归属、大促价格快照、活动结束及支付补报相关前序迁移。
CREATE TABLE group_buy_shop_daily_publication (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '商城号',
    merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '店铺号',
    daily_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '运营服务当前店铺的日常活动编号',
    activity_id BIGINT DEFAULT NULL COMMENT '核心活动编号，未开场时为空',
    publication_request TEXT NULL COMMENT '已生效报价快照，用于幂等校验',
    stopped TINYINT(1) NOT NULL DEFAULT 0 COMMENT '已关闭并禁止再次开场',
    PRIMARY KEY (mall_id, merchant_id, daily_id),
    UNIQUE KEY uk_shop_daily_activity (activity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商铺日常拼团核心生效记录';
-- 回滚应用时保留此表、活动、订单及报价快照，避免重试生成重复活动。

-- groupbuy-ops/db/migration/2026-12-21-5-mall-shop-directory-configuration.sql
-- 商城运营工作台按已关联店铺编号批量拉取资料。
CREATE TABLE ops_mall_shop_directory_configuration (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    directory_url VARCHAR(1024) NOT NULL COMMENT '已批准的店铺资料 HTTPS 地址',
    credential_ciphertext VARBINARY(640) NOT NULL COMMENT '与商城和目录地址绑定的调用凭证密文',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最近配置更新时间',
    PRIMARY KEY (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- groupbuy-ops/db/migration/2026-12-21-6-operations-workbenches.sql
-- 首页待审列表按本次入队时间稳定分页，商城工作台保存最近一次取到的店名。
ALTER TABLE ops_mall_application ADD KEY idx_onboarding_workbench_queue (status, updated_at, id);
ALTER TABLE ops_shop_sso_association ADD COLUMN workbench_shop_name VARCHAR(128) NULL
    COMMENT '最近一次核验接口或店铺目录确认的店铺名称';
ALTER TABLE ops_shop_daily_activity ADD KEY idx_mall_workbench_daily (mall_id, start_at, id);

-- groupbuy-core/db/migration/2026-12-21-3-operations-workbench-queries.sql
-- 运营工作台按商城或店铺及交易时间分页，店铺列表按当前时点批量汇总。
-- 执行前确认目标库已应用商城归属和活动运营迁移，使用 EXPLAIN 核对典型商城范围。
ALTER TABLE group_buy_team_order
    ADD KEY idx_operations_mall_lock_page (mall_id, create_time, id),
    ADD KEY idx_operations_shop_lock_page (mall_id, merchant_id, create_time, id);

ALTER TABLE group_buy_team
    ADD KEY idx_operations_mall_team_page (mall_id, start_time, id),
    ADD KEY idx_operations_shop_team_page (mall_id, merchant_id, start_time, id),
    ADD KEY idx_operations_shop_team_active (mall_id, merchant_id, status, end_time);

ALTER TABLE activity
    ADD KEY idx_operations_shop_activity_active (mall_id, merchant_id, status, end_time);

-- 回退应用可保留索引。必要时使用 ALTER TABLE … DROP INDEX 分别撤销上述新增索引。

-- groupbuy-ops/db/migration/2026-12-21-7-shop-campaign-enrollment.sql
-- 新版单店大促报价以 SKU 归属隔离，批准方案与待审核方案独立保留。
CREATE TABLE ops_shop_campaign_enrollment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    campaign_id BIGINT NOT NULL,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    merchant_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    external_shop_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    shop_name VARCHAR(128) NOT NULL,
    sku_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    goods_name VARCHAR(128) NOT NULL,
    start_at DATETIME(3) NOT NULL,
    end_at DATETIME(3) NOT NULL,
    version BIGINT NOT NULL,
    status VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    review_status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    ever_approved BOOLEAN NOT NULL DEFAULT FALSE COMMENT '报名曾有商城审核通过的报价',
    approved_offer JSON NULL COMMENT '商城最近一次批准的完整报价',
    pending_offer JSON NULL COMMENT '当前提交方案或最后一次未通过的方案',
    reason VARCHAR(500) NULL,
    review_reason VARCHAR(500) NULL,
    publication_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
    activity_id VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NULL,
    next_attempt_at DATETIME(3) NULL,
    submitted_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_shop_campaign_sku (mall_id, campaign_id, merchant_id, sku_id),
    KEY idx_shop_campaign_own_list (mall_id, merchant_id, id),
    KEY idx_shop_campaign_mall_list (mall_id, campaign_id, id),
    KEY idx_shop_campaign_reservation (mall_id, merchant_id, sku_id, start_at, end_at),
    KEY idx_shop_campaign_due (status, next_attempt_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- groupbuy-core/db/migration/2026-12-21-4-mall-shop-identity.sql
-- 接入商城直接使用本商城的店铺编号。统一店铺列的长度和精确比较规则，商城归属仍由 mall_id 限定。
-- 在 2026-12-21-3 之后、同批应用新版核心和 OPS 前执行。适用于尚未使用旧平台店铺编号的首版数据库。
ALTER TABLE sku
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE group_buy_activity_admin
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE activity
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE sc_sku_activity
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号',
    MODIFY COLUMN eligibility_shop_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NULL COMMENT '老带新活动所属商城侧店铺，NULL 为不限新老客';

ALTER TABLE group_buy_team
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号',
    MODIFY COLUMN eligibility_shop_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NULL COMMENT '开团时保存的老带新商城侧店铺';

ALTER TABLE group_buy_team_order
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE notify_task
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '回调归属的商城侧店铺编号';

ALTER TABLE group_buy_campaign_product
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin DEFAULT NULL COMMENT '活动归属的商城侧店铺编号';

ALTER TABLE group_buy_skip_account
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE group_buy_skip_record
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE group_buy_shop_daily_publication
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号';

-- groupbuy-ops/db/migration/2026-12-21-8-mall-shop-identity.sql
-- 商城编号与商城侧店铺编号共同标识店铺。首次成功接入只记这对编号，无需分配平台店铺号。
-- 在 2026-12-21-7 之后、同批应用新版核心和 OPS 前执行。适用于尚未使用旧平台店铺编号的首版数据库。
ALTER TABLE ops_shop_sso_association
    DROP PRIMARY KEY,
    DROP INDEX uk_ops_shop_sso_mall_shop,
    DROP COLUMN merchant_id,
    ADD PRIMARY KEY (mall_id, external_shop_id);

ALTER TABLE ops_campaign_submission
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号';

ALTER TABLE ops_campaign_product_lock
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号';

ALTER TABLE ops_shop_daily_activity
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号';

ALTER TABLE ops_shop_campaign_enrollment
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号',
    MODIFY COLUMN external_shop_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号';

-- groupbuy-ops/db/migration/2026-12-22-2-platform-activity-enforcement.sql
-- 已有库按日期顺序执行。回退应用时保留已确认下架和审计；回退前核对所有下架任务完成。
CREATE TABLE ops_activity_takedown (
    target_type VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '日常活动或大促商品',
    target_id VARCHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '日常排期编号或大促报名编号',
    campaign_id BIGINT NULL COMMENT '大促编号，日常活动为空',
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '商城编号',
    merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号',
    sku_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NULL COMMENT '同一场大促禁止该店铺该 SKU 再次报名或获批',
    actor_id BIGINT NOT NULL COMMENT '发起平台运营账号',
    reason VARCHAR(500) NOT NULL COMMENT '违规处置原因，仅平台监管可见',
    requested_at DATETIME(3) NOT NULL COMMENT '下架决定持久化时间',
    completed_at DATETIME(3) NULL COMMENT '核心已确认关停并完成状态写回的时间',
    next_attempt_at DATETIME(3) NULL COMMENT '下次重试或领取租约截止时间',
    PRIMARY KEY (target_type, target_id),
    KEY idx_ops_activity_takedown_sku (mall_id, merchant_id, campaign_id, sku_id),
    KEY idx_ops_activity_takedown_due (next_attempt_at, target_type, target_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台违规下架决定和执行记录';

INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order)
VALUES ('activity:enforcement', NULL, '活动监管', 'MENU', 100);

INSERT INTO ops_role_permission (role_code, permission_code)
VALUES ('SUPER_ADMIN', 'activity:enforcement'), ('OPERATOR', 'activity:enforcement');

-- groupbuy-ops/db/migration/2026-12-22-3-mall-customer-profile.sql
-- 老带新查询地址按已接入商城保存，凭证与商城和查询地址一起绑定。
CREATE TABLE ops_mall_customer_profile_configuration (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    profile_url VARCHAR(1024) NOT NULL COMMENT '部署允许的用户资格查询 HTTPS 地址',
    credential_ciphertext VARBINARY(1024) NOT NULL COMMENT '与商城和查询地址绑定的 Bearer 凭证密文',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最近配置更新时间',
    PRIMARY KEY (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- groupbuy-ops/db/migration/2026-12-22-4-mall-customer-rule.sql
-- 每个商城保存一套老带新门槛，未设自定义门槛时应用默认 7 天、3 笔。
CREATE TABLE ops_mall_customer_rule (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    new_customer_days INT NOT NULL COMMENT '注册时长须严格小于该天数，最小为 1',
    max_completed_orders INT NOT NULL COMMENT '已完成订单数须小于等于该值，最小为 0',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最近配置更新时间',
    PRIMARY KEY (mall_id),
    CONSTRAINT chk_ops_mall_customer_rule_days CHECK (new_customer_days >= 1),
    CONSTRAINT chk_ops_mall_customer_rule_orders CHECK (max_completed_orders >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- groupbuy-core/db/migration/2026-12-22-1-team-customer-rule.sql
-- 老带新组队保存开团时的注册天数和完成订单数门槛。
-- 历史组队的空快照沿用 7 天、3 笔，普通拼团保持为空。
ALTER TABLE group_buy_team
    ADD COLUMN customer_new_days INT NULL COMMENT '开团时的新客注册天数门槛',
    ADD COLUMN customer_max_completed_orders INT NULL COMMENT '开团时的新客已完成订单数上限',
    ADD CONSTRAINT chk_group_buy_team_customer_rule CHECK (
        (customer_new_days IS NULL AND customer_max_completed_orders IS NULL)
        OR (customer_new_days IS NOT NULL AND customer_max_completed_orders IS NOT NULL
            AND customer_new_days >= 1 AND customer_max_completed_orders >= 0)
    );

-- groupbuy-ops/db/migration/2026-12-22-5-mall-skip-group-rule.sql
-- 每个商城独立设置免拼机会门槛，未单独配置时使用 2 笔。
CREATE TABLE ops_mall_skip_group_rule (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    enabled BOOLEAN NOT NULL DEFAULT FALSE COMMENT '商城是否开放免拼',
    required_orders INT NOT NULL DEFAULT 2 COMMENT '获得一次免拼机会所需的有效订单数',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最近配置更新时间',
    PRIMARY KEY (mall_id),
    CONSTRAINT chk_ops_mall_skip_group_rule_orders CHECK (required_orders >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- groupbuy-ops/db/migration/2026-12-23-1-mall-activity-policy.sql
-- 每个商城分别保存常规玩法和优惠方式范围。
CREATE TABLE ops_mall_activity_policy (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    play_mask TINYINT UNSIGNED NOT NULL DEFAULT 7 COMMENT '普通、阶梯、老带新的启用位',
    discount_mask TINYINT UNSIGNED NOT NULL DEFAULT 31 COMMENT '直减、满减、折扣、满折、N 元购的启用位',
    PRIMARY KEY (mall_id),
    CONSTRAINT chk_ops_mall_activity_play_mask CHECK (play_mask <= 7),
    CONSTRAINT chk_ops_mall_activity_discount_mask CHECK (discount_mask <= 31)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- groupbuy-core/db/migration/2026-12-23-1-activity-customer-rule.sql
-- 新活动保存自身的老带新门槛。旧映射保留 NULL，继续使用原商城门槛。
ALTER TABLE sc_sku_activity
    ADD COLUMN customer_new_days INT NULL COMMENT '活动的新客注册天数门槛',
    ADD COLUMN customer_max_completed_orders INT NULL COMMENT '活动的新客已完成订单数上限',
    ADD CONSTRAINT chk_sc_sku_activity_customer_rule CHECK (
        (customer_new_days IS NULL AND customer_max_completed_orders IS NULL)
        OR (customer_new_days IS NOT NULL AND customer_max_completed_orders IS NOT NULL
            AND customer_new_days >= 1 AND customer_max_completed_orders >= 0)
    );

-- groupbuy-core/db/migration/2026-12-23-2-activity-audience-tag.sql
-- 商城活动可固定引用一个参与人群标签，已有活动为空表示不限。
ALTER TABLE activity
    ADD COLUMN required_audience_tag_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '商城活动必需人群标签 ID，空表示不限';

-- groupbuy-ops/db/migration/2026-12-23-2-mall-audience-tags.sql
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

-- groupbuy-core/db/migration/2026-12-23-3-activity-audience-match.sql
-- ID 不包含逗号，最多 20 个 64 字符 ID，另预留 19 个分隔符。
-- NULL 保留旧单标签列的语义，新规则使用排序后的 ID 和明确的匹配方式。
ALTER TABLE activity
    ADD COLUMN required_audience_tag_ids VARCHAR(1299) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '商城活动所选人群标签 ID，以逗号分隔',
    ADD COLUMN audience_tag_match_mode VARCHAR(3) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT 'ANY 命中任一标签，ALL 命中全部标签',
    ADD CONSTRAINT chk_activity_audience_tag_match_mode CHECK (audience_tag_match_mode IN ('ANY','ALL'));

-- groupbuy-core/db/migration/2026-12-23-4-activity-audience-size.sql
-- 在多标签迁移后执行。扩宽标签列表和发布快照，避免大人群规则被截断。
ALTER TABLE activity
    MODIFY COLUMN required_audience_tag_ids LONGTEXT CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '商城活动所选人群标签 ID，以逗号分隔';

ALTER TABLE group_buy_shop_daily_publication
    MODIFY COLUMN publication_request LONGTEXT NULL COMMENT '已生效报价快照，用于幂等校验';

ALTER TABLE group_buy_campaign_product
    MODIFY COLUMN campaign_request LONGTEXT NULL COMMENT '用于幂等比较的已审大促报名意图';

-- groupbuy-ops/db/migration/2026-12-23-3-mall-campaign-audience-size.sql
-- 扩大大促规则存储空间，兼容已保存规则并支持包含更多人群标签的草稿和发布记录。
ALTER TABLE ops_campaign MODIFY COLUMN campaign_rules LONGTEXT NULL;

-- groupbuy-ops/db/migration/2026-12-23-4-mall-bearer-policy.sql
-- 暂停商城接入配置写入，迁移后同时升级拼团核心与运营服务，再恢复写入。
CREATE TABLE ops_mall_bearer_policy (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    global_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '全局发送 Bearer，关闭时按各接口设置',
    PRIMARY KEY (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE ops_shop_authorization_configuration
    MODIFY COLUMN credential_ciphertext VARBINARY(640) NULL COMMENT '绑定商城及核验地址的服务凭证密文',
    ADD COLUMN bearer_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否发送店铺授权核验凭证';

ALTER TABLE ops_mall_shop_directory_configuration
    MODIFY COLUMN credential_ciphertext VARBINARY(640) NULL COMMENT '与商城和目录地址绑定的调用凭证密文',
    ADD COLUMN bearer_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否发送店铺资料服务凭证';

ALTER TABLE ops_mall_customer_profile_configuration
    MODIFY COLUMN credential_ciphertext VARBINARY(1024) NULL COMMENT '与商城和查询地址绑定的 Bearer 凭证密文',
    ADD COLUMN bearer_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否发送用户资格查询凭证';

ALTER TABLE ops_mall_sku_service
    MODIFY COLUMN search_url VARCHAR(1024) NULL COMMENT '商城 SKU 搜索 HTTPS 地址',
    MODIFY COLUMN verify_url VARCHAR(1024) NULL COMMENT '商城 SKU 批量复核 HTTPS 地址',
    MODIFY COLUMN credential_ciphertext VARBINARY(640) NULL COMMENT '迁移前共用凭证密文，供旧版识别历史配置',
    ADD COLUMN search_credential_ciphertext VARBINARY(640) NULL COMMENT 'SKU 搜索凭证密文',
    ADD COLUMN verify_credential_ciphertext VARBINARY(640) NULL COMMENT 'SKU 复核凭证密文',
    ADD COLUMN search_bearer_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否发送 SKU 搜索凭证',
    ADD COLUMN verify_bearer_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否发送 SKU 复核凭证',
    ADD COLUMN legacy_shared_mode TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否仍可通过旧接口同时配置两项凭证',
    ADD COLUMN search_credential_legacy TINYINT(1) NOT NULL DEFAULT 0 COMMENT '搜索凭证是否使用历史双地址绑定',
    ADD COLUMN verify_credential_legacy TINYINT(1) NOT NULL DEFAULT 0 COMMENT '复核凭证是否使用历史双地址绑定',
    ADD COLUMN legacy_search_url VARCHAR(1024) NULL COMMENT '历史密文绑定的搜索地址',
    ADD COLUMN legacy_verify_url VARCHAR(1024) NULL COMMENT '历史密文绑定的复核地址';

-- 让历史配置继续发送凭证。旧 SKU 密文绑定两个地址，保留快照用于读取，
-- 首次换发任一接口凭证时，新密文改用单接口地址绑定。
START TRANSACTION;
UPDATE ops_shop_authorization_configuration SET bearer_enabled = 1 WHERE credential_ciphertext IS NOT NULL;
UPDATE ops_mall_shop_directory_configuration SET bearer_enabled = 1 WHERE credential_ciphertext IS NOT NULL;
UPDATE ops_mall_customer_profile_configuration SET bearer_enabled = 1 WHERE credential_ciphertext IS NOT NULL;
UPDATE ops_mall_sku_service
SET search_credential_ciphertext = credential_ciphertext,
    verify_credential_ciphertext = credential_ciphertext,
    search_bearer_enabled = 1,
    verify_bearer_enabled = 1,
    legacy_shared_mode = 1,
    search_credential_legacy = 1,
    verify_credential_legacy = 1,
    legacy_search_url = search_url,
    legacy_verify_url = verify_url
WHERE credential_ciphertext IS NOT NULL;
COMMIT;

-- groupbuy-core/db/migration/2026-12-25-post-payment-skip-group.sql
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

-- 第四、五批开发者诊断日志
-- 用商城与组队编号定位整团投递状态，不扫描其他商城的通知任务。
ALTER TABLE notify_task ADD INDEX idx_notify_mall_team (mall_id,team_id,id);

-- 禁止持久化请求正文、响应正文、用户、会话、凭证、签名、地址和错误原文。
CREATE TABLE developer_call_log (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    kind VARCHAR(12) NOT NULL COMMENT 'API、SERVICE、NOTIFY',
    operation VARCHAR(48) NOT NULL,
    request_id CHAR(36) CHARACTER SET ascii NOT NULL,
    related_id CHAR(36) CHARACTER SET ascii NULL COMMENT '试算请求或上游调用编号',
    test_mode TINYINT(1) NOT NULL DEFAULT 0,
    config_revision BIGINT NULL COMMENT '联调时使用的商城服务版本',
    succeeded TINYINT(1) NOT NULL,
    code VARCHAR(64) NOT NULL,
    http_status INT NULL,
    elapsed_ms INT NOT NULL,
    attempt INT NULL,
    out_trade_no VARCHAR(64) COLLATE utf8mb4_bin NULL,
    order_id VARCHAR(64) COLLATE utf8mb4_bin NULL,
    team_id VARCHAR(64) COLLATE utf8mb4_bin NULL,
    event_id VARCHAR(128) COLLATE utf8mb4_bin NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_dev_calls_kind (mall_id,kind,id),
    KEY idx_dev_calls_order (mall_id,out_trade_no,id),
    KEY idx_dev_calls_internal (mall_id,order_id,id),
    KEY idx_dev_calls_team (mall_id,team_id,id),
    KEY idx_dev_calls_event (mall_id,event_id,id),
    KEY idx_dev_calls_request (mall_id,request_id),
    KEY idx_dev_calls_related (mall_id,related_id),
    KEY idx_dev_calls_expire (created_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;
