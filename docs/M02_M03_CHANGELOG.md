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

## 2026-12-13 V1.4 详情可见性调整

依据 SRS V1.4 的 FR-P1-05-01、FR-P1-05-04 与 4.4.4，改动如下（只涉及 B 自己的文件）：

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `m02item/service/ItemService.java` | `isVisible` 改为 `visibility()` 三值判定（`NONE`/`BASIC`/`FULL`）；已售增加会话参与者；自主下架给参与者基础详情；管理员下架对参与者拒绝 | V1.4 按下架来源区分可见性，并要求会话参与者可看已售详情 | 仅 B；`detail()` 行为变化 |
| `m02item/service/ItemService.java` | `detail()` 在 `BASIC` 级别裁剪描述、卖家资料、其余图片、收藏态、评价，并置 `restricted=true` | 「基础详情」字段范围由产品负责人确认：保留标题/价格/成色/封面/状态/下架提示 | 仅 B |
| `m02item/service/ItemService.java` | 新增 `findStatus(itemId)` | 供 C 下单前校验在售、A 的「已售禁止未沟通用户发起新会话」使用 | 新增契约，不影响已有方法 |
| `m02item/service/ConversationPort.java` | 新增 `isParticipant(itemId, userId)` | 判定原会话参与者；B 不 import A 的包，由 A 在集成分支提供适配 Bean | A 需实现适配；未提供时降级为不可见 |
| `m02item/dto/ItemDetailVO.java` | 新增 `restricted` 字段 | 前端据此切换基础详情渲染 | 仅 B |
| `frontend/src/views/items/ItemDetail.vue` | `restricted=true` 时隐藏描述、卖家卡、评价区与全部操作按钮，显示下架提示 | 与后端裁剪保持一致 | 仅 B |
| `database/migrations/drafts/V003__m02_m03_item.sql` | 改名为 `V006__m02_m03_item.sql`，SQL 与头部说明同步更新 | A 已占用 `V003=m01_bio`、`V004=m05_system_notice`、`V005=m01_m05_timestamps`，顺延取 `V006` 消除同号歧义 | 执行路径变化，待全组统一编号 |
| `docs/M02_M03_TEST_CASES.md` | 新增 8 条 V1.4 用例 | 留档 | — |

验证：后端以 JDK 17 + 团队 pom 编译通过；前端以 A 的骨架 + B 片段生产构建通过（133 modules）。会话相关用例待 A 的 `ConversationPort` 接入后联调。

未改动：`CurrentUser`、`UploadController`、`UploadService`、`UploadWebConfig`（按 A 的要求暂缓，等他推 `integration/ab` 后按实际代码对齐）。

回滚：`git revert` 本次提交；迁移可用 `git mv` 改回原名。

## 2026-12-13 会话接口按 A 的实际实现拆分，前端接入先聊后买

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `m02item/service/ConversationAccessPort.java` | 新增，方法 `hasConversationForItem(itemId, userId)` | A 的 `MessageItemAccessAdapter` 实现的是 `ConversationAccessPort.hasConversationForItem`；它与负责下架回调的 `ConversationPort` 是两个接口 | 仅 B；A 的现有适配器可直接对接，无需改动 |
| `m02item/service/ConversationPort.java` | 移除 `isParticipant`，恢复只负责 `markReadOnlyByItem(itemId)` | 同上，职责分离 | 仅 B |
| `m02item/service/ItemService.java` | 注入 `ObjectProvider<ConversationAccessPort>`，可见性判定改调 `hasConversationForItem` | 同上 | 仅 B，行为不变 |
| `frontend/src/api/m02/index.js` | 新增 `getConversationEligibility(itemId)`，调 `GET /api/v1/conversations/by-item/{id}/me` | V1.4 强制先聊后买，接口由 A 提供（zc `05fdd3f`） | 仅新增函数，不改 A 的 api 模块 |
| `frontend/src/views/items/ItemDetail.vue` | 「确认下单」受 `canOrder` 控制；无会话时置灰并提示先咨询；`restricted` 详情不请求会话接口 | 同上 | 仅 B |

