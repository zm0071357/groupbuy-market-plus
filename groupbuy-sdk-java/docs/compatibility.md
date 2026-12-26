# RC1 消费工程兼容性

SDK 用 JDK 17、Maven 3.9.16 构建。四个公共模块均输出 Java 8 字节码。示例商城使用 JDK 17。Java 8 兼容测试是在 JDK 17 驱动的 Maven 中使用 Surefire 启动独立 Java 8 测试进程。

| 工程 | JVM | 验证内容 |
| --- | --- | --- |
| java-client | Java 8、17 | 无 Spring 环境消费 client/server JAR，自定义传输模拟余额调用，解析资格结果 |
| boot27 | Java 8 + Boot 2.7.18 | 装配真实 Web 宿主，向选择性注册的资格端点发 HTTP 请求 |
| boot27 | Java 17 + Boot 2.7.12 | 同一份公共构件，运行同一宿主断言 |
| boot34 | Java 17 + Boot 3.4.3 | 同上，使用 Spring MVC 6 |

```bash
# JAVA_HOME 指向 JDK 17，JAVA8_HOME 指向 JDK 8
mvn clean install
bash scripts/verify-compatibility.sh
bash scripts/verify-contracts.sh
```

以 `target/compatibility/<消费工程>-jdk<版本>/result.xml` 为准。脚本会检查实际 java.version、执行数量及失败和跳过状态。示例程序的本地账本不属于正式依赖。未宣称支持所有 Boot 补丁版、WebFlux、原生镜像或其他 JVM。

## 避免依赖管理冲突

客户端使用 HttpClient 5.4.2，以及 httpcore5、httpcore5-h2 5.3.3。在宿主项目使用 Boot BOM 时，核对实际解析版本，避免被旧 BOM 降级。参考 [Boot 2.7 消费 POM](../compatibility/boot27/pom.xml) 和 [Boot 3.4 消费 POM](../compatibility/boot34/pom.xml)。传递引入的 Jackson 由宿主 BOM 管理。SDK 使用私有映射器，Java 时间类型由 jackson-datatype-jsr310 支持。Lombok 仅用于编译。

## 仓库与版本

当前为同仓独立聚合工程，平台自身从根 POM 构建。SDK 测试使用同仓的 [v1 契约清单](../../contracts/groupbuy/v1/manifest.json)，不存在第二套人工维护的样本。拆仓时要连同测试样本、路径和校验摘要一起迁移。正式对外发布前补全制品仓库授权、目标商城试点及升级回滚证据。
