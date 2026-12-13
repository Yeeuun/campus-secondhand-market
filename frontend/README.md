# B 模块前端接入说明

## 独立运行（预览）

```bash
npm install
npm run dev
```

- 默认地址 `http://localhost:5173`，`/api` 与 `/uploads` 代理到团队后端 `http://localhost:8080`。
- 后端以 `--m02.dev-auth=true` 启动时，代理注入的 `X-Debug-User-Id: 1002` 会被 B 的 DevAuthFilter 写入 Session（改成其他 ID 即可切换预览身份）；A 的登录页上线后不再需要该开关。
- 分类（E）与当前用户（A）两个只读接口由 `vite.config.js` 内置中间件 mock，其余请求走真实后端；这两个模块就绪后删除 mock 即可。
- 前端目录放在仓库 `frontend/`，与团队约定的 Vite 地址、`/api` `/uploads` 代理一致；团队骨架原先未包含前端代码，本目录由 B 在自有分支提供。

## 目录

```
src/
├── api/
│   ├── http.js        axios 实例：统一响应、401 回跳、CSRF 头
│   └── item.js        商品、收藏、上传、分类接口
├── components/
│   ├── ItemCard.vue   商品卡片（可显示状态角标）
│   └── ImageUploader.vue  1~9 张图片上传（前端预校验 + 进度 + 删除）
├── views/
│   ├── ItemList.vue   列表与组合筛选
│   ├── ItemDetail.vue 详情、收藏、咨询/下单入口、评价展示
│   ├── ItemPublish.vue 发布/编辑
│   ├── MyItems.vue    我的发布（上下架）
│   ├── Favorites.vue  我的收藏
│   └── Placeholder.vue 外部模块（下单/会话/举报/登录）占位页
└── utils/dict.js      状态文案、成色字典
```

## 路由

```js
const routes = [
  { path: '/items', component: () => import('./views/ItemList.vue') },
  { path: '/items/publish', component: () => import('./views/ItemPublish.vue') },
  { path: '/items/:id', component: () => import('./views/ItemDetail.vue') },
  { path: '/my/items', component: () => import('./views/MyItems.vue') },
  { path: '/my/favorites', component: () => import('./views/Favorites.vue') }
]
```

`/items/publish` 必须在 `/items/:id` 之前注册。

## 界面风格

对齐团队交互原型 `campusmarket_1.html`：Tailwind CSS 3.4 原子类，indigo→cyan 渐变主色，毛玻璃吸顶导航，圆角卡片与胶囊筛选，商品三态徽标配色统一（在售绿 / 已售蓝 / 下架红）。接入团队工程时无需改动样式方案，Tailwind 配置随 `src` 一起复制即可。

## 依赖

- Vue 3（`<script setup>`）
- vue-router 4
- axios ≥ 1.0（`paramsSerializer: { indexes: null }` 用于成色多选数组序列化）
- Tailwind CSS 3.4 + PostCSS + Autoprefixer（`tailwind.config.js`、`postcss.config.js`）

## 与其他模块的页面衔接

| 入口 | 跳转 | 约定 |
|---|---|---|
| 详情页“咨询卖家” | `/messages?itemId={id}` | A 模块消息页按 itemId 创建或复用会话 |
| 详情页“立即下单” | `/orders/new?itemId={id}` | C 模块下单页读取 itemId，提交时带约定时间与地点 |
| 详情页“举报” | `/reports/new?itemId={id}` | D 模块举报表单读取 itemId |
| 详情页评价区 | 无跳转 | 直接渲染 `GET /items/{id}` 返回的 `reviews` |
| 个人主页商品 | 无 | A 调用 `GET /items/by-seller/{sellerId}?status=on_sale\|sold` |

## 登录与 CSRF

- `api/http.js` 使用 `withCredentials: true`，依赖 A 模块的 Session Cookie。
- 401 时自动跳 `/login?redirect=当前地址`。
- 写请求读取 `<meta name="csrf-token">` 并放入 `X-CSRF-Token`；如果团队用 Cookie 方案，可改为读取 Cookie。

## 成色字典

后端使用整型码 1~4，页面统一通过 `utils/dict.js` 转换：

| 码 | 文案 |
|---|---|
| 1 | 全新 |
| 2 | 几乎全新 |
| 3 | 轻微使用痕迹 |
| 4 | 明显使用痕迹 |

发布页提交 `condition`（数字），列表与详情用 `conditionText(code)` 展示。

## 草稿说明

正式基线 SRS V1.0 的 M02 不包含草稿状态，页面不提供“保存草稿”，发布即进入在售与审核队列。
