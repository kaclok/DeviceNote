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

已建函数：`rebuild_org_relation()`（全量重建闭包表）、`py_initial(text)`（姓名拼音首字母，A~Z / 非汉字 `#`，脚本 `backend/db/org/查询/14 姓名拼音首字母函数.sql`，人员列表左侧字母索引栏用）、`org_full_name_from_company(text)`（组织全称：从所属公司起拼，脚本 `backend/db/org/查询/15 组织全称函数（从所属公司起）.sql`，`org_full_name` 的唯一口径）。
未建函数：`fn_org_after_insert()`、`fn_move_org()`（设计稿提及的触发器函数，库中不存在任何触发器）。

> `py_initial` 的原理与坑：GBK 一级汉字本身按拼音排列，取第一个字的 GBK 双字节值落区间即可（与 MySQL 那套 `CONVERT(... GBK)` 同源）。库里有一条姓名带零宽空格的（`\u200b周文成`），任何转不了 GBK 的字符都会让 `convert_to` 抛异常，所以函数里用 `BEGIN...EXCEPTION` 兜住返回 `#`，并把零宽字符先 `ltrim` 掉 —— 否则一条脏数据能把整页查询打挂。
> 排序建议配 `collate "zh-x-icu"`（本实例有该 ICU 排序规则，`\u200b` 也不影响），即拼音序；默认 `en_US.UTF-8` 排中文是按码位，不是拼音。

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

1. **`org_code` / `user_id` 是业务主键**，均为 `varchar`，没有自增 id。编码规则：`org_code` 按层级拼接（4→28 位：根 4 位 + 每级 3 位，最多 9 层），`user_id` 固定 6 位工号。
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
| `org_full_name` | varchar(500) | NOT NULL | 组织全称，**从所属公司（`org_type=1`）起**用 `/` 拼到当前组织（如 `陕西金泰化学神木电石有限公司/生产技术部/电石三分厂`）；公司节点只有自己的名字。口径唯一 = 库函数 `org_full_name_from_company(org_code)`，后端新建/更名/移动/合并/拆分都调它重算 |
| `parent_org_code` | varchar(30) | FK→self, ON DELETE RESTRICT | 直接上级；根节点为 NULL |
| `org_type` | smallint | CHECK IN (1,2,3,4)（库内仍留 3/4，业务只用 1/2） | 1公司 2部门；原「3 小组」已并入部门，现无数据 |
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
| 组织类型 | `t_org.org_type` | 1 公司 · 2 部门（原 3 小组已并入部门；库 CHECK 仍留 3/4，代码只认 1/2） |
| 组织状态 | `t_org.org_status` | 1 正常 · 2 停用 · 3 已撤销 |
| 账号状态 | `t_user.user_status` | 1 正常 · 2 禁用 · 3 锁定 |
| 任职类型 | `t_user_org.employment_type` | 1 正式 · 2 兼职 · 3 借调 · 4 临时 |
| 变更类型 | `t_org_change_batch.change_type` | CREATE · RENAME · MOVE · MERGE · SPLIT · CANCEL |
| 变更状态 | `t_org_change_batch.batch_status` | DRAFT · APPROVED · EXECUTED · CANCELLED |
| 变更关系 | `t_org_change_relation.relation_type` | 1 MERGE · 2 SPLIT · 3 REPLACE |

---

## 五、约束与索引（完整性要点）

**唯一性/排他**（⚠️ 2026-11-28 15:5x 复核，与最初建档时已不同，见下方“现状偏差”）

- `t_org_pkey(org_code)`、`t_user_pkey(user_id)`、`pk_org_relation(ancestor_code, descendant_code)`
- `t_org_change_relation` 的 `id` 是 `GENERATED ALWAYS AS IDENTITY`（注意：是 ALWAYS，插入时不能显式给 id）

**外键现状**

| 关系 | 状态 |
|------|------|
| `t_org.parent_org_code → t_org.org_code` | ✅ ON DELETE RESTRICT |
| `t_org_relation.ancestor/descendant → t_org` | ✅ ON DELETE RESTRICT |
| `t_user_org.user_id → t_user.user_id` | ✅ ON DELETE RESTRICT，**不可延迟（插入即校验）** |
| `t_user_org.org_code → t_org.org_code` | ❌ **库中不存在** |

**查询索引**

- 树：`idx_org_parent`、`idx_org_type_status`、`idx_org_status`、`idx_org_name`
- 闭包：`pk_org_relation`、`idx_org_relation_descendant`、`idx_org_relation_ancestor_distance`
- 人员：❌ `t_user_org` **当前一条索引都没有**

**触发器**

| 触发器 | 表 | 时机 | 作用 |
|--------|----|------|------|
| `trg_auto_refresh_time` | `t_org`、`t_user` | `BEFORE UPDATE FOR EACH ROW` | 刷新 `update_time`（`fn_auto_refresh_time`，用 jsonb 动态赋值） |

闭包表 `t_org_relation` 仍不会自动维护，需手动调 `rebuild_org_relation()`。

**⚠️ 现状偏差（2026-11-28 15:50 复核，必须知道）**

库被重建过一次，最初装上的约束与触发器有相当一部分不见了，而数据本身是干净的（3093 条任职、`id` 无重复、`id = user_id||'|'||org_code` 全一致、无孤儿）：

| 项目 | 最初 | 现在 |
|------|------|------|
| `t_user_org` 主键 `t_user_org_pkey(id)` | 有 | ❌ 无（无任何索引） |
| `uk_user_primary_org`（在任主职 ≤ 1） | 有 | ❌ 无 |
| `trg_user_need_primary_org`（在任主职 ≥ 1，延迟校验） | 有 | ❌ 无 |
| `t_user_org.org_code → t_org` 外键 | 有 | ❌ 无 |
| `trg_touch_update_time` | 有 | 换成了 `trg_auto_refresh_time`（功能等价） |