验证：后端编译通过；前端生产构建通过。A 的会话资格接口请求失败时，按钮回到按商品状态判断，最终由 C 后端强制校验。

回滚：`git revert` 本次提交。

## 2026-12-13 对接 C 的快照字段、恢复在售校验与回归脚本

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `m02item/service/ItemTradePort.java` | `ItemSnapshot` 增加 `coverUrl` | C 要求订单快照带商品封面 | C 的适配器需读取新字段；其余字段与顺序未变 |
| `m02item/repository/ItemImageRepository.java` | 新增 `findCoverUrl(itemId)`，优先 `is_cover=1` 再按 `sort_no` | 同上 | 仅 B |
| `m02item/service/ItemService.java` | `lockById` 返回封面；`restoreOnSaleIfSold` 增加卖家账号有效性与商品可上架校验，不满足时转下架并通知下游 | V1.4 4.4.4：账号失效或信息不全的商品不应恢复在售 | 仅 B；账号失效写 `source=admin`，信息不全写 `source=seller` |
| `m02item/service/AccountStatusPort.java` | 新增，`isActive(userId)` | 账号状态由 A 维护，B 不读 `user` 表 | A 需提供适配 Bean；未提供或查询失败时按有效处理 |
| `database/migrations/drafts/V006__m02_m03_item.sql` | 时间字段统一 `DATETIME(6)`；头部版本号修正为 V006 | 与 A 的迁移精度一致 | 无功能变化 |
| `scripts/m02_m03_regression.ps1` | 新增回归脚本，参数化 Session Cookie 与 CSRF Token，不实现登录、不保存口令 | 联调库就绪后可直接执行 | 仅新增；文件需保存为 UTF-8 with BOM 供 PowerShell 5 解析中文 |

验证：JDK 17 编译通过；脚本通过 PowerShell 语法检查。恢复在售的 4 条用例（TC-P1-02-032~035）待联调库就绪后执行。

回滚：`git revert` 本次提交；移除 `AccountStatusPort` 注入即可回到原恢复逻辑。

## 2026-12-13 封禁时下架待交易中的已售商品

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `m02item/service/PendingTradeQueryPort.java` | 新增，`findPendingTradeItemIds(long sellerId)` | C 已在 ABC 提供 `OrderModuleCollaborationService.findPendingTradeItemIds`，B 不读 `trade_order` 表 | C 侧实现该端口（或集成层加适配 Bean）；未实现时只下架在售商品 |
| `m02item/service/ItemService.java` | `forceOffShelfBySeller` 改为「在售 + 待交易已售」去重合并，逐件重新加锁下架；抽出 `forceOffShelfIfPresent` 供批量场景跳过已处理商品 | V1.4 4.4.4：封禁卖家名下待交易商品须一并下架，但不误伤已完成交易的商品 | 仅 B；返回值改为实际下架件数 |

验证：JDK 17 编译通过。联调用例 TC-P1-02-036/037 待联调库就绪后执行。

回滚：`git revert` 本次提交；移除 `PendingTradeQueryPort` 注入即恢复只下架在售商品的旧行为。

## 2026-12-13 批量下架改为按商品 ID 升序加锁

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `m02item/repository/ItemRepository.java` | `findOnSaleIdsBySeller` 增加 `ORDER BY id ASC` | 与团队「多行锁按 ID 升序获取」约定一致 | 仅 B |
| `m02item/service/ItemService.java` | 封禁下架的 ID 集合由 `LinkedHashSet` 改为 `TreeSet`，SQL 与内存双重保证升序 | 同上，避免批量锁顺序不确定带来死锁风险 | 仅 B |

