# M02 / M03 变更记录

本文件只记录 B 模块自身文件的变更。团队公共文件（`pom.xml`、`application.yml`、`common/*`、`database/*.md`、`docs/INTEGRATION.md`、`.gitignore`）以及 A/C/D/E 分支上的文件一律不改；需要他们配合的事项只写进 `M02_M03_INTEGRATION.md` 的「给 A 的联调申请单」。

每条记录包含：日期、文件、改了什么、为什么、影响谁、怎么回滚。

## 2026-12-13 前端瘦身为 B 业务片段（未提交）

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `frontend/{README.md,index.html,package.json,package-lock.json,vite.config.js}` | 删除 | 与 A 的 `zc` 分支前端骨架同名不同内容，合并时 8 处 add/add 冲突 | 仅 B；A 骨架保持原样 |
| `frontend/src/{App.vue,main.js,router/index.js,api/http.js,views/Placeholder.vue}` | 删除 | 同上，骨架归 A 维护 | 仅 B |
| `frontend/src/api/item.js` | 改名为 `src/api/m02/index.js` | 对齐 A 的 `api/m01`、`api/m05` 命名 | 仅 B |
| `frontend/src/api/m02/index.js` | 改为 `import { http } from '../m01/http.js'`，统一 `.then(r => r.data.data)`；新增 `listItemsBySeller` | 复用 A 的 axios 实例，自动带 Cookie 与 `X-CSRF-TOKEN`，避免两套 http 封装 | 仅 B；依赖 A 已提供的 `api/m01/http.js` |
| `frontend/src/views/*.vue`（5 个） | 移到 `src/views/items/`，修正 import | 与 A 的 `views/` 结构共存 | 仅 B |
| `frontend/src/components/{ItemCard,ImageUploader}.vue` | 移到 `src/components/items/` | 同上 | 仅 B |
| `frontend/src/utils/dict.js` | 改名为 `src/utils/items.js` | 与 A 的 `utils/m01.js` 等命名一致 | 仅 B |
| `frontend/src/views/items/ItemDetail.vue` | `/users/me` 由自建 http 改为 A 的 `getMe({ silent: true })`；卖家判定兼容 `userId`/`id` | 当前用户接口属 M01，不应由 B 重复实现 | 仅 B |
| `frontend/src/styles.css`、`frontend/tailwind.config.js`、`frontend/postcss.config.js` | 已删除（见下条） | B 页面改为自包含样式，不再依赖 Tailwind | 不冲突，A 无需加依赖 |

回滚：`git reset --hard 3eb246f`（该提交是已推送的稳定点）。

## 2026-12-13 前端改为自包含样式，移除 Tailwind 依赖（未提交）

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `frontend/src/views/items/*.vue`（5 个）、`frontend/src/components/items/*.vue`（2 个） | Tailwind 原子类全部替换为 `b-*` 语义类，每个组件自带 `<style scoped>` | A 的前端骨架没有 Tailwind，且约定不改 A 的 `package.json`/`main.js`，由 B 侧适配 | 仅 B；A 只需挂路由，零新增依赖 |
| `frontend/src/utils/items.js` | `STATUS_CLASS` 改为 `badge-on-sale`/`badge-sold`/`badge-off-shelf`，由各页面 scoped 样式定义 | 原值指向 Tailwind 类名 | 仅 B |
| `frontend/tailwind.config.js`、`frontend/postcss.config.js`、`frontend/src/styles.css` | 删除 | 自包含样式后不再需要，也避免 A 的构建因缺 `tailwindcss` 包而失败 | 仅 B |

样式全部限定在 `<style scoped>` 内，类名前缀 `b-`，不会泄漏到 A 的页面。回滚：`git revert` 本次提交；若需恢复 Tailwind 版，见上一节记录。

## 2026-12-13 迁移脚本移入 drafts 并改编号（未提交）

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `database/migrations/V001__m02_m03_item.sql` | 移到 `database/migrations/drafts/V003__m02_m03_item.sql`，文件头补编号说明与 V1.3 字段依据 | `zc` 已用 `drafts/V001`(M01)、`V002`(M05)，且约定未定版迁移放 `drafts/`，避免编号冲突 | 执行路径变化，文档已同步；未改 `migrations/README.md` 与 `database/README.md` |

回滚：`git mv` 回原路径即可，SQL 内容未变。

## 2026-12-13 测试用例文档与上传异常修复（提交 3eb246f）

| 文件 | 变更 | 原因 |
|---|---|---|
| `docs/M02_M03_TEST_CASES.md` | 新增，`TC-P1-02-*` 24 项、`TC-P1-03-*` 20 项、待联调 7 项 | 满足 DoD「测试用例编写完成并留档」 |
| `m02item/support/UploadExceptionHandler.java` | 新增，处理 `MaxUploadSizeExceededException` 等 multipart 异常 | 超 5MB 上传原返回 500，应为 400；multipart 解析先于 Controller，模块级 Advice 拦不到 |
| `m02item/controller/UploadController.java` | 非 multipart / 缺 `file` 显式返回 400 | 原返回 500 |
| `m02item/support/ModuleExceptionHandler.java` | 补缺参、类型不匹配映射 | 参数错误统一 400 |

影响：`UploadExceptionHandler` 为全局 Advice，但只匹配 multipart 相关异常，不影响团队 `GlobalExceptionHandler` 的其他行为。回滚：`git revert 3eb246f`。

## 2026-12-13 集成说明与 C 契约对齐（提交 18ad825）

| 文件 | 变更 | 原因 |
|---|---|---|
| `docs/M02_M03_INTEGRATION.md` | 新增 B 的接口、接入条件、契约对应、验证记录 | 按 C 的文档样式交付，便于联调 |
| `m02item/service/ItemTradePort.java` | 方法改名为 `lockById`/`markSold`/`restoreOnSaleIfSold` | 对齐 C 文档已公布的 `OrderItemPort` 方法名 |
| `m02item/service/ItemService.java` | `lockById` 不再代替 C 校验在售；`markSold` 更新 0 行时报 409 | 与 C 的同事务复核职责划分一致 |
| `m02item/service/OrderClosePort.java` | 方法改为 `closePendingForOffShelf(itemId)` | 对齐 C 的 `OrderModuleCollaborationService` |

影响：B 不 import C 的包，分支可独立编译；合并时只需一个适配器 Bean。回滚：`git revert 18ad825`。

## 2026-12-13 迁移 M02/M03 到团队工程（提交 2370901）

新增 64 个文件：`backend/src/main/java/com/campusmarket/m02item/**`、`m03search/**`、`database/migrations/V0xx__m02_m03_item.sql`（后移入 drafts）、`database/seed/m02_m03_demo.sql`、`frontend/**`。技术栈由 MyBatis 改为团队统一的 `JdbcTemplate`，业务规则保持 SRS 三态口径。团队原有文件 0 修改。回滚：`git revert 2370901`。

## 待办（不属于 B 单方改动）

| 事项 | 依赖 | 说明 |
|---|---|---|
| 卖家封禁时下架「待交易中的已售」商品 | C | V1.3 FR-P1-08-04；需 C 提供待交易商品查询，B 不擅自按 `sold` 全量下架以免误伤已完成商品 |
| 已售商品对买家可见 | C | 依赖 `OrderQueryPort.hasRelatedOrder` |
| Tailwind 采纳与路由挂载 | A | 见 `M02_M03_INTEGRATION.md` 申请单 |
