BEGIN;

-- =====================================================
-- t_org有父子关系变动的时候需要重新构建
-- =====================================================

-- A（集团）
-- ├── B（公司）
-- │   ├── C（部门）
-- │   └── D（部门）
-- └── E（公司）
-- 
-- ancestor	descendant	distance	含义
-- A	A	0	自身
-- A	B	1	A 是 B 的直接上级
-- A	C	2	A 是 C 的隔一级上级
-- A	D	2	
-- A	E	1	
-- B	B	0	
-- B	C	1	
-- B	D	1	
-- C	C	0	
-- D	D	0	
-- E	E	0

-- 根据t_org全量重建t_org_relation表
TRUNCATE TABLE public.t_org_relation;

INSERT INTO public.t_org_relation (ancestor_code, descendant_code, distance)
WITH RECURSIVE closure AS (
    -- 种子：每个节点到自身
    SELECT org_code AS ancestor_code, org_code AS descendant_code, 0 AS distance
    FROM public.t_org

    UNION ALL

    -- 向上扩展：已知 ancestor->descendant，找 descendant 的子节点
    SELECT c.ancestor_code, o.org_code, c.distance + 1
    FROM closure c
    JOIN public.t_org o ON o.parent_org_code = c.descendant_code
)
SELECT ancestor_code, descendant_code, distance FROM closure;

CREATE OR REPLACE FUNCTION public.rebuild_org_relation()
RETURNS void
LANGUAGE plpgsql
AS $$
BEGIN
    -- 清空现有闭包数据
    TRUNCATE TABLE public.t_org_relation;

    -- 递归重建
    INSERT INTO public.t_org_relation (ancestor_code, descendant_code, distance)
    WITH RECURSIVE closure AS (
        SELECT org_code AS ancestor_code, org_code AS descendant_code, 0 AS distance
        FROM public.t_org
        UNION ALL
        SELECT c.ancestor_code, o.org_code, c.distance + 1
        FROM closure c
        JOIN public.t_org o ON o.parent_org_code = c.descendant_code
    )
    SELECT ancestor_code, descendant_code, distance FROM closure;

END;
$$;

COMMIT;