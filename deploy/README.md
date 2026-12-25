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

- **域名模式下对外只开 80/443**，8080/8081/8082/3306 一律不发布到公网；**没有域名时**（2.2）临时对外开 8081/8082，功能相同但没有 HTTPS。
- 前后端必须同源（`frontend/src/http.js` 用 `/api/v1` + `withCredentials`），所以由 caddy → nginx 两层反代。
- 管理端必须独立域名（静态资源是绝对 `/assets/`，挂子路径会 404）。
- **只能单实例**：Session 与限流是内存状态，不能开多副本。

## 1. 买机器

| 项 | 建议 | 说明 |
|---|---|---|
| 规格 | **2C4G 最省心；2C2G 也能跑**（必须加 2G swap + lowmem 叠加层，见 1.1） | JVM 512m + MySQL 8（buffer pool 256M），1C1G 跑不起来 |
| 地区 | 香港节点（免备案）／境内节点（需 ICP 备案 7–20 个工作日） | 只演示一周就别走备案 |
| 计费 | 轻量应用服务器**包月**最划算；按量付费只有 CVM/ECS 才有 | 按量一周通常比包月还贵，且**释放实例会连系统盘一起删** |
| 镜像 | Ubuntu 22.04 LTS | |
| 防火墙 | 走 IP 模式放行 22、8081、8082；走域名模式放行 22、80、443 | 22 建议限自己 IP |

### 1.1 内存能压到多低

| 规格 | 能不能跑 | 代价 |
|---|---|---|
| 2C4G | 能，默认参数直接跑 | 无，省心 |
| **2C2G** | **能**，是本项目的最低可行配置 | 必须加 2G swap + 挂 `docker-compose.lowmem.yml`；首次镜像构建会慢（10–20 分钟） |
| 1C2G | 勉强，构建极易 OOM | 不建议，除非在本地构建好镜像再 `docker save/load` 传上去 |
| 1C1G | **不行** | MySQL 8 起不来 |

2C2G 的两步准备：

```bash
# ① 开 2G swap（不建 swap，首次构建 maven+vite 会被 OOM 杀掉）
fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
echo '/swapfile none swap sw 0 0' >> /etc/fstab

# ② 启动时多挂一个 lowmem 叠加层
docker compose -f deploy/docker/docker-compose.yml \
               -f deploy/docker/docker-compose.lowmem.yml \
               -f deploy/docker/docker-compose.http.yml \
               --env-file deploy/docker/.env up -d --build
```

`lowmem` 做的事：MySQL 关 `performance_schema`、buffer pool 压到 96M、连接数限 60；JVM 堆 384M、元空间 160M、改 SerialGC。常驻内存从约 1.8G 降到约 1.2G。

**磁盘别跟着缩**：系统盘至少 40G。镜像构建阶段（Maven 依赖 + node_modules + 镜像层）就要吃掉 8–10G，数据库和上传文件还要占地方，20G 很容易在构建到一半时磁盘满。

### 1.2 腾讯云轻量应用服务器（最常见的坑）

腾讯云轻量的 Ubuntu 镜像**默认登录用户是 `ubuntu`，不是 `root`**，所以：

```powershell
ssh ubuntu@<公网IP>
sudo -i          # 切到 root，后面的命令就不用每条加 sudo
```

装完 Docker 后，如果不想每次都 `sudo`：

```bash
sudo usermod -aG docker ubuntu && newgrp docker
```

另外两点：

- **防火墙要单独加规则**：控制台 → 实例 → 「防火墙」标签 → 添加规则，放行 `22`、`8081`、`8082`（协议 TCP，源 `0.0.0.0/0`）。轻量默认只开 22/80/443/3389，不加 8081/8082 浏览器打不开。
- **境内节点（广州/上海/北京）用域名必须备案**，所以没备案就只能走 2.2 的 IP 模式；IP 直接访问不受备案限制。香港节点无此限制。

## 2. 域名

### 2.1 先看清楚：DuckDNS 在国内不可用

2026-12-24 实测（本机，国内网络）：`duckdns.org` DNS 能解析、TCP 443 能连通，但 **TLS 握手被打断**（`ERR_CONNECTION_CLOSED` / `SSL connection could not be established`）。这是网络层面的阻断，换浏览器或换网络都没用。

所以只有两条现实路线：

| 路线 | 成本 | 适用 |
|---|---|---|
| **A. 先不买域名，用公网 IP + HTTP** | 0 元 | 现在就上线演示，见 2.2 |
| **B. 买一个便宜域名** | 首年约 10–40 元（`.top`/`.xyz` 常有活动价） | 想要 HTTPS 和正常网址，见 2.3 |

香港节点买域名**不需要 ICP 备案**，解析完 5 分钟就能用。

### 2.2 没有域名：用 IP 直接跑（推荐先用这个）

