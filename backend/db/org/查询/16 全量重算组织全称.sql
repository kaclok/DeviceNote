-- 按「从所属公司起」口径，**全量重算所有组织**的 org_full_name。
--
-- 为什么要单独一个脚本：15 号脚本只是「创建函数」，函数本身不针对任何部门 —— 它吃一个
-- org_code 参数，对哪一行调用就只算哪一行；想全表生效，必须对每一行调用一次。
-- PG 的 UPDATE 里 set 右边可以引用本行字段，所以一条 update 就把 122 行全部算完，
-- 不需要循环 / 游标 / 逐部门跑。
--
-- 幂等：重复执行结果不变（值相同也会计入影响行数，那是 PG 的计数口径，不是改动）。
-- 依赖：public.org_full_name_from_company(text)，本脚本自带 create or replace，可直接整段跑。
--
-- 用法：整段丢进 psql / Navicat 执行；也可以只跑其中的 update 那一条（函数已存在时）。

begin;

-- ① 口径函数（唯一实现）：从所属公司（org_type = 1）起用 / 拼到当前组织
create or replace function public.org_full_name_from_company(p_org_code text)
    returns text
    language sql
    stable
as
$$
with recursive up as (
    -- 自己算第 0 级；已经到达公司级就不再往上取父节点，所以链顶就是「所属公司」
    select o.org_code, o.org_name, o.parent_org_code, o.org_type, 0 as lvl
    from public.t_org o
    where o.org_code = p_org_code
    union all
    select p.org_code, p.org_name, p.parent_org_code, p.org_type, up.lvl + 1
    from public.t_org p
             join up on p.org_code = up.parent_org_code
    where up.org_type <> 1
)
select string_agg(org_name, '/' order by lvl desc)
from up;
$$;

comment on function public.org_full_name_from_company(text) is
    '组织全称，从所属公司（org_type=1）起用 / 拼接到当前组织；组织自己就是公司时只返回自己的名称';

-- ② 全量重算：一条语句覆盖全部组织（公司节点算出来就是自己的名字）
update public.t_org
set org_full_name = public.org_full_name_from_company(org_code);

-- ③ 校验：应为 0（存储值与函数算出来的完全一致）
select count(*) as mismatch_cnt
from public.t_org
where org_full_name is distinct from public.org_full_name_from_company(org_code);

-- ④ 看结果（全库按层级顺序，公司在前、部门在后）
select org_code,
       case org_type when 1 then '公司' else '部门' end as 类型,
       org_name as 名称,
       org_full_name as 组织全称
from public.t_org
order by length(org_code), org_code;

commit;
