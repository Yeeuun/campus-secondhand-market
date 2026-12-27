# 项目文档索引

## 项目与需求

- [项目入口](../README.md)
- [需求版本与命名](requirements/README.md)
- [一期系统设计](一期系统设计说明书.docx) · [一期软件设计](一期软件设计说明书.docx)
- [前端页面布局规范](UI_PAGE_LAYOUT_STANDARD.md)
- [原型索引](prototype/README.md)

## 开发与交付

- [Docker 部署手册](../deploy/README.md)
- [数据库协作规范](DATABASE_ACCESS.md) · [迁移说明](../database/migrations/README.md)
- [用户端说明](../frontend/README.md) · [管理端说明](../admin-frontend/README.md) · [后端说明](../backend/README.md)
- [A–E 成员工作汇总](team/README.md) · [历史工作日志](../worklog/2026-12-15.md)
- [AI 网关说明](AI_GATEWAY.md)

## 模块与验收

| 范围 | 资料 |
| --- | --- |
| M01 账号 | [接口契约](m01/M01-API契约.md) · [测试记录](m01/M01-测试记录.md) |
| M02/M03 商品检索 | [集成说明](M02_M03_INTEGRATION.md) · [测试用例](M02_M03_TEST_CASES.md) |
| M04 订单 | [集成说明](M04_INTEGRATION.md) · [验收](M04_ACCEPTANCE.md) |
| M05 消息 | [模块协作](m05/M05-模块协作说明.md) · [风控验收](m05/M05-消息风控交付验收.md) · [交易完成验收](M05-trade-completion-acceptance.md) |
| M06/M07 评价举报 | [协作契约](M02_M06_M07_CONTRACT.md) · [信誉与评价联动](M09_CREDIT.md) |
| M08 管理端 | [全量联调](M08_FULL_ADMIN_INTEGRATION_RESULTS.md) · [封禁联调](M08_BAN_MYSQL_INTEGRATION_RESULTS.md) |
| M09 信誉 | [模块说明](M09_CREDIT.md) · [回填与边界验收](M09_BACKFILL_IMAGES_BOUNDARY_ACCEPTANCE.md) |
| M10 AI 审核 | [接入说明](M10_INTEGRATION.md) · [DeepSeek 接入](M10-DeepSeek-integration.md) |
| M11 求购订阅 | [MySQL 验收](M11-V2.6-mysql-acceptance.md) · [通知协作](M11-personal-notification-collaboration.md) |
| M12 发布辅助 | [商品集成说明](M02_M03_INTEGRATION.md) · [A/B 联调](Sprint2-AB-integration.md) |
| M13 拉黑 | [A/D 联调](Sprint2-AD-integration.md) · [A/C 联调](Sprint2-AC-integration.md) |
| M14 客服 | [验收](M14_ACCEPTANCE.md) · [模型质量抽查](M14_DEEPSEEK_QUALITY.md) |

## 联调记录

[第一轮 ABC](INTEGRATION_ABC.md) · [Sprint 2 A/B](Sprint2-AB-integration.md) · [A/C](Sprint2-AC-integration.md) · [A/D](Sprint2-AD-integration.md) · [A/E](Sprint2-AE-integration.md)。

历史报告保留原始版本、环境和限制。需求版本以 requirements 中的正式稿为准；运行与部署配置以现有部署手册及文件为准。报告中的早期待办需结合后续提交判断。
