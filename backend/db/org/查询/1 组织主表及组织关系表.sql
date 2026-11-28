BEGIN;

-- =====================================================
-- 1. 组织主表
-- =====================================================

CREATE TABLE IF NOT EXISTS public.t_org (
    org_code VARCHAR(30) PRIMARY KEY,
    org_name VARCHAR(100) NOT NULL,
    org_full_name VARCHAR(500) NOT NULL,

    -- 直接上级组织编码
    parent_org_code VARCHAR(30),

    -- 1公司 2部门 3小组
    org_type SMALLINT NOT NULL,

    -- 1正常 2停用 3已撤销
    org_status SMALLINT NOT NULL DEFAULT 1,

    sort_no INTEGER NOT NULL DEFAULT 0,

    remark VARCHAR(1000),

    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- 这就要求根节点的parent_org_code必须为null
    CONSTRAINT fk_org_parent
        FOREIGN KEY (parent_org_code)
        REFERENCES public.t_org(org_code)
        ON DELETE RESTRICT,

    CONSTRAINT chk_org_type
        CHECK (org_type IN (1, 2, 3)),

    CONSTRAINT chk_org_status
        CHECK (org_status IN (1, 2, 3)),

    CONSTRAINT chk_org_not_self
        CHECK (
            parent_org_code IS NULL
            OR parent_org_code <> org_code
        )
);

COMMENT ON TABLE public.t_org IS '组织架构主表';
COMMENT ON COLUMN public.t_org.org_code IS '组织编码，创建后永久唯一，不允许重复使用';
COMMENT ON COLUMN public.t_org.org_name IS '组织名称';
COMMENT ON COLUMN public.t_org.org_full_name IS '组织完整名称';
COMMENT ON COLUMN public.t_org.parent_org_code IS '直接上级组织编码';
COMMENT ON COLUMN public.t_org.org_type IS '组织类型：1公司 2部门 3小组';
COMMENT ON COLUMN public.t_org.org_status IS '组织状态：1正常 2停用 3已撤销';

-- =====================================================
-- 2. 组织主表索引
-- =====================================================

CREATE INDEX IF NOT EXISTS idx_org_parent
    ON public.t_org(parent_org_code);

CREATE INDEX IF NOT EXISTS idx_org_type_status
    ON public.t_org(org_type, org_status);

CREATE INDEX IF NOT EXISTS idx_org_status
    ON public.t_org(org_status);

CREATE INDEX IF NOT EXISTS idx_org_name
    ON public.t_org(org_name);


-- =====================================================
-- 3. 组织闭包关系表
-- distance = 0 表示组织自身
-- distance = 1 表示直接上下级
-- distance = 2 表示跨两级
-- =====================================================

CREATE TABLE IF NOT EXISTS public.t_org_relation (
    ancestor_code VARCHAR(30) NOT NULL,
    descendant_code VARCHAR(30) NOT NULL,
    distance INTEGER NOT NULL,

    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_org_relation
        PRIMARY KEY (ancestor_code, descendant_code),

    CONSTRAINT fk_org_relation_ancestor
        FOREIGN KEY (ancestor_code)
        REFERENCES public.t_org(org_code)
        ON DELETE RESTRICT,

    CONSTRAINT fk_org_relation_descendant
        FOREIGN KEY (descendant_code)
        REFERENCES public.t_org(org_code)
        ON DELETE RESTRICT,

    CONSTRAINT chk_org_relation_distance
        CHECK (distance >= 0),

    CONSTRAINT chk_org_relation_self
        CHECK (
            (distance = 0 AND ancestor_code = descendant_code)
            OR
            (distance > 0 AND ancestor_code <> descendant_code)
        )
);

COMMENT ON TABLE public.t_org_relation IS '组织上下级闭包关系表';
COMMENT ON COLUMN public.t_org_relation.ancestor_code IS '祖先组织编码';
COMMENT ON COLUMN public.t_org_relation.descendant_code IS '后代组织编码';
COMMENT ON COLUMN public.t_org_relation.distance IS '组织层级距离，0表示自身，1表示直接下级';

CREATE INDEX IF NOT EXISTS idx_org_relation_descendant
    ON public.t_org_relation(descendant_code);

CREATE INDEX IF NOT EXISTS idx_org_relation_ancestor_distance
    ON public.t_org_relation(ancestor_code, distance);

COMMIT;