```bash
docker compose -f deploy/docker/docker-compose.yml -f deploy/docker/docker-compose.http.yml \
  --env-file deploy/docker/.env up -d --build
```

- 用户端：`http://<公网IP>:8081`
- 管理端：`http://<公网IP>:8082`
- 防火墙要放行 **8081 和 8082**；80/443 可以先不开。
- 这个模式下 `SESSION_COOKIE_SECURE` 自动为 `false`，否则浏览器不回传 Cookie、登录会失败。
- 浏览器会标「不安全」，属正常现象，功能不受影响。

### 2.3 买了域名：切 HTTPS

1. 域名解析：加两条 A 记录，都指向服务器公网 IP
   - `@` 或 `app` → 用户端（如 `shop.example.com`）
   - `admin` → 管理端（如 `admin.example.com`）
2. 把两个域名填进 `deploy/docker/.env` 的 `USER_DOMAIN` / `ADMIN_DOMAIN`，`ACME_EMAIL` 填你的邮箱；
3. 去掉 `-f docker-compose.http.yml` 重新 up：

```bash
docker compose -f deploy/docker/docker-compose.yml --env-file deploy/docker/.env up -d --build
```

Caddy 会自动申请并续期 Let's Encrypt 证书，不用你手动申请。前提是 **80 端口可达**（首次签发要用 80 做校验），防火墙别只开 443。

## 3. 首次部署

登录服务器（Windows 直接用 PowerShell，不用装工具）：

```powershell
ssh root@<公网IP>
```

然后在服务器上依次执行：

```bash
# 1) 装 Docker
curl -fsSL https://get.docker.com | sh

# 2) 拉代码（部署分支是 deploy/docker-cloud）
git clone https://github.com/Yeeuun/campus-secondhand-market.git
cd campus-secondhand-market
git checkout deploy/docker-cloud

# 3) 填配置（只有 4 组必填）
cp deploy/docker/.env.example deploy/docker/.env
nano deploy/docker/.env
#   DB_PASSWORD / MYSQL_ROOT_PASSWORD
#   M01_VERIFICATION_SECRET  ← 生成：openssl rand -base64 48
#   USER_DOMAIN / ADMIN_DOMAIN / ACME_EMAIL（没域名就先留占位）
#   QQ 邮箱四项（M01_SMTP_ENABLED 等）

# 4) 起全栈（首次会构建镜像，约 5–10 分钟）
#    没有域名（IP 模式）：
docker compose -f deploy/docker/docker-compose.yml -f deploy/docker/docker-compose.http.yml \
  --env-file deploy/docker/.env up -d --build
#    有域名（HTTPS 模式）：
# docker compose -f deploy/docker/docker-compose.yml --env-file deploy/docker/.env up -d --build

# 5) 看状态
docker compose -f deploy/docker/docker-compose.yml ps
docker compose -f deploy/docker/docker-compose.yml logs -f backend
```

首次启动时 `db` 容器会自动执行 `initdb/01_schema.sql` 和 `02_config_seed.sql`，建出 24 张业务表 + `schema_version` + 分类字典 + 管理员账号。

> 镜像构建要连外网拉 Maven 依赖和 npm 包，香港节点一般没问题；如果卡在 `dependency:go-offline`，多半是网络，重试或换源。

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
| `docker compose exec db mysql -e "select version from schema_version"` | 有 `V100__baseline_sprint2`，且 V001–V019 都已登记（共 11 条） |
| `docker compose exec db mysql -e "select * from credit_maintenance"` | 有 `id=1, paused=0, last_review_id=0` 一行（M09 回填维护表，缺失会让管理员回填接口 500） |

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

两套东西各有分工，不要混：

| | 作用 | 谁用 |
|---|---|---|
| `deploy/docker/initdb/01_schema.sql` | **新建库的唯一入口**，已包含 `database/migrations` 里 V001–V019 的全部最终结果（24 张表，含内联的 V016 两张 M09 维护表） | 首次部署、重建环境 |
| `database/migrations/V0xx__*.sql` | 团队在**已有库**上继续演进的变更记录（当前号段到 V019） | 本地开发、线上增量变更 |

规则：

1. `01_schema.sql` 冻结后**不要在部署时改它**；新增表/列时两边都要动——先按团队号段写 `V02x__*.sql`，需要重建环境时再重新生成基线。
2. 线上增量变更前先备份（第 5 节第 6 小节的 `mysqldump`），再：

```powershell
pwsh -File deploy\db-apply.ps1 -Container campusmarket-db-1
```

脚本按 `schema_version` 只跑没应用过的版本。注意：**已经体现在 `01_schema.sql` 里的 V001–V019 不需要再跑**，`db-apply` 只处理基线之后的新版本。

3. 详细规范见 `database/migrations/README.md`（由负责数据库的同学维护）。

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
