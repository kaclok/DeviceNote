-- 重算 t_org.org_full_name
--
-- 背景：建档数据里的 org_full_name 系统性少拼层级（深度 ≥2 的节点只保留了祖父级下面的一段），
-- 例：1030015001 工会工作部 → '金泰化学本部/工会工作部'（应为
--     '陕西投资集团有限公司/陕西金泰化学科技集团有限公司/金泰化学本部/工会工作部'）；
--     1030017006 生产技术部 → 空串。
-- 而 OrgChangeService 的更名 / 调整上级就是按「上级全称 + '/' + 本节点名」重算子树的，
-- 基准错了会把错误一路继承下去，前端「组织全称」也一直是错的。
--
-- 口径：节点全称 = 上级全称 + '/' + 本节点名称；
--       根节点保持现状（它的全称里含一个表外的上级「陕西投资集团有限公司」，属于既有约定，不改）。
-- 可重复执行：只更新真正有差异的行。
WITH RECURSIVE t AS (
    SELECT org_code, org_name, parent_org_code, org_full_name::text AS full
    FROM public.t_org
    WHERE parent_org_code IS NULL
    UNION ALL
    SELECT o.org_code, o.org_name, o.parent_org_code, t.full || '/' || o.org_name
    FROM public.t_org o
             JOIN t ON o.parent_org_code = t.org_code
)
UPDATE public.t_org x
SET org_full_name = t.full
FROM t
WHERE x.org_code = t.org_code
  AND x.org_full_name IS DISTINCT FROM t.full;

-- 校验：应为 0
-- select count(*) from public.t_org o join public.t_org p on p.org_code = o.parent_org_code
--  where o.org_full_name is distinct from (p.org_full_name || '/' || o.org_name);
