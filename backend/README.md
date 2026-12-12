# Backend

一期 Spring Boot 单体后端骨架。当前提供 `/api/v1/health` 和统一响应封装，尚未连接 MySQL，也没有实现业务模块、Session 登录或管理员鉴权。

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

持久化技术和迁移工具尚未在 Sprint 1 设计基线中冻结；添加前由团队确认后，在 `pom.xml`、`application.yml` 和 `database/migrations/` 同步约定。
