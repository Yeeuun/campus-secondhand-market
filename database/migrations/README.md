# Migration scripts

已评审的 M08 分类与审计基础表位于 `V001__create_category_and_audit_log.sql`。M08 封禁审计明细表位于 `V010__m08_audit_log_detail.sql`，依赖前者；在运行封禁接口或审计列表前应用。`drafts/` 内的其他模块脚本仍是本地草案，合入共享迁移序列前需由对应模块负责人核对版本号与字段。

`V015__m09_credit_rules_v27.sql` 在 M09 V010 已建表后执行，更新 `ck_credit_reason` 与旧流水原因码，保留历史 delta、balance 和 requested_delta。脚本查询当前数据库、指定表的 CHECK 元数据，仅在原约束存在时删除，兼容原约束缺失及重复执行。已执行旧版 V015 的库不必重跑。应用升级前暂停计分写入并备份；历史举报不自动补扣或改变已有分值。回退旧应用前须恢复兼容旧原因码的 CHECK 约束；无需删除流水。

`V016__m09_credit_maintenance.sql` 必须在部署本次应用前执行，新增 `credit_maintenance` 和 `credit_backfill_lock`，不改变既有信誉分和流水。初始 online；重复执行不重置暂停状态和游标。所有应用实例升级后，管理员通过 `/api/v1/admin/credit-backfill/start` 进入维护模式，再循环调用 `/page`。回填自动核对全体账号，只有核对通过才恢复正常计分；失败或进程退出保持暂停，不可手工清空状态绕过核对。不要混用不认识维护状态的旧版计分实例。