后果：**“一人一主职”现在完全没有数据库兜底**，只能靠应用层（`OrgChangeService` 的合并逻辑已按此自校验，见 9.4）。恢复脚本：主键与索引用 `1 组织主表及组织关系表.sql` / `3 人员组织任职关系表.sql` 里的定义，主职唯一用 `9 人员必须有在任主职.sql`（需连 `uk_user_primary_org` 一起建）。**没有你的确认我没有擅自加回**。

---

## 六、当前数据现状

| 指标 | 数值 | 备注 |
|------|------|------|
| 组织总数 | 122 | 根 1 + 二级 5 + 三级 75 + 四级 41 |
| 根组织 | `1030` 陕西金泰化学科技集团有限公司 | `org_full_name` = 自己的名称（12-01 起改为「从所属公司起」口径，不再带表外前缀 `陕西投资集团有限公司`） |
| 二级单位（公司） | 5 | 本部 / 神木氯碱 / 神木电石 / 运营服务 / 氯碱化工 |
| 公司节点（type=1） | 7 | 含 1 停用（君能清洁能源）、1 已撤销（运营服务） |
| 部门节点（type=2） | 115 | 原「小组」已并入部门，无 type=3 数据 |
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
> - `GET /x/org/users?org_code=&is_direct=&is_need_history=&kw=&initial=&pageNo=&pageSize=` —— 某组织的人员列表（**已分页**）。`is_direct` 默认 `true` = 只要挂在本组织的人（不含子部门/孙部门），`false` = 本组织 + 全部下级组织（`t_org_relation` 展开）；`is_need_history` 默认 `true` = 含历史任职，`false` = 只要在任（`end_time is null`）；`kw` 匹配姓名/工号；`initial` 是姓名拼音首字母（A~Z 或 `#`，只接单个合法字符，其它值当不筛），口径 = 库函数 `py_initial`。一条记录 = 一条任职（`uoId` = `t_user_org.id`），兼岗的人在多个组织下各出现一次；直系模式主职在前，展开模式先按 `distance`/`sort_no`/`org_code` 分桶让同部门的人聚在一起，桶内按姓名拼音（`collate "zh-x-icu"`）。出参 `{rows,total,pageNo,pageSize}` —— 不再回吐「有哪些字母」：索引栏是前端固定清单（全部 + 23 个字母），选哪个就传 `initial` 筛哪个，没人也是空列表 + 一句提示，不把字母从栏里抽走。
> - `POST /x/org/user/update` —— **改一条任职**（人员列表行内编辑 / 人员资料「账号信息」页签）：`{uoId, employmentType, startTime, endTime, isPrimary, remark}`。`uoId` = 该行 `t_user_org.id`；`employmentType` 只接受 1 正式 / 2 兼职 / 3 借调 / 4 临时；`startTime` 必填；`endTime` 传 `null` 表示改回「在任」（后端把列显式写成 `null`，所以能把离任撤回）；`isPrimary` 传 `null` = 这一项不动（老前端只提交三项时行为不变）。`remark` 是任职备注，`null` = 不改、**空串 = 清空**（与 `endTime` 的 null = 改回在任语义相反，所以库里单开一条 `updateUserPostRemark` 语句写它，不并进那条五列 update）。五项与库中一致返回 400「提交值与当前一致」，避免无意义写。**主职是「一人一主职」的唯一写入口**：置 `true` 时同一事务内先 `clearOtherPrimary` 把他其它在任主职降为兼职再置本条，返回 `{uoId, isPrimary, demoted}`（`demoted` = 被他这次置主职降级的条数）；`isPrimary=false` 或结束 `isPrimary` 的那条，若同人无其它在任主职则 400（会留下「有任职却无主职」的人，库上已无 `uk_user_primary_org` / `trg_user_need_primary_org` 兜底）；已离任（新 `endTime` 非空）的任职不能置为主职。不写 `t_org_change_batch` —— 人员任职变动不是组织结构变更，混进组织台账会让批次追溯变糊，变更只留日志。
> - `POST /x/org/user/create` —— **新增人员**（人员列表工具栏「+」→ `/home/user-add` 人员资料页）：`{orgCode, userId, userName, mobile, userStatus, userRemark, employmentType, startTime, isPrimary, remark}`。工号在 `t_user` 里不存在时连带建账号（`pwd` 过 `PwdUtil.encrypt` 写初始口令 `123456`；`user_status` 取 `userStatus`（默认 1），`remark` 取 `userRemark`（不传则记「组织架构新增」）），已存在则**沿用原账号**、不覆盖姓名 / 生日 / 状态 / 备注（账号是主数据，不从这个入口改）。判重只看 `t_user_org.id = user_id|org_code`：已存在即 400「用户已存在」（若那条是**已离任的历史任职**，文案补一句「该组织下有历史任职，不能重复添加」—— 历史行同样占着主键 id，想再回来只能清空它的 `end_time`）。`userId` 必须是 6 位数字；`mobile` 是账号表里 HR 口径的 8 位生日（`yyyyMMdd`，不是手机号），填了必须 8 位；`userStatus` 只接 1/2/3；`employmentType` 默认 1；`startTime` 默认当前时间。已停用 / 已撤销的组织拒收新人（与「停用后不接收新下级」同一口径）。主职沿用 `user/update` 的口径：`isPrimary` 不传时按「他还没有主职」推断，传 `true` 且已有在任主职则同一事务里先把旧的降为兼职（返回 `demoted` 条数），传 `false` 而他没有别的在任主职则 400「本次任职必须设为主职」。返回 `{uoId, userId, userName, userCreated, isPrimary, demoted, initPwd?}`（`initPwd` 仅在新建账号时返回）。不写 `t_org_change_batch`。
> - `GET /x/user/get?user_id=` —— **人员资料**（`t_user` 那一行）：工号 / 姓名 / 出生日期 / 账号状态 / 备注 + 创建、更新、最后登录、口令更新时间戳。`pwd` 在服务层置空，不外发。
> - `GET /x/user/exists?user_id=` —— **检测工号是否已有账号**（新增人员页工号框后的「检测」按钮）：不存在是**合法结果**（200 + `{exists:false}`），不要拿 `/x/user/get` 的「账号不存在」失败来判别；存在时返回 `{exists:true, userId, userName, userStatus, postCount}`，`postCount` = 该工号名下任职条数（含历史），用来让人先确认「是这个人」再提交；`user_id` 为空 → 400。只读，不写库、不写变更批次。
> - `POST /x/user/update` —— **改人员资料**：`{userId, userName, mobile, userStatus, remark}`。与 `/x/org/user/update`（改任职）分工明确：这里改「他是谁」，那里改「他挂在哪个部门」。工号是主键不在这里改；四项与库中一致返回 400「提交值与当前一致，没有需要修改的内容」。不写 `t_org_change_batch`。
> - `GET /x/user/orgs?user_id=` —— **该工号的全部任职**（含历史与跨部门兼岗），人员资料页「账号信息」页签的数据源。与人员列表共用 `userOrgSelect` 列口径（含 `orgName` / `orgFullName` / 主职 / 类型 / 起止 / `remark` 任职备注），排序：在任优先 → 主职优先 → 开始时间倒序 → 组织编码。这一页主职 / 任职类型 / 结束时间 / 任职备注可就地改，保存仍走 `POST /x/org/user/update` 逐条提交（带主职 / 离任的整套校验）；所属组织与开始时间在这一页只读。出参没有 `initials`，字母索引栏是前端固定清单。
> - `GET /x/org/childrenPage?org_code=&pageNo=&pageSize=` —— **直系子组织列表（已分页）**，只取 `parent_org_code = org_code` 且未撤销（`org_status <> 3`），按 `sort_no, org_code` 排序。每行多带 `userCount`（**该组织及其全部下级的在任人数**：`t_user_org` 里 `end_time is null` 按 `user_id` 去重，join 闭包表 `t_org_relation` 取子树 —— 公司/部门节点本身基本不直接挂人，只数直系会全是 0；一人多岗跨部门兼职能命中同一祖先，故必须去重而不是数任职条数）。顺序靠**拖拽整行**调整，走 `POST /x/org/sort`（见下），不再行内编辑 `sort_no`；改名连带重算整棵子树 `org_full_name`（批次 `RENAME`），入口在概要行「更名」按钮。出参同 `{rows,total,pageNo,pageSize}`。
> - `GET /x/org/all?is_need_revoked=` —— 全量组织（默认排除已撤销），供前端一次建树；百余个节点，比逐层懒加载快，搜索/展开都在前端本地做。
> - `GET /x/org/get?org_code=` —— 单个组织详情（编辑面板回显），不存在时 `data` 为空。
>
> 变更类接口（2026-11-28 实现，全部 `POST`，一个调用 = 一个事务 = 一个变更批次，返回 `{batchNo, orgCode}`）：
>
> | 接口 | 语义 | 批次 `change_type` | 映射行 |
> |------|------|-------------------|--------|
> | `/x/org/create` | 新建；`org_code` 可不传（服务端按「上级编码 + 3 位序号」生成），传了也必须是同一形态且全表唯一（含已撤销的组织），序号 001~999；`sort_no` 缺省取编码里的序号，`org_full_name` 落库后按库函数 `org_full_name_from_company` 重算（公司节点 = 自己的名字，部门 = 公司/…/本部门）；`orgStatus` 接受 1 正常（默认）/ 2 停用 / 3 已撤销（终态，建好不在树中显示，用于补录历史组织）；`parentOrgCode` 可指向任一正常组织，上级已停用 / 已撤销 / 层级到顶（编码将超 28 位，即超过 9 层）时拒绝 | `CREATE` | 无 |
> | `/x/org/createDefaults` | 新建弹窗的默认值：`{parentOrgCode, parentOrgName, parentOrgFullName, nextOrgCode, nextSortNo}`。与 `create` 共用 `nextSeqOf`（上级状态 / 层级上限 / 序号用尽都在这里判），保证弹窗里看到的就是落库值；弹窗换上级时重取一次，并发下以 create 那次为准 | 无 | 无 |
> | `/x/org/update` | **属性更新：只改 `org_type` / `sort_no` / 备注**（不动名称、不动上级，因此不影响子树全称）。只传要改的字段；一个字段都没变返回 400「提交值与当前一致，没有需要修改的内容」，不会产生空 `SET` 的 SQL，也不记批次；请求里只带 `orgName` 会被拒（提示走 `/x/org/rename`） | `UPDATE` | 无 |
> | `/x/org/rename` | **更名（独立入口）**：只改 `org_name`（必填，且不能与原名相同；同级重名校验范围 `org_status <> 3`），并把整棵子树的 `org_full_name` 按库函数口径重算。前端入口 = 概要行「更名」按钮（只提交 `orgName` 一个字段）。属性变更走 `/x/org/update`，换上级走 `/x/org/move` —— 一个动作一个入口 | `RENAME` | 无 |
> | `/x/org/move` | 调整上级（前端「移动」按钮）：编码不变，只改 `parent_org_code`（`sortNo` 不传则保持原值），重算子树全名并重建闭包。拒绝：目标是自己（「不能把组织挂到自己下面」）、目标是自己的下级（闭包表判环）、目标已撤销、**目标已停用**（与「停用后不接收新下级」同一口径）、目标下同名、上级没变又没给 `sortNo`（「上级没有变化」） | `MOVE` | 无 |
> | `/x/org/merge` | 多个 source 并入 target：下级上挂、在任人员迁移、source 置撤销 | `MERGE` | source→target，`relation_type=1` |
> | `/x/org/split` | 一个 source 拆成 ≥2 个平级新组织，人员按 `userIds` 分配 | `SPLIT` | source→各新组织，`relation_type=2` |
> | `/x/org/revoke` | 撤销：`org_status=3`，不删数据 | `CANCEL` | 无 |
> | `/x/org/disable` | 停用：`org_status=2`，不删数据、不动人员、不级联下级；停用后不能再在其下新建 | `UPDATE` | 无 |
> | `/x/org/enable` | 启用：`org_status` 由 2 恢复为 1 | `UPDATE` | 无 |
| `/x/org/sort` | 拖拽调序：只收「这一页的新顺序」（`parentOrgCode/pageNo/pageSize/orgCodes`），服务端按同一口径切出该页、插回全量序列后把同级 `sort_no` 重写成 `1..n`（只更变化的行）；提交的成员必须与本页完全一致 | `UPDATE` | 无 |
>
> 校验失败统一返回 `code=400` + 中文原因；异常冒泡即整体回滚（含已插入的批次与已创建的组织）。
>
> 代码：`org/o/{TOrg,TUserOrg,TOrgChangeBatch,TOrgChangeRelation,OrgChangeType}` + `org/o/req/*` + `org/dao/OrgDao` + `xmlMapper/OrgDao.xml` + `org/service/{OrgService,OrgChangeService}`，入口 `logic/controller/CUserOrg`。

