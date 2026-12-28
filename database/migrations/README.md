# Migration scripts

已评审的正式迁移按编号递增执行，顺序与空库验证口径见 `docs/DATABASE_ACCESS.md`。

- `V001__create_category_and_audit_log.sql`：M08 分类与审计基础表。
- `V010__m08_audit_log_detail.sql`：M08 封禁审计明细表，依赖 V001（唯一外键 `audit_id → audit_log.id`）。
- `V011__m10_ai_audit_record.sql`：M10 AI 审核记录。
- `V013__m10_conversation_risk_delivery.sql`：会话风险投递。
- `V014__m11_wanted_post.sql`：M11 求购主表（已执行，不得回写）。
- `V015__m09_credit_rules_v27.sql`：M09 信誉原因码迁移（C 提供）。
- `V016__m09_credit_maintenance.sql`：M09 信誉回填维护表（D 提供）。
- `V017__m02_m03_item.sql`：M02/M03 `item`、`item_image`、`favorite`（`IF NOT EXISTS`，V014 之后执行）。
- `V018__m03_keyword_subscription.sql`：M03 `keyword_subscription`，在 V017 之后执行。
- `V019__m11_wanted_condition_expectation.sql`：给 `wanted_post` 补 `condition_expectation`，在 V014 之后执行，`information_schema` 判断后 `ALTER`，可重复执行。

`V015__m09_credit_rules_v27.sql` 在 M09 V010 已建表后执行，更新 `ck_credit_reason` 与旧流水原因码，保留历史 delta、balance 和 requested_delta。脚本查询当前数据库、指定表的 CHECK 元数据，仅在原约束存在时删除，兼容原约束缺失及重复执行。已执行旧版 V015 的库不必重跑。应用升级前暂停计分写入并备份；历史举报不自动补扣或改变已有分值。若现有库通过其他脚本建表且缺少 `ck_credit_reason`，先核对结构，跳过 DROP CHECK 语句后执行其余语句。回退旧应用前须恢复兼容旧原因码的 CHECK 约束；无需删除流水。

`V016__m09_credit_maintenance.sql` 必须在部署本次应用前执行，新增 `credit_maintenance` 和 `credit_backfill_lock`，不改变既有信誉分和流水。初始 online；重复执行不重置暂停状态和游标。所有应用实例升级后，管理员通过 `/api/v1/admin/credit-backfill/start` 进入维护模式，再循环调用 `/page`。回填自动核对全体账号，只有核对通过才恢复正常计分；失败或进程退出保持暂停，不可手工清空状态绕过核对。不要混用不认识维护状态的旧版计分实例。

`drafts/` 内是尚未拿到正式编号的本地草案，合入共享迁移序列前需由对应模块负责人核对版本号与字段。B 的 M02/M03、M11 草案已于 2026-12-24 迁入 V017～V019 并从 `drafts/` 删除（V015/V016 由 C、D 的 M09 迁移占用）。
