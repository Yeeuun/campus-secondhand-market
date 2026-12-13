# 校园集市 D 模块

## Platform
web

## Product
校内师生在订单完成后提交交易评价，在商品、用户和订单页面举报违规内容。D 开发评价、举报提交及共享展示组件，A/B/C/E 分别负责账号、商品、订单和管理处置。

## Users and context
学生在宿舍或教室使用手机、电脑完成简短表单，使用浅色界面和清晰的字段提示。沿用 campusmarket_1.html 的靛蓝主色、浅灰背景与系统中文字体。

## Constraints
Vue 3 + Spring Boot + MySQL；依据 2026-12-05 正式基线及 12-06 设计联调稿。身份来自服务端 Session；共享上传能力通过接口接入；演示身份只在显式 demo 配置启用。
