# org 库说明 · 组织架构与用户主数据

> 库：`10.8.54.24:5432/org`（PostgreSQL 17.2，schema 仅 `public`）
> 账号：`postgres / root`（配置见 `backend/single-device-note/src/main/resources/application-deploy.yml` 的 `spring.datasource.dynamic.datasource.org`）
> 定位：**只存组织架构 + 用户/任职**，不承载业务数据。业务库通过 `org_code` / `user_id` 跨库关联（不建跨库外键）。
> 脚本来源：`backend/db/org/查询/*.sql`（设计稿）、`backend/db/org/org.sql`（整库导出）。
> 整理时间：2026-11-28

---

## 一、表清单与状态

| # | 表名 | 用途 | 库中是否存在 | 行数 |
|---|------|------|-------------|------|
| 1 | `t_org` | 组织主表（树节点） | ✅ | 122 |
| 2 | `t_org_relation` | 组织闭包关系表（祖先-后代） | ✅ | 400 |
| 3 | `t_user` | 用户主表（工号即主键） | ✅ | 2765 |
| 4 | `t_user_org` | 人员-组织任职关系 | ✅ | 3093 |
| 5 | `t_org_change_batch` | 组织变更批次（单据头） | ✅ | 0 |
| 6 | `t_org_change_relation` | 合并/拆分/替换映射（单据行） | ✅ | 0 |
| 7 | `matrix` | 未知用途，空表 | ⚠️ 待确认 | 0 |
| 8 | `t_org_leader` | 组织负责人任职历史 | ❌ 未建 | — |
| 9 | `t_org_version` | 组织架构版本主表 | ❌ 未建 | — |
| 10 | `t_org_version_detail` | 组织架构版本快照 | ❌ 未建 | — |
| 11 | `t_org_change_log` | 组织变更日志（仅在设计稿提及） | ❌ 未建 | — |

已建函数：`rebuild_org_relation()`（全量重建闭包表）。
未建函数：`fn_org_after_insert()`、`fn_move_org()`（设计稿提及的触发器函数，库中不存在任何触发器）。

---

## 二、核心模型

三张实体表 + 一张闭包表，四者构成完整的树 + 人模型：

```
t_org ──parent_org_code──▶ t_org          (自引用，根节点 parent 为 NULL)
  │
  ├─ t_org_relation (ancestor, descendant, distance)   -- 闭包表，distance=0 自身
  │
  └─ t_user_org (user_id, org_code, is_primary)        -- 任职关系，可一人多岗
         │
         └─ t_user (user_id, pwd, user_name)           -- 账号
```

要点：

1. **`org_code` / `user_id` 是业务主键**，均为 `varchar`，没有自增 id。编码规则：`org_code` 按层级拼接（4→13 位），`user_id` 固定 6 位工号。
2. **`t_org_relation` 是派生数据**，可由 `t_org` 递归全量重建，视为缓存/索引，不是真相源。
3. **`t_user_org.id` 是复合语义主键**，值为 `user_id || '|' || org_code`，由应用层生成（库中 3093/3093 全部符合此规则），不是自增。
4. **一人多岗**：`uk_user_primary_org` 是**部分唯一索引**（`WHERE is_primary AND end_time IS NULL`），保证"同一人当前只能有一个主组织"，但允许多条非主组织任职同时有效。
5. **任职是时间区间模型**：`end_time IS NULL` 表示在任；离职/调岗 = 回填 `end_time`，不物理删除。

---

## 三、字段字典

### 3.1 t_org 组织主表

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| `org_code` | varchar(30) | PK | 组织编码，创建后永久唯一，**不允许重复使用**（撤销后也不复用） |
| `org_name` | varchar(100) | NOT NULL | 组织名称 |
| `org_full_name` | varchar(500) | NOT NULL | 完整路径，用 `/` 拼接（如 `陕西金泰化学科技集团有限公司/金泰化学本部/采购供应部`） |
| `parent_org_code` | varchar(30) | FK→self, ON DELETE RESTRICT | 直接上级；根节点为 NULL |
| `org_type` | smallint | CHECK IN (1,2,3,4) | 1公司 2部门 3小组（4 已放开但无数据，含义未定义） |
| `org_status` | smallint | CHECK IN (1,2,3), 默认 1 | 1正常 2停用 3已撤销 |
| `sort_no` | integer | 默认 0 | 同级排序 |
| `remark` | varchar(1000) | | |
| `create_time` / `update_time` | timestamp | 默认 CURRENT_TIMESTAMP | `update_time` 由 `trg_touch_update_time` 触发器自动刷新，应用层不用再写 |

