# M04 前端

Vue 3 + Vite + JavaScript + Vue Router + Axios + Element Plus。运行 `npm install`、`npm run dev`，访问 http://127.0.0.1:5173/orders；生产构建执行 `npm run build`，针对性检查执行 `npm test`。

开发服务器默认显示**开发演示数据**，页面可显式切换真实接口。演示订单只保存在浏览器当前页面的内存中，支持创建、接单、拒绝、取消和确认流程；不会请求后端或写入数据库。真实接口失败时只显示错误，绝不回退演示数据。生产构建默认使用真实接口，且不显示演示模式入口。

`src/api/orders.js` 封装现有六个后端接口，`src/api/http.js` 解包 `{code,message,data}` 并携带 Cookie。CSRF 头设置函数已预留，具体字段和 token 来源待 A 模块确认；没有模拟登录、固定用户 ID 或 Token。订单写操作成功后重新拉取列表，409 冲突提示后刷新（含创建申请）；提交期间阻止重复操作。

`CreateOrderDialog.vue` 可由 B 商品详情页独立引入，例如：

```vue
<CreateOrderDialog v-model="createOpen" :item-id="item.id" @created="refreshOrders" @conflict="refreshOrders" />
```

组件会提交 `{itemId, appointTime, appointPlace}`；调用方应提供真实商品 ID，监听 `created` 刷新数据。当前订单页在开发演示模式提供体验入口，真实模式仅在 URL 含有效 `?itemId=123` 时展示入口，供后续 B 页面衔接；正式路由和商品详情入口待团队约定。

`src/views/orders`、`src/components/orders` 是 M04 页面；`src/router`、`src/layouts`、`src/styles` 是可与团队合并的基础骨架。默认 `vite.config.js` 只代理 `/api` 和 `/uploads` 至本机后端；测试身份代理仅在 `database/local-test/m04/vite.browser.config.mjs`。商品名称、价格、图片和交易对象资料尚不在真实订单 DTO 中。

2026-12-13 的独立浏览器联调使用真实 Vue、Spring Boot HTTP 和 MySQL，配合本地测试专用模拟 A/B 依赖，五条链路均通过：申请→接单→双方确认；拒绝；待确认取消；接单后取消并恢复商品在售；同商品多申请接受一笔后取消其他申请。还观察了刷新持久化、分页、重复点击防护、403/409 响应和过期页面 409 自动刷新。发现创建申请遇到 409 时未刷新列表，现已修复。运行方法与清理要求见 `database/local-test/m04/README.md`，模块接入边界见 `docs/M04_INTEGRATION.md`。正式 Session、CSRF、A/B 商品与账号服务、数据库迁移仍待团队联调。
