# 校园二手交易平台

项目采用 Vue 3 + Spring Boot 单体应用 + MySQL，业务模块遵循公共骨架，通过同一应用内的 Java Service 协作。

## 技术与目录约定

| 部分 | 约定 |
|---|---|
| 前端 | Vue 3、Vite、JavaScript |
| 后端 | Java 17、Spring Boot 3.5.16、Maven；公共入口 `com.campusmarket.CampusMarketApplication` |
| 数据库 | 本机 MySQL 8.x，数据库名 `campus_market` |
| 数据访问 | Spring JDBC / JdbcTemplate；Repository 只访问本模块所属表 |
| API | `/api/v1`；公共 `ApiResponse` 返回 `code/message/data` |
| 登录态 | Session + Cookie；后端检查身份、账号状态、资源权限及 CSRF |
| SQL | `database/migrations/Vxxx__description.sql`；按版本手动执行，不改写已应用脚本 |

- `backend/`：公共启动入口、`common/` 及 M01–M08 模块，每个模块按 `controller/service/dto/entity/repository` 分层。
- `frontend/`：D 模块评价、举报组件及演示页面；不代表其他模块的完整前端。
- `database/migrations/`：D 模块 MySQL 迁移，表名和外键需与主责模块确认。
- `docs/INTEGRATION.md`、`docs/MODULE_SKELETON.md`：公共协作规范。
- `docs/DATABASE_ACCESS.md`：本机数据库与账号配置。
- `docs/D模块联调说明.md`：A/B/C/E 的 Service 接入点和 D 模块接口契约。

## 模块分工与当前实现

| 模块 | 负责人 | 当前分支情况 |
|---|---|---|
| M01 账号、M05 消息 | A | 公共包骨架，真实 Service 待接入 |
| M02 商品、M03 搜索收藏 | B | 公共包骨架，真实 Service 待接入 |
| M04 订单 | C | 公共包骨架，真实 Service 待接入 |
| M06 评价、M07 举报提交 | D | 已实现，位于 `m06review/`、`m07report/` |
| M08 管理处置 | E | 公共包骨架，待接入 M07 `ReportQueue` |

D 模块支持完成后 7 天内双向评价、到期补默认好评、商品/个人评价列表、举报提交、24 小时重复举报复用及后台处置 Service。规则与待确认字段见 D 模块联调说明。

正式环境通过 `ActorPort`、`OrderPort`、`ImagePort`、`TargetPort` 接入对应模块的 Java Service，不直接读写其所属表。缺少适配时返回明确的 `503 *_ADAPTER_REQUIRED`。其他模块尚未完成时，仅健康检查和演示模式可独立验证；不能视为团队整体联调完成。

## 正式联调运行

准备 Java 17、Maven 和本机 MySQL 8.x，按 `docs/DATABASE_ACCESS.md` 创建数据库和账号，通过环境变量提供配置：

```powershell
$env:DB_URL = 'jdbc:mysql://127.0.0.1:3306/campus_market?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai'
$env:DB_USERNAME = 'campus_market'
$env:DB_PASSWORD = '本机数据库密码'
cd backend
mvn spring-boot:run
```

公共启动入口为 `CampusMarketApplication`，健康检查为 `GET http://localhost:8080/api/v1/health`。生产配置不会自动建表或装载演示数据。先准备 A/B/C 已确认的表，再按迁移说明手动执行 D 的脚本。

提供 C 的 `OrderPort` 适配后，设置 `D_SCHEDULER_ENABLED=true` 启用到期评价扫描；默认关闭，避免未接入订单 Service 时不断执行失败任务。

## 本地演示

演示与正式联调共用同一启动入口。显式启用 `demo` 后使用 H2 夹具、演示 Session、演示订单和上传接口；数据保存在项目根目录 `.runtime/`。禁止同时启用 demo 和 integration/production。

```powershell
./scripts/maven.ps1 -MavenArgs @('-f','backend/pom.xml','clean','package')
./scripts/start-demo.ps1
# 另开终端
cd frontend
npm ci
npm run dev
```

后端默认 8080，前端默认 5173。演示账号 1 为买家、2 为卖家、3 为非参与人。页面提供“新建可评价演示订单”，保留已有评价，可重复验证。

统一可执行产物为 `backend/target/campusmarket-backend-0.1.0-SNAPSHOT.jar`。不再发布独立 D 模块启动器或依赖 JAR。

## 验证

```powershell
./scripts/maven.ps1 -MavenArgs @('-f','backend/pom.xml','clean','package')
cd frontend
npm test
npm run build
# 启动 demo 后运行浏览器测试
npm run test:e2e
```

后端测试覆盖公共启动入口、健康检查、正式环境缺少服务时的行为、演示隔离、身份与 CSRF、评价期限/并发、举报去重和处置事务。MySQL 专项测试仅使用独立可丢弃库，准备步骤见 `docs/D模块验证记录.md`。
