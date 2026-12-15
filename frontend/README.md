# CampusMarket 前端

Vue 3 + Vite + JavaScript + Vue Router + Axios。整合 A 的登录、个人资料和消息，B 的商品与收藏，以及 C 的订单页面。保留各业务页面的 scoped 样式，不复制原型的模拟身份和数据。

## 本地启动

```powershell
npm ci
npm run dev
```

前端地址为 `http://127.0.0.1:5173`，后端地址为 `http://127.0.0.1:8080`。Vite 只将相对路径 `/api`、`/uploads` 代理到后端。浏览器统一使用 `127.0.0.1`，通过服务端 Session Cookie 登录；写请求的 CSRF 令牌由 A 的 Axios 请求封装从内存附加。前端不模拟身份，不使用 `X-Debug-User-Id`。

设置 `VITE_ADMIN_FRONTEND_URL` 后，管理员通过校园邮箱登录会跳转到独立的 `admin-frontend/`；普通用户继续进入商品页面。管理员端和用户端需使用同一主机名，以共享后端 Session Cookie。

正式运行要求已启动本地后端并完成数据库迁移。Mock 邮箱验证码仅按后端明确的 dev/test 配置使用，收件说明见 `docs/m01/`。不得对公网启用 Mock。

## 页面路由

| 路径 | 页面 |
|---|---|
| `/login` | 校园邮箱登录 |
| `/me` | 本人资料与个人中心 |
| `/profiles/:id` | 公开主页 |
| `/messages` | 站内消息 |
| `/orders` | 我的订单（C） |
| `/items`、`/items/:id` | 商品列表与详情 |
| `/items/publish` | 发布商品 |
| `/my/items` | 我的发布 |
| `/my/favorites` | 我的收藏 |

商品详情中的咨询入口转到 `/messages?itemId={真实商品ID}`。B 尚未提供的分类及模块依赖必须使用明确的不可用状态，不可使用本地身份或伪造生产数据。

## 构建与测试

```powershell
npm test
npm run build
```

preview 使用 `http://127.0.0.1:4173` 并带同样代理，仅用于本机构建预览。正式发布需配置同源反向代理 `/api`、`/uploads` 和 history 路由回退；Vite dev/preview 不是生产服务器。

测试结果见 `docs/m01/M01-测试记录.md`。自动化的 Axios adapter 仅存在 tests 中，不进入页面运行代码，也不替代浏览器端真实后端验收。

## M04 集成边界

订单页面使用 M01 Session 与共享 Axios/CSRF 客户端，开发及生产均请求真实接口。M04 默认关闭，正式启用依赖 B 商品适配器及团队数据库迁移；聊天下单入口沿用 M05 买家、商品在售和会话可写条件。详见 `../docs/M04_INTEGRATION.md`。
