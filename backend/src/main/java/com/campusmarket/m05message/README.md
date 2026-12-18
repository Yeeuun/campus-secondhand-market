# M05 站内消息

已实现消息中心、四个基线路由、补充已读路由、MySQL两表、联系方式拦截和后端只读规则。完整契约、数据库／协作边界、设计及实际测试结果见仓库 docs/m05。B 尚未实现，因此本轮使用显式测试适配，不代表真实跨模块验收。

## 运行

先按根 README 配置真实 MySQL 与 M01 两表，检查并手动应用 database/migrations/drafts/V002__m05_messages.sql。V002待团队确认，已有表不可重放，应用不自动建表。

仓库根执行 `./backend/scripts/Start-M05Dev.ps1`：真实MySQL、dev、Mock邮件、回环8080；不启用测试商品，未接入B时明确不可用。脚本兼容 Windows PowerShell 5.1/7，UTF-8 with BOM；通过现有DPAPI安全导入DB与HMAC，不读取SMTP凭据。前端 `cd frontend; npm ci; npm run dev`，访问 http://127.0.0.1:5173/messages，/api与/uploads经Vite代理。

## 合成商品独立验收（仅本机）

1. 用两个独立浏览器上下文（普通＋无痕／两个浏览器）登录自己的合成校园账号，Mock验证码只从backend/target/m01-mailbox读取，不通过SMTP。记录GET /users/me返回的卖家userId。
2. 在backend/target/m05-dev-items.json写本机合成商品列表；sellerId须换为实际合成卖家ID，不能使用真实个人账号：

```json
[{"id":90005001,"sellerId":2,"title":"合成测试教材","status":"on_sale"}]
```

3. 停止原后端，执行 `./backend/scripts/Start-M05Dev.ps1 -EnableDevItems`。必须Mock＋dev/test＋server.address=127.0.0.1且无prod；配置不满足启动失败。文件只能位于backend/target，不公开映射。
4. 买家访问 http://127.0.0.1:5173/messages?itemId=90005001，点击确认咨询，再真实发送。卖家在消息中心查看未读与回复；其他账号不得访问会话。
5. 仅改本机合成文件status为sold/off_shelf验证保留聊天／只读。此文件不模拟B数据库锁，不能证明真实B状态竞态。验收后可改回on_sale自行复测，不改其他模块表。

正式环境禁止测试商品和Mock邮件；Linux使用根README的受保护环境配置、真实SMTP以及B提供的Service Bean，不依赖DPAPI或本地fixture。M05使用REST轮询，不增加基础设施。

## 测试

backend 执行 `mvn verify` 为隔离回归；真实MySQL须先检查迁移，再从仓库根执行 `./backend/scripts/Test-M05MySql.ps1`。只追加唯一m05-it-合成记录，不清表，默认MySQL套件跳过不能视为通过。frontend执行npm test与npm run build。真实SMTP本轮不测试／不发邮件，M01已有验收结论不扩大到其他模块。
