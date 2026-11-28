https://chatgpt.com/share/6b09373d-f8a8-83ec-9d7a-9075cdd32a66


org 数据库 · public 模式
核心组织模型
表名	用途
t_org	组织主表
t_org_relation	组织闭包关系表


组织变更管理
表名	用途
t_org_change_batch	组织变更批次
t_org_change_relation	合并拆分映射
t_org_change_log	组织变更日志


人员与负责人
表名	用途
t_user_org	人员组织任职关系
t_org_leader	组织负责人任职历史


历史版本
表名	用途
t_org_version	组织版本主表
t_org_version_detail	组织版本快照


函数
- fn_org_after_insert()：新增组织时维护闭包关系
- fn_move_org()：组织移动时维护闭包关系