**前端页面（2026-11-28，仿 cghtz 目录布局）**

入口 `pages/smlj/org/index.html`（`__APP_CONFIG__ = { backend: 'org' }`），代码在 `src/cms/smlj/org/`：

| 路径 | 作用 |
|------|------|
| `main.js` / `App.vue` | 模块入口（ElementPlus + 全局样式 + router），**无登录态**（`/x/**` 未挂 token 拦截器）。⚠️ 这里必须显式引 `element-plus/es/components/message-box/style/css`：`ElMessageBox` 是 JS 直接调用、不经过模板，按需导入插件注入不到样式，不引就是「无定位无宽度的裸 div」（停用/撤销确认框挤在左上角），与 `cghtz/main.js` 同一坑 |
| `router/{Router.js,Index.js}` | 布局路由 `/home`（redirect `/home/info`）+ 三条页签子路由 `/home/users`、`/home/children`、`/home/info` + **四条表单子路由** `/home/create`、`/home/rename`、`/home/move`、`/home/user-add`（`meta.form=true`）；人员资料页内页签也是子路由：新增只有 `/home/user-add/base`（老地址 `/post`、`/account` 都重定向回 base），编辑有 `/home/user-edit/base|post|list`（老 `/account` → list）；`PREFIX = /pages/smlj/org/index.html` |
| `api/ApiX.js` | 接口层：`getAllOrgs` / `getOrg` / `getChildren` / `getChildOrgsPage` / `getOrgUsers` / `getUserProfile` / `getUserPosts` / `getCreateDefaults` / `createOrg` / `updateOrg` / `moveOrg` / `sortOrgs` / `updateUserPost` / `createUserPost` / `updateUserProfile` / `enableOrg` / `disableOrg` / `revokeOrg` |
| `system/SysX.js` | 业务层，统一 `(paras, signal, onBefore, onAfter)` + `isCanceled` 守卫（取消的请求不回调失败分支） |
| `system/OrgStore.js` | **组织数据唯一来源**：`rows/loading/selectedCode/lastTabPath/usersBackToFirst` + `orgTree/currentOrg/parentName` + `loadOrgs/selectOrg/parentOptions/orgForForm/backPath`；三个视图共用一份树，避免各拉一份互不同步。`bindTree()` 由布局层注入 `clearFilter/reveal`（表单页拿不到 OrgTree 的 ref） |
| `system/Dict.js` | `gd.json` 静态字典的唯一查询口（`orgTypeMeta/orgStatusMeta/typeLabel/fmtTime`） |
| `components/OrgTree.vue` | 左侧组织树（纯展示）：本地搜索过滤、**默认收缩** + 搜索框右侧「全部展开」勾选框（取消勾选保持当前展开态）、类型色块（公司/部门）、撤销态删除线；`defineExpose({clearFilter, revealNode})` 供新建后清搜索词 / 展开定位 |
| `views/home.vue` | 布局层：左树 + 当前组织概要 + 页签导航 + `<router-view>`（`<keep-alive :include="['orgUsers','orgChildren','orgInfo']">`，页签切回来不丢页码与搜索词，**表单页不在白名单所以每次都是干净表单**）+ 概要行右侧**唯一控件「操作」下拉**（`新建组织` / `更名` / `移动` ｜ 分隔线 ｜ `停用|启用` ｜ 分隔线 ｜ 红色 `撤销`）。菜单前四项 `router.push('/home/xxx?org=<code>')`，停用/撤销就地弹确认框；`meta.form` 的路由会隐藏页签条并把表单页顶到页签区 |
| `views/users.vue` | 人员列表（服务端分页），含下级组织 / 含历史任职两个开关（默认都开）；工具栏 `+` = **新增人员**（跳子路由 `/home/user-add`，原先是右侧抽屉）；**主职 / 任职类型 / 开始时间 / 结束时间四列行内可编辑**，改完点本行「保存」逐条提交 `/x/org/user/update`（脏检查基线 = 该页拉回来时的值，未改动时保存置灰）；**所属组织列的 tooltip 显示组织全称**（`org_full_name`，单元格内省略）；主职行的结束时间锁定，理由见下 |
| `views/children.vue` | 下级组织（直系子部门分页），**整行拖拽调序**（松手即存，走 `/x/org/sort`，失败重拉本页还原）；部门名称 / 显示顺序都是只读文本 |
| `framework/components/DragSortList.vue` | **公共拖拽排序列表**（原生 HTML5 拖拽，零依赖）：`rows/rowKey/cols/disabled/stickyHead` + `#head`/`#row`/`#empty` 插槽，drop 后 emit `reorder({from,to,rows})`，不持有数据、不改数组 |
| `views/info.vue` | 组织信息（属性编辑），只提交真正变过的字段 |
| `views/orgCreate.vue` | **新建组织表单页**（`/home/create`，原为弹窗）：上级 `el-tree-select`（停用 / 层级到顶置灰）、编码只暴露后 3 位序号、状态三档含「已撤销」、全称实时预览；成功后清搜索词 → 选中新节点 → 拉树 → 展开定位，再回页签 |
| `views/orgRename.vue` | **组织更名表单页**（`/home/rename`，原为弹窗）：只提交 `orgName`，编码只读，全称实时预览；名称没变时按钮置灰 |
| `views/orgMove.vue` | **移动组织表单页**（`/home/move`，原为弹窗）：新上级候选剔除自己与整棵子树、停用/已撤销置灰；根组织深链进来直接退回页签 |
| `views/userForm.vue` | **人员资料页的壳**（`/home/user-add` 新增、`/home/user-edit` 编辑，同一组件，`meta.mode` 区分）：标题行（返回 / 标题 / 副标题）+ 页签（编辑态「基本信息 / 新增任职 / 任职列表」三个，新增态只有一个「基本信息」，**页签本身也是子路由**）+ 子路由容器 + 吸底「取消 / 添加|保存」。表单对象、校验规则、`provide('userFormCtx')` 都在这一个文件里；保存时先跑 `base` 校验器（新增态这一个校验器里含「账号 + 第一条任职」两段表单，见 `userFormBase.vue`），有问题停在 base 让红字露出来；新增走 `/x/org/user/create`、编辑走 `/x/user/update` |
| `views/userFormBase.vue` | 人员资料 · **基本信息**（`/home/user-{add,edit}/base`）：工号 / 姓名 / 出生日期 / 账号状态 / 备注（`t_user`）；新增可填工号，编辑只读；编辑模式底部多一块只读「账号流水」（创建 / 更新 / 最后登录 / 口令更新）。**新增态工号框后面有「检测」按钮**（`GET /x/user/exists`）：不存在 → 橙字「提交时自动建账号」，存在 → 绿字报出姓名 / 账号状态 / 名下任职数，并提示沿用原账号不覆盖；填了姓名且与库里不一致时追加橙字「请核对工号」；工号一改，上次结果立刻作废。**新增态这一页还带一段「任职」**（所属组织只读 = 左侧选中项 / 任职类型 / 开始时间 / 主职 / 任职备注，独立一个 `el-form`，model 是 `postForm`）：新人的第一条任职必须跟账号一起建，由页脚「添加」一次提交，所以不再单独占一个页签 |
| `views/userFormPost.vue` | 人员资料 · **新增任职**（`/home/user-edit/post`，**仅编辑模式**）：给已有的人再挂一条任职 —— 组织自己选（`OrgStore.parentOptions`，停用 / 已撤销置灰）、任职类型 / 开始时间 / 主职 / 任职备注，页签内一个「新增任职」按钮立即提交（复用 `POST /x/org/user/create`：工号已存在则沿用原账号，不覆盖姓名/生日/状态/备注），成功后表单复位 + 重拉任职列表。⚠️ 必须有 `?user=`，没有就整表禁用并说明原因，不给点。新增人员那条任职不走这里（已并进「基本信息」） |
| `views/userFormPosts.vue` | 人员资料 · **任职列表**（`/home/user-edit/list`，仅编辑模式）：该工号**全部**任职（含已离任与跨部门兼岗，在任优先）的可编辑表格（序号 / 所属组织 / 状态 / 主职 / 任职类型 / 开始时间 / 结束时间 / 任职备注）：**主职（开关）/ 任职类型（下拉）/ 结束时间（日期）/ 任职备注（输入）就地可改**，由页脚「保存」与「基本信息」一起按需提交；**当前任职（`end_time` 为空）整行高亮 + 状态列「当前任职」标签**，已离任的行写「已离任」；不列组织编码，同名部门靠「上级公司」小字 + 全路径 tooltip 区分；唯一在任主职的开关点不动，主职行的结束时间锁死 |
| `data/gd.json` | `orgTypes`(1公司/2部门) / `orgStatus`(1正常/2停用/3已撤销) / `employmentTypes` / 分页参数 |
| `styles/org.css` | 全局样式（下拉、树选择面板 teleport 到 body，scoped 命中不到） |
| `styles/pane.scss` | 列表页签公共版式（`.tab-pane` 滚动容器 / 工具栏 / 吸底分页），由两个列表视图 `@use` 引入，规则只此一份 |
| `styles/form-page.scss` | 表单页公共版式（`.form-page` = 标题行 + 可滚动表单体 + 吸底按钮条，`.form-tip` 说明小字），各表单视图与人员资料的两个子视图都 `@use` 引入（**子视图也要引**，否则 `.form-tip` 不换行、说明文字挤在输入框后面）。按钮条里的 `.foot-inner` 宽度锁在表单列（726px），主按钮落在表单右端而不是面板最右下角 —— 面板宽 1200+ 时右对齐会把按钮甩到视线之外，且开发期的 vConsole 悬浮开关（fixed、z-index 10000）正好压在右下角，按钮会被整个盖住 |

