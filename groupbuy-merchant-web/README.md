# 团一团商家平台

商城开发者使用邮箱验证码注册，登录后可提交商城入驻申请、查看进度、补交资料和更新待开通商城的回调地址。商家使用所属商城发放的账号登录。

## 本地开发

使用 Node.js 22.12 或以上版本。先启动商家后端，再运行以下命令。

```bash
npm ci
npm run dev
```

默认代理 `/merchant/api` 至 `http://127.0.0.1:8093`，可用 `GROUPBUY_MERCHANT_API_TARGET` 指向其他商家后端。

## 构建与部署

```bash
npm run build
```

将 `dist` 作为站点根目录部署。反向代理同源的 `/merchant/api/` 至商家后端，其他前端路由回退到 `index.html`。浏览器只向商家后端发送商家会话凭证。