锁顺序约定（商品 → 订单 → 用户 → 会话 → 消息）已记录在 `INTEGRATION.md` 的「并发与锁顺序约定」。封禁的完整事务边界仍待 B/C/E 一起核对，本轮不改动既有锁策略。

验证：JDK 17 编译通过。

## 2026-12-13 账号状态校验改为 fail-closed

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `m02item/service/ItemService.java` | 账号状态判定改为三态 `ACTIVE / INACTIVE / UNKNOWN`；`AccountStatusPort` 缺失或抛异常时返回 `UNKNOWN`，商品转 `off_shelf`（`source=seller`，原因「暂时无法校验卖家账号状态，请稍后重新上架」），不再恢复在售 | Codex 发现原实现 fail-open：账号服务不可用时会误把不应上架的商品恢复在售 | 仅 B；正式环境更安全，卖家仍可自行重新上架 |
| `m02item/service/ItemService.java` | 新增 `standaloneMode`，由 `m02-standalone` profile 判定；该模式下账号查询缺失或异常按有效处理 | 独立测试没有 M01 账号服务，需保留本地验证订单取消流程的能力 | 仅 B |

区分处理：

| 情况 | 结果 |
|---|---|
| `isActive` 返回 true | 继续校验商品信息，满足则恢复 `on_sale` |
| `isActive` 返回 false | 转 `off_shelf`，`source=admin`，原因「卖家账号已停用」，卖家不可自行重上 |
| Port 缺失 / 抛异常（正式环境） | 转 `off_shelf`，`source=seller`，原因「暂时无法校验卖家账号状态」，卖家可自行重上 |
| Port 缺失 / 抛异常（`m02-standalone`） | 按 `ACTIVE` 处理，走正常恢复流程 |

验证：JDK 17 编译通过。正式环境失败路径与独立模式降级路径均待联调（TC-P1-02-038/039）。

回滚：`git revert` 本次提交，回到 fail-open 版本。

## 2026-12-13 恢复在售契约与 C 对齐（返回处置结果、去掉反向回调）

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `m02item/service/ItemTradePort.java` | `restoreOnSaleIfSold` 返回 `RestoreOutcome`；新增枚举 `RESTORED_ON_SALE` / `KEPT_UNAVAILABLE` | C 需要按结果区分普通订单取消与管理员取消 | C 的 `OrderItemPort` 适配需消费返回值 |
| `m02item/service/ItemService.java` | 账号状态无法确认时改为**抛 503 `DEPENDENCY_UNAVAILABLE`**，不再转下架 | C 要求不静默降级，避免「订单已取消但商品状态被擅自改动」 | 调用方事务回滚后重试 |
| `m02item/service/ItemService.java` | 恢复前新增审核驳回判断：`rejected` 不恢复，转下架；`pending` 按先发后审正常恢复 | C 提出审核状态需参与恢复判定 | 仅 B |
| `m02item/service/ItemService.java` | `blockRestore` **移除 `notifyDownstream` 调用** | 本方法由 C 在取消订单事务内调用，再回调 `OrderClosePort` 会形成 C→B→C 循环调用 | 会话只读与订单关闭由 C 的取消流程负责 |
| `m02item/support/ErrorCode.java` | 新增 `DEPENDENCY_UNAVAILABLE`（503） | 账号服务不可用需要明确错误码 | 仅新增，不影响既有码 |

验证：JDK 17 编译通过。TC-P1-02-041（不回调下游）已通过代码核对。

回滚：`git revert` 本次提交；恢复返回 `void` 需同步回退 C 的适配。

## 2026-12-14 新增 M06/M07 对接文档

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `docs/M02_M06_M07_CONTRACT.md` | 新增 | 与 D（`lzy`）联调核对后发现 4 处缺口：图片 URL 正则不兼容 B 的月份目录、未实现 `ReviewQueryPort`、`ImagePort` 缺少上传归属数据源、评价昵称需 M01 能力 | 仅文档，不改代码 |

