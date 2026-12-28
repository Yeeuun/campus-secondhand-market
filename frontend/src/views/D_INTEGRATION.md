# D 页面交付给 A 的接入说明

D 在 lzy 补回以下文件；本次经明确授权接入 router/index.js，ABC 的 App、main、登录守卫、其他模块路由和依赖清单保持原样：

- views/ReviewView.vue、views/ReportView.vue
- api/d.js（复用 A 的 api/m01/http.js，统一 Session/Cookie、CSRF 和会话失效处理）
- components/ReviewForm.vue、components/ReportForm.vue
- d-styles.css（由两个页面自行引入，无需修改 main.js）

## 已接入的 router/index.js 变更

已导入真实页面，并移除不再使用的 Placeholder 导入：

```js
import ReviewView from '../views/ReviewView.vue'
import ReportView from '../views/ReportView.vue'
```

`/reports/new` 已替换为 ReportView，保留原路由名以兼容已有命名跳转；`props` 占位说明已移除：

```js
{ path: '/reports/new', name: 'report-not-integrated', component: ReportView, meta: { requiresAuth: true } },
```

已加入评价页路由，位于兜底重定向之前：

```js
{ path: '/orders/:orderId(\\d+)/review', name: 'review', component: ReviewView, meta: { requiresAuth: true } },
```

复用现有 createAuthGuard，不另外设置登录或 CSRF。举报页和评价页均设置 requiresAuth；现在可通过上述地址进入真实页面，业务权限仍由后端复核。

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

后续业务联调应验证：未登录回跳、举报对象传参、完成订单评价、返图失败重试、403/CSRF 提示及提交后禁止重复评价。D 本次单独编译页面组件以确认依赖完整，并运行 ABC 现有前端测试与生产构建；路由已接入，但尚不代表真实业务浏览器验收完成。

本次验证：ABC 前端测试 27 项通过；主应用生产构建成功；ReviewView、ReportView 及其表单、API、样式独立编译成功。本次仅接入两条 D 路由，main.js、现有登录守卫、其他模块路由和依赖清单保持不变。


## 页面体验补充（2026-12-16）

评价截止时间复用订单时间格式，只显示 YYYY-MM-DD HH:mm。两页样式使用现有系统的靛蓝按钮、圆角卡片和表单间距，样式限定在 d-page 下。

举报页按 targetType 返回订单、商品详情或用户主页，并兼容 B 原有 itemId 参数。调用方可附加 returnTo 保存来源的查询参数；仅接受本系统订单、商品、用户页面的相对地址。

POST /reports 响应保留原有 data 字段，新增 duplicate 布尔值。首次 false，24 小时内复用已有记录 true；前端分别显示“举报已提交”和“你已举报过该对象”。后端在原去重事务中确定标记，没有修改数据库结构。

验证：前端 29 项、H2 集成 7 项、本机 MySQL 10 项通过；生产构建成功。模拟接口浏览器检查通过截止时间、来源返回、首次/重复提示及移动端布局；MySQL 测试验证首次/重复标记与同一记录 ID。
