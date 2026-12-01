-- 组织全称（从所属公司起）：只保留「本公司 + 其下各级部门」，不再带集团 / 上级公司的前缀。
--
-- 为什么不直接用 t_org.org_full_name：那一列是从根节点一路拼到底的
--   （陕西投资集团有限公司/陕西金泰化学科技集团有限公司/陕西金泰化学神木电石有限公司/生产技术部/电石三分厂），
-- 前端要的是以本企业开头的那种写法。两份口径各有用处，所以这里单独给一个函数，别在页面里各拼一套。
--
-- 口径（唯一规则）：
--   ① 沿 parent_org_code 向上走，遇到第一个 org_type = 1（公司）就停 —— 这个节点就是「组织所属公司」；
--      组织自己就是公司时，就是它自己（结果只有它自己的名字）。
--   ② 从这家公司开始往下到当前组织为止，按层级用「/」拼接，公司名在最前。
--   org_type 只有两类（1 公司 / 2 部门，见 chk_org_type），所以「最近的公司祖先」不会歧义。
--
-- 例：1030017006007 电石三分厂
--   祖先链（自下而上）：电石三分厂(2) → 生产技术部(2) → 陕西金泰化学神木电石有限公司(1) → 陕西金泰化学科技集团有限公司(1)
--   第一个公司 = 陕西金泰化学神木电石有限公司
--   → 陕西金泰化学神木电石有限公司/生产技术部/电石三分厂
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

-- ===== 验证（不需要执行，留着看效果） =====
-- 电石三分厂 → 陕西金泰化学神木电石有限公司/生产技术部/电石三分厂
-- select org_code, org_name, public.org_full_name_from_company(org_code) as short_name
-- from public.t_org
-- where org_code in ('1030017006007', '1030017', '1030017010', '1030017006');

-- ===== 可选：把存储列也换成本口径 =====
-- 只有当「页面展示用的全称」都改成这个口径时才执行；执行前想清楚下面这条注意事项。
-- ⚠️ 后端的重算全称走的是另一条 SQL（OrgDao.refreshFullNameTree：prefix + '/' + 名称，从根往下拼），
--    组织更名 / 移动 / 新建之后会把 org_full_name 又写回长格式。要长期生效必须同步改后端那条语句，
--    否则库里会出现「旧的短、刚改过的长」两种格式并存。
-- update public.t_org set org_full_name = public.org_full_name_from_company(org_code);
