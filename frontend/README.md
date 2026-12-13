# CampusMarket 前端

本目录整合 A（M01/M05）与 B（M02/M03）页面，使用 Vue 3、Vite、Vue Router 和 Axios。登录、个人中心、公开主页、站内消息及订单待接入入口沿用 A 的认证外壳；商品列表、详情、发布、我的发布和收藏保留 B 的独立 scoped 样式业务页面。

## 本地启动

```powershell
npm ci
npm run dev
```

前端地址为 `http://127.0.0.1:5173`，后端地址为 `http://127.0.0.1:8080`。Vite 只将相对路径 `/api`、`/uploads` 代理到后端。浏览器统一使用 `127.0.0.1`，通过服务端 Session Cookie 登录；写请求的 CSRF 令牌由 A 的 Axios 请求封装从内存附加。前端不模拟身份，不使用 `X-Debug-User-Id`。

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

`vite.config.js` 的 dev 与 preview 代理均固定到 `127.0.0.1:8080`。生产部署须由同源反向代理提供 `/api`、`/uploads` 及 history 路由回退；Vite dev server 不是生产服务器。
