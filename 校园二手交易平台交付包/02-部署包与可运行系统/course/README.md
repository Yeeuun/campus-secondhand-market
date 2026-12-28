# 校园二手交易平台课程完整部署包

源码基线 202269f65d13cf211b904d994890685aec3b5f1a。包含 Java 17 目标 JAR、用户端与管理端生产静态文件、MySQL 8 初始化 SQL、Nginx 和 systemd 模板。

默认仅绑定本机端口，使用开发验证码收件箱，关闭真实邮件和外部 AI。请勿将开发配置暴露到公网。正式环境须关闭 Mock，配置 HTTPS、真实邮件、独立密钥及访问控制。

## 方式一 Docker Compose

准备 Docker Desktop 或 Docker Engine + Compose v2、Python 3，以及空闲的本机 18080、18081、18082 端口。首次启动需要下载 MySQL、Nginx 和 Java 运行镜像。

在解压目录执行

    python scripts/init-env.py
    docker compose --env-file .env config --quiet
    docker compose --env-file .env up -d --build
    docker compose --env-file .env ps

Windows 可用 py -3 scripts/init-env.py。脚本仅在 .env 不存在时生成随机密码和验证码密钥。保护 .env 文件，不要上传或分享。首次启动需等待数据库初始化和后端就绪。启动前用 docker compose ls 检查项目名是否已被其他实例使用。

- 用户端 http://127.0.0.1:18081
- 管理端 http://127.0.0.1:18082
- 后端健康接口 http://127.0.0.1:18080/api/v1/health

查看状态和日志

    docker compose ps
    docker compose logs --tail=100 db backend web

## 登录

管理员使用 admin@example.test，普通用户可使用 buyer@example.test 或 seller@example.test。页面获取验证码后，在本机查看开发收件箱

    docker compose exec backend sh -c 'cat /app/mailbox/*.txt'

验证码一次性使用，十分钟内有效。不同身份请使用独立浏览器配置文件，避免共享 Session。数据库初始包含分类和合成管理员。

停止服务并保留数据

    docker compose down

数据库和上传文件保存在命名卷中。删除卷会永久清除数据，操作前应确认项目归属并备份。

## AI 配置与验证

默认不调用外部模型。各模块的行为如下。

| 模块 | 可选模型功能 | 默认或失败处理 |
|---|---|---|
| M10 | 对商品、举报证据和风险会话进行辅助审核，生成风险级别、要点和摘要 | 默认使用本地模拟审核；模型失败时进入人工复核处理 |
| M11 | 为商品与关键词订阅匹配扩展语义关键词 | 使用本地同义词和匹配规则 |
| M12 | 根据商品资料及可读取的上传图片生成标题、描述建议和提示 | 回退本地建议；参考价由本地成交数据或品类规则计算 |
| M14 | 首页、商品、会话问答，以及符合条件会话的价格、时间、地点摘要 | 部分简单问题由本地规则回答；其余无可靠模型结果时返回降级提示或不可确认的摘要 |

默认不配置模型不代表所有功能均有本地 AI 替代。M14 摘要无法可靠生成时应查看原始会话。

如明确允许外部调用，在本机 .env 中设置以下配置项。密钥仅在本机安全填写，勿写入交付包或日志。

    SPRING_PROFILES_ACTIVE=dev,deepseek,m10-deepseek
    DEEPSEEK_API_KEY=<在本机填写>
    M10_DEEPSEEK_API_KEY=<在本机填写>

deepseek profile 配置 m14 路由，使用 DEEPSEEK_API_KEY。m10-deepseek profile 配置 M10 的 DeepSeek provider 和 m10 路由，使用 M10_DEEPSEEK_API_KEY。M11、M12 没有默认外部路由，按需将以下配置加入 .env，复用 deepseek 模型配置。

    CAMPUS_AI_ROUTES_M11=deepseek
    CAMPUS_AI_ROUTES_M12=deepseek

包内 profile 使用 DeepSeek Chat Completions 地址和 deepseek-flash 模型名。涉及图片时应先确认所用模型及接口支持图片输入。外部调用可能产生费用，并发送经过业务处理的内容。未获授权时保持默认配置。

修改 .env 后重新创建后端容器

    docker compose up -d --force-recreate --no-deps backend

