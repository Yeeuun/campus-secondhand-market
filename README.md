# 校园集市 · D 模块

已实现 M06 交易评价、M07 举报提交，包含 Spring Boot 后端、Vue 3 组件、MySQL 迁移及测试。依据 2026-12-05 正式需求基线和 12-06 系统/软件设计联调稿。原始文档与 HTML 原型没有被修改。

## 本地运行

需要 Java 17、Node 22、可用的 Maven（脚本也会查找 Maven Wrapper 缓存，未找到则下载 Maven 3.9.9）。在项目根目录执行：

```powershell
./scripts/maven.ps1 -MavenArgs @('-f','backend/pom.xml','package')
./scripts/start-demo.ps1
```

另开终端：

```powershell
cd frontend
npm ci
npm run dev
```

打开终端显示的本地地址，默认 http://127.0.0.1:5173 。后端默认端口 8080。演示账号 1 是买家，2 是卖家，3 是非参与人；演示订单 100 可评价，101 未完成，102 已超期。演示模式使用持久化 H2，数据和返图在项目根目录 `.runtime/`。同一方提交后不可再次评价；重复打开演示不会重置记录。100 的期限从首次创建演示库起算，超过7天后它也会过期。

`demo` 登录是测试适配器，不能用于正式系统。默认 profile 为 `integration`，没有 `/demo/session` 和上传演示接口；同时启用 demo 与 integration/production 会启动失败。

提交评价页的“新建可评价演示订单”可以随时创建一笔刚完成的演示订单，自动选中并显示评价表单。订单标签按当前账号的实际资格显示，已评价/过期的历史记录保留。此能力只在 demo 中启用，不改变正式订单或评价规则。

## 联调交付物

- [团队接入说明](docs/D模块联调说明.md)：A/B/C/E 的接入点、字段、Bean 替换及责任边界。
- [接口契约](docs/openapi.yaml)：可导入 Apifox / Swagger Editor。未冻结字段均在接入说明标注。
- [请求示例](docs/d-module.http)：使用团队 Session Cookie 和 CSRF 令牌调用。
- [需求及验证记录](docs/D模块验证记录.md)：需求覆盖、测试命令及已知限制。
- `database/V001__d_review_report.sql`：D 的正式 MySQL 表；`V002`：共享表名确认后的外键。
- `frontend/src/d-module.js`：前端公开导出；三个组件不依赖演示 App。
- `backend/src/main/java/com/campusmarket/d/Ports.java`：跨模块 Java 接口。

## 加入团队工程

后端 `mvn package` 生成普通依赖 JAR 和带 `-exec` 的独立运行 JAR。团队的单体 Spring Boot 应用依赖普通 JAR；Boot 自动发现 D 组件及默认适配器，无需另启一个 D 服务。也可以迁入源码和资源，务必保留 `META-INF/spring/...AutoConfiguration.imports`。不要将演示 `application.yml`、演示表脚本或 `dev.campusmarket.dlauncher` 启动器覆盖到团队工程。

团队通过 Maven 依赖接入时，先在本工程运行 `./scripts/maven.ps1 -MavenArgs @('-f','backend/pom.xml','install')`，再在宿主 POM 添加 `com.campusmarket:campusmarket-d:1.0.0-SNAPSHOT` 依赖（不加 classifier）。跨电脑使用源码模块、团队制品库或迁入源码；本机 install 不会自动同步到其他成员电脑。

前端迁入 `src/api`、`src/components` 和 `src/d-module.js`，按接入说明传入 A 的 CSRF 获取函数。样式可采用 `styles.css` 中的 `.d-*` 规则；全局和演示壳样式应由团队页面统一管理。

## 测试

```powershell
./scripts/maven.ps1 -MavenArgs @('-f','backend/pom.xml','test')
cd frontend
npm test
npm run build
npm run test:e2e
```

浏览器测试需要已启动的 demo 后端，测试会新建演示订单，可在原演示库重复运行；默认使用 Windows Edge，可设置 `BROWSER_PATH` 指向本机浏览器。请使用专门的演示库，不要指向正式数据。MySQL 专项测试准备方法见验证记录。
