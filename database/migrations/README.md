# Migration scripts

已评审的正式迁移按编号递增执行，顺序与空库验证口径见 `docs/DATABASE_ACCESS.md`。

- `V001__create_category_and_audit_log.sql`：M08 分类与审计基础表。
- `V010__m08_audit_log_detail.sql`：M08 封禁审计明细表，依赖 V001（唯一外键 `audit_id → audit_log.id`）。
- `V011__m10_ai_audit_record.sql`：M10 AI 审核记录。
- `V013__m10_conversation_risk_delivery.sql`：会话风险投递。
- `V014__m11_wanted_post.sql`：M11 求购主表（已执行，不得回写）。
- `V017__m02_m03_item.sql`：M02/M03 `item`、`item_image`、`favorite`（`IF NOT EXISTS`，V014 之后执行）。
- `V018__m03_keyword_subscription.sql`：M03 `keyword_subscription`，在 V017 之后执行。
- `V019__m11_wanted_condition_expectation.sql`：给 `wanted_post` 补 `condition_expectation`，在 V014 之后执行，`information_schema` 判断后 `ALTER`，可重复执行。

`drafts/` 内是尚未拿到正式编号的本地草案，合入共享迁移序列前需由对应模块负责人核对版本号与字段。B 的 M02/M03、M11 草案已于 2026-12-24 迁入 V017～V019 并从 `drafts/` 删除（V015/V016 由 C、D 的 M09 迁移占用）。