### 3.2 t_org_relation 组织闭包表

| 字段 | 类型 | 说明 |
|------|------|------|
| `ancestor_code` | varchar(30) | 祖先，FK→t_org，PK 之一 |
| `descendant_code` | varchar(30) | 后代，FK→t_org，PK 之一 |
| `distance` | integer | 层级距离，0=自身，1=直接下级，2=跨两级 |
| `create_time` | timestamp | |

约束 `chk_org_relation_self`：`distance=0` 必须自身，`>0` 必须不同。

### 3.3 t_user 用户主表

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| `user_id` | varchar(30) | PK | 用户唯一工号（6 位） |
| `pwd` | varchar(255) | NOT NULL, `length(trim)>0` | 密码哈希，**禁止明文**。库中全部为 BCrypt `$2a$10$` |
| `user_name` | varchar(100) | NOT NULL, `length(trim)>0` | 姓名 |
| `mobile` | varchar(30) | 有普通索引（非唯一） | 手机号 |
| `user_status` | smallint | CHECK IN (1,2,3), 默认 1 | 1正常 2禁用 3锁定 |
| `pwd_update_time` | timestamp | | 密码修改时间 |
| `last_login_time` | timestamp | | 最后登录时间 |
| `create_by` / `update_by` | varchar(30) | | **存 `t_user_org.id`**，不是 user_id —— 因为创建人可能调岗，只存 user_id 会丢失"当时在哪个部门" |
| `create_time` / `update_time` | timestamp | 默认 CURRENT_TIMESTAMP | `update_time` 由触发器自动刷新 |
| `remark` | varchar(500) | | |

### 3.4 t_user_org 人员组织任职表

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| `id` | varchar(50) | PK | 应用层生成：`user_id\|org_code` |
| `user_id` | varchar(30) | FK→`t_user.user_id`，ON DELETE RESTRICT | 人员编码，必须是已存在的工号 |
| `org_code` | varchar(30) | FK→t_org | 组织编码 |
| `is_primary` | boolean | 默认 true | 是否主组织 |
| `employment_type` | smallint | CHECK IN (1,2,3,4), 默认 1 | 1正式 2兼职 3借调 4临时 |
| `start_time` | timestamp | NOT NULL | 任职开始 |
| `end_time` | timestamp | NULL，CHECK `end_time > start_time` | 在任为 NULL |
| `create_time` | timestamp | | |
| `remark` | varchar(500) | | |

**「必须有主职」由谁保证**：`uk_user_primary_org` 只禁止"多于一条"，管不了"一条都没有"。缺的另一半由约束触发器 `trg_user_need_primary_org` 承担 —— 事务**提交时**若某人仍有在任任职却无在任主职，直接拒绝提交。详见第九节。

### 3.5 t_org_change_batch 变更批次

| 字段 | 类型 | 说明 |
|------|------|------|
| `batch_no` | varchar(50) PK | 批次号 |
| `change_type` | varchar(30) | CHECK IN `CREATE/RENAME/MOVE/MERGE/SPLIT/CANCEL` |
| `change_title` | varchar(200) | 如"2024年Q1营销部门合并" |
| `batch_status` | varchar(20) | 默认 `DRAFT`；`DRAFT → APPROVED → EXECUTED`，任意阶段可 `CANCELLED` |
| `execute_user_id` | varchar(30) | 变更执行人 |
| `effective_time` | timestamp NOT NULL | 生效时间 |
| `execute_time` | timestamp | 实际执行时间 |
| `remark` | varchar(1000) | |