页面口径：

- 左侧树数据来自 `/x/org/all`（一次取全量），前端按 `parent_org_code` 建树、`sort_no` 排序；组织变更后重新拉一次即可。
- 人员列表走**服务端分页**，`含下级组织` 开关 → `is_direct`，`含历史任职` 开关 → `is_need_history`（页面默认两者都开，即「本组织 + 全部子孙的在任与历史任职」），关键字 300ms 防抖。关键字框右侧是**圆形放大镜图标按钮**（与 `+` 同一形状，`plain` 主色以示主次），替代原「查询」文字按钮，悬停出 tooltip「查询」；点击等同重新查询 —— 回到第 1 页并滚到顶部（`@click="onFilterChange"`，直接挂 `loadUsers` 会把 MouseEvent 当 `keepScroll` 传进去）。
- 人员列表工具栏的 `+`（圆形图标按钮）：在当前选中组织下新增人员，跳子路由 `/home/user-add` 的人员资料页。这一页**只有一个页签**（账号字段 + 下方一段「任职」），页脚「添加」一次提交账号与第一条任职。工号填完可以点后面的「检测」先问一句：不存在就提示会自动建账号，已存在则报出姓名 / 账号状态 / 名下任职数（`GET /x/user/exists`，不存在也是 200，不是错误）；填的姓名和库里不一致会单独提醒核对工号 —— 建错人再删很麻烦。`所属组织` 只读（要挂到别的部门先在左树选中）；工号 6 位数字；`出生日期` 写进 `t_user.mobile`（HR 口径的 8 位生日 `yyyyMMdd`，不是手机号）；提交前不做本地判重 —— 列表只是分页里的一页，看不到该人的全部任职，判重一律由后端按 `t_user_org.id` 做。组织已停用 / 已撤销时按钮置灰并用 tooltip 说明原因。成功后回第一页并重拉（新人按主职 / 姓名拼音排序，可能落在别的页）；建了账号会提示初始口令，置为主职降级了别人的主职会补一条 info 提示。
- **人员资料页：新增与编辑是同一套页面**（`views/userForm.vue`），差别只有两处 —— 工号在编辑模式只读（账号主键）；**新增态只有「基本信息」一个页签**（任职字段并进这一页，新人不能没有任职），编辑态三个页签（基本信息 / 新增任职 / 任职列表，后者看全部历史且当前任职行高亮）。页签各自是子路由（新增 `/home/user-add/base`、编辑 `/home/user-edit/base|post|list`；老地址新增 `/post`、`/account` → base，编辑 `/account` → list），页签切换用 `router.replace` 并把原始 query（`?org` / `?user`）带上，刷新、转发都能落回某个人的某个页签。表单对象放在壳里、`provide` 给子视图，切页签不丢已填内容（子视图被壳内部 `<keep-alive>` 缓存，各段 `el-form` 的校验器也一直可用）。⚠️ 布局层给表单路由的 `:key` 是「父路由 path + `?user`」：不加 key 时新增与编辑（同一个组件）会复用实例，切到另一个人时数据不重载。
- 人员任职编辑：四列直接可编辑，**逐行保存**（不是整表提交）。前端只拿「这一页拉回来时的值」做脏检查，未改动时保存按钮置灰；后端再挡一次（五项与库一致 → 400），两边都不信对方的判断。失败保留用户输入不重拉，成功后只更新该行基线。
  - `结束时间` 留空 = 在任，清空即可把离任撤回（`endTime: null` 是唯一能把列写回 `null` 的口径）。
  - **主职是 `el-switch`**：打开并保存 = 把这条提为该人的主职，后端在同一事务里把他其它在任主职降为兼职（提交前有确认框说明会改哪一条），因此保存成功后要重拉本页（保持滚动位置）让同页被降级的那条跟着变。已离任的任职开关置灰（历史只留痕）。失败时开关回滚到原值 —— 主职失败原因基本都是「只能有一条」，留着会让人误以为改成功了。
  - **主职行的结束时间锁定**：结束主职 = 这个人没有在任主职。要走就走「先把另一条在任任职设为主职（这条自动降为兼职）→ 再结束」。后端另有两道闸：结束唯一在任主职、取消唯一在任主职都返回 400 并提示先设新主职。
  - 在「只看在任」下把某条设为离任后，列表会重拉一次让它消失，避免留在页面上误导。
