# M04 前端骨架

Vue 3 + Vite + JavaScript + Vue Router + Axios + Element Plus。`npm install` 后执行 `npm run dev`，访问 http://127.0.0.1:5173/orders 。生产构建执行 `npm run build`。

当前订单页默认为**开发演示数据**，明显标注在页面上；可手动切换“真实接口”模式。真实请求失败时显示错误，不会回退演示数据。订单按钮只展示状态和角色对应的操作，尚未接入写接口。商品标题、价格、图片和交易对象资料未在现有订单列表 DTO 中提供，本阶段不伪造这些真实字段。

`src/api` 封装后端接口与统一响应，`src/views/orders`、`src/components/orders` 为 M04 页面；`src/router`、`src/layouts`、`src/styles` 为团队公共骨架。开发代理仅转发 `/api` 和 `/uploads`；Axios 携带同源 Cookie，CSRF 获取方式待 A 模块确认。不要将模拟身份 Header、用户 ID 或 Token 加入运行代码。

正式联调前需确认统一前端配置、A/B 适配器、数据库迁移、订单展示字段和详情接口。当前未开发其他模块页面，也未接入登录。
