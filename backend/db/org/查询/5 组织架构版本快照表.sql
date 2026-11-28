BEGIN;

-- =====================================================
-- 11. 组织架构版本主表
-- =====================================================

CREATE TABLE IF NOT EXISTS public.t_org_version (
    version_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    version_no VARCHAR(50) NOT NULL UNIQUE,

    version_name VARCHAR(200) NOT NULL,

    batch_no VARCHAR(50),

    effective_time TIMESTAMP NOT NULL,

    create_user VARCHAR(30),

    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    remark VARCHAR(1000),

    CONSTRAINT fk_org_version_batch
        FOREIGN KEY (batch_no)
        REFERENCES public.t_org_change_batch(batch_no)
);

COMMENT ON TABLE public.t_org_version IS '组织架构版本主表';


-- =====================================================
-- 12. 组织架构版本明细表
-- 保存组织节点快照
-- =====================================================

CREATE TABLE IF NOT EXISTS public.t_org_version_detail (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    version_id BIGINT NOT NULL,

    org_code VARCHAR(30) NOT NULL,

    org_name VARCHAR(100) NOT NULL,

    org_full_name VARCHAR(500) NOT NULL,

    parent_org_code VARCHAR(30),

    org_type SMALLINT NOT NULL,

    org_status SMALLINT NOT NULL,

    sort_no INTEGER NOT NULL DEFAULT 0,

    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_org_version_detail_version
        FOREIGN KEY (version_id)
        REFERENCES public.t_org_version(version_id)
        ON DELETE CASCADE,

    CONSTRAINT chk_org_version_detail_type
        CHECK (org_type IN (1, 2, 3, 4)),

    CONSTRAINT uk_org_version_detail
        UNIQUE (version_id, org_code)
);

COMMENT ON TABLE public.t_org_version_detail IS '组织架构版本快照明细表';

CREATE INDEX IF NOT EXISTS idx_org_version_detail_parent
    ON public.t_org_version_detail(version_id, parent_org_code);

CREATE INDEX IF NOT EXISTS idx_org_version_detail_org
    ON public.t_org_version_detail(org_code);

COMMIT;