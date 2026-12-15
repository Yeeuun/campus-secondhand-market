# ZC 与 E 本机联调验证

2026-12-14，在 ZC 联调目录 `D:/lesson/SoftwareEngineering/zc/campus-secondhand-market`（7f543ff）运行后端，通过浏览器操作 ZC 前端 5174、E 管理后台 5173，共用 8080 后端和本机 campus_market MySQL。

## 验证结果

- 补齐 ZC V003、V004、V005 缺失的九个字段，并回读确认。历史时间按 ZC 草案回填。消息通知唯一约束和类型检查约束已执行。
- 创建本机专用账号 admin_test@mail.szpu.edu.cn，用户 ID 1，role=admin，status=active。
- 页面获取验证码成功，验证码由开发模式写入本机 target/m01-mailbox。浏览器填写验证码后进入个人中心。
- E 页面复用 ZC 登录会话。GET /api/v1/users/me 返回 OK，userId=1，role=admin，status=active。
- 在 E 页面新增“联调测试分类1214”，成功生成分类 ID 1。完整刷新页面后仍可回读。
- 新增记录可在审计页面查看，actor_id=1，action=CATEGORY_CREATED，target_id=1。
- 在页面停用测试分类，成功生成 CATEGORY_DISABLED 审计记录。
- 通过 Navicat 独立查询 category JOIN audit_log，确认分类 enabled=0，新增和停用两条审计记录均已落入 MySQL。

## 范围和保留数据

本次完成本地模拟验证码、真实登录会话、管理员校验、分类新增回读及停用、审计落库链路。未验证真实 SMTP 邮件投递。商品审核、举报、用户治理当前仍是前端演示数据，未纳入本次通过结论。

保留测试管理员、已停用的测试分类及两条审计记录，方便复查。浏览器会话目前已登录。没有为本次成功链路修改业务代码，也没有合并分支。首次分类新增在真实 MySQL 上成功，本次没有复现先前 H2 生成键问题。

## 登录跳转补齐

后续在 ZC 联调目录 frontend 增加 adminNavigation.js，修改 LoginView.vue 和 authGuard.js。管理员 role=admin 且 status=active 时，登录提交成功后或带已有会话访问登录页时，自动跳转 E 后台。普通用户保留原路由逻辑。

开发模式默认跳转 http://127.0.0.1:5173/。部署时使用 VITE_ADMIN_URL 指定 E 后台地址，未设置时生产构建默认 /admin/，需要部署方映射到 E 前端。当前只验证本机双端口环境。

新增四项身份分流测试，前端共 23 项测试通过，生产构建通过。浏览器分别验证已有管理员会话访问登录页、退出后重新获取验证码并登录，两条路径均自动进入 E 管理后台。普通用户分流通过自动化测试，未另建普通用户进行浏览器测试。改动尚未提交或合并到分支。