核对方式：拉取 `lzy`（`b7f519a`）源码逐文件比对，非推测。

## 2026-12-14 封禁候选查询改为 fail-closed

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `m02item/service/ItemService.java` | 抽出 `pendingTradeItemIds(sellerId)`；正式环境 `PendingTradeQueryPort` 缺失或抛异常时抛 503 `DEPENDENCY_UNAVAILABLE`，事务回滚 | C 指出降级为「只下架在售」会遗漏待交易中的已售商品，把不完整处置当成功 | 封禁方需处理 503 并重试 |
| `m02item/service/ItemService.java` | `m02-standalone` 下保留降级（只下架在售 + `WARN` 日志） | 独立开发没有订单服务，需保留本地验证能力 | 仅 B |

与 `AccountStatusPort` 的处理保持一致：正式环境不静默降级，独立模式单独兼容。

验证：JDK 17 编译通过。TC-P1-02-042 待联调。

回滚：`git revert` 本次提交，回到「异常时只下架在售」的降级行为。

## 2026-12-14 同步 integration/abc（e0eab05）到 lyj

按已确认的分支规则（ABC 稳定后各成员把 `integration/abc` merge 进个人分支，在个人分支开发，不用 rebase），把 `origin/integration/abc` 最新提交 `e0eab05` 合入 `lyj`。合并提交 `97ae178`，**零冲突**，JDK 17 编译通过（174 个源文件）。

合并后 `lyj` 相对 `integration/abc` 只剩 B 自有文档两处差异（`docs/M02_M03_CHANGELOG.md`、`docs/M02_M06_M07_CONTRACT.md`），未夹带任何代码改动。

**C 的 M04 适配已随 abc 进入 B 分支，B 侧契约全部落实：**

| 契约 | 合并后状态 |
|---|---|
| `ItemTradePort.ItemSnapshot` | 含 `coverUrl`（C 的订单快照需要） |
| `ItemTradePort.restoreOnSaleIfSold` | 返回 `RestoreOutcome`，C 已按枚举分支处理 |
| `AccountStatusPort` + `integration/ab/M01AccountStatusAdapter` | A 已提供实现，B 的账号 fail-closed 校验可用 |
| `PendingTradeQueryPort` | C 的 `findPendingTradeItemIds` 已接入 |
| `OrderClosePort` / `OrderQueryPort` | C 已适配 |
| `common/UploadRoot` | A 的统一存储根，B 的 `UploadService`/`UploadWebConfig` 已随 abc 切换 |

**合并过程中被 abc 版本覆盖的 B 文件（均为 A 的提交所改，非 B 主动修改）：**

| 文件 | 来源提交 | 改动 |
|---|---|---|
| `m02item/controller/UploadController.java` | `49554df` | 上传入口统一到 A 的 `UploadStorage` |
| `m02item/service/UploadService.java` | `49554df` | 存储根改用 `UploadRoot` |
| `m02item/support/UploadWebConfig.java` | `49554df` | 静态映射改用 `UploadRoot` |
| `m02item/support/CurrentUser.java` | A 的登录弹层重构 | 对齐新的会话读取方式 |
| `frontend/src/views/items/ItemDetail.vue` | `a13a6eb` 等 | 下单入口改由 A 的路由/弹层驱动 |

回滚：`git revert -m 1 97ae178`。

## 2026-12-14 重写 M06/M07 对接文档（第二轮核对）

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `docs/M02_M06_M07_CONTRACT.md` | 整篇重写 | 第一版按 `lzy@b7f519a` 写的「四处缺口」已被 D 在 `24c9926` 全部补齐，原文已过期会误导 | 仅文档，不改代码 |

第二轮核对基线：`lzy@24c9926` 对照 `integration/abc@e0eab05`，逐文件比对。

新增结论：

