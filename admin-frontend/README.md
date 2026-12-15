# CampusMarket 管理后台前端

Vue 3 + Vite 的 E（M08 管理员审核与举报处置）前端起步工程，位于仓库根目录 `frontend/`。默认使用 `src/api/mockAdminApi.js`，便于在后端接口未齐备时继续开发页面。

## 本地启动

使用 Node.js 20.19+ 或 22.12+，在本目录执行：

```bash
npm install
npm run dev
```

Vite 将 `/api` 和 `/uploads` 代理到 `http://localhost:8080`。

## 当前页面

- 工作台
- 商品审核：审核通过、违规强制下架
- 举报处置：驳回或成立后选择处置动作
- 分类管理：两级分类新增、编辑和启停；停用保留历史关联，不物理删除
- 用户治理：封禁与解除封禁
- 审计日志：只读查询

## 接入状态

`VITE_ADMIN_API_MODE=mock` 是默认模式。设置 `VITE_ADMIN_CATEGORY_API_MODE=http` 可单独连接分类与分类审计接口；这要求后端已执行 `database/migrations/V001__create_category_and_audit_log.sql`，并且 M01 已提供管理员会话身份。商品、用户、举报、统计等接口依赖 A/B/C/D 模块服务契约，尚未接通时应继续使用 mock。

服务端管理接口必须校验登录 Principal 和 `ADMIN` 角色；M01 还需由可信认证过滤器设置 `authenticatedUserId` 请求属性。前端隐藏页面或按钮不能代替权限检查。分类变更要求填写理由，并在同一事务写入只读审计日志。

当前 mock 数据保存在浏览器内存中，刷新后恢复初始状态。
