# 数据库兼容性

300825b 与 202269f 的 database/、deploy/docker/initdb/、后端资源配置和依赖文件无变化。无需增量迁移。保留 campus_market_demo、现有数据及上传文件。禁止向已有数据库重新导入初始化 SQL。

更新前备份并使用授权账号只读核对实际数据库。若版本或结构与已部署基线不符，请停止更新并由数据库负责人核查。

    mysql -u YOUR_DB_USER -p campus_market_demo
    SELECT version FROM schema_version ORDER BY version;
    SELECT table_name, column_name FROM information_schema.columns
      WHERE table_schema = DATABASE()
      AND ((table_name = 'wanted_post' AND column_name = 'condition_expectation')
        OR (table_name = 'ai_audit_record' AND column_name = 'risk_delivery_due_at'))
      ORDER BY table_name, column_name;

应用回滚不自动恢复数据库。此版本无 DDL 变更，通常只需切回旧应用。数据异常时先停写并评估备份，避免覆盖更新后新增数据。