| 结论 | 依据 |
|---|---|
| `lzy` 仍不能整树合并 | 51 个共同文件与 abc 不一致，缺 7 个关键类（`AccountStatusPort`、`PendingTradeQueryPort`、`M01AccountStatusAdapter`、三个 M04 适配器、`UploadRoot`） |
| `integration/abcd/OrderAdapters.java` 必须裁剪 | 与 C 的 `M02OrderItemAdapter` / `M02OrderCollaborationAdapter` / `M05OrderConversationAdapter` 重复声明 4 个订单端口 Bean，`OrderApplicationService` 按类型注入会 `NoUniqueBeanDefinitionException` |
| 迁移脚本重复 | 根目录 `V001__d_review_report.sql` 与 `drafts/V008` 内容完全相同；`V007__m04_order.sql` 与 ABC 的 `V007__m04_trade_order.sql` 撞号 |
| `common/` 扩张需 A 评审 | 新增 11 个文件，并修改 `GlobalExceptionHandler`、`UploadStorage` |
| 评价发图的运行期依赖 | 正式环境 `ImagePort` 走 `UploadRecords`，依赖未评审的 `drafts/V009` |

结论来自源码比对与 Bean 依赖分析，未执行合并，未改动任何代码。

回滚：`git revert` 本次提交，恢复第一版文档。

## 2026-12-14 BD 代码兼容性验证（仅验证，不合入 lyj）

D 在 `lzy@1bdf22c` 按上一轮反馈收敛了整合范围：`lzy` 现在等于 `integration/abc@e0eab05` + 自有 45 个文件，`common/`、`application.yml`、`demo` 环境零改动，`OrderAdapters` 只保留 `OrderPort`。

为确认能否合并，在**临时分支** `try/bd-lzy-merge` 上执行了 `git merge origin/lzy`：

| 项 | 结果 |
|---|---|
| 冲突 | 零冲突，合并提交 `4e2892a` |
| 规模 | 36 个文件，+988 / -4 |
| 编译 | JDK 17，202 个源文件，BUILD SUCCESS |
| 集成测试 | `ABCDIntegrationTest` 6 项 + `DemoProfileStartupTest` 1 项，7/7 通过 |
| Bean 冲突 | 无 `NoUniqueBeanDefinitionException`（`OrderAdapters` 只剩 `OrderPort`，与 C 的三个适配器不冲突） |
| 路由冲突 | 无 `Ambiguous mapping`（D 已删除 `demo/DemoController` 的上传路由） |

**结论：`lzy@1bdf22c` 与 `abc@e0eab05` 可以无冲突合并，且合并后能编译、能启动。**

**决策：不把 D 的代码合入 `lyj`**，临时分支验证后已删除，`lyj` 保持 `7a44110`。原因：

1. 按已确认的分支规则，D 的代码应经 `integration/abc` 流入 B，不由 B 直接拉 `lzy`，避免绕过 A 的统一合并入口；
2. 同一份代码若同时存在于 `lyj` 与 `lzy`，D 后续继续提交时 `lyj` 里的副本不会同步，A 若从 `lyj` 取值可能把旧版 D 覆盖进 abc；
3. `lyj` 需要保持「B 自有文件 + 公共基线」，A 用 `git diff --stat origin/integration/abc...origin/lyj` 做范围校验时才能只看 B 的差异。

**验证时发现的两个待办（归属他人）：**

| 事项 | 归属 | 说明 |
|---|---|---|
| `drafts/V008`、`V009` 未评审 | A | 不执行则 `review`/`report`/`upload_record` 表不存在，评价与举报接口会 500 |
| D 的前端页面在收敛时丢失 | D | `24c9926` 有 `ReviewView.vue`、`ReportView.vue`、`api/d.js`，`1bdf22c` 中已不存在，abc 也没有；前端 `/reports/new` 仍是占位页 |

回滚：本条仅文档记录，无代码改动。