### 3.6 t_org_change_relation 变更映射

| 字段 | 类型 | 说明 |
|------|------|------|
| `id` | bigint | IDENTITY 自增（库中唯一用自增的表） |
| `batch_no` | varchar(50) | FK→t_org_change_batch |
| `source_org_code` | varchar(30) | FK→t_org，原部门 |
| `target_org_code` | varchar(30) | FK→t_org，目标部门 |
| `relation_type` | smallint | CHECK IN (1,2,3)：1 MERGE 2 SPLIT 3 REPLACE |
| 约束 | | `source <> target` |

### 3.7 matrix（待确认）

`id smallint PK` / `matrix_name varchar(255)` / `fields varchar(255)`，空表，无注释、无外键、无索引。疑似早期"权限矩阵/表单字段配置"草稿，**建议确认后要么补语义要么删掉**。

---

## 四、枚举字典（统一口径）

| 域 | 字段 | 值 |
|----|------|-----|
| 组织类型 | `t_org.org_type` | 1 公司 · 2 部门 · 3 小组 · (4 已放开未定义) |
| 组织状态 | `t_org.org_status` | 1 正常 · 2 停用 · 3 已撤销 |
| 账号状态 | `t_user.user_status` | 1 正常 · 2 禁用 · 3 锁定 |
| 任职类型 | `t_user_org.employment_type` | 1 正式 · 2 兼职 · 3 借调 · 4 临时 |
| 变更类型 | `t_org_change_batch.change_type` | CREATE · RENAME · MOVE · MERGE · SPLIT · CANCEL |
| 变更状态 | `t_org_change_batch.batch_status` | DRAFT · APPROVED · EXECUTED · CANCELLED |
| 变更关系 | `t_org_change_relation.relation_type` | 1 MERGE · 2 SPLIT · 3 REPLACE |

---

## 五、约束与索引（完整性要点）

**唯一性/排他**

- `t_org_pkey(org_code)`、`t_user_pkey(user_id)`、`t_user_org_pkey(id)`、`pk_org_relation(ancestor_code, descendant_code)`
- `uk_user_primary_org ON t_user_org(user_id) WHERE is_primary AND end_time IS NULL` ← 主组织唯一靠它，**不要改成普通唯一索引**
- `t_org_change_relation` 的 `id` 是 `GENERATED ALWAYS AS IDENTITY`（注意：是 ALWAYS，插入时不能显式给 id）

**外键现状**

| 关系 | 状态 |
|------|------|
| `t_org.parent_org_code → t_org.org_code` | ✅ ON DELETE RESTRICT |
| `t_org_relation.ancestor/descendant → t_org` | ✅ ON DELETE RESTRICT |
| `t_user_org.org_code → t_org.org_code` | ✅ |
| `t_user_org.user_id → t_user.user_id` | ✅ ON DELETE RESTRICT，**不可延迟（插入即校验）** |

**查询索引**

- 树：`idx_org_parent`、`idx_org_type_status`、`idx_org_status`、`idx_org_name`
- 闭包：`idx_org_relation_descendant`、`idx_org_relation_ancestor_distance`
- 人员：`idx_user_org_org(org_code, end_time)`、`idx_user_org_user(user_id, start_time DESC)`、`idx_user_mobile`、`idx_user_name`、`idx_user_status`

**触发器**：

| 触发器 | 表 | 时机 | 作用 |
|--------|----|------|------|
| `trg_touch_update_time` | `t_org`、`t_user` | `BEFORE UPDATE FOR EACH ROW` | 刷新 `update_time` |
| `trg_user_need_primary_org` | `t_user_org` | `AFTER INSERT/UPDATE/DELETE`，`DEFERRABLE INITIALLY DEFERRED` | 有在任任职者必须有在任主职 |

闭包表 `t_org_relation` 仍不会自动维护，需手动调 `rebuild_org_relation()`。

---

## 六、当前数据现状