- 「任职列表」页签的提交口径：只提交**真改过**的那几条（基线按 `uoId` 存五项快照），置主职那条排最前（后端置主职先降旧的），「主职由开变关、别的没动」的行不提交（会被置主职那条顺手降级，单独提交只会撞 400）；中途失败即停，已成功的基线已回写，重试只发剩下的，并重拉任职（置主职可能已改了别人的行）。
- 组织信息面板：`组织名称`(必填) / `组织编码`(只读) / `上级组织`(**只读**，调上级走概要行「移动」按钮，面板不提供入口) / `显示排序` / `组织类型`(radio 取自 `t_org.org_type` 1公司/2部门) / `备注` / `组织全称`(只读 textarea) / 状态与时间(只读)，按钮：保存修改、重置。
- 保存时只提交**真正改过**的字段（后端 `update` 收到全 null 会报错），一个字段都没变直接提示「没有修改任何内容」，不产生空变更批次。
- 下级组织的顺序 = `sort_no`（同级越小越前）：整行可拖，**松手即保存**，只能在本页内调（跨页要翻页再拖）。前端只提交本页编码顺序，`sort_no` 由服务端按全量序列重排 —— 页面看不到别的页，用页内序号直接写回会跟其它页撞值。
- 作用于「当前组织」的操作全部收在概要行右侧**唯一的一个「操作」下拉**里，头部不再平铺任何按钮 —— 组织名与状态才是这行的主角。菜单顺序：`新建组织` / `更名` / `移动` ｜ ——分隔线—— `停用|启用` ｜ ——分隔线—— `撤销`（危险色）；菜单在 body 上渲染，样式走 `popper-class="org-more-menu"`：
  - **前四项各是一条子路由**（`/home/create`、`/home/rename`、`/home/move`、`/home/user-add`，`meta.form=true`），跳转带 `?org=<code>`：表单页顶替页签区、页签条隐藏，布局层靠 `isFormRoute` 判断。做成路由而不是弹窗/抽屉的理由：刷新不丢、链接可转发、浏览器后退即「取消」、表单再长也有独立滚动区。表单页「返回 / 取消 / 提交成功」统一回 `OrgStore.state.lastTabPath`（布局层记的最后一个页签，默认 `/home/info`）。
  - `新建组织`：字段与「组织信息」同构（名称 / 编码 / 上级 / 排序 / 类型 / 备注 / 全称 / 状态），编码只暴露后 3 位序号、全称随名称实时联动、排序默认同级序号、状态可单选 正常|停用|已撤销；进页面先取 `/x/org/createDefaults` 预填。当前组织停用或已撤销时菜单项置灰。成功后清树搜索词 → 选中新节点 → 拉树 → `reveal` 展开定位 → 回页签。
  - `更名`：只提交 `orgName`，编码只读、全称按「从所属公司起拼」实时预览（公司节点只有新名称）；名称没变时「保存」置灰（后端会回「提交值与当前一致」）；成功后重拉全量，树的节点文字与整棵子树全称一起刷新。
  - `移动`：选新上级（`el-tree-select`，**候选里已剔除自己与整棵子树**，停用/已撤销置灰，移动不改编码所以不看层级上限）+ 可选「显示排序」；「移动后全称」实时预览，上级与排序都没变时「保存」置灰。成功后重拉并 `reveal` 定位到新位置。根组织没有上级：菜单项置灰（`title` 说明原因），深链进来直接退回页签。
  - `停用|启用`：只切 `org_status` 2↔1，不级联下级、不动人员；菜单项文案随状态切换，已撤销时不出现。`撤销`：终态，二次确认并说明前置条件，菜单里用分割线独立成段 + 危险色。这两项只改一个状态，仍用 `ElMessageBox` 就地确认，不占页面；菜单项没有 loading 态，`toggleStatus` 自己用 `statusSaving` 挡连点。
