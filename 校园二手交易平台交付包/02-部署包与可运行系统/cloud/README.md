# Campus Market 增量更新正式包

基线 202269f65d13cf211b904d994890685aec3b5f1a，上一版 300825b3d1f1d358a9eb3fdde546d486180d67e8。

本次更新消息页系统通知刷新、未读数量同步及分页状态处理。线上状态未核验，更新前请按下列步骤备份并核对。

本包复用现有 Nginx、systemd、MySQL。配置模板仅供参考，保留线上 /etc/campusmarket/backend.env、Nginx 访问控制、服务配置及 /var/lib/campusmarket/uploads。无新增迁移，不运行初始化 SQL。参见 DATABASE-COMPATIBILITY.md。

## 配置核对

检查 SERVER_ADDRESS=127.0.0.1、SERVER_PORT=18080、M04_ORDER_ENABLED=true、DB_URL 指向 campus_market_demo、UPLOAD_DIR 指向现有上传目录。保留现有 SMTP 和验证码配置。

M14 的真实模型需要启用 deepseek profile 并设置 DEEPSEEK_API_KEY。M10 的真实审核需要 m10-deepseek profile 和 M10_DEEPSEEK_API_KEY，否则默认本地审核。M11 搜索匹配和 M12 商品辅助没有独立默认模型路由，未配置时采用业务降级。若明确希望二者调用已配置的 DeepSeek，可在环境中设置 CAMPUS_AI_ROUTES_M11=deepseek 和 CAMPUS_AI_ROUTES_M12=deepseek，并确保 deepseek profile 已启用。按需将 prod,deepseek,m10-deepseek 合入现有 SPRING_PROFILES_ACTIVE。启用真实调用会产生费用。密钥仅在服务器安全配置中填写。配置未核验，不自动改动。

## Windows 上传

替换 SSH 地址后执行。

    $server = 'ubuntu@服务器公网IP'
    $archive = 'D:\projects\campusmarket-demo-202269f.tar.gz'
    scp $archive "$archive.sha256" "${server}:/tmp/"

## Ubuntu 校验与备份

先确认版本、磁盘空间、当前服务健康和数据库只读检查。下列命令在 Bash 执行。备份账号需具有相应读取权限，命令交互输入密码。

    set -e
    cd /tmp
    sha256sum -c campusmarket-demo-202269f.tar.gz.sha256
    test ! -e /tmp/campusmarket-demo-202269f
    tar -xzf campusmarket-demo-202269f.tar.gz
    cd /tmp/campusmarket-demo-202269f
    sha256sum -c manifest.sha256
    readlink -f /opt/campusmarket/current
    systemctl status campusmarket --no-pager
    curl --retry 30 --retry-connrefused --retry-delay 2 -fsS http://127.0.0.1:18080/api/v1/health
    df -h /opt /var/lib/campusmarket
    umask 077
    backup="$HOME/campusmarket-backup-$(date +%Y%m%d-%H%M%S)"
    mkdir "$backup"
    read -r -p 'MySQL backup user: ' db_user
    mysqldump --single-transaction --no-tablespaces -u "$db_user" -p campus_market_demo > "$backup/database.sql"
    sudo tar -C /var/lib/campusmarket -czf - uploads > "$backup/uploads.tar.gz"
    test -s "$backup/database.sql"
    test -s "$backup/uploads.tar.gz"

## 切换版本

确认备份成功且数据库只读检查符合预期后执行。旧版本必须确认为 300825b。目标目录已存在时停止核查。

    set -e
    cd /tmp/campusmarket-demo-202269f
    old=$(readlink -f /opt/campusmarket/current)
    test -f "$old/backend/app.jar"
    grep -F 'Source: 300825b3d1f1d358a9eb3fdde546d486180d67e8' "$old/BUILD-INFO.txt"
    release=/opt/campusmarket/releases/202269f
    previous=/opt/campusmarket/previous-202269f
    next=/opt/campusmarket/current.next-202269f
    sudo test ! -e "$release"
    sudo test ! -L "$release"
    sudo test ! -e "$previous"
    sudo test ! -L "$previous"
    sudo test ! -e "$next"
    sudo test ! -L "$next"
    sudo cp -a /tmp/campusmarket-demo-202269f "$release"
    sudo chown -R root:root "$release"
    sudo find "$release" -type d -exec chmod 755 {} +
    sudo find "$release" -type f -exec chmod 644 {} +
    sudo ln -s "$old" "$previous"
    sudo ln -s "$release" "$next"
    sudo mv -Tf "$next" /opt/campusmarket/current
    sudo systemctl restart campusmarket
    sudo systemctl is-active campusmarket
    curl --retry 30 --retry-connrefused --retry-delay 2 -fsS http://127.0.0.1:18080/api/v1/health
    curl -fsS -o /dev/null http://127.0.0.1:18081/
    curl -fsS -o /dev/null http://127.0.0.1:18082/

健康检查失败时查看 sudo journalctl -u campusmarket -n 100 --no-pager，执行下方应用回滚。管理端本机访问检查不验证公网访问控制，保留已有 ACL。

## 应用回滚

    set -e
    old=$(readlink -f /opt/campusmarket/previous-202269f)
    test -f "$old/backend/app.jar"
    grep -F 'Source: 300825b3d1f1d358a9eb3fdde546d486180d67e8' "$old/BUILD-INFO.txt"
    next=/opt/campusmarket/current.rollback-202269f
    sudo test ! -e "$next"
    sudo test ! -L "$next"
    sudo ln -s "$old" "$next"
    sudo mv -Tf "$next" /opt/campusmarket/current
    sudo systemctl restart campusmarket
    sudo systemctl is-active campusmarket
    curl --retry 30 --retry-connrefused --retry-delay 2 -fsS http://127.0.0.1:18080/api/v1/health
    curl -fsS -o /dev/null http://127.0.0.1:18081/
    curl -fsS -o /dev/null http://127.0.0.1:18082/

本次无数据库迁移，不执行初始化 SQL。不要自动恢复数据库或覆盖上传目录。