| 指标 | 数值 | 备注 |
|------|------|------|
| 组织总数 | 122 | 根 1 + 二级 5 + 三级 75 + 四级 41 |
| 根组织 | `1030` 陕西金泰化学科技集团有限公司 | `org_full_name` 带外部前缀 `陕西投资集团有限公司/...`（该父级不在表内） |
| 二级单位（公司） | 5 | 本部 / 神木氯碱 / 神木电石 / 运营服务 / 氯碱化工 |
| 公司节点（type=1） | 7 | 含 1 停用（君能清洁能源）、1 已撤销（运营服务） |
| 部门/小组 | 85 / 30 | |
| 叶子组织 | 109 | |
| 无人组织 | 40 | 含全部公司节点（人员基本挂在部门上） |
| 用户总数 | 2921 | 全部 `user_status=1`；11:26 采样时为 2765，说明**数据仍在导入**，以最新查询为准 |
| 任职记录 | 3093 | 主组织 2920 + 非主 173 |
| 多岗人数 | 156 | 同时在 ≥2 个组织任职 |
| 已结束任职 | 0 | 种子数据无离职 |
| 孤立用户 / 主组织异常 / 悬空引用 | 0 / **1（存量）** / 0 | 工号 `033922` 郭一鸣 3 条任职全非主职；新写入已被 `trg_user_need_primary_org` 拦住，存量需人工指定主职（见 9.2） |
| 闭包表完整性 | 400 / 400 | 与递归应有行数完全一致 |
| 密码 | 2921 条全部 BCrypt `$2a$10$` | |
| `mobile` | 2921 条全为 8 位数字（如 `19811128`） | ⚠️ **是生日不是手机号**，种子数据特征 |
| `create_by` / `update_by` | 全空 | |
| 建表时间 | 全部 `2026-11-28 10:28:48` | 一次性导入 |

---

## 七、库与设计稿的差异（需要你定夺）

| # | 差异 | 影响 |
|---|------|------|
| 1 | `t_org_leader`、`t_org_version`、`t_org_version_detail`、`t_org_change_log` 四张表未建 | 负责人、版本快照、变更日志这三块功能暂时没有落点 |
| 2 | ~~`t_user_org.user_id` 外键缺失~~ → 已补 `fk_user_org_user`（2026-11-28 下午） | 已无风险；但不可延迟，导入必须先 `t_user` 后 `t_user_org` |
| 3 | `chk_org_type` 库中放开了 4，脚本是 1-3；`t_org_version_detail` 也校验 1-4 | 第 4 类是什么没定义，建议要么补齐语义要么收回 1-3 |
| 4 | 变更单据 `change_type` / `batch_status` 用 varchar + CHECK | 与 `docs/数据库设计规范.md`（状态/类型列一律 smallint）不一致；单据类可解释为例外，但需明确 |
| 5 | 闭包表无触发器，只有手动 `rebuild_org_relation()` | 组织增删改后如不重建，`t_org_relation` 会失真；这是后续实现的**核心一致性风险** |
| 6 | `matrix` 表空且无注释 | 用途不明 |
| 7 | `org` 数据源只配在 `application-deploy.yml`，`application-dev.yml` 里没有 | 本地 dev 跑不起来，需补一段 |

---

## 八、后续实现的落点建议

**后端**（`backend/single-device-note`，包 `com.smlj.singledevice_note`）

- 控制器：新建 `logic/controller/COrg.java`，`@RequestMapping("/org")`，与 `CCbsBiz` 平级；`CUserOrg.java` 目前是空壳（`@RequestMapping("/x")`），可废弃或改作它用。
- DAO：`logic/o/vo/table/dao/TOrgDao.java` + `resources/xmlMapper/TOrgDao.xml`，与现有 `TCbs*Dao` 同构。
- 跨库：DAO 上 `@DS("org")`。
  ⚠️ **`@DS` 与 `@Transactional` 同时使用时切换会失效**（本项目既有坑），跨库写操作不要指望单事务，改为"先写 org 库、再重建闭包"的分步提交。
- 分页沿用项目既有口径：入参 `pageNo/pageSize`（默认 14，上限 200），出参 `{rows,total,pageNo,pageSize}`。
- 空集返回注意 `spring.jackson.default-property-inclusion: NON_EMPTY` 会把空数组字段整个吞掉。