- 页签内容由子路由渲染，切换即换 URL，刷新/分享能停在同一个页签；表单页同理（带 `?org=`）。`<keep-alive :include>` 只缓存三个页签视图（各自 `defineOptions({name})` 声明名字）——**不能把整个 keep-alive 用 v-if 摘掉**，那样缓存会跟着销毁，页签的页码与搜索词全丢。
- 页签内容由子路由渲染，切换即换 URL，刷新/分享能停在同一个页签。
- dev 代理：`dev_backends.mjs` 里 `org: { api: '/api-org', url: 'http://localhost:7090' }`；访问 `http://localhost:4177/pages/smlj/org/index.html`。

**组织全称数据修复（`11 重算组织全称.sql`）**

建档数据的 `org_full_name` 系统性少拼层级：深度 ≥2 的节点只保留了祖父级以下那一段（如 `1030015001 工会工作部 = 金泰化学本部/工会工作部`），`1030017006 生产技术部` 甚至是空串；而更名 / 调上级正是按「上级全称 + '/' + 本节点名」重算子树的，基准错就会一路继承。已按该口径重算 122 行中的 121 行（根节点保留原值，它的全称里有一个表外上级「陕西投资集团有限公司」），修完「与上级不一致」为 0。原值备份在 `py/_org_fullname_before.json`，脚本可重复执行。（12-01 起口径再变：改为「从所属公司起」，已用 `update public.t_org set org_full_name = public.org_full_name_from_company(org_code)` 回填全部 122 行，并与函数比对零差异。）

