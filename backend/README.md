# Backend

M01–M07 已在统一 Spring Boot 应用中整合。真实服务适配位于 `integration/ab` 与 `integration/abcd`；数据库、配置、启停及验证以 [ABCD 整合说明](../docs/INTEGRATION_ABCD.md) 为准。

## 环境

- JDK 17 或更高版本（团队建议统一使用 JDK 17）
- Maven 3.6.3 或更高版本

## 运行

```powershell
mvn spring-boot:run
```

打开 `http://localhost:8080/api/v1/health`，应返回 `code/message/data` 结构。

## 包结构建议

后续按模块号组织 Controller、Service、DTO 与数据访问代码，公共响应与异常处理放在 `common/`。跨模块业务操作调用对方 Service，不直接绕过模块修改其表。

```text
com.campusmarket/
├─ common/
├─ m01auth/
├─ m02item/
├─ m03search/
├─ m04order/
├─ m05message/
├─ m06review/
├─ m07report/
└─ m08admin/
```

持久层已统一为 Spring JDBC（JdbcTemplate）；自动迁移工具尚未选定，当前按团队评审后的版本化 SQL 手动执行。

## 持久层约定

全组统一使用 Spring JDBC（JdbcTemplate）访问本机 MySQL 8.x。仓储类位于各自模块的 repository/ 包；业务规则留在 service/；模块间通过 Service 契约协作，不直接访问其他模块的数据表。本机连接变量、迁移顺序和数据归属见 [docs/DATABASE_ACCESS.md](../docs/DATABASE_ACCESS.md)。

## M01 更新

本分支已增加 M01 登录与资料、Spring Security Session/CSRF、JdbcTemplate 仓储和头像上传；上文“仍待实现”描述初始骨架。启动、必需 HMAC key、显式 Mock、本机收件与临时测试服务器见 [M01 README](src/main/java/com/campusmarket/m01auth/README.md)。SQL 为待协调编号草案，不会自动执行。执行 `mvn verify` 编译测试，H2 仅为 test scope。
