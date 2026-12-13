# Migration scripts

MySQL 8.x 正式迁移统一放在本目录，按 `Vxxx__description.sql` 顺序手动执行。数据库名为 `campus_market`，连接与账号规范见 [DATABASE_ACCESS](../../docs/DATABASE_ACCESS.md)。

- `V001__d_review_report.sql`：M06/M07 的评价、举报及去重锁表。
- `V002__d_shared_foreign_keys.sql`：确认 A/B/C 物理表后添加外键；不得先于其所属表执行。

字段与外键需由相关主责模块评审后纳入共享基线。不要改写已执行脚本，修正通过新版本追加。不得加入演示数据、数据库密码或真实用户数据。

本次只调整这两份脚本的目录，SQL 内容未变；已执行者不要重复执行。执行前置条件、兼容/回滚及验证方式见 [database/README](../README.md)。
