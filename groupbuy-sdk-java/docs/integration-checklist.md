# 接入验证记录

## 第四、五批 RC2

2026-12-26，本地验证基线 `701fa8c4`。Core 424、OPS 329、SDK 23、前端 12 项通过，另有 5 组消费工程验证。隔离 MySQL 8.0.41 验证首次初始化、增量迁移和过期清理。模拟 HTTP 接口验证开发者页面，Core 实际组装并签名的九类场景在进程内通过网关适配至 SDK，16 次投递、14 个不同事件。独立测试接收进程通过本机 HTTP 验签和重复接收测试。尚未在外部商城和公网回调地址验证。详见[操作说明](../../docs/developer-tools.md)。

## 第三批 RC1

2026-12-26，协议基线 `7651c443`，本轮程序验证基线 `73cd8ea5`。SDK 与平台同仓。下表按验证层级记录，不能用本地模拟结果推断第三方商城已经上线。

## 本地验证

| 环境 | 可复现命令 | 结果 |
| --- | --- | --- |
| Core · JDK 17 | 在平台根目录运行 `mvn -f groupbuy-core/pom.xml clean package -DskipTests=false -Dtest='*UnitTest' -Dsurefire.failIfNoSpecifiedTests=false` | 416 项通过，0 跳过 |
| OPS · JDK 17 | 指向专用 Redis 的 `GROUPBUY_MERCHANT_TEST_REDIS_ADDRESS`，运行 `mvn -f groupbuy-ops/pom.xml clean package -DskipTests=false` | 321 项通过，0 跳过。数据库集成用例使用隔离 H2 |
| SDK · JDK 17 | 在 SDK 目录运行 `mvn clean install`、`bash scripts/verify-contracts.sh` | 19 项通过，25 个协议样本与标准路径清单校验通过。公共构件均为 Java 8 字节码 |
| 消费工程 | `bash scripts/verify-compatibility.sh` | 5 种组合通过，见[矩阵](compatibility.md) |
| 运营前端 | 在前端目录执行 `node --experimental-strip-types --test test/*.test.mjs`、`npm run build` | 8 项通过。生产构建通过，主资源包存在分块体积提示 |
| 开发者页面 | Chromium，1360 × 900、360 × 800，模拟开发者中心接口 | 验证长地址、未批准拦截、预览无凭证、冲突后重读、保存模板、权限隔离 |
| MySQL 8.0.41 | 新库执行根目录 db/init.sql。独立旧表执行 OPS 的 2026-12-26-1-sdk-service-config-revision.sql | 初始版本为 0。两个会话以版本 0 条件更新，受影响行数分别为 1 和 0。回滚后目标商城为 1，另一商城为 0 |
| 离线模拟 | `bash scripts/run-scenarios.sh offline` | 本轮编号 demo-79020034-3d7。两类事件各投递两次，2 条接收记录、2 笔履约、1 笔模拟退款、1 笔关单 |

## 按业务场景交接

| 场景 | 本地证据 | 发布前仍需核对 |
| --- | --- | --- |
| A01 最小接入 | FirstTeamTest、ReceiverMvcTest | 接入目标商城现有四类业务实现 |
| A02 付款与重试 | OrderLifecycleTest、TrialClientTest、TransportPolicyTest | 原支付渠道时间、补报、原单实际可支付条件 |
| A03 可靠接收 | ReceiptRecoveryTest、NotificationDispatcherTest | 真实数据库提交后断网，平台重投并由商城防重 |
| A04 超时与退款 | 混合超时离线演练，迟到付款及重复退款的文件库测试 | 渠道核实、退款单号与真实账本对账 |
| A05 虚拟和乱序 | RefundAndVirtualTeamTest、通知样本 | 真实清单与余单通知乱序、实际履约状态 |
| A06 安全与轮换 | SDK 原文、时间窗、跨商城和双密钥测试，Core 发送端测试 | 商城全部接收实例先部署，实际切换及重试验签 |
| A07 版本和授权 | MallSdkConfigurationCaseTest、MallSdkConfigurationPersistenceTest、H2 第五项故障回滚、MySQL 条件竞争 | 目标库权限、全部 OPS 实例升级、真实页面与允许列表联调 |
| A08 扩展玩法 | 标签空值、邀请、免拼 SDK 样本及平台单测 | 真实商城标签、免拼账本和邀请人映射 |
| A09 兼容性 | 同一版本构件，五个 JVM/框架组合 | 目标商城的安全链、统一响应拦截器和依赖树 |
| A10 切换回退 | 基础路径与模板前缀测试，保留原单项入口 | 真实旧团、新团分别向不同 HTTPS 目标投递及回退 |

## 真实隔离环境清单

- [ ] 确认专用测试商城、允许写入的环境、已开场活动和接收端服务。不得使用生产商城或真实资金渠道。
- [ ] 申请并核对查询地址。确认 Core 与 OPS 的用户资格允许列表、加密配置一致，确保商城服务凭证与回调签名密钥分别配置。
- [ ] 通过真实开发者中心保存模板并重读，验证单项编辑后旧向导不能覆盖配置。核实一次无权限访问。
- [ ] 按[示例说明](../groupbuy-sdk-example/README.md)运行 integration，取真实试算、锁单、付款、补查、通知证据。另行验证退款、密钥轮换、旧地址在途通知和补偿，记录运行编号。
- [ ] 核对无敏感信息泄露，确认真实回退方案、构件仓库及授权，再决定是否发布。未经验证的组合与真实联调不能标记通过。

## 回滚

先关闭批量向导并保留现有单项配置。保留版本列，不重置配置版本，不回退至尚未推进版本的混合写入。切换服务地址前保留原地址和凭证来源。若恢复旧地址，重新填写该地址的凭证。继续接收所有绑定旧目标的在途事件。交易异常优先按商城单号和事件编号排查，不以新单重试代替原单恢复。
