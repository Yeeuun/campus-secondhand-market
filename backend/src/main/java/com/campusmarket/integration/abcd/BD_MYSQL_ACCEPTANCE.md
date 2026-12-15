# D 本机 MySQL 验收记录

日期：2026-12-15（Asia/Shanghai）。使用项目原有本机 MySQL 8.0.44 实例 `127.0.0.1:33079`，数据库 `campus_market`，并非共享联调库。未操作本机 MySQL80 的 3306 实例。

## 迁移执行

检查时本实例只有 MySQL 系统库，没有 campus_market。因此先新建空 campus_market，顺序执行仓库原版 V001–V007，再执行 V008、V009；未删除、重建或修改现有业务表。所有脚本均执行成功，未自动重复执行迁移。

**V009 已实际执行成功，upload_record 已存在；带图评价验收实际使用了该表。**

| 脚本 | 执行结果 | SHA-256 |
|---|---|---|
| V001__m01_auth.sql | 成功 | `fad6f85294b950b44c49ac0e94f0475bb2c0f61501e11add8b820e2aaf746545` |
| V002__m05_messages.sql | 成功 | `9467d71a0f6d2861d1bec2ebf9d832bedaa850a57a06da32a4e2ab52b0126f63` |
| V003__m01_bio.sql | 成功 | `dfd3ef793d6fbce4df26249e180e129d206d728253a06190317a8985433cbeff` |
| V004__m05_system_notice.sql | 成功 | `ca5d7a9543f1838fc01cf396d86c84e13bc6b5b4a46767cbbded00ffb1196ae8` |
| V005__m01_m05_timestamps.sql | 成功 | `45958e58f8e4feb7ed78cf20d4da75f1ddb998ee67910cb65a9b946f3362c0b6` |
| V006__m02_m03_item.sql | 成功 | `562f91cf6bdeafeab210f7ea4c42c26eed71c3a4f0023215740c531dd6509605` |
| V007__m04_trade_order.sql | 成功 | `6299ccf0eb305177f401627588916e912f1c547f33b5724bc690e0cb3a48d685` |
| V008__m06_m07_review_report.sql | 成功 | `ffcdc1e6da0e78f14cf600e4f6808981606bd05e7e1bdd96e9617e9c09983c98` |
| V009__shared_upload_record.sql | 成功 | `f72ea4eda6f234be7c86463a89051f0ef851d6adbb73016cf1fe7f29c65e556d` |

## 真实数据库接口验收

执行 `BDMySqlVerificationTest`：9 项通过、0 失败、0 跳过。Spring Boot 加载真实 A/B/C/D 服务与安全过滤链，JdbcTemplate 使用 MySQL Connector/J 连接上述数据库，未使用 H2 建表或替代数据库。通过 MockMvc 发起 HTTP 控制器调用；测试身份由 Spring Security 测试支持注入，CSRF 仍参与校验，不经过真实邮件登录。

| 核心路径 | 验证结果 |
|---|---|
| 普通评价提交 | POST /reviews 返回 201，评价等级和内容正确 |
| 默认好评 | 已完成超过 7 天订单生成双方默认好评，再次执行不重复；详情 autoDefault=true |
| 商品详情评价区 | reviewsAvailable=true；昵称、等级、内容、时间均正确；无评价返回空数组 |
| 带图评价 | A 共享上传入口 usage=review 返回月份 URL，V009 写入归属记录，提交评价返回 201 |
| 越权图片 | 他人、商品用途及不存在的图片记录均返回 INVALID_IMAGE |
| 举报三类目标 | item、user、order 三种真实存在目标均返回 201 |
| 商品目标校验 | 不存在返回 TARGET_NOT_FOUND；on_sale、sold、off_shelf 均可举报 |
| 权限与 CSRF | 非订单参与人举报订单被拒绝，匿名读取及缺 CSRF 写入被拒绝 |
| 集成构造 | 四种 C 订单端口各唯一，沿用 A 上传入口，无重复 Bean |

测试使用合成用户、商品、已完成订单，在每项测试事务内准备并回滚；不清空已有表。执行后复核 review、report、report_guard、upload_record、user、item、trade_order 均无残留测试行。上传文件保存在 backend/target/bd-mysql-uploads，不作为业务数据提交。

## 复跑

本机该实例已启动且 V001–V009 已执行后，在仓库根目录运行：

```powershell
$env:BD_MYSQL_VERIFY = 'true'
mvn -f backend/pom.xml -Dtest=BDMySqlVerificationTest test
```

此测试固定指向本机 33079/campus_market，只在显式 BD_MYSQL_VERIFY=true 时执行。不要用它替换团队成员各自的连接配置，也不要重放已执行 SQL。Windows 若 Mockito 动态附加被限制，需按本机 Byte Buddy Agent 路径显式传入 Surefire 的 javaagent；本轮已使用启动期 Agent。

## 反馈给 B 的边界

D 本机真实 MySQL 后端核心路径已经跑通，尤其 V009 运行期依赖已确认。B 下一步可在自己本机准备同一版本迁移，通过自己的前后端验证 D 的评价和举报接口；本机数据库不是供其他成员连接的共享服务。

本轮没有进行 B 前端真实浏览器验收。空评价区的接口输出已验证，现有 B 页面对应文案为“暂无已买评价（订单完成后 7 天内可评，超 7 天默认好评）”。自动好评仅验证对已知订单执行 fillOverdue；全量定时扫描仍等待 C 的 CompletedOrderQueryPort，默认关闭。不能把本轮结果表述为定时扫描已启用或 BD 双方验收已经结束。
