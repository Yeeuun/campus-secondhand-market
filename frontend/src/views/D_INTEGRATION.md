# D 页面交付给 A 的接入说明

D 在 lzy 单独补回以下文件，不修改 ABC 的 App、main、router、登录守卫、页面入口和依赖清单：

- views/ReviewView.vue、views/ReportView.vue
- api/d.js（复用 A 的 api/m01/http.js，统一 Session/Cookie、CSRF 和会话失效处理）
- components/ReviewForm.vue、components/ReportForm.vue
- d-styles.css（由两个页面自行引入，无需修改 main.js）

## A 负责的 router/index.js 变更

导入真实页面，移除该文件中不再使用的 Placeholder 导入：

```js
import ReviewView from '../views/ReviewView.vue'
import ReportView from '../views/ReportView.vue'
```

将现有 `/reports/new` 的占位记录替换为下列记录。先保留原路由名，避免影响已有命名跳转；`props` 占位说明一并移除：

```js
{ path: '/reports/new', name: 'report-not-integrated', component: ReportView, meta: { requiresAuth: true } },
```

若 A 同时开放评价页，在兜底重定向之前加入：

```js
{ path: '/orders/:orderId(\\d+)/review', name: 'review', component: ReviewView, meta: { requiresAuth: true } },
```

复用现有 createAuthGuard，不另外设置登录或 CSRF。D 本次没有修改路由，因此主应用暂时仍显示举报占位；A 合入路由改动后页面才可访问。

## 入口参数

| 场景 | URL |
|---|---|
| 评价订单 | `/orders/100/review` |
| 举报商品 | `/reports/new?targetType=item&targetId=10` |
| 举报用户 | `/reports/new?targetType=user&targetId=2` |
| 举报订单 | `/reports/new?targetType=order&targetId=100` |
| 商品/用户举报关联订单 | 追加 `&orderId=100` |

对应商品、用户及订单页面按钮也由其负责人接入，本次没有修改这些页面。无效目标参数不会渲染可提交的举报表单。

## 后端与验收

后端使用现有 `/reviews`、`/reviews/eligibility`、`/reports` 和共享 `/uploads` 接口。返图以 usage=review 上传，部署前须准备 V008/V009，后端继续校验归属、用途、订单参与人和评价期限。

A 接入后应验证：未登录回跳、举报对象传参、完成订单评价、返图失败重试、403/CSRF 提示及提交后禁止重复评价。D 本次单独编译页面组件以确认依赖完整，并运行 ABC 现有前端测试与生产构建；不宣称路由已接入或真实业务浏览器验收完成。

本次验证：ABC 前端测试 27 项通过；主应用生产构建成功；ReviewView、ReportView 及其表单、API、样式独立编译成功。router/index.js、main.js 和依赖清单与上一提交一致。