## 2026-12-14 更新 BD 状态与职责分工

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `docs/M02_M06_M07_CONTRACT.md` | 补「状态更新」提示与第八节；第二节保留为历史记录 | 上一条记录的两个待办已变化，原文「不能整树合并」已过期，会误导 D 与 A | 仅文档 |
| `docs/M02_M03_CHANGELOG.md` | 新增本节 | 记录 D 的最新提交与各方确认的职责分工 | 仅文档 |

D 已完成两轮修正：

| 提交 | 内容 |
|---|---|
| `1bdf22c` | 以 `abc@e0eab05` 为基线收敛，合并障碍全部消除 |
| `3414b3f` | 补回 `ReviewView.vue`、`ReportView.vue`、`api/d.js`、`d-styles.css`，路由待 A 接入 |

至此上一条列出的「D 前端页面丢失」已闭环，代码层面 BD 无需再改。

与 A 确认后的职责分工（B 不再跟）：

| 事项 | 负责人 |
|---|---|
| `lzy` 合入 `integration/abc` | A，等 D 正式交付后统一合入 |
| `V008`、`V009` 执行验证 | D |
| 正式数据库迁移方案 | 组长组织确认；`V007` 不通过单纯加 `IF NOT EXISTS` 解决重复迁移 |
| `m04.order.enabled` 启用策略 | C |
| `/reviews`、`/reports/new` 前端路由 | A，需改 `router/index.js` |

A 合入后，B 按原规则 `git merge origin/integration/abc` 同步。

回滚：本条仅文档记录，无代码改动。

## 2026-12-15 新增封禁联合处置接口（供 E 编排）

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `m02item/service/ItemGovernancePort.java` | 新增 `findDisposalCandidates`、`lockByIdsAscending`、`offShelfBatchSilently` 及三个 record | E 的批量封禁要求「先完成商品/订单/用户锁定，再统一处置与通知」 | 仅新增方法；`forceOffShelf`、`forceOffShelfBySeller` 行为与签名均不变 |
| `m02item/service/ItemService.java` | 实现上述三个方法，新增 `requireWritableTransaction`、`normalizeItemIds` 两个私有辅助 | 同上 | 不改变 B 自身发布、上下架、交易协作流程 |

实现要点：

- `findDisposalCandidates` 只读不加锁，返回在售与待交易商品 ID；待交易部分沿用既有 fail-closed 行为，正式环境端口缺失或异常时抛 503，不降级。
- `lockByIdsAscending` 与 `offShelfBatchSilently` 都先对 ID 去重并按升序排列，再**逐条** `SELECT ... FOR UPDATE`。不使用 `WHERE id IN (...) ORDER BY id FOR UPDATE`，因为 MySQL 不保证该写法下的加锁顺序。
- 两个方法都要求调用方已开启可写事务，否则抛 `IllegalStateException`，避免行锁提前释放。
- 处置时按锁内事实复核，不信任候选列表：`off_shelf` 返回 `ALREADY_OFF_SHELF`；`sold` 商品需再次确认为待交易范围，否则返回 `TRADE_COMPLETED` 并跳过，防止把已完成交易的已售商品误下架；非三态值返回 `UNSUPPORTED_STATUS`。
- 下架时 `off_shelf_source` 写 `admin`，**`audit_status` 保持原值**，不写 `rejected`：封禁不是审核结论。
- 全程不调用 `notifyDownstream`，不关单、不改会话、不发通知，通知与收尾由 E 在同一事务内完成。
- **调用顺序约束**：本批订单必须在商品处置之后才取消。已售商品是否仍属处置范围依赖订单侧待交易查询，订单一旦取消，`sold` 商品就无法再区分「待交易」与「已完成」，会被判为 `TRADE_COMPLETED` 而跳过。
- 验证：JDK 17，`mvn -DskipTests compile` BUILD SUCCESS。B 无 m02 单元测试基线，本次未新增测试，验证依赖编译与 E 侧联调。

