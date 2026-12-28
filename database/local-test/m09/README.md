# M09 59／60／100 分合成数据

脚本：`seed_credit_boundaries.sql`。仅用于 MySQL 8 的隔离库 **campus_market_m09_ui**，不连接或修改 campus_market。先在该全新测试库按团队结构准备 user、item、trade_order、review 和 credit_score_log（M01、M02、M04、M06、M09 对应迁移）。正式应用启动前需准备其余所需表，脚本不替代整个项目初始化。

使用数据库工具以 UTF-8 执行脚本，或在 mysql 客户端执行 `source 绝对路径/seed_credit_boundaries.sql`，不要使用 `--force`。需要创建临时存储过程的权限。脚本拒绝重复的合成邮箱，所有数据插入与分数写入在同一事务中，失败回滚；不会删除、覆盖已有账号。重复准备请使用全新隔离库，不手工重置真实用户信誉。

| 合成邮箱 | 规则历史 | 结果与预期 |
|---|---|---|
| m09-boundary59@mail.szpu.edu.cn | 2 次好评、9 次差评，11 笔独立已完成订单 | 59 分，信用待观察，显示“该用户近期信用偏低，请核实后再面交” |
| m09-boundary60@mail.szpu.edu.cn | 8 次差评，8 笔独立已完成订单 | 60 分，信用待观察，不显示低信用提示 |
| m09-boundary100@mail.szpu.edu.cn | 新用户，作为评价方，不收到评价 | 100 分，信用极好，无本人计分流水 |

脚本生成匹配的真实表结构记录、评价来源与信用流水，原始 delta、requested_delta、balance 均一致，适用于详情/公开主页/本人流水和隐藏重算联调。它不是运行中的业务计分入口；真实操作仍走 ReviewService/CreditService。

执行后查询输出的用户 id，访问 `/profiles/{id}` 或使用该用户的 Session 访问 `/me/credit`；商品可按 seller_id 查询。登录沿用 M01，本地需显式启用隔离环境的 Mock 邮件或自己的测试邮件配置，脚本不写登录口令或伪造 Session。

已在独立 MySQL 8.0.44 临时实例执行，核对结果：59 分/11 条流水、60 分/8 条流水、100 分/0 条流水；分数与 `100 + SUM(delta)` 一致。
