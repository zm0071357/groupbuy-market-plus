# 最小示例商城

用 JDK 17 在 `groupbuy-sdk-java` 执行 `mvn clean package`，然后执行 `bash scripts/run-scenarios.sh offline`。程序只在本机随机端口监听，使用进程内模拟平台、模拟支付账本、临时 H2 数据库和每次随机生成的回调密钥。不创建真实平台订单，不实际支付或发货。

## 演练结果

- 清和茶铺 `qinghe-01` 的 `TEA-001` 试算后以原单号创建两笔锁单。商品价 89 元，减 5 元商城券、加 6 元运费后，商城模拟入账 90 元。向平台只提交原始支付时间，按团号处理第二笔参团。
- 模拟平台独立生成签名，通过真实 HTTP 向 Starter 投递成团通知两次。第二个团一笔付款、一笔未付，投递两次超时通知。按事件唯一键可靠接收后分别执行履约、退款和关单。补查第一笔订单并回报第三笔退款。
- 预期打印 `fulfilled=2, refunded=1, closed=1, events=2`。演练以随机编号隔离，默认 H2 随进程退出清空。恢复测试使用相同数据库重建处理器，验证处理器重启、同一事件不同正文、事务失败、虚拟成团余单及已退款订单保护。
- 代码入口是 `ExampleOrderService`、`ReceiptService` 和 `ActionWorker`。真实商城需按原始订单和支付记录核实金额和归属，使用持久化业务库及已有的可靠任务调度。样例只展示已知支付状态，不能替代资金系统、持久队列或实际商城的售后策略。

## 隔离联调

`bash scripts/run-scenarios.sh integration` 仅用于已经授权的专用测试商城。该命令会写平台锁单并模拟上报付款，禁止使用真实商城或生产凭证。没有条件时只运行 offline。联调模式不启用模拟平台。

1. 在专用环境准备测试店铺和商品，发布可参团的普通单档两人团，用户 `user-1001`、`user-1002` 在活动期间均可下单。按当前商城规则配置商品门槛、允许列表和反向代理，公网 HTTPS 的标准路径转发到本机 `127.0.0.1:18095/groupbuy`，端口可用 `EXAMPLE_PORT` 指定。演练需要在启动前已有活动，示例进程不能替代完整的运营工作台。
2. 在安全配置中注入 `GROUPBUY_MALL_ID`、`GROUPBUY_PLATFORM_URL`、`GROUPBUY_API_KEY`、`GROUPBUY_PUBLIC_BASE_URL`（包含 /groupbuy）、`GROUPBUY_WEBHOOK_KEY`。配置四个独立的令牌 `MALL_SHOP_AUTH_TOKEN`、`MALL_SHOP_PROFILE_TOKEN`、`MALL_SKU_SEARCH_TOKEN`、`MALL_SKU_VERIFY_TOKEN`。如需测试示例员工，设置 `EXAMPLE_EMPLOYEE_SESSION` 并使用 `staff-01`，未配置时授权核验拒绝。
3. 确认接收端和平台启用的签名密钥一致，核实隔离环境后再设置 `GROUPBUY_CONFIRM_ISOLATED=YES`。执行脚本，等待真实成团通知并补查，两笔均履约才成功。等待上限 90 秒。此路径只自动演练正常首团，超时、轮换、完整售后和旧团地址切换按联调清单单独验证。
4. 记录运行编号，平台测试订单以该编号为前缀。失败后先查原订单和平台投递状态，未处理完的事件必须由持续可用的测试接收服务处理。不要把临时示例部署成长期通知端点。只清理本次测试数据。

## RC2 专用测试回调进程

在第三方商城的隔离测试环境中，先通过安全方式注入 `GROUPBUY_MALL_ID` 和当前商城的 `GROUPBUY_WEBHOOK_KEY`，然后在 SDK 根目录执行：

```bash
bash scripts/run-scenarios.sh test-notify
```

该模式常驻本机 `127.0.0.1:18096`，端口可用 EXAMPLE_PORT 覆盖。用商城测试网关将获准的 HTTPS 目标转发至 `/groupbuy/trade/test-notify`，不得改写原始正文或丢失测试头。此模式不装配交易客户端、正式交易处理器、订单服务或数据源。日志只展示合成事件编号、动作和接收状态。演示用内存窗口最多保留最近 1000 个编号，重启后清空，不能替代真实交易持久化。重复模拟事件会显示“首次接收”和“重复接收”。其余演练模式与此模式独立运行。
