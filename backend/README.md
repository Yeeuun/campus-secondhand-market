# Backend

项目采用 Java 17、Spring Boot 3.5.16、Maven 和 Spring JDBC，所有业务模块共用单体应用入口 `com.campusmarket.CampusMarketApplication`。

## 结构

```text
com.campusmarket/
├─ CampusMarketApplication.java
├─ common/          # ApiResponse、异常处理、通用分页/校验、安全与装配
├─ health/          # GET /api/v1/health
├─ m01auth/ ... m05message/   # 团队模块骨架
├─ m06review/       # controller/service/dto/entity/repository
├─ m07report/       # controller/service/dto/entity/repository
├─ m08admin/        # 管理员骨架
└─ demo/            # 仅 demo profile 注册的演示控制器
```

Controller 使用公共 `ApiResponse`，Service 处理业务规则与事务，Repository 只读写所属表。`OrderSnapshot` 是 C 提供的服务数据，不在 common 放业务实体。

正式环境通过 M01 `ActorPort`、M04 `OrderPort`、共享上传 `ImagePort`、举报目标 `TargetPort` 的 Java Service 适配接入；E 使用 M07 `ReportQueue`。具体接口包名及方法见 [D 模块联调说明](../docs/D模块联调说明.md)。未接入服务时返回 503，不绕过主责模块查询其私有表。

`common/config/` 中的条件默认 Bean 由 Boot 自动配置延后注册，团队可提供接口 Bean 替换，无需 `@Primary`。直接访问其他模块夹具表的适配器只在 demo/test profile 注册。

## 运行

```powershell
$env:DB_USERNAME = 'campus_market'
$env:DB_PASSWORD = '本机数据库密码'
mvn spring-boot:run
```

默认地址 `http://localhost:8080`；数据库为本机 MySQL 的 `campus_market`。可通过 `DB_URL` 覆盖连接地址；不提交真实密码或 `.env`。

默认 profile 为 integration，不自动建表。迁移脚本位于 `database/migrations/`，按团队评审后的版本顺序手动执行，未配置 Flyway/Liquibase。C 的 Service 接入后，设置 `D_SCHEDULER_ENABLED=true` 启用补评任务。

本地演示在项目根目录运行 `scripts/start-demo.ps1`，显式启用 demo profile，使用 H2 和演示数据。演示代码不会注册到 integration/production。

## 构建与测试

```powershell
mvn clean package
java -jar target/campusmarket-backend-0.1.0-SNAPSHOT.jar
```

测试使用 H2，真实 MySQL 专项验证见 `docs/D模块验证记录.md`。运行产物只有公共后端可执行 JAR，不需要独立 D 服务或 D 启动入口。
