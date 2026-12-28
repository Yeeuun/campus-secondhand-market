# M09 信誉分

维护 0～120 的信誉分计分规则与 credit_score_log；同步接收 M06 的评价事件，支持生效举报扣分、管理员隐藏恶意评价后的历史重算和个人流水查询。

模块分层：controller → service → repository，dto/entity 为 API 与流水对象。账号及审计/裁决通过 CreditAccountPort、CreditGovernancePort 对接归属模块，不直接访问 user、report、audit_log；隔离测试使用仅位于 test 目录的夹具适配。

规则、REST、事务/去重语义、数据库迁移、历史回填、前端组件与测试说明见 [M09_CREDIT.md](../../../../../../../docs/M09_CREDIT.md)。
