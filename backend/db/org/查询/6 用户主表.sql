
BEGIN;

-- =====================================================
-- 1. 用户主表
-- =====================================================

CREATE TABLE IF NOT EXISTS public.t_user (
    -- 用户唯一工号
    user_id VARCHAR(30) PRIMARY KEY,

    -- 密码哈希值，不允许存储明文密码
    pwd VARCHAR(255) NOT NULL,

    -- 用户姓名
    user_name VARCHAR(100) NOT NULL,

    -- 联系方式
    mobile VARCHAR(30),


    -- 账号状态：1正常 2禁用 3锁定
    user_status SMALLINT NOT NULL DEFAULT 1,

    -- 密码修改时间
    pwd_update_time TIMESTAMP,

    -- 最后登录时间
    last_login_time TIMESTAMP,

    -- 创建人，用t_user_org表的id, 因为创建人可能发生部门变更，只保留user_id会不明确部门信息
    create_by VARCHAR(30),

    -- 修改人，用t_user_org表的id, 因为修改人可能发生部门变更，只保留user_id会不明确部门信息
    update_by VARCHAR(30),

    -- 创建时间
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- 修改时间
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- 备注
    remark VARCHAR(500),

    CONSTRAINT chk_user_status
        CHECK (user_status IN (1, 2, 3)),

    CONSTRAINT chk_pwd
        CHECK (LENGTH(TRIM(pwd)) > 0),

    CONSTRAINT chk_user_name
        CHECK (LENGTH(TRIM(user_name)) > 0)
);

COMMENT ON TABLE public.t_user IS '用户主表';

COMMENT ON COLUMN public.t_user.user_id IS '用户唯一工号';
COMMENT ON COLUMN public.t_user.pwd IS '密码哈希值，禁止存储明文密码';
COMMENT ON COLUMN public.t_user.user_name IS '用户姓名';
COMMENT ON COLUMN public.t_user.mobile IS '手机号码';
COMMENT ON COLUMN public.t_user.user_status IS '账号状态：1正常 2禁用 3锁定';
COMMENT ON COLUMN public.t_user.pwd_update_time IS '密码修改时间';
COMMENT ON COLUMN public.t_user.last_login_time IS '最后登录时间';
COMMENT ON COLUMN public.t_user.create_by IS 't_user_org表的id, 因为创建人可能发生部门变更，只保留user_id会不明确部门信息';
COMMENT ON COLUMN public.t_user.update_by IS 't_user_org表的id, 因为修改人可能发生部门变更，只保留user_id会不明确部门信息';


-- =====================================================
-- 2. 用户索引
-- =====================================================

-- 手机号唯一
CREATE INDEX IF NOT EXISTS idx_user_mobile
    ON public.t_user (mobile);

-- 按账号状态查询
CREATE INDEX IF NOT EXISTS idx_user_status
    ON public.t_user (user_status);

-- 按姓名查询
CREATE INDEX IF NOT EXISTS idx_user_name
    ON public.t_user (user_name);

-- =====================================================
-- 3. 为人员组织任职表增加用户外键
-- =====================================================

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_user_org_user'
          AND conrelid = 'public.t_user_org'::regclass
    ) THEN
        ALTER TABLE public.t_user_org
        ADD CONSTRAINT fk_user_org_user
        FOREIGN KEY (user_id)
        REFERENCES public.t_user(user_id)
        ON DELETE RESTRICT;
    END IF;
END;
$$;

COMMIT;
