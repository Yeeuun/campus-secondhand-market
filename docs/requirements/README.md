# 需求文档（SRS）

本目录只放**需求侧**文档：SRS 正式稿、需求变更说明。模块设计、联调记录放 `docs/Mxx_*.md`，验收证据放 `docs/acceptance/`，数据库变更放 `database/migrations/`。

## 当前正式稿

| 文件 | 文档标识 | 版本状态 | 对应代码 |
| --- | --- | --- | --- |
| `Campus_Secondhand_Overall_SRS_V2.5.docx` | — | 一期总体 SRS（12-03 定稿） | Sprint 1 之前的整体范围 |
| `Campus_Secondhand_Sprint1_SRS_V1.5.docx` | `XYJY-SRS-S1-2026-V1.5` | V1.5 正式修订版（2026-12-15） | M01–M08，`main` 骨架与 `ljy` 的 Sprint 1 部分 |
| `Campus_Secondhand_Sprint2_SRS_V2.7.docx` | `XYJY-SRS-S2-2026-V2.7` | V2.7 正式修订版（2026-12-23），锁死 M09 阈值/举报固定扣分 | M09–M14，`ljy`；配套迁移 `database/migrations/V015__m09_credit_rules_v27.sql` |

## 命名规范

```
Campus_Secondhand_{范围}_SRS_V{主}.{次}.docx
```

- `范围` 只能是 `Overall`（总体）、`Sprint1`、`Sprint2` 这类能区分迭代的词，**不要再用 `Phase1`**，也不要把范围省略后只留 `SRS_V2.x`——省略范围会和 Sprint 2 的 `V2.x` 撞号。
- 版本号在范围内独立递增：Sprint 1 是 `V1.x`，Sprint 2 是 `V2.x`，总体稿是自成一线的 `V2.x`，文件名里必须带 `Overall` 才不会混淆。
- 不保留 `(1)`、`(2)` 这类副本后缀；同一版本只有一份，副本请移到 `_archive/`。
- 文档内“文档标识”优先：需要引用时用 `XYJY-SRS-S{1,2}-2026-V{x.y}`。

## 历史版本

历史版本不进仓库，统一放在需求文档原目录下的 `_archive/`：`Phase1_*` 全系列、`Sprint1 V1.0–V1.4`、`Sprint2 V2.0–V2.6`、以及所有 `(1)(2)(3)` 副本。

## 原型

静态原型放 `docs/prototype/`，见该目录 README。