| 分组 | 接口 | 说明 |
|------|------|------|
| 组织 | `GET /x/org/children` ✅ | 子组织列表，见上 |
| 组织 | `GET /x/org/childrenPage` ✅ | 直系子组织分页（带 `userCount`），见上 |
| 组织 | `GET /x/org/all` ✅ | 全量组织（默认排除已撤销），前端一次建树，见上 |
| 组织 | `GET /x/org/get` ✅ | 单个组织详情，见上 |
| 组织 | `POST /x/org/create` ✅ | 新建，编码服务端生成，可传排序与初始状态，见上 |
| 组织 | `GET /x/org/createDefaults` ✅ | 新建弹窗默认值（编码 / 排序 / 上级全称），见上 |
| 组织 | `POST /x/org/update` ✅ | 只改 sort_no / org_type / 备注（不含名称、上级），见上 |
| 组织 | `POST /x/org/rename` ✅ | 更名：改 org_name + 重算子树全名，RENAME 批次 |
| 组织 | `POST /x/org/move` ✅ | 调整上级，防环 + 重算全名 + 重建闭包，见上 |
| 组织 | `POST /x/org/merge` ✅ | 合并（含人员迁移），见上 |
| 组织 | `POST /x/org/split` ✅ | 拆分（含人员分配），见上 |
| 组织 | `POST /x/org/revoke` ✅ | 撤销，见上 |
| 组织 | `POST /x/org/disable` ✅ | 停用（可逆，`org_status=2`），见上 |
| 组织 | `POST /x/org/enable` ✅ | 启用（`2 → 1`），见上 |
| 组织 | `POST /x/org/sort` ✅ | 拖拽调序（按页切片后全量重排 `sort_no`），见上 |
| 组织 | `POST /org/tree` | 全树（可按 `org_status`、`org_type`、关键字过滤），一次返回供前端建树 |
| 组织 | `POST /org/page` | 平铺列表分页（管理页用） |
| 组织 | `POST /org/disable` | 停用（`org_status=2`），与撤销区分 |
| 组织 | `POST /org/relation/rebuild` | 手动重建闭包（运维口；接口内部已自动重建） |
| 用户 | `GET /x/org/users` ✅ | 某组织人员（**已分页**，`{rows,total,pageNo,pageSize}`），`is_direct` / `is_need_history` / `kw` 可选，见上 |
| 任职 | `POST /x/org/user/update` ✅ | 改一条任职的主职 / 类型 / 开始 / 结束时间（人员列表行内编辑）；`endTime=null` 改回在任；`isPrimary=true` 会把同人其它在任主职降为兼职，取消 / 结束 / 离任任职置主职均被拒；不记组织变更批次，见上 |
| 任职 | `POST /x/org/user/create` ✅ | 新增人员（人员列表「+」→ 表单页）：工号不存在则建账号，已存在则沿用；`user_id + org_code` 已有任职（含历史）返回「用户已存在」；停用 / 撤销组织拒收，见上 |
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

