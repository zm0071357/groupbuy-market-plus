# 产品

<!-- impeccable:product-schema 1 -->

## Platform

web

## Stack

Vue 3、Vite、TypeScript、Tailwind CSS。交互基础组件使用 Reka UI，样式在项目内按 shadcn-vue 的方式维护。

## Users

超级管理员创建和维护内部账号。平台开发人员和运营按各自授权使用平台。商城开发者通过邮箱注册后提交入驻申请，并按所属商城使用开发者中心。

## Product Purpose

团一团开放平台统一承载商城入驻和平台运营。商城开发者提交入驻资料并跟踪进度，运营人员核验商城主体，审核通过后商城自动登记启用。开发者中心提供商城成员、邀请、负责人交接与接口密钥管理。

## Capabilities and Constraints

浏览器调用 `groupbuy-ops`，按当前身份及后端授权展示入口。后端校验接口权限和申请归属。平台支持账号密码和邮箱验证码登录。
