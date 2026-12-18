# Migration scripts

已评审的 M08 分类与审计基础表位于 `V001__create_category_and_audit_log.sql`。M08 封禁审计明细表位于 `V010__m08_audit_log_detail.sql`，依赖前者；在运行封禁接口或审计列表前应用。`drafts/` 内的其他模块脚本仍是本地草案，合入共享迁移序列前需由对应模块负责人核对版本号与字段。
