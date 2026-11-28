BEGIN;

-- =====================================================
-- 10. 组织负责人任职表
-- =====================================================

CREATE TABLE IF NOT EXISTS public.t_org_leader (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    org_code VARCHAR(30) NOT NULL,

    user_id VARCHAR(30) NOT NULL,

    -- 1主要负责人 2分管领导 3副职负责人
    leader_type SMALLINT NOT NULL,

    start_time TIMESTAMP NOT NULL,
    end_time TIMESTAMP,

    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    remark VARCHAR(500),

    CONSTRAINT fk_org_leader_org
        FOREIGN KEY (org_code)
        REFERENCES public.t_org(org_code),

    CONSTRAINT chk_org_leader_type
        CHECK (leader_type IN (1, 2, 3)),

    CONSTRAINT chk_org_leader_time
        CHECK (
            end_time IS NULL
            OR end_time > start_time
        )
);

COMMENT ON TABLE public.t_org_leader IS '组织负责人任职历史表';

-- 每个组织只能有一名当前非代理主要负责人
CREATE UNIQUE INDEX IF NOT EXISTS uk_org_main_leader
    ON public.t_org_leader(org_code)
    WHERE leader_type = 1
      AND end_time IS NULL;

CREATE INDEX IF NOT EXISTS idx_org_leader_user
    ON public.t_org_leader(user_id);

CREATE INDEX IF NOT EXISTS idx_org_leader_org
    ON public.t_org_leader(org_code, end_time);

COMMIT;