BEGIN;

-- 触发器传参给函数，外部传递字段名
-- TG_ARGV 是触发器参数数组，TG_ARGV[0] 是第一个参数（字符串）。
-- NEW 是 record 类型，PL/pgSQL 不支持 NEW.动态字段名 := ... 这种语法（不能把变量当字段名用）。所以用 jsonb_populate_record 把 NEW 转成 jsonb、改指定 key、再转回 record。这是动态改字段的标准技巧。
-- 如果字段名不存在，jsonb_populate_record 会忽略未知 key（不会报错），相当于没改。需要严格校验可自己加判断。

CREATE OR REPLACE FUNCTION public.fn_auto_refresh_time()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    v_col text;
BEGIN
    -- 触发器参数第一个即字段名；未传则默认 update_time
    v_col := COALESCE(TG_ARGV[0], 'update_time');

    -- 动态赋值：NEW 是 record，用 jsonb 技巧改字段
    NEW := jsonb_populate_record(NEW, jsonb_build_object(v_col, CURRENT_TIMESTAMP));

    RETURN NEW;
END;
$$;

-- 只有将上述函数绑定到具体表的触发器上才能正常工作
-- 2. 绑定到 t_org（先 DROP 保证可重复执行）
DROP TRIGGER IF EXISTS trg_auto_refresh_time ON PUBLIC.t_org;
CREATE TRIGGER trg_auto_refresh_time BEFORE UPDATE ON public.t_org FOR EACH ROW
EXECUTE FUNCTION public.fn_auto_refresh_time('update_time');

DROP TRIGGER IF EXISTS trg_auto_refresh_time ON PUBLIC.t_user;
CREATE TRIGGER trg_auto_refresh_time BEFORE UPDATE ON public.t_user FOR EACH ROW
EXECUTE FUNCTION public.fn_auto_refresh_time('update_time');

COMMIT;