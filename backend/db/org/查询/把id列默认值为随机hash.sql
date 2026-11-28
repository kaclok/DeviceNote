-- 1. 去掉 IDENTITY 属性
ALTER TABLE public.t_org_change_relation
    ALTER COLUMN id DROP IDENTITY IF EXISTS;

-- 2. 把类型从 int8 改成 varchar（uuid 文本是 36 位，留余量用 64）
ALTER TABLE public.t_org_change_relation
    ALTER COLUMN id TYPE varchar(64);

-- 3. 设置默认值为随机 uuid
ALTER TABLE public.t_org_change_relation
    ALTER COLUMN id SET DEFAULT gen_random_uuid()::text;