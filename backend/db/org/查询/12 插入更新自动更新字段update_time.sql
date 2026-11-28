BEGIN;

-- 1. 触发器函数：改 NEW 后返回，不产生第二条 UPDATE
-- 用事务时间戳：同一事务内多行更新得到同一个时间，便于按批次追溯
-- 在任何表上绑定这个触发器后，每次 UPDATE 某行时，自动把该行的 update_time 字段设为当前时间
    CREATE
    OR REPLACE FUNCTION PUBLIC.fn_auto_refresh_update_time () RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    NEW.update_time := CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$;

-- 只有将上述函数绑定到具体表的触发器上才能正常工作
-- 2. 绑定到 t_org（先 DROP 保证可重复执行）
DROP TRIGGER
IF EXISTS trg_auto_refresh_update_time ON PUBLIC.t_org;
    CREATE TRIGGER trg_auto_refresh_update_time BEFORE UPDATE ON PUBLIC.t_org FOR EACH ROW
        EXECUTE FUNCTION PUBLIC.fn_auto_refresh_update_time ();
        
DROP TRIGGER
IF EXISTS trg_auto_refresh_update_time ON PUBLIC.t_user;
    CREATE TRIGGER trg_auto_refresh_update_time BEFORE UPDATE ON PUBLIC.t_user FOR EACH ROW
        EXECUTE FUNCTION PUBLIC.fn_auto_refresh_update_time ();
        
        
COMMIT;