**建议的接口草案**

> 已实现（2026-11-28）：
>
> - `GET /x/org/children?org_code=&is_direct_children=` —— `is_direct_children` 默认 `true`（直系下级），`false` 时返回以该组织为根的全部后代；走 `t_org_relation` 一次 join，不做递归，按 `distance` 分层 + 层内 `sort_no` 排序（父节点必在子节点前）。
> - `GET /x/org/users?org_code=&is_direct=&is_need_history=` —— 某组织的人员列表。`is_direct` 默认 `true` = 只要挂在本组织的人（不含子部门/孙部门），`false` = 本组织 + 全部下级组织（`t_org_relation` 展开）；`is_need_history` 默认 `true` = 含历史任职，`false` = 只要在任（`end_time is null`）。一条记录 = 一条任职（`uoId` = `t_user_org.id`），兼岗的人在多个组织下各出现一次；直系模式主职在前，展开模式先按 `distance`/`sort_no`/`org_code` 分桶让同部门的人聚在一起。
>
> 代码：`org/o/{TOrg,TUserOrg}` + `org/dao/OrgDao` + `xmlMapper/OrgDao.xml` + `org/service/OrgService`，入口 `logic/controller/CUserOrg`。

| 分组 | 接口 | 说明 |
|------|------|------|
| 组织 | `GET /x/org/children` ✅ | 子组织列表，见上 |
| 组织 | `POST /org/tree` | 全树（可按 `org_status`、`org_type`、关键字过滤），一次返回供前端建树 |
| 组织 | `POST /org/page` | 平铺列表分页（管理页用） |
| 组织 | `POST /org/save` | 新增/编辑；新增时校验 `org_code` 不复用、自动生成 `org_full_name` |
| 组织 | `POST /org/move` | 调整上级；需防环（`t_org_relation` 判断目标不是自己的后代），完成后重建闭包 |
| 组织 | `POST /org/disable` / `/org/revoke` | 停用/撤销；撤销前校验无在职人员、无下级 |
| 组织 | `POST /org/relation/rebuild` | 手动重建闭包（运维口） |
| 用户 | `GET /x/org/users` ✅ | 某组织人员，`is_direct` / `is_need_history` 可选，见上 |
| 用户 | `POST /org/user/page` | 工号/姓名/状态/组织（含子部门）筛选，分页 |
| 用户 | `POST /org/user/save` | 新增/编辑；`pwd` 走 BCrypt，禁止回传明文 |
| 用户 | `POST /org/user/resetPwd` | 重置密码，写 `pwd_update_time` |
| 用户 | `POST /org/user/status` | 启用/禁用/锁定 |
| 任职 | `POST /org/userorg/list` | 某人的全部任职（含历史） |
| 任职 | `POST /org/userorg/transfer` | 调岗：结束旧任职 + 新增新任职（同事务内两步，主组织同步切换） |
| 任职 | `POST /org/userorg/add` / `/end` | 兼岗新增 / 结束任职 |

**查询口径约定**

- "某组织的人" = 默认 `t_user_org.org_code = ?`，只含本组织；含下级由 `is_direct=false` 走 `t_org_relation` 展开（`distance >= 0`，自身也在内）。
- ⚠️ `endTime` 为 null（在任）时，`NON_EMPTY` 会把这个字段整个吞掉，前端判在任用 `!row.endTime`。
- "某组织及其所有下级的人" = `t_org_relation` 里 `ancestor_code = ?` 取 `descendant_code`，再关联 `t_user_org`，而不是应用层递归。
- "当前在任" = `t_user_org.end_time IS NULL`；查历史必须显式放开。
- 组织树默认排除 `org_status <> 1`，除非管理页显式要求。
- ⚠️ 空结果会被 Jackson 吞掉字段：全局 `default-property-inclusion: NON_EMPTY`，所以叶子组织查子级时响应里**没有 `data` 字段**（只有 `code/message`）。前端一律按 `res.data ?? []` 处理，别写 `res.data.length`。

---

## 九、数据库侧自动维护的两条不变量

