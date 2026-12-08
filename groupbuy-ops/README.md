# 团一团运营后端

通过 `ddd-project-init` 的 `create-ddd-project.sh` 生成，模板为 `ddd-scaffold-std-jdk17:1.8`。Java 根包为 `groupbuy.ops`。

空骨架包含 `api`、`trigger`、`case`、`domain`、`infrastructure`、`app` 和 `types`。示例用例和部署配置已移除。旧版本迁移保存在 `db/migration/`，空骨架启动时不连接数据库。现有运营前端的业务接口将在各用例方案确认后实现。

```bash
mvn -f groupbuy-ops/pom.xml clean package
java -jar groupbuy-ops/groupbuy-ops-app/target/groupbuy-ops.jar
```

默认端口为 `8092`，本地验证可以用 `--server.port=0` 分配临时端口。
