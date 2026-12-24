# database/archive/pre-sprint2

**历史归档，不要执行。**

这里存放 Sprint2 结束前的全部迁移脚本原样副本（22 个文件，含 `drafts/`）。它们无法构成一条可执行的建库路径：

| 问题 | 具体表现 |
|---|---|
| 编号撞车 | `V001` 有两个不同文件；`V010` 也有两个 |
| 编号断档 | 根目录缺 `V002–V009`、`V012`（都在 `drafts/`） |
| 编号未定稿 | 4 个 `*_number_pending.sql` |
| 顺序依赖断裂 | `V015` 依赖 `drafts/V010` 建的 `credit_score_log`，按名排序必然失败 |
| 无执行记录 | 没有 `schema_version` 表 |
| 不幂等 | 裸 `CREATE TABLE`，对已有库重跑会中断 |

**现在的建库入口**：`deploy/docker/initdb/01_schema.sql`（Sprint2 结构基线，22 张表）。
**以后的变更方式**：见 `database/migrations/README.md`。

保留这批文件只为了查历史（“这个字段当初是谁加的”），不参与任何部署流程。
