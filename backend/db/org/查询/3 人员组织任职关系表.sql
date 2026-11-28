BEGIN;

-- =====================================================
-- 9. 人员组织任职关系表
-- =====================================================

CREATE TABLE IF NOT EXISTS public.t_user_org (
    -- insert id如果不提供id则数据库自动生成id
    -- 由应用层提供；不提供时由应用层用 user_id||'|'||org_code 生成
    id VARCHAR(64) PRIMARY KEY DEFAULT gen_random_uuid()::text,

    user_id VARCHAR(30) NOT NULL,

    org_code VARCHAR(30) NOT NULL,

    -- 是否主组织
    is_primary BOOLEAN NOT NULL DEFAULT TRUE,

    -- 1正式 2兼职 3借调 4临时
    employment_type SMALLINT NOT NULL DEFAULT 1,

    start_time TIMESTAMP NOT NULL,
    end_time TIMESTAMP,

    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    remark VARCHAR(500),

    CONSTRAINT fk_user_org_org
        FOREIGN KEY (org_code)
        REFERENCES public.t_org(org_code),

    CONSTRAINT chk_user_org_employment_type
        CHECK (employment_type IN (1, 2, 3, 4)),

    CONSTRAINT chk_user_org_time
        CHECK (
            end_time IS NULL
            OR end_time > start_time
        )
);

COMMENT ON TABLE public.t_user_org IS '人员组织任职关系表';
COMMENT ON COLUMN public.t_user_org.user_id IS '人员编码';
COMMENT ON COLUMN public.t_user_org.org_code IS '组织编码';
COMMENT ON COLUMN public.t_user_org.is_primary IS '是否主组织：true是，false否';
COMMENT ON COLUMN public.t_user_org.employment_type IS '任职类型：1正式 2兼职 3借调 4临时';

-- 每个人只能有一个当前主组织
CREATE UNIQUE INDEX IF NOT EXISTS uk_user_primary_org
    ON public.t_user_org(user_id)
    WHERE is_primary = TRUE
      AND end_time IS NULL;

CREATE INDEX IF NOT EXISTS idx_user_org_org
    ON public.t_user_org(org_code, end_time);

CREATE INDEX IF NOT EXISTS idx_user_org_user
    ON public.t_user_org(user_id, start_time DESC);


COMMIT;