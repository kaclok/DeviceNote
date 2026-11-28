BEGIN;

-- =====================================================
-- 9. 有在任任职的人员必须有在任主职
--
-- 与 uk_user_primary_org 互补：
--   索引 uk_user_primary_org  → 禁止"多于一条"在任主职（≤1）
--   本触发器                  → 禁止"一条都没有"（≥1）
-- 两者合起来才是"有且仅有一条"。
--
-- 为什么不能用索引：唯一索引表达的是"同一 key 不允许重复"，无法表达"至少存在一条"；
-- PG 没有 ASSERTION，CHECK 不允许子查询，所以只能靠触发器。
--
-- 为什么用 CONSTRAINT TRIGGER + DEFERRABLE INITIALLY DEFERRED：
-- 调岗 = 结束旧任职 + 插入新任职（主职随之切换），事务中间态必然"没有主职"。
-- 普通 AFTER 行触发器会在第一个 UPDATE 后立刻报错，把合法操作挡死；
-- 延迟到 COMMIT 校验，才能既放行合法的多步操作，又在事务结束时兜住不合法结果。
--
-- 放行规则：
--   1) t_user 里查不到这个人（删人、或先建任职后建用户）→ 放行
--   2) 该用户已无任何在任任职 end_time IS NULL（整体离职/停用）→ 放行
--   3) 其余情况：必须至少有一条 is_primary=true 且 end_time IS NULL
-- =====================================================

CREATE OR REPLACE FUNCTION public.fn_user_need_primary_org()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    v_user_id varchar(30);
BEGIN
    IF TG_OP = 'DELETE' THEN
        v_user_id := OLD.user_id;
    ELSE
        v_user_id := NEW.user_id;
    END IF;

    -- 1) 用户主表里没有这个人，放行（删人、导入顺序）
    IF NOT EXISTS (SELECT 1 FROM public.t_user WHERE user_id = v_user_id) THEN
        RETURN NULL;
    END IF;

    -- 2) 已无在任任职，允许没有主职（整体离职）
    IF NOT EXISTS (SELECT 1 FROM public.t_user_org
                   WHERE user_id = v_user_id
                     AND end_time IS NULL) THEN
        RETURN NULL;
    END IF;

    -- 3) 仍有在任任职，必须有一条在任主职
    IF NOT EXISTS (SELECT 1 FROM public.t_user_org
                   WHERE user_id = v_user_id
                     AND is_primary = TRUE
                     AND end_time IS NULL) THEN
        RAISE EXCEPTION '用户 % 仍有在任任职，但没有任何在任主职（is_primary=true 且 end_time 为空）', v_user_id
            USING ERRCODE = 'check_violation',
                  HINT = '把其中一条任职设为 is_primary=true，或结束该用户的全部任职';
    END IF;

    RETURN NULL;
END;
$$;

COMMENT ON FUNCTION public.fn_user_need_primary_org() IS '约束触发器函数：有在任任职的用户必须有一条在任主职';

DROP TRIGGER IF EXISTS trg_user_need_primary_org ON public.t_user_org;

CREATE CONSTRAINT TRIGGER trg_user_need_primary_org
    AFTER INSERT OR UPDATE OR DELETE ON public.t_user_org
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW
    EXECUTE FUNCTION public.fn_user_need_primary_org();

COMMIT;

-- =====================================================
-- 附一：体检语句（找出当前违反规则的存量数据）
-- =====================================================
-- SELECT u.user_id, u.user_name,
--        (SELECT count(*) FROM public.t_user_org x
--          WHERE x.user_id = u.user_id AND x.end_time IS NULL)                    AS 在任任职数,
--        (SELECT count(*) FROM public.t_user_org x
--          WHERE x.user_id = u.user_id AND x.is_primary AND x.end_time IS NULL)   AS 在任主职数
-- FROM public.t_user u
-- WHERE EXISTS (SELECT 1 FROM public.t_user_org x
--                WHERE x.user_id = u.user_id AND x.end_time IS NULL)
--   AND NOT EXISTS (SELECT 1 FROM public.t_user_org x
--                    WHERE x.user_id = u.user_id AND x.is_primary AND x.end_time IS NULL);

-- =====================================================
-- 附二：存量修复（先人工确认选哪条当主职，再执行；下文以 033922 为例）
-- =====================================================
-- UPDATE public.t_user_org
--    SET is_primary = TRUE
--  WHERE id = '033922|1030015004';
