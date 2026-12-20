# M04 / C-E 联合验收资产

基线为 `8812e74a18a68ad1a80457311e5940086f997ee5`，MySQL 8.0.45。7 组服务层测试通过，使用 Spring Boot 正式 A/B/C/E/M05 服务、JDBC 和事务管理器。没有发起 HTTP 端到端请求。JSONL 为各组结束时数据库快照和观测到的锁等待，JUnit 摘要仅保留用例名称和统计。测试源码从实际执行夹具归档，未加入默认 Maven 测试集。

## 复现条件

仅在可丢弃的独立 MySQL 实例或专用库操作。夹具会清空 `campus_market_ce_final_test` 中的指定表，严禁连接业务库。准备该名称的空库，字符集 utf8mb4、排序规则 utf8mb4_0900_ai_ci。按顺序执行仓库 `database/migrations/drafts/V001__m01_auth.sql` 至 `V009__shared_upload_record.sql`，随后执行 `database/migrations/V001__create_category_and_audit_log.sql` 和 `V010__m08_audit_log_detail.sql`。只在专用库执行。

测试账号需拥有该库读写权限，并临时拥有 `performance_schema.data_locks` 和 `data_lock_waits` 的 SELECT 权限。管理员在专用库创建以下故障触发器，测试结束后删除。开启 binlog 时可能需要管理员执行建触发器，不调整服务器全局配置。

```sql
DELIMITER //
CREATE TRIGGER ce_final_audit_fail BEFORE INSERT ON audit_log
FOR EACH ROW
BEGIN
  IF NEW.reason = 'ce-audit-failure' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test audit failure';
  END IF;
END//
DELIMITER ;
```

从安全的本机环境设置 `DB_URL`（指向上述专用库）、`DB_USERNAME`、`DB_PASSWORD` 和至少 32 字节随机材料的 `M01_VERIFICATION_SECRET`。不要把凭据写入文件或命令历史。将本目录的 `CeFinalAcceptanceTest.java` 临时复制到 `backend/src/test/java/com/campusmarket/m08admin/`，在 backend 下执行 `mvn -Dtest=CeFinalAcceptanceTest test`。夹具以合成身份调用正式服务，使用独立线程、门闩、有限超时及 MySQL 锁等待观测。结果写入 `backend/target`。

无论成功或失败，管理员均需执行 `DROP TRIGGER IF EXISTS ce_final_audit_fail`，撤销临时 performance_schema 权限，移除临时复制的测试源码并清除进程中的凭据。保留所需证据前检查内容。首次准备遇到缺少验证密钥、触发器权限及故障条件过宽的问题，修正测试环境后最终运行通过。正式业务代码未变更。
