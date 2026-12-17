# 与 ZC 分支联调完成记录

E 分支为 feature/e-admin。联调的 M01/M05 基线为 ZC 的 7f543ffc9253a58be65b6ec4f99490d0beb872ee，完整浏览器和 MySQL 验证记录见 worklog/2026-12-14-zc-e-integration.md。

E 本次接入 CurrentUserService.requireAdmin()、当前用户身份查询和 CSRF 令牌。分类新增、回读、停用和审计已在同一本机 MySQL 验证。E 后台使用 5173，ZC 用户前端使用 5174，后端使用 8080。

## 集成依赖

本分支保存 E 模块代码，M01 实现需使用上述 ZC 基线。当前 E 后端的 CurrentUserService 引用要求联合编译，不应将本次提交描述为脱离 ZC 可独立启动的完整应用。联调目录在 D:/lesson/SoftwareEngineering/zc/campus-secondhand-market，其中已放入 E 的 m08admin 后端代码，E 前端仍在本仓库单独运行。本次没有把两套前端源码相互覆盖。

## 管理员登录跳转

docs/zc-admin-login.patch 保存 ZC 前端登录页、路由守卫、新增管理员跳转辅助方法及四项测试。应用目标为 ZC 7f543ff。先在 ZC 仓库根目录执行 git apply --check，再执行 git apply 应用该补丁。当前本机联调目录已经应用，请勿重复执行。

管理员登录后进入 E 前端，开发模式默认 http://127.0.0.1:5173/。正式部署配置 VITE_ADMIN_URL，默认生产路径为 /admin/，需映射到 E 前端。普通用户沿用原用户端路由。浏览器已验证新登录及已有会话两种跳转路径，前端 23 项测试与构建通过。

## 数据库和范围

database/check_zc_admin.sql 为只读结构核对。database/create_local_zc_admin.sql 为本机开发账号创建模板，需手动填写测试邮箱，已有账号不覆盖。正式迁移以团队协调后的编号和结构为准。数据库中已补齐的字段不会随 Git 提交自动应用到其他机器。

验证码使用本地 Mock 邮件，真实 SMTP 投递未纳入通过结论。商品审核、举报、用户治理仍为演示数据，C/E 订单和封禁对接将单独开展。
