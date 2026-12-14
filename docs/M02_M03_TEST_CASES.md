# M02 / M03 测试用例与执行记录

对应分支：`lyj`。依据：《校园二手交易平台 Sprint 1 需求规格说明书》XYJY-SRS-S1-2026-V1.0、《一期软件设计说明书》0.3（商品三态：在售 / 已售 / 已下架；先发后审）。
用例编号沿用 SRS 第 10 章规则 `TC-P1-02-*`、`TC-P1-03-*`，每个故事覆盖正常流、异常流与权限校验三类。

## 执行环境与数据

- 后端：`backend/`，JDK 17，`SERVER_PORT=8080`，本机 MySQL `campus_market`，`--m02.dev-auth=true`（模拟 A 的登录态，正式联调时改用真实 Session）。
- 数据：`database/migrations/V001__m02_m03_item.sql` + `database/seed/m02_m03_demo.sql`。
- 账号：1001 普通用户；1002 卖家（商品 1002 在售、1007 卖家自主下架）；1003 无关联买家。
- 上传测试图：合法 JPEG 26KB；合法 JPEG 6MB（用于超限）；文本文件伪装 jpg（用于损坏校验）。
- 执行日期：2026-12-13；执行方式：真实 HTTP 请求逐条断言状态码与响应体字段。

## M02 商品发布与三态管理

| 用例编号 | 需求映射 | 场景与步骤 | 预期 | 实测 |
| --- | --- | --- | --- | --- |
| TC-P1-02-001 | FR-P1-02-01/02 | 正常填写全字段 + 1 张图发布 | 200，`status=on_sale`、`auditStatus=pending`，进入在售列表 | 通过 |
| TC-P1-02-002 | 字段必填 | 缺标题提交 | 400 `INVALID_INPUT`，定位 title | 通过 |
| TC-P1-02-003 | 标题 2~40 字 | 1 字、41 字分别提交 | 均 400 | 通过 |
| TC-P1-02-004 | 成色 1~4 | 成色传 5 | 400 | 通过 |
| TC-P1-02-005 | 价格 0~99999.99 | -1、100000 分别提交 | 均 400 | 通过 |
| TC-P1-02-006 | 价格下界 | 0 元（免费送出） | 200 允许 | 通过 |
| TC-P1-02-007 | 描述 ≤1000 字 | 1001 字 | 400 | 通过 |
| TC-P1-02-008 | 图片 1~9 张 | 0 张、10 张分别提交 | 均 400 | 通过 |
| TC-P1-02-009 | 图片地址白名单 | 传站外 URL `http://x.com/a.jpg` | 400，防止伪造图片引用 | 通过 |
| TC-P1-02-010 | 上传 | multipart 提交合法 jpg，`usage=item` | 201，返回 `/uploads/yyyyMM/uuid.jpg` | 通过 |
| TC-P1-02-011 | 单张 ≤5MB | 提交 6MB 合法 jpg | 400 `INVALID_IMAGE`，提示单张不超 5MB | 通过 |
| TC-P1-02-012 | 文件真实性 | 文本文件改名 jpg 上传 | 400，文件头/解码校验拦截 | 通过 |
| TC-P1-02-013 | 请求形式 | 非 multipart 或缺 `file` 部分 | 400，不得 500 | 通过（见缺陷 D-01） |
| TC-P1-02-014 | usage 枚举 | 传 `usage=hack` | 400 | 通过 |
| TC-P1-02-015 | BR-P1-02-01 | 编辑本人在售商品 | 200，内容更新且重新进入待审 | 通过 |
| TC-P1-02-016 | BR-P1-02-01 | 编辑本人卖家自主下架商品 | 200 允许 | 通过 |
| TC-P1-02-017 | 越权 | 编辑他人商品 | 403 `FORBIDDEN` | 通过 |
| TC-P1-02-018 | 下架 | 本人下架、再次下架 | 200；重复下架幂等仍为 200 | 通过 |
| TC-P1-02-019 | 重新上架 | 卖家自主下架后重新上架 | 200，回到在售列表 | 通过 |
| TC-P1-02-020 | 越权 | 下架他人商品 | 403 | 通过 |
| TC-P1-02-021 | 参数 | `action=delete` | 400，仅支持 off_shelf/on_shelf | 通过 |
| TC-P1-02-022 | FR-P1-02-03 | 我的发布按三态筛选、分页 | 200，仅本人数据，含已售与已下架 | 通过 |
| TC-P1-02-023 | 权限 | 未登录分别调用发布/下架/上传 | 均 401 `SESSION_EXPIRED` | 通过 |
| TC-P1-02-024 | 异常 | 查询不存在商品 999999 | 404 `ITEM_NOT_FOUND` | 通过 |

