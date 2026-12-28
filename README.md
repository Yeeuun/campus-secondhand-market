# 校园二手交易平台

面向校园用户的二手商品交易平台，提供商品发布与检索、站内沟通、订单确认、评价信誉和举报治理。管理员通过独立后台处理审核、用户治理及审计。

## 系统组成

- 用户端 · Vue 3、Vite、Vue Router、Axios，位于 [frontend](frontend/README.md)。
- 管理端 · Vue 3、Vite，位于 [admin-frontend](admin-frontend/README.md)。
- 后端 · Java 17、Spring Boot、Spring JDBC，位于 [backend](backend/README.md)。各模块在单体应用内通过 Java Service 协作。
- 数据库 · MySQL 8，表归属与脚本说明见 [数据库文档](docs/DATABASE_ACCESS.md)。

## 功能范围

| 业务 | 功能 |
| --- | --- |
| 账号与消息 | 校园邮箱登录、个人资料、站内会话、通知、拉黑与消息风险提示 |
| 商品与发现 | 商品发布、图片、分类、检索、收藏、求购与订阅匹配、发布辅助 |
| 交易 | 购买申请、卖家确认、预约、线下交易完成与订单状态管理 |
| 评价与信誉 | 双向评价、信誉流水、举报、评价隐藏与信誉重算 |
| 管理与 AI | 商品与举报审核、用户治理、分类、审计、AI 辅助审核及客服问答 |

## 快速入口

- **部署** · 按 [现有 Docker 部署手册](deploy/README.md) 操作。部署基线为 [初始化结构](deploy/docker/initdb/01_schema.sql)，空库初始化与已有库升级须分别核对。部署配置以手册和仓库中的实际文件为准。
- **本地开发** · 先阅读 [数据库规范](docs/DATABASE_ACCESS.md) 和 [后端说明](backend/README.md)。后端在 backend 目录使用 Maven 构建；两个前端分别在各自目录运行 npm ci 和 npm run dev。用户端默认 5173，管理端默认 5174，后端默认 8080。
- **测试** · 后端在 backend 目录运行 mvn verify；前端在各自目录运行 npm test 和 npm run build。真实 MySQL、SMTP 与模型验收需要独立配置，环境跳过项不能计作通过。
- **文档** · [需求说明书](docs/需求说明书) · [系统设计说明书 V2.0](docs/系统设计说明书_V2.0.docx) · [软件设计说明书 V2.0](docs/软件设计说明书_V2.0.docx) · [V2.0 修订说明](docs/设计文档修订说明_V2.0.md) · [会议记录](docs/会议记录) · [总结反思文档](docs/总结反思文档) · [可行性分析](docs/可行性分析) · [竞品分析](docs/竞品分析) · [问卷调查](docs/问卷调查)。

## 目录

| 路径 | 内容 |
| --- | --- |
| backend/ | 后端源码、测试及模块说明 |
| frontend/ | 用户端 |
| admin-frontend/ | 管理端 |
| database/ | 数据库协作资料、迁移与本地测试资料 |
| deploy/ | Docker 部署手册、配置及初始化基线 |
| docs/ | 需求说明书、系统与软件设计说明书（V2.0 及一期版）、会议记录、总结反思文档、可行性/竞品/问卷分析及数据库协作规范 |
| worklog/ | 已保留的按日期工作记录 |
| scripts/ | 辅助与验收脚本 |

## 协作与验收

用户身份来自服务端 Session，写请求按既有机制校验 CSRF。跨模块操作通过所属模块服务执行。详细责任与证据见 [总结反思文档](docs/总结反思文档)。AI 输出仅供辅助，处置由业务规则及管理员确认。
