# 产品

<!-- impeccable:product-schema 1 -->

## Platform

web

## Stack

Vue 3、Vite、TypeScript、Tailwind CSS。交互基础组件使用 Reka UI，样式在项目内按 shadcn-vue 的方式维护。

## Users

内部超级管理员创建和维护账号。开发者和运营通过各自的授权使用后台。

## Product Purpose

团一团是拼团业务的内部运营入口。首期完成登录、用户列表、创建账号、角色分配、密码重置和账号启停。

## Capabilities and Constraints

浏览器调用 `groupbuy-ops`，使用当前用户权限展示可用入口。运营后端负责接口鉴权。后台按实际响应展示数据和错误状态。
