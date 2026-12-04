# 拼团中台

现有拼团微服务位于 `groupbuy-core/`，负责商城接入、活动、拼团交易和通知。根 POM 聚合服务构建。

使用 JDK 17 和 Maven，在仓库根目录执行 `mvn -f groupbuy-core/pom.xml clean package -DskipTests`。JAR 位于 `groupbuy-core/groupbuy-market-plus-app/target/groupbuy-market-plus-app.jar`。接入、数据库迁移和运行说明见[核心服务文档](groupbuy-core/README.md)。
