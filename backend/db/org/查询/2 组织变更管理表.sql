BEGIN;

-- =====================================================
-- 6. 组织变更批次表
-- =====================================================

CREATE TABLE IF NOT EXISTS public.t_org_change_batch (
    batch_no VARCHAR(50) PRIMARY KEY,

    -- CREATE / RENAME / MOVE / MERGE / SPLIT / CANCEL
    change_type VARCHAR(30) NOT NULL,

    change_title VARCHAR(200) NOT NULL,

    -- DRAFT / APPROVED / EXECUTED / CANCELLED
    batch_status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',

    execute_user_id VARCHAR(30),

    effective_time TIMESTAMP NOT NULL,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    execute_time TIMESTAMP,

    remark VARCHAR(1000),

    CONSTRAINT chk_org_change_type
        CHECK (
            change_type IN (
                'CREATE',
                'RENAME',
                'MOVE',
                'MERGE',
                'SPLIT',
                'CANCEL'
            )
        ),

    CONSTRAINT chk_org_change_status
        CHECK (
            batch_status IN (
                'DRAFT',
                'APPROVED',
                'EXECUTED',
                'CANCELLED'
            )
        )
);

COMMENT ON TABLE public.t_org_change_batch IS '组织变更批次表，一个batch对应多个relation';
COMMENT ON COLUMN public.t_org_change_batch.change_type IS '变更类型 新建、更名、迁移（调整上级）、合并、拆分、撤销';
COMMENT ON COLUMN public.t_org_change_batch.change_title IS '变更标题，如2024年Q1营销部门合并';
COMMENT ON COLUMN public.t_org_change_batch.batch_status IS '草稿 → 审批通过 → 已执行；任意阶段可置为已取消。它控制这条变更单当前处于生命周期哪一步';
COMMENT ON COLUMN public.t_org_change_batch.execute_user_id IS '变更执行人';
COMMENT ON COLUMN public.t_org_change_batch.effective_time IS '生效时间';
COMMENT ON COLUMN public.t_org_change_batch.execute_time IS '变更执行时间';


-- =====================================================
-- 7. 组织合并拆分关系表
-- =====================================================

CREATE TABLE IF NOT EXISTS public.t_org_change_relation (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    batch_no VARCHAR(50) NOT NULL,

    source_org_code VARCHAR(30) NOT NULL,
    target_org_code VARCHAR(30) NOT NULL,

    -- MERGE / SPLIT / REPLACE
    relation_type SMALLINT NOT NULL,

    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    remark VARCHAR(500),

    CONSTRAINT fk_org_change_relation_batch
        FOREIGN KEY (batch_no)
        REFERENCES public.t_org_change_batch(batch_no),

    CONSTRAINT fk_org_change_relation_source
        FOREIGN KEY (source_org_code)
        REFERENCES public.t_org(org_code),

    CONSTRAINT fk_org_change_relation_target
        FOREIGN KEY (target_org_code)
        REFERENCES public.t_org(org_code),

    CONSTRAINT chk_org_change_relation_type
        CHECK (relation_type IN (1, 2, 3)),

    CONSTRAINT chk_org_change_relation_not_self
        CHECK (source_org_code <> target_org_code)
);

COMMENT ON TABLE public.t_org_change_relation IS '组织合并拆分映射关系表';
COMMENT ON COLUMN public.t_org_change_relation.batch_no IS '属于哪次变更';
COMMENT ON COLUMN public.t_org_change_relation.source_org_code IS '原部门';
COMMENT ON COLUMN public.t_org_change_relation.target_org_code IS '目标部门';
COMMENT ON COLUMN public.t_org_change_relation.relation_type IS '部门如何变更 1MERGE 2SPLIT 3REPLACE';

CREATE INDEX IF NOT EXISTS idx_org_change_relation_batch
    ON public.t_org_change_relation(batch_no);

CREATE INDEX IF NOT EXISTS idx_org_change_relation_source
    ON public.t_org_change_relation(source_org_code);

CREATE INDEX IF NOT EXISTS idx_org_change_relation_target
    ON public.t_org_change_relation(target_org_code);


COMMIT;