回滚：`git revert` 本提交即可；删除后 `ItemGovernancePort` 恢复为两个方法，既有封禁流程 `forceOffShelfBySeller` 不受影响。

## 2026-12-15 同步 integration/abc（313fdeb）并新增发布/重新上架账号提交屏障

### 同步 abc 313fdeb

按分支规则把 `origin/integration/abc` 最新提交 `313fdeb` 合入 `lyj`（合并提交 `b29a7c3`），**零冲突**，JDK 17 编译通过（主代码 + 测试代码 `test-compile`）。

本次 abc 带入：A 新增 `UserDirectoryService.lockAll(Collection<Long>)`（`@Transactional(MANDATORY)`，升序行锁，返回含 `status` 的 `User`）；A 合入 D 的全套代码（`m06review/`、`m07report/`、`integration/abcd/`、`drafts/V008`、`drafts/V009`、前端评价/举报页面与 `router/index.js` 路由）；M05 批量通知（`OrderNotificationService`）。B 侧仅同步，未改动这些文件。

合并后 `lyj` 相对 `origin/integration/abc` 的差异仍只在 B 自有文件，A 的 `git diff --stat origin/integration/abc...origin/lyj` 范围校验不受影响。

### 新增发布 / 重新上架的封禁提交屏障

| 文件 | 变更 | 原因 | 影响 |
|---|---|---|---|
| `m02item/service/AccountLockPort.java` | 新增端口 `boolean isActiveLocked(Long userId)` | A 的 `lockAll` 已提供带行锁的账号状态，B 需独立于 `AccountStatusPort`（非锁读）的锁定校验入口，避免发布/上架「查状态→写库」窗口内被并发封禁（TOCTOU） | 仅 B；不改 A 的 `UserDirectoryService` 签名 |
| `integration/ab/M01AccountLockAdapter.java` | 新增适配器，调 `users.lockAll(List.of(userId))` 并判 `status=="active"` | 复用 A 的 `MANDATORY` 升序行锁；A 侧异常在 integration 层隔离，`ItemService` 不 import A 的异常类 | 仅 B；与 `M01AccountStatusAdapter` 异常传播策略一致 |
| `m02item/service/ItemService.java` | 注入 `ObjectProvider<AccountLockPort>`，新增私有 `requireAccountActive(userId)`；在 `publish` 插入前、`onShelf` 拿商品锁后调用 | 被封禁用户不得发布或重新上架 | 仅 B 的发布与重新上架入口；`update`/`sellerOffShelf` 未加（按对方消息范围，不扩展） |

实现要点：

- 与既有 `sellerState` 同一 fail-closed 模式：端口缺失时 `m02-standalone` 降级放行，正式环境抛 503 `DEPENDENCY_UNAVAILABLE`；端口返回 false 抛 403 `FORBIDDEN`（"账号已被封禁，不能发布或重新上架商品"）；端口抛异常 catch 后 503。
- `publish`：`validateContent` 之后、`itemRepository.insert` 之前锁账号行校验；账号行锁随事务提交才释放，A 的封禁事务写 `banned` 需等该锁，从而与发布串行化，消除并发窗口。
- `onShelf`：`lockItem` + 归属校验之后才锁账号，锁顺序 商品 → 用户，与封禁编排的全局锁顺序一致，无死锁。
- 不复用 `AccountStatusPort`：该端口是非锁读，供 `restoreOnSaleIfSold` 恢复路径使用，语义不同；新增独立端口避免改变既有适配器行为。
- 三个跨模块约束 B 侧均已有对应能力，无需改 B 代码：`lockByIdsAscending` 对传入的任意 itemId 加锁（支持 E 合并卖家候选与买家订单 itemId）；`restoreOnSaleIfSold` 已实现买家订单取消后的商品恢复判定（按该商品卖家状态）；B 的静默下架不发通知，事务边界由 A/M05/E 掌控。
- 验证：JDK 17，`mvn -DskipTests test-compile` BUILD SUCCESS（主代码 + 测试代码，含 D/A 新增的集成测试）；IDE 诊断 0 问题。B 无 m02 单元测试基线，未新增测试，行为验证依赖编译与 E 侧联调。

