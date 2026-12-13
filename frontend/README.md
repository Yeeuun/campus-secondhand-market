# CampusMarket M01 前端

Vue 3 + Vite + JavaScript + Vue Router + Axios。包含 M01 登录与个人资料、M05 消息和 M04 订单页面。原型来自 `../sprint1/campusmarket_1.html`（相对于仓库根目录），保留蓝白渐变、白色圆角卡片和个人中心侧栏，不复制原型的虚构业务数据或演示登录。

## 启动

需要 Node.js 22.12+（本轮 Node 24.14.0 / npm 11.9.0）。Day 2 已通过真实 MySQL 联调：先在仓库根目录执行 `./backend/scripts/Start-M01Dev.ps1`，再在另一个终端进入 frontend 执行 `npm run dev`。安全配置见 docs/m01/M01-数据库设计.md；MySQL dev 的收件目录为 backend/target/m01-mailbox/。

以下仅为缺少 MySQL 凭据时的备用 H2 测试启动方式，不能代替 MySQL 验收。在两个终端分别启动：

```powershell
# 终端一：在仓库根目录执行。已有后端服务时不要重复启动。
cd backend
mvn spring-boot:test-run "-Dspring-boot.run.profiles=test" "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --server.port=8080"
```

```powershell
# 终端二：在仓库根目录执行
cd frontend
npm ci
npm run dev
```

打开 **http://127.0.0.1:5173**，不要混用其他主机名。`/api` 和 `/uploads` 均代理至 `http://127.0.0.1:8080`，Axios 使用相对 `/api/v1`。端口被占用时明确报错，不悄悄换端口。没有开放 CORS 或关闭 CSRF。

后端为显式 H2 内存测试环境：账号和验证码随服务重启丢失；仅使用合成测试数据，不代表 MySQL 已验收。MySQL 启动另见后端 M01 README。

## 登录与 Mock 收件

1. 输入白名单校园邮箱，点击获取验证码；成功后显示 60 秒倒计时。
2. 在本机打开 `backend/target/test-mailbox/` 最新修改的 txt，核对 Recipient，再将 Code 输入登录表单。MySQL dev 模式收件目录为 `backend/target/m01-mailbox/`。
3. 使用收到的随机码登录，进入 `/me`。没有固定验证码，也没有前端伪造登录。页面不展示验证码，登录输入框仅接受用户输入。
4. 登录后重新领取 CSRF，再查询本人资料；修改昵称／头像保存后再次 GET me。刷新页面也重新向后端查询身份。

本地收件说明仅在 Vite 开发模式显示；生产构建不显示目录。严禁将收件文件提交或把测试 Mock 暴露到公网。

## 状态和异常

Session Cookie 由浏览器保存、自动携带；用户资料和 CSRF 只保存在内存，无 localStorage/sessionStorage。跨页共享状态使用小型 reactive 模块，当前无需额外 Pinia。

统一请求拦截器在每个写请求附加 X-CSRF-TOKEN。401 清除用户和 CSRF 并返回登录页；账号封禁清除身份并提示。CSRF_INVALID 会刷新令牌，**不会自动重放写请求**，用户再次点击确认。网络错误保留可重试入口，退出失败不会假装成功。

倒计时按截止时间计算，避免后台标签页定时器节流导致变慢；同页切换邮箱按邮箱区分。完整刷新后以服务端冷却为准，429 时保守重新等待 60 秒，不能绕过后端限制。

邮箱域名默认 `mail.szpu.edu.cn`。若后端白名单改变，前端构建配置 `VITE_CAMPUS_EMAIL_DOMAINS` 可提供逗号分隔域名并重新启动／构建；它不是密钥，须与后端配置一致。真正准入仍由后端判断。

## 页面和目录

| 路径 | 功能 |
|---|---|
| /login | 校园邮箱验证码登录 |
| /me | 本人资料、头像上传预览、保存取消、退出 |
| /profiles/:id | 后端公开资料和 NOT_INTEGRATED 依赖状态；仍需登录 |

API 全部位于 `src/api/m01/`；页面在 `src/views/`，组件在 `src/components/`，共享状态在 `src/state/`。组件采用 scoped 样式，共用基础样式限定在 `.m01-shell`。无大型 UI 框架或外部图片／字体依赖。

本人接口当前无 email，页面只在后端真实提供时展示，不补写或推测邮箱。头像 JPEG/PNG 上限 2 MiB；选择后本地预览，上传成功才能保存服务端 URL，取消恢复已保存资料。B/D 尚未接入，公开主页不制造商品和评价。

## 检查与构建

```powershell
npm test
npm run build
npm run preview
```

preview 使用 `http://127.0.0.1:4173` 并带同样代理，仅用于本机构建预览。正式发布需配置同源反向代理 `/api`、`/uploads` 和 history 路由回退；Vite dev/preview 不是生产服务器。

测试结果见 `docs/m01/M01-测试记录.md`。自动化的 Axios adapter 仅存在 tests 中，不进入页面运行代码，也不替代浏览器端真实后端验收。

## M04 集成边界

订单页面使用 M01 Session 与共享 Axios/CSRF 客户端，开发及生产均请求真实接口。M04 默认关闭，正式启用依赖 B 商品适配器及团队数据库迁移；聊天下单入口沿用 M05 买家、商品在售和会话可写条件。详见 `../docs/M04_INTEGRATION.md`。
