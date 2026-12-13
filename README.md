# 校园二手交易平台

本仓库维护校园二手交易平台的协作框架，采用 Vue 3、Spring Boot 和 MySQL 的前后端分离方案。当前提交包含项目结构、后端基础骨架、接口协作约定和数据库目录约定；业务模块按团队分工逐步实现。

## 项目架构

```mermaid
flowchart LR
  U[Vue 3 前端] -->|REST /api/v1| S[Spring Boot 后端]
  S --> DB[(MySQL)]
  S --> FS[/uploads 图片目录/]
  S --> Mail[校园邮件服务]
```

开发环境中，Vite 将 `/api` 和 `/uploads` 请求代理到本地 Spring Boot 服务。后端以单体应用承载各业务模块，通过模块边界和 Service 接口协作；图片文件保存到上传目录，数据库保存文件访问 URL。

## 技术约定

| 部分 | 约定 |
|---|---|
| 前端 | Vue 3、Vite、JavaScript |
| 后端 | Java 17、Spring Boot 3.5.x、Maven |
| 数据库 | MySQL 8.x；结构通过版本化迁移脚本维护 |
| 数据访问 | 全组统一使用 Spring JDBC（JdbcTemplate） |
| API | REST/JSON，统一前缀 `/api/v1`；响应包含 `code`、`message`、`data` |
| 会话 | 服务端 Session 与 Cookie；后端负责身份和权限校验 |

## 目录说明

- `backend/`：Spring Boot 基础骨架，包含统一响应、异常处理和健康检查接口。
- `database/`：数据库迁移目录及协作约定，目前不包含业务表迁移。
- `docs/INTEGRATION.md`：模块接口、状态和协作边界约定。
- `docs/DATABASE_ACCESS.md`：本机 MySQL、Spring JDBC 和迁移脚本协作规范。
- `frontend/`：本地工作目录中的前端内容不属于本次提交范围；E 管理端页面、API、mock 数据和样式仍由负责同学在本地开发。

## 模块分工

| 模块 | 负责人 | 职责范围 |
|---|---|---|
| M01 登录与账号、M05 站内消息 | A | 登录态、账号、会话和站内消息 |
| M02 商品、M03 搜索与收藏 | B | 商品信息、图片、状态、搜索和收藏 |
| M04 订单与交易 | C | 订单状态、交易流程和取消处理 |
| M06 评价、M07 举报提交 | D | 评价、举报数据及重复举报处理 |
| M08 管理员与举报处置 | E | 分类、审核、举报处理、用户管理和审计日志 |

模块分工描述的是项目协作范围，不代表对应业务功能已经全部实现或提交。E 的前端实现没有包含在本次 main 提交中；跨模块调用和数据访问应遵循 `docs/INTEGRATION.md` 中的约定。

## 当前提交包含的实现

- Spring Boot 应用启动入口。
- 通用 API 响应结构和全局异常处理。
- `GET /api/v1/health` 健康检查接口。
- M01–M08 后端模块包骨架，统一采用 Controller、Service、DTO、Entity、Repository 分层。
- 后端 Maven 配置、数据库目录说明、接口协作文档和[模块骨架说明](docs/MODULE_SKELETON.md)。

本次提交不包含 SRS、会议记录等原始项目材料，也不包含 E 管理端的页面、API、mock 数据或样式。后端已配置 Spring JDBC 与本机 MySQL 连接入口；M01–M08 目前只有包结构和协作边界，业务 Repository、数据库迁移、Session 登录和真实权限控制仍待实现。

## 本地运行

启动后端（需要 JDK 17 和 Maven）：

```powershell
cd backend
mvn spring-boot:run
```

检查健康接口：`GET http://localhost:8080/api/v1/health`。目前该接口只验证后端进程可用，不依赖数据库。

前端配置和 E 管理端实现尚未纳入本次提交，因此此提交本身不提供可运行的前端页面。

## M01 后端更新（2026-12-12）

上文骨架状态描述初始 main 基线；本分支新增 M01 邮箱验证码、Session/CSRF、个人资料、头像与账号状态协作，以及配套 Vue 登录与资料前端，其他模块仍为骨架，不含 M05。后端与收件见 [M01 README](backend/src/main/java/com/campusmarket/m01auth/README.md)，前端启动见 [frontend/README.md](frontend/README.md)，接口与测试见 [docs/m01](docs/m01/M01-API契约.md)。统一使用 127.0.0.1：前端 5173 代理后端 8080。无凭据时可显式启动仅本机 H2 测试服务联调，不等同真实 MySQL 验收。

2026-12-13：M01 已完成本机 MySQL 8.0.39 业务验收与重启持久化验证，开发启动优先使用 Start-M01Dev.ps1。真实 MySQL、H2 与浏览器结果分别记录在 M01 测试记录，SMTP 和其他模块联调仍待完成。

## 协作约定

1. API 使用 `/api/v1` 前缀，成功与失败响应遵循统一结构。
2. 业务模块通过约定的 Service 边界协作，不直接修改其他模块的数据表。
3. 登录身份、管理员角色和资源权限由后端校验，前端显示状态不能代替权限控制。
4. 新增数据库结构使用 `database/migrations/` 下的版本化脚本，并同步模块协作文档。
5. 状态枚举、字段或跨模块行为发生变更时，先更新 `docs/INTEGRATION.md` 并与相关模块负责人确认。