回滚：`git revert` 屏障提交，删除 `AccountLockPort.java`、`M01AccountLockAdapter.java` 并还原 `ItemService` 的构造器与两处调用即可；merge 回滚用 `git revert -m 1 b29a7c3`。

## 待办（不属于 B 单方改动）

| 事项 | 依赖 | 说明 |
|---|---|---|
| 卖家封禁时下架「待交易中的已售」商品 | C | V1.3 FR-P1-08-04；需 C 提供待交易商品查询，B 不擅自按 `sold` 全量下架以免误伤已完成商品 |
| 已售商品对买家可见 | C | 依赖 `OrderQueryPort.hasRelatedOrder` |
| Tailwind 采纳与路由挂载 | A | 见 `M02_M03_INTEGRATION.md` 申请单 |

## 2026-12-24 迁移迁入正式号段（V017 / V018 / V019）

PO 于 2026-12-24 批准 B 的三份草案迁入 `database/migrations/`，按「建表 → 建表 → 补列」排序。首次领号 V015/V016/V017 后，发现 `V015` 已被 C 的 `V015__m09_credit_rules_v27.sql`（ljy）、`V016` 已被 D 的 `V016__m09_credit_maintenance.sql`（lzy）占用；PO 同意「顺延、能合并就好」，B 的号段整体后移两位：

| 正式编号 | 内容 | 原草案 | 变更 |
|---|---|---|---|
| `V017__m02_m03_item.sql` | `item`、`item_image`、`favorite` | `drafts/V006__m02_m03_item.sql` | 仅改头部注释与号段；保留 `CREATE TABLE IF NOT EXISTS` |
| `V018__m03_keyword_subscription.sql` | `keyword_subscription` | `drafts/V012__m03_keyword_subscription.sql` | 同上 |
| `V019__m11_wanted_condition_expectation.sql` | 补 `wanted_post.condition_expectation TINYINT NULL AFTER category_id` | `drafts/M11__wanted_condition_expectation_pending.sql` | 改为 `information_schema` 判断后再 `ALTER`，空库与旧 drafts 环境均可重复执行 |

- 依赖确认：`V010`～`V014` 中唯一外键是 `V010` 的 `fk_audit_log_detail_log (audit_id) → audit_log(id)`，没有指向 `item`/`favorite` 的强外键，因此 B 的表可延后到 V017 之后建。
- 不改 `V014`，`wanted_post.condition_expectation` 只能由 V019 新增。
- 空库验证（本机 MySQL 8.0，临时库 `campus_market_mig_v17`）：`V001→V010→V011→V013→V014→V017→V018→V019` 8/8 成功；`item`、`item_image`、`favorite`、`keyword_subscription` 均生成，`wanted_post` 第 4 列为 `condition_expectation tinyint NULL`；V017～V019 重跑一次仍全部成功（幂等）；验证后已删库。
- 团队全序列验证（临时库 `campus_market_mig_full`，含 C 的 V015、D 的 V016）：`V015` 在真正空库上会因 `credit_score_log` 不存在而失败（`ERROR 1146`），该表目前只在 `drafts/V010__m09_credit.sql` 里建；`V016` 及 B 的 V017～V019 可正常执行。此项已反馈给 PO，由 C/D 补正式建表迁移后再按全序列验收。
- 三份草案已从 `drafts/` 删除，历史记录仍保留在本文件与 `docs/Sprint2-AB-integration.md` 中；执行顺序与存量环境口径统一写在 `docs/DATABASE_ACCESS.md`。