> ⚠️ **2026-11-28 15:50 复核：本节的索引与触发器在库里都已不存在**（库被重建过，`t_user_org` 现在没有任何约束/索引/触发器）。数据本身仍是干净的（一人最多一条主职、无一人零主职）。下面的设计与验证过程仍然有效，但**当前没有数据库兜底**，恢复需重跑 `9 人员必须有在任主职.sql`（含 `uk_user_primary_org`）。已实现的组织变更接口在代码侧自校验，见 9.4。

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

### 9.4 组织变更接口的事务与不变量

**事务怎么开**：`OrgChangeService` 类上 `@DS("org")`、方法上 `@Transactional`。顺序必须是「先切库、再开事务」——`@DS` 拦截器优先级高于事务拦截器，事务开启时路由数据源取到的就是 org 的连接。若只在 `OrgDao` 上留 `@DS`，事务会先在默认库 `main` 上取连接，后面切库不生效。所以 controller 上**不能**再加 `@Transactional`。

**一次调用 = 一个事务 = 一个变更批次**：`t_org_change_batch` 落 `EXECUTED`（本模块都是即时执行，不走 DRAFT/APPROVED 流程），`execute_time` 与 `effective_time` 默认取当前时间，可用 `effectiveTime` 覆盖。

**各操作改了什么**

| 操作 | `t_org` | `t_user_org` | 闭包 |
|------|---------|--------------|------|
| 新建 | 插入一行；`org_code = 上级编码 + 3 位序号`（上限 28 位 / 9 层，与后端 MAX_CODE_LEN、前端 OrgStore.CODE_MAX_LEN 同值） | — | 重建 |
| 更名 | 改 `org_name`，并重算整棵子树 `org_full_name` | — | 不动 |
| 属性变更 | 改 `sort_no` / `org_type` / `remark` | — | 不动 |
| 调整上级 | 改 `parent_org_code`（+ `sort_no`），重算子树全名 | — | 重建 |
| 合并 | source 的下级上挂 target；source 置 `org_status=3` | 在任任职迁到 target；目标已有在任任职的结束源任职 | 重建 |
| 拆分 | source 的上级下新建 N 个组织；source 置 `org_status=3` | 按 `userIds` 迁到各新组织 | 重建 |
| 撤销 | `org_status=3` | — | 不动（树形未变） |

**合并里两条容易踩的分支**

1. **某人在目标组织已有在任任职**：不迁移（否则同一人同一组织两条在任），改为把源任职 `end_time` 置为本次执行时间，保留历史轨迹。若被结束的是主职，再把目标那条提为主职，避免"有任职却无主职"。
2. **某人在目标组织只有历史任职**（`end_time` 非空）：迁移需要把 `id` 改成 `user|target`，会和历史行撞车。这种人不静默处理，**整批拒绝**并返回工号清单，由人工先清理。

**拆分为什么要求"人必须分完"**：拆分的语义是原组织消失。若拆分后原组织还有在任人员，这些人的归属就是模糊的，所以只要 `countActiveUsersInOrg(source) > 0` 就整体回滚报错（返回剩余人数），强制前端把人分完。

**`rebuild_org_relation()` 的锁影响（重要）**：该函数内部 `TRUNCATE t_org_relation`，需要 `ACCESS EXCLUSIVE` 锁。任何一个长事务/未提交的读事务持有 `t_org_relation` 的共享锁，都会把组织变更接口卡住（实测就是被一个未提交的 SELECT 卡了 30 秒）。运维侧注意：别在长事务里读闭包表；连接池里也别留 `autocommit=false` 的空转连接。

**已知未覆盖**：`/org/disable`（停用，`org_status=2`）尚未实现——撤销与停用的语义差别（停用是否允许保留在任人员、是否计入组织树）需要先定。

## 十、待你确认的问题

1. 四张未建表（负责人 / 版本 / 变更日志）**这次要不要一起建**？还是先把 `t_org + t_user + t_user_org` 三张做透？
2. 闭包表维护走 **"改完就调 `rebuild_org_relation()` 全量重建"**（简单、122 节点毫秒级），还是写增量维护？前者够用，建议先这样。
3. `matrix` 表留还是删？
4. `t_user.mobile` 现在是生日占位——**真实手机号有没有来源**？这直接影响后面短信/提醒类功能。
5. `org` 库的账号和现有 `cght.t_user`（合同台账）、`cbs` 账号域是什么关系：**统一登录**还是各自独立？org 是否只做人员主数据、权限仍留在业务库？
6. `org_type=4` 代表什么？收回 1-3 还是补齐定义？
