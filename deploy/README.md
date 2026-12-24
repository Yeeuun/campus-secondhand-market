# 部署上线手册（Docker + Linux 云主机）

> 对应目标：一台云主机跑起整套系统，外网可通过 HTTPS 访问用户端与管理端。
> 前置：仓库已包含 `deploy/docker/initdb/` 基线，建库不再依赖 `database/migrations`。

---

## 0. 架构

```
浏览器 ──HTTPS:443──► caddy（自动证书）
                        ├─ USER_DOMAIN  ──► web:8081 ─┐
                        └─ ADMIN_DOMAIN ──► web:8082 ─┤
                                                       └─ /api、/uploads ──► backend:8080
                                                                                │
                                                                          db:3306（仅内网）
```

- **对外只开 80/443**，8080/8081/8082/3306 一律不发布到公网。
- 前后端必须同源（`frontend/src/http.js` 用 `/api/v1` + `withCredentials`），所以由 caddy → nginx 两层反代。
- 管理端必须独立域名（静态资源是绝对 `/assets/`，挂子路径会 404）。
- **只能单实例**：Session 与限流是内存状态，不能开多副本。

## 1. 买机器

| 项 | 建议 | 说明 |
|---|---|---|
| 规格 | **2C4G，系统盘 40–60G** | JVM 512m + MySQL 8（buffer pool 256M），2G 内存容易 OOM |
| 地区 | 香港节点（免备案）／境内节点（需 ICP 备案 7–20 个工作日） | 只演示一周就别走备案 |
| 计费 | 轻量应用服务器**包月**最划算；按量付费只有 CVM/ECS 才有 | 按量一周通常比包月还贵，且**释放实例会连系统盘一起删** |
| 镜像 | Ubuntu 22.04 LTS | |
| 防火墙 | 放行 22（限自己 IP）、80、443 | |

## 2. 域名（DuckDNS 免费方案）

1. 打开 https://www.duckdns.org ，用 GitHub/Google 登录；
2. 建两个子域名：`yourname` 和 `yourname-admin`（免费，一个账号可建多个）；
3. 两个都填服务器公网 IP，点 `update ip`；
4. 等 1–2 分钟，`ping yourname.duckdns.org` 能解析到你的 IP 即可。

> 说明：Caddy 会给这两个域名自动申请 Let's Encrypt 证书并自动续期，不需要你手动申请证书。
> 前提是 80 端口可达（首次签发要用 80 做 HTTP-01 校验），所以防火墙别只开 443。

## 3. 首次部署

```bash
# 1) 装 Docker
curl -fsSL https://get.docker.com | sh

# 2) 拉代码
git clone https://github.com/Yeeuun/campus-secondhand-market.git
cd campus-secondhand-market
git checkout ljy   # 或最终用于演示的分支

# 3) 填配置
cp deploy/docker/.env.example deploy/docker/.env
nano deploy/docker/.env      # DB 密码、M01_VERIFICATION_SECRET、两个域名、QQ 邮箱授权码

# 4) 起全栈（首次会构建后端与前端镜像，约 5–10 分钟）
docker compose -f deploy/docker/docker-compose.yml --env-file deploy/docker/.env up -d --build

# 5) 看状态
docker compose -f deploy/docker/docker-compose.yml ps
docker compose -f deploy/docker/docker-compose.yml logs -f backend
```

首次启动时 `db` 容器会自动执行 `initdb/01_schema.sql` 和 `02_config_seed.sql`，建出 22 张表 + 分类字典 + 管理员账号。

## 4. 要不要演示数据

```bash
# 方式一：空数据卷首次启动就带上演示数据
docker compose -f deploy/docker/docker-compose.yml -f deploy/docker/docker-compose.demo.yml \
  --env-file deploy/docker/.env up -d --build

# 方式二：已有数据卷，手动补
docker compose -f deploy/docker/docker-compose.yml exec -T db \
  mysql -uroot -p"$MYSQL_ROOT_PASSWORD" campus_market_sprint2 < deploy/docker/initdb/03_demo_seed.sql
```

演示数据应通过接口或前端操作产生（订单有状态机，手写 INSERT 会造出不一致数据）。

## 5. 上线验证清单

| 检查项 | 期望结果 |
|---|---|
| `https://USER_DOMAIN` | 用户端首页打开，分类栏有 6 个分类 |
| `https://ADMIN_DOMAIN` | 管理后台登录页打开（不是白屏、控制台无 `/assets/` 404） |
| 证书 | 浏览器显示锁标，无告警 |
| 注册 → 收验证码 | QQ 邮箱收到邮件（首次从新 IP 发信可能触发 QQ 安全验证，需网页端确认） |
| 登录后刷新 | 不掉登录态（掉了说明 Cookie/secure 与协议不匹配） |
| 发布商品传图 | 图片能显示（`/uploads/...` 200） |
| `docker compose exec db mysql -e "select count(*) from schema_version"` | 至少 1 条 `V100__baseline_sprint2` |

## 6. 日常运维

```bash
# 重启后端（改了环境变量后）
docker compose -f deploy/docker/docker-compose.yml up -d backend

# 看日志
docker compose -f deploy/docker/docker-compose.yml logs -f --tail=200 backend

# 数据库备份（有数据后，改表前必做）
docker compose -f deploy/docker/docker-compose.yml exec -T db \
  mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" campus_market_sprint2 > backup_$(date +%F).sql

# 上传目录是命名卷 uploads，重建容器不丢
```

## 7. 以后要改数据库

见 `database/migrations/README.md`。要点：**基线永不修改**，新变更以 `V<日期>_<序号>__描述.sql` 放进 `database/migrations/`，用 `deploy/db-apply.ps1` 应用并登记到 `schema_version`。

## 8. 常见故障

| 症状 | 原因 | 处理 |
|---|---|---|
| 全站 500、日志报 `Table doesn't exist` | initdb 没执行（数据卷非空） | `docker compose down -v` 后重来，或手工导 `01_schema.sql` |
| 证书签发失败 | 80 端口不通 / DNS 没生效 | 放行 80，`dig` 确认解析 |
| 页面能开，接口全 401、刷新就掉登录 | 混用了 http 与 https / `SESSION_COOKIE_SECURE` 不匹配 | 统一走 https，`SESSION_COOKIE_SECURE=true` |
| 管理端白屏、`/assets/` 404 | 被挂到了子路径 | 必须用独立域名 |
| 上传图片 404 | `UPLOAD_DIR` 指到了容器外或临时目录 | 保持 `/app/uploads` 挂 `uploads` 卷 |
| 注册收不到验证码 | SMTP 授权码错 / 发件人≠登录账号 / 域名白名单不符 | 检查 `.env` 四项，先在服务器上发一封测试邮件 |

## 9. 发布纪律

本项目是**开发完成后统一部署**，没有做持续集成/持续部署，所以下面几条靠人守：

1. **只从稳定分支部署**：`git checkout` 到一个已验证的分支（如 `ljy`）再 `up -d --build`，不要拿个人开发分支直接部署到演示机，否则别人演示时会看到半成品。
2. **部署前本地先跑通**：`mvn -B verify`、`npm test`、`npm run build` 三个过了再上服务器，别把服务器当调试环境。
3. **改数据库前先备份**：见第 7 节，`mysqldump` + 云控制台快照，两样都做。
4. **部署后走一遍第 5 节验证清单**，特别是登录后刷新不掉线、图片能显示——这两项最能暴露配置问题。
5. **谁改了 `.env` 谁负责重启**：改完 `docker compose up -d backend`，不要只改文件等下次重启才生效。
