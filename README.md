# 团一团开放平台

商城负责下单和支付，拼团核心负责试算、组队、锁单、结算、退单及通知。平台运营、平台开发人员和商城开发者从团一团开放平台登录，按服务端授予的权限使用系统。商城侧账号发放及店铺授权随商家工作区开放。

| 应用 | 职责 | 本地入口 |
| --- | --- | --- |
| `groupbuy-core` | 正式商城登记、活动、交易和通知 | dev 默认端口 `8091` |
| `groupbuy-ops` | 平台账号、认证、申请及运营审核开通 | 默认端口 `8092` |
| `groupbuy-ops-web` | 开放平台登录、邮箱注册、商城入驻和运营工作台 | Vite 启动后打印的地址 |

## 构建和启动

使用 JDK 17、Maven 和 Node.js 22.12 或以上版本。

```bash
mvn clean verify
npm --prefix groupbuy-ops-web ci
npm --prefix groupbuy-ops-web run build
```

首次部署使用 [MySQL 8 初始化脚本](db/init.sql)。已有数据库按照 [开放平台后端说明](groupbuy-ops/README.md) 应用尚未执行的迁移，再核对账号、邮箱绑定、申请归属及在途开通记录。

按[拼团服务配置](groupbuy-core/README.md#快速开始)和[开放平台后端配置](groupbuy-ops/README.md)准备数据源、Redis、运营退出任务加密密钥、核心管理凭证及邮箱发信。然后启动核心和开放平台，再启动前端。

```bash
java -jar groupbuy-core/groupbuy-core-app/target/groupbuy-core-app.jar
java -jar groupbuy-ops/groupbuy-ops-app/target/groupbuy-ops.jar
npm --prefix groupbuy-ops-web run dev
```

前端开发代理默认指向 `http://127.0.0.1:8092`，使用 `GROUPBUY_OPS_API_TARGET` 覆盖。生产站点在同源代理上开放 `/platform/api/**`、`/ops/api/**`、`/merchant/api/**`，部署 [前端构建产物](groupbuy-ops-web/README.md)。切流兼容路由 `/internal/merchant/**` 保留在受控网络。

## 登录及商城入驻

平台登录页提供「账号密码」与「邮箱验证码」两种登录方式。商城开发者使用邮箱注册并设置密码，平台生成全局唯一的 8 位纯数字用户名。账号提交成功后，页面和注册成功通知邮件展示用户名。一个已验证邮箱只能绑定一个登录账号。

商城开发者进入「商城入驻」查看本人申请。运营审核通过时分配 `mallId`，运营确认当前回调地址联调结果后，由超级管理员开通。变更回调地址会使旧联调结果失效。开通结果待确认期间，平台冻结本次开通使用的资料并按原登记标识重试。

升级前核实原商家账号库、Redis 剩余会话、邮件发信服务和旧站点转发。统一站点可接管旧商家页面，回滚窗口仍可恢复旧页面及独立后端发布版本。 [合并迁移与回滚方案](docs/superpowers/plans/2026-12-09-merge-merchant-into-ops.md)
