# Migration scripts

已评审的 M08 分类与审计基础表位于 `V001__create_category_and_audit_log.sql`。M08 封禁审计明细表位于 `V010__m08_audit_log_detail.sql`，依赖前者；在运行封禁接口或审计列表前应用。`drafts/` 内的其他模块脚本仍是本地草案，合入共享迁移序列前需由对应模块负责人核对版本号与字段。

`V015__m09_credit_rules_v27.sql` 在 M09 V010 已建表后执行一次，更新 `ck_credit_reason` 与旧流水原因码，保留历史 delta、balance 和 requested_delta。应用升级前暂停计分写入并执行迁移；历史举报不自动补扣或改变已有分值。若现有库通过其他脚本建表且缺少 `ck_credit_reason`，先核对结构，跳过 DROP CHECK 语句后执行其余语句。回退旧应用前须恢复兼容旧原因码的 CHECK 约束；无需删除流水。