### 9.1 `update_time` 自动刷新

**结论：走数据库触发器，应用层不再写。**

理由：

- PostgreSQL 没有 MySQL 的 `ON UPDATE CURRENT_TIMESTAMP`，唯一等价物是 `BEFORE UPDATE` 触发器 —— 直接改 `NEW.update_time` 再 `RETURN NEW`，不产生第二条 UPDATE、不会递归。
- 应用层写要求**每条 UPDATE 都记得加**，漏一条就是永久脏数据，事后无法还原。
- 触发器覆盖**所有写入路径**：应用、DBA 手工修数、导入脚本、以后新增的服务，不依赖谁守规矩。
- 现状是"各自实现"：`NavDao.xml`、`TCbsContractorQualDao.xml`、`TCbsEnterpriseDao.xml`、`TFileInfoDao.xml` 各写各的 `update_time = now()`，正是容易漏的形态。

落地（脚本 `backend/db/org/查询/8 更新时间自动维护.sql`，**已在 org 库执行并验证**）：

| 对象 | 内容 |
|------|------|
| `public.fn_touch_update_time()` | `NEW.update_time := CURRENT_TIMESTAMP; RETURN NEW;` |
| `trg_touch_update_time`（每表一个） | `BEFORE UPDATE ... FOR EACH ROW` |
| 覆盖范围 | 脚本遍历 `information_schema`，自动给 schema 内所有含 `update_time` 的表挂触发器；新表加列后重跑脚本即可 |

org 库已挂：`public.t_org`、`public.t_user`（本库仅这两张表有该列）。验证结果：同一事务内更新两表，`update_time` 同步刷新为事务时间，回滚后数据原样复原。

**五个注意点**

1. **事务时间而非逐行时间**：用 `CURRENT_TIMESTAMP`（事务开始时刻），同一事务内多行得到同一时间，便于按批次追溯；要真实逐行落库时刻就换 `clock_timestamp()`。
2. **回灌历史数据要保留原值**：迁移会话先 `ALTER TABLE ... DISABLE TRIGGER trg_touch_update_time`，导完启用；或超级用户 `SET session_replication_role = replica;`。否则历史时间会被刷成导入时间。
3. **应用层别再写 `update_time`**：触发器会无条件覆盖，传了也不生效，留着只会造成"以为自己在控制"的误解。
4. **时区**：两库会话 `TimeZone` 均为 `Asia/Shanghai`，`localtimestamp` 与 `now()` 一致，列是 `timestamp without time zone` 不会差 8 小时。但换服务器/换连接池时仍需确认会话时区，否则会整体偏移。
5. **只覆盖 `public`**：脚本里写死 `c.table_schema = 'public'`，跨 schema 时改这一段。

**是否推广到主库**：`device-note` 还有 9 张表带 `update_time`（`cbs.t_contractor_qual`、`cbs.t_enterprise`、`file.t_file`、`jobvalue` 5 张、`nav.plant`），同一个函数 + 把 schema 条件放开即可复用。**尚未执行**，等你确认后再动。

### 9.2 有且仅有一条在任主职

`uk_user_primary_org` 管"不多于一条"，`trg_user_need_primary_org` 管"不少于一条"，合起来才是完整约束。

**为什么必须是延迟约束触发器**

- 唯一索引只能禁止重复，表达不了"至少存在一条"；PG 没有 `ASSERTION`，`CHECK` 不允许子查询 —— 索引方案在本命题上无解。
- 调岗 = 结束旧任职 + 插入新任职，事务中间态必然"没有主职"。普通 `AFTER` 行触发器会在第一步就报错，把合法业务挡死；`CONSTRAINT TRIGGER ... DEFERRABLE INITIALLY DEFERRED` 把校验推迟到 `COMMIT`，中间态不判，结束时才判。

**放行规则**（避免误伤正常场景）