## M03 检索与收藏

| 用例编号 | 需求映射 | 场景与步骤 | 预期 | 实测 |
| --- | --- | --- | --- | --- |
| TC-P1-03-001 | BR-P1-03-01 | 拉取在售列表全量 | 返回项 `status` 全为 `on_sale` | 通过 |
| TC-P1-03-002 | FR-P1-03-01 | 关键词“高等数学” | 命中标题匹配商品 | 通过 |
| TC-P1-03-003 | 异常 | 不存在的关键词 | 200，`total=0`，不报错 | 通过 |
| TC-P1-03-004 | 边界 | 关键词 60 字 | 200，按 50 字截断，不 500 | 通过 |
| TC-P1-03-005 | 分类筛选 | `categoryId=2` | 200，结果均属于该分类 | 通过 |
| TC-P1-03-006 | 价格区间 | `minPrice=10&maxPrice=1000` | 200，结果落在区间内 | 通过 |
| TC-P1-03-007 | 区间异常 | `minPrice=100&maxPrice=10` | 400，提示区间颠倒 | 通过 |
| TC-P1-03-008 | 成色多选 | `conditions=1&conditions=2` | 200，按多值过滤 | 通过 |
| TC-P1-03-009 | 组合筛选 | 关键词+分类+价格+成色同时传 | 200，条件为“与”关系 | 通过 |
| TC-P1-03-010 | 分页 | `pageSize=2`、`pageSize=200`、`page=999` | 每页 2 条；pageSize 截断为 50；越界返回空页不报错 | 通过 |
| TC-P1-03-011 | FR-P1-03-03 | 打开在售商品详情 | 含全部字段、图片、卖家、收藏态、评价区、日期格式化 | 通过 |
| TC-P1-03-012 | BR-P1-02-02 | 下架商品详情：本人 / 无关联买家 | 本人 200；他人 403 | 通过 |
| TC-P1-03-013 | 异常 | 详情 ID 不存在 | 404 | 通过 |
| TC-P1-03-014 | FR-P1-03-04 | 收藏、再次收藏、查列表 | 两次均 200，列表仅 1 条（唯一键幂等） | 通过 |
| TC-P1-03-015 | 异常 | 收藏不存在商品 | 404 | 通过 |
| TC-P1-03-016 | 幂等 | 取消收藏、重复取消 | 均 200，列表归零 | 通过 |
| TC-P1-03-017 | 收藏列表 | 查看返回字段 | 含标题、价格、封面、`itemStatus`、`favoritedAt` | 通过 |
| TC-P1-03-018 | BR-P1-03-03 | 收藏已下架商品 | 允许收藏，列表保留并标注 `off_shelf` | 通过 |
| TC-P1-03-019 | 权限 | 未登录检索、收藏 | 均 401 | 通过 |
| TC-P1-03-020 | 个人主页协作 | `by-seller` 传 `on_sale`/`sold`/`off_shelf` | 前两者 200；非法状态 400 | 通过 |

## 待联调用例（依赖其他模块，当前不可单独执行）

| 用例编号 | 依赖 | 场景与预期 |
| --- | --- | --- |
| TC-P1-02-025 | C | 已售商品的编辑、下架、重新上架均返回 409 `ITEM_STATE_CONFLICT` |
| TC-P1-02-026 | E | 管理员强制下架、审核驳回的商品，卖家重新上架返回 409，且可见下架原因 |
| TC-P1-02-027 | E | 审核通过只改 `audit_status`，不把卖家自主下架的商品重新上架；驳回即强制下架 |
| TC-P1-02-028 | E | 封禁用户时其名下全部在售商品逐件强制下架 |
| TC-P1-02-029 | C / A | 下架后同事务关闭待确认申请（`cancelled/system`），相关会话只读且历史消息保留 |
| TC-P1-02-030 | C | 接单先锁商品行再更新订单；并发接单仅一笔成功；待交易取消时仅已售商品恢复在售 |
| TC-P1-03-021 | C | 已售商品详情仅卖家、关联订单用户、管理员可见，其余人 403 |