登录后可在浏览器开发者工具查看 M14 的 /api/v1/ai/customer-service/status 响应。gatewayState 为 AVAILABLE 仅表示本地配置可用。实际调用时查看后端日志中的 AI model、outcome、elapsedMs，并检查业务响应的 degraded、reason 或 M12 的 source。固定规则回答可能不调用模型。M10 还应查看管理端审核结果，网关成功不代表业务结果通过校验。

    docker compose logs --since=10m backend

## 常见问题

Docker 未启动或连接失败

    docker context show
    docker info
    docker compose version

启动 Docker Desktop 或确认 Docker Engine 正在运行，再执行启动命令。

端口被占用

    Get-NetTCPConnection -State Listen -LocalPort 18080,18081,18082 -ErrorAction SilentlyContinue

Linux 可执行

    ss -ltnp | grep -E ':18080|:18081|:18082'

确认占用进程归属。可修改 compose.yaml 中 ports 的本机端口部分，保留容器端口，并使用新地址访问。

MySQL 初始化失败

    docker compose ps
    docker compose logs --tail=150 db

检查 .env 密码是否生成、SQL 挂载路径及日志。初始化仅对空卷执行。已有数据时先备份并核对卷归属。更改 .env 中的数据库密码不会自动修改已初始化的 MySQL 账号。

后端启动或健康检查失败

    docker compose logs --tail=150 backend db
    curl -fsS http://127.0.0.1:18080/api/v1/health

检查数据库状态、账号和验证密钥。Windows PowerShell 可用 Invoke-RestMethod http://127.0.0.1:18080/api/v1/health。

用户端或管理端打不开

    docker compose ps web
    docker compose logs --tail=100 web backend
    curl -fsS http://127.0.0.1:18081/
    curl -fsS http://127.0.0.1:18082/
    curl -fsS http://127.0.0.1:18081/api/v1/health
    curl -fsS http://127.0.0.1:18082/api/v1/health

上述 curl 命令适用于 Linux。Windows 可使用 curl.exe。核对端口映射及 web 目录，检查 /api/ 请求是否由 Nginx 转发。

验证码文件不存在或过期

    docker compose exec backend ls -la /app/mailbox
    docker compose logs --tail=100 backend

先在页面请求验证码。确认 dev profile 和 M01_MOCK_MAIL_ENABLED=true，邮箱域名与配置匹配。过期后重新获取。验证码文件仅供本机开发读取。

AI 提示未配置模型

检查对应 profile、路由及密钥是否在本机 .env 中设置，再重新创建 backend。不要输出完整环境变量。M14 可通过登录后的状态接口检查，其他模块结合日志和业务返回判断。

环境变量修改未生效

    docker compose --env-file .env config --quiet
    docker compose up -d --force-recreate --no-deps backend

仅 restart 不会重新注入 Compose 环境变量。检查命令是否在正确目录执行。数据库账号密码变更须同步处理数据库内账号。

## 数据库

database/init/01_schema.sql 包含完整结构、版本记录和维护初始行。02_config_seed.sql 包含分类与合成管理员。MySQL 只在空数据卷首次启动时按文件名执行。已有业务库不要导入初始化脚本。

## 原生 Linux 可选方式

需要 Java 17、MySQL 8、Nginx 和 systemd。为课程系统创建空的独立数据库，依次导入两个 SQL，创建仅对该库有读写权限的应用账号。参考 config/backend.env.example 创建权限受限的 /etc/campusmarket-course/backend.env，填写数据库密码及随机的至少 32 字节验证码密钥。

将 backend、web 放至 /opt/campusmarket-course，创建专用 campusmarket-course 系统用户，赋予其 /var/lib/campusmarket-course/uploads 和 mailbox 写权限。确认端口及配置文件归属后，将 systemd/campusmarket-course.service 安装至 /etc/systemd/system/，将 nginx/campusmarket-course.conf 安装为独立站点配置。

    sudo systemctl daemon-reload
    sudo systemctl enable --now campusmarket-course
    sudo nginx -t
    sudo systemctl reload nginx
    curl -fsS http://127.0.0.1:18080/api/v1/health

原生 Mock 邮件保存在 /var/lib/campusmarket-course/mailbox，仅允许授权本机用户读取。

## 文件校验

在解压目录执行

    sha256sum -c manifest.sha256

压缩包旁的 .sha256 用于校验压缩包本身。Windows 可使用 Get-FileHash -Algorithm SHA256。
