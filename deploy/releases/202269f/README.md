# 202269f 部署材料

源码基线 `202269f65d13cf211b904d994890685aec3b5f1a`。

- [课程完整部署包](course/README.md) 包含空库初始化、Compose 和本机运行说明。
- [云端增量更新包](cloud/README.md) 用于从已部署的 300825b 更新，保留数据库、密钥和上传目录。
- 云端数据库说明见 [DATABASE-COMPATIBILITY.md](cloud/DATABASE-COMPATIBILITY.md)。

各目录的 `.tar.gz` 与同名 `.sha256` 配套使用。先校验压缩包，再解压并按包内说明操作。课程包的验证范围见 [VALIDATION.md](course/VALIDATION.md)。