## 缺陷记录与回归

| 编号 | 现象 | 根因 | 修复 | 回归 |
| --- | --- | --- | --- | --- |
| D-01 | 非 multipart / 缺 `file` 的上传请求返回 500 | 缺参异常未纳入 400 处理 | 补 `MissingServletRequestPartException`、`MultipartException` 映射 | 通过 |
| D-02 | 超 5MB 图片返回 500 而非 400 | multipart 解析先于 Controller，带 `basePackages` 的 Advice 拿不到 handler，被全局 500 兜底 | 新增全局 `UploadExceptionHandler` 专管 multipart 异常；`ModuleExceptionHandler` 顺序后移避免遮蔽 | 通过（响应为 400 `INVALID_IMAGE`） |

修复后已重跑上传全组及发布、参数校验、越权、收藏等回归用例，均通过。

## V1.4 新增用例：详情可见性

2026-12-13 依据 SRS V1.4 的 FR-P1-05-01、FR-P1-05-04 补充。会话数据由 A 的 `ConversationPort.isParticipant` 提供，未接入时自动降级。

| 编号 | 场景 | 前置 | 预期 | 状态 |
|---|---|---|---|---|
| TC-P1-02-025 | 卖家自主下架后，原会话参与者查看详情 | `off_shelf`，`off_shelf_source=seller`，viewer 与该商品有会话 | 200；`restricted=true`；返回标题、价格、成色、封面、状态；`description`/`seller` 为 null，`reviews` 为空，`favorited=false` | 待联调 |
| TC-P1-02-026 | 卖家自主下架后，无会话无订单用户查看详情 | 同上，viewer 与该商品无会话、无订单 | 403 `FORBIDDEN` | 已执行（降级路径，等同原「他人访问已下架商品 403」） |
| TC-P1-02-027 | 管理员违规下架后，原会话参与者查看详情 | `off_shelf`，`off_shelf_source=admin` | 403 `FORBIDDEN`，禁止通过原会话绕过 | 待联调 |
| TC-P1-02-028 | 管理员违规下架后，卖家查看详情 | 同上，viewer=卖家 | 200，含 `rejectReason` 下架原因 | 待联调 |
| TC-P1-02-029 | 已售商品的会话参与者（无订单）查看详情 | 商品 `sold`，viewer 有会话但无订单 | 200，完整详情 | 待联调 |
| TC-P1-02-030 | `ConversationPort` 未实现时降级 | 不提供 `ConversationPort` Bean | 自主下架商品对非卖家返回 403，不得 500 | 已执行 |
| TC-P1-02-031 | `ItemQueryPort.findStatus` 契约 | 分别请求存在/不存在的商品 | 返回 `on_sale`/`sold`/`off_shelf`；不存在返回 null | 已执行（手工调用） |
| TC-P1-03-022 | 基础详情前端渲染 | 接口返回 `restricted=true` | 隐藏描述、卖家卡、评价区与收藏/咨询/下单/举报按钮，显示「该商品已由卖家下架，仅可查看基础信息」 | 已执行（生产构建通过 + 代码核对） |
| TC-P1-03-023 | 已建立会话时可下单 | 在售商品，`GET /conversations/by-item/{id}/me` 返回 `hasConversation=true, canOrder=true` | 「确认下单」可点击，无提示文案 | 待联调 |
| TC-P1-03-024 | 未建立会话时禁止下单 | 同上，返回 `hasConversation=false, canOrder=false` | 「确认下单」置灰，并提示「请先点击「站内咨询」与卖家沟通，约定时间地点后再下单」 | 待联调 |
| TC-P1-03-025 | 会话资格接口不可用时的降级 | 接口 404/500 或未部署 | 不阻断页面渲染，按钮按商品状态判断可点，最终由 C 后端强制校验 | 已执行（构建验证 + 异常分支代码核对） |
| TC-P1-02-032 | 取消订单后正常恢复在售 | `sold`、卖家账号有效、标题价格与图片完整、`audit_status` 为 `pending` 或 `approved` | 恢复 `on_sale`，`off_shelf_source` 清空，`audit_status` 不变，返回 `RESTORED_ON_SALE` | 待联调 |
| TC-P1-02-033 | 卖家账号停用时取消订单 | `sold`、`AccountStatusPort.isActive` 返回 false | 转 `off_shelf`，`off_shelf_source=admin`，原因「卖家账号已停用」，返回 `KEPT_UNAVAILABLE` | 待联调 |
| TC-P1-02-034 | 商品图片缺失时取消订单 | `sold`、商品无图片 | 转 `off_shelf`，`off_shelf_source=seller`，原因「商品信息不完整，请补充后重新上架」，返回 `KEPT_UNAVAILABLE` | 待联调 |
| TC-P1-02-035 | 交易快照包含封面 | 调用 `ItemTradePort.lockById` | `ItemSnapshot.coverUrl` 为封面地址（优先 `is_cover=1`），无图时为 `null` | 待联调 |
| TC-P1-02-036 | 封禁卖家时下架在售与待交易商品 | 卖家有 2 件在售、1 件 `sold` 且有 `pending_trade` 订单、1 件 `sold` 已完成 | 前 3 件转 `off_shelf`（`source=admin`），已完成的 `sold` 保持不变，返回下架件数 3 | 待联调 |
| TC-P1-02-037 | 独立模式下待交易查询缺失 | 不提供 `PendingTradeQueryPort`、激活 `m02-standalone` | 只下架在售商品，已售商品不受影响，不报 500 | 已执行（降级分支代码核对） |
| TC-P1-02-042 | 正式模式下待交易查询缺失或异常 | 非 `m02-standalone`，`PendingTradeQueryPort` 缺失或 `findPendingTradeItemIds` 抛异常 | **抛 503 `DEPENDENCY_UNAVAILABLE`**，事务回滚，本次封禁不下架任何商品，不把不完整处置当成功 | 待联调 |
| TC-P1-02-038 | 账号服务不可用时取消订单（正式环境） | `sold`、`AccountStatusPort` 缺失或抛异常、非 `m02-standalone` | **抛 503 `DEPENDENCY_UNAVAILABLE`**，调用方事务回滚；商品状态不变，不静默恢复或下架 | 待联调 |
| TC-P1-02-039 | 独立模式下账号服务缺失 | `sold`、无 `AccountStatusPort`、激活 `m02-standalone` | 按账号有效处理，正常恢复 `on_sale`，返回 `RESTORED_ON_SALE` | 待联调 |
| TC-P1-02-040 | 审核驳回商品取消订单 | `sold`、`audit_status=rejected` | 转 `off_shelf`，`source=seller`，原因「商品审核未通过，请修改后重新发布」，返回 `KEPT_UNAVAILABLE` | 待联调 |
| TC-P1-02-041 | 恢复流程不回调下游 | 取消订单触发恢复受阻 | 不调用 `OrderClosePort`、`ConversationPort`，避免与 C 的取消流程循环调用 | 已执行（代码核对：`blockRestore` 无 `notifyDownstream`） |

## 统计与说明

- 已执行 **44 项，全部通过**（M02 24 项、M03 20 项）；待联调 **7 项**。
- V1.4 新增 **22 项**（TC-P1-02-025~042、TC-P1-03-022~025）：已执行 8 项，待联调 14 项。
- 联调库就绪后可直接执行 `scripts/m02_m03_regression.ps1`（参数化 Session Cookie 与 CSRF Token，覆盖发布、校验、编辑、三态、检索、收藏、上传共 24 个断言）。
- 本轮使用 `m02.dev-auth` 模拟登录态，不代表 A/C/D/E 正式联调结果；上表“待联调”项在对应模块就绪后执行。
- 非功能项未在本轮覆盖：1000 条商品下列表 95% ≤500ms 的压测、校园网首屏 3 秒、CSRF 与正式 Session 方案，需在共享演示环境补测。
- 复现方式：应用迁移与 seed → 以 `--m02.dev-auth=true` 启动后端 → 用 `X-Debug-User-Id` 切换上表账号逐条调用 `/api/v1` 接口。