| 场景 | 是否放行 | 原因 |
|------|---------|------|
| `t_user` 里查不到该 user_id | 放行 | 删人、或导入时先建任职后建用户 |
| 该用户已无任何 `end_time IS NULL` 的任职 | 放行 | 整体离职/停用，本就不该有主职 |
| 仍有在任任职且有一条 `is_primary` 在任 | 放行 | 正常态 |
| 仍有在任任职但无在任主职 | **拒绝** | 报 `check_violation`，提示用户工号 |

**已验证的五个场景**（均在事务内验证后回滚）

| 操作 | 结果 |
|------|------|
| 把某人唯一在任任职改成非主职 | 拒绝 ✔ |
| 调岗：结束旧任职 + 插入新主职（同一事务） | 通过 ✔ |
| 整体离职：结束某人全部任职 | 通过 ✔ |
| 给无主职用户再加一条非主职 | 拒绝 ✔ |
| 删除多岗用户的唯一主职（其余任职仍在） | 拒绝 ✔ |

**存量问题**：工号 `033922` 郭一鸣 3 条任职（销售部 / 烧碱分厂 / 营销管理部）全部非主职，需人工指定一条为主职，语句见 `9 人员必须有在任主职.sql` 附二。触发器只拦新写入，不会自动改存量。

**注意**：这个约束依赖"改动与校验在同一事务内提交"。本项目 `@DS` + `@Transactional` 会失效，若调岗被拆成两个独立事务提交（先结束旧职、再插新职），第一个事务收尾时就会被拒 —— 这是预期内的强制，接口层面必须保证调岗是单事务或单条 SQL。

### 9.3 任职必须指向真实存在的人

`fk_user_org_user`：`t_user_org.user_id → t_user.user_id`，`ON DELETE RESTRICT`、`ON UPDATE NO ACTION`，**不可延迟（`condeferrable=false`），插入/更新那一刻就校验**，存量数据已校验通过（`convalidated=true`，0 条孤儿）。

实测行为：

| 操作 | 结果 |
|------|------|
| 插一条 `user_id='999999'` 的任职（该工号不存在） | 拒绝：违反外键 `fk_user_org_user` ✔ |
| 删除有任职记录的用户（如 `001010`） | 拒绝：`t_user` 上的删除违反 `t_user_org` 的外键 ✔ |

因此三条实现约束：

1. **导入顺序必须 `t_user` → `t_user_org`**。外键不可延迟，反过来插会当场失败。
2. **删人必须先处理任职**：要么先删/结束其任职，要么改用软删（`user_status=2/3`）。`ON DELETE RESTRICT` 意味着库里永远不存在"有任职的孤儿用户被删掉"。
3. **调岗、兼岗不受影响**：改的是 `org_code` / `is_primary` / `end_time`，`user_id` 不变。只有"换人"（把某条任职改挂到另一个工号）才会触碰外键。

若要支持"同一事务内先插任职后插用户"或整表清空重建，需要改成 `DEFERRABLE INITIALLY DEFERRED`，且删除动作只能用 `NO ACTION`（`RESTRICT` 本身不可延迟）：

```sql
ALTER TABLE public.t_user_org DROP CONSTRAINT fk_user_org_user;
ALTER TABLE public.t_user_org
    ADD CONSTRAINT fk_user_org_user FOREIGN KEY (user_id)
    REFERENCES public.t_user(user_id) ON DELETE NO ACTION
    DEFERRABLE INITIALLY DEFERRED;
```

## 十、待你确认的问题

1. 四张未建表（负责人 / 版本 / 变更日志）**这次要不要一起建**？还是先把 `t_org + t_user + t_user_org` 三张做透？
2. 闭包表维护走 **"改完就调 `rebuild_org_relation()` 全量重建"**（简单、122 节点毫秒级），还是写增量维护？前者够用，建议先这样。
3. `matrix` 表留还是删？
4. `t_user.mobile` 现在是生日占位——**真实手机号有没有来源**？这直接影响后面短信/提醒类功能。
5. `org` 库的账号和现有 `cght.t_user`（合同台账）、`cbs` 账号域是什么关系：**统一登录**还是各自独立？org 是否只做人员主数据、权限仍留在业务库？
6. `org_type=4` 代表什么？收回 1-3 还是补齐定义？
