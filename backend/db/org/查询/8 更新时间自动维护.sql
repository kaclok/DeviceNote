BEGIN;

-- =====================================================
-- 8. update_time 自动维护
-- PostgreSQL 没有 MySQL 的 ON UPDATE CURRENT_TIMESTAMP，
-- 唯一等价物是 BEFORE UPDATE 触发器：改 NEW.update_time 后返回，不产生递归。
--
-- 覆盖范围：本 schema 下所有「含 update_time 列」的普通表。
-- 新表加了 update_time 后，重跑本脚本即可自动挂上，不用逐表改 SQL。
--
-- ⚠️ 数据回灌若要保留历史 update_time，迁移会话里先关触发器：
--    ALTER TABLE public.t_xxx DISABLE TRIGGER trg_touch_update_time;
--    （或超级用户 SET session_replication_role = replica;）
-- =====================================================

CREATE OR REPLACE FUNCTION public.fn_touch_update_time()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    -- 用事务时间戳：同一事务内多行更新得到同一个时间，便于按批次追溯
    NEW.update_time := CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$;

COMMENT ON FUNCTION public.fn_touch_update_time() IS 'BEFORE UPDATE 触发器函数：把 update_time 刷成当前事务时间';

DO $$
DECLARE
    r record;
BEGIN
    FOR r IN
        SELECT c.table_schema, c.table_name
        FROM information_schema.columns c
        JOIN information_schema.tables t
          ON t.table_schema = c.table_schema
         AND t.table_name = c.table_name
        WHERE c.column_name = 'update_time'
          AND c.table_schema = 'public'
          AND t.table_type = 'BASE TABLE'
        ORDER BY c.table_name
    LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS trg_touch_update_time ON %I.%I',
                       r.table_schema, r.table_name);
        EXECUTE format('CREATE TRIGGER trg_touch_update_time
                        BEFORE UPDATE ON %I.%I
                        FOR EACH ROW
                        EXECUTE FUNCTION public.fn_touch_update_time()',
                       r.table_schema, r.table_name);
        RAISE NOTICE 'trigger installed on %.%', r.table_schema, r.table_name;
    END LOOP;
END;
$$;

COMMIT;
