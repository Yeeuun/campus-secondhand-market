# 全项目模块骨架与协作边界

## 目的与状态

本文件说明项目共用代码骨架，供各模块从统一的目录、分层和服务边界开始开发。当前 lzy 分支已在 M06/M07 的标准包中加入业务实现，其余模块仍为骨架；D 的接入契约见 `D模块联调说明.md`。

系统采用 Vue 3 + Spring Boot 单体应用 + MySQL。后端各模块在同一个 Spring Boot 应用中运行，以 Java Service 边界协作；不通过 HTTP 调用同一应用内的模块。前端管理端实现仍在 E 的本地工作内容中，不包含在公共骨架中。

## 模块与负责人

| 包名 | 模块 | 负责人 | 主要职责 |
|---|---|---|---|
| `m01auth` | 登录与账号 | A | 登录身份、账号状态、Session |
| `m02item` | 商品 | B | 商品、图片、审核状态与下架 |
| `m03search` | 搜索与收藏 | B | 搜索、筛选、收藏 |
| `m04order` | 订单与交易 | C | 申请、交易状态和线下交付确认 |
| `m05message` | 站内消息 | A | 商品会话、消息和读写限制 |
| `m06review` | 评价 | D | 已完成订单的双向评价 |
| `m07report` | 举报 | D | 举报记录、重复举报和处理协作 |
| `m08admin` | 管理员 | E | 分类、审核、举报处置、账号管理、审计 |

每个模块采用 `controller/service/dto/entity/repository` 分层。模块 README 记录职责和依赖。公共能力放在 `com.campusmarket.common`，不得将某一模块的业务实体放到 common 中。

## 关键协作方向

- M03 查询 M02 的商品信息与可见状态。
- M04 通过 M02 的服务协调商品锁定、恢复等状态变化。
- M05 使用 M01 的用户身份，并根据 M02 商品状态控制会话读写。
- M06 依赖 M04 提供的订单完成状态。
- M08 通过 M07 处理举报，通过 M02 处理商品审核，通过 M01 处理账号状态，通过 M04 处理管理员订单操作。
- M08 自己维护分类与审计记录；不得直接更新 M01、M02、M04、M07 的表。

这些是服务依赖方向。M06/M07 已提供 OrderPort、ImagePort、TargetPort、ReportQueue 服务接口，身份使用 common.security.ActorPort；其他模块的实现及双方最终契约仍需按 `docs/INTEGRATION.md` 确认。正式环境不得通过 D 的 Repository 直接查询 A/B/C 的表。

## 后续接入顺序

1. 模块负责人检查本模块 README 与系统/软件设计文档，确认职责和字段。
2. 在 `service/` 定义本模块用例及需要开放给其他模块的服务契约。
3. 在 `dto/` 明确跨模块入参、返回值和状态枚举。
4. 在 `entity/`、`repository/` 与 `database/migrations/` 只实现本模块拥有的数据。
5. 在 `controller/` 将 REST 接口映射到 Service，并统一使用 `ApiResponse`。
6. 相关负责人共同更新 `docs/INTEGRATION.md`，之后再开展跨模块联调。

本骨架不代表各模块功能已经实现，也不代表草稿接口已通过团队评审。

## 数据访问约定

全组统一使用 Spring JDBC（JdbcTemplate）。Repository 只能读写本模块所属表；SQL 迁移由各模块负责人按 docs/DATABASE_ACCESS.md 约定追加到 database/migrations/，不得修改已共享的历史脚本。
