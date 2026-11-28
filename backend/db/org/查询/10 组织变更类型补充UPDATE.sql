BEGIN;

-- =====================================================
-- 组织变更类型补充 UPDATE
-- 原设计只有 新建/更名/迁移/合并/拆分/撤销，装不下「只改 sort_no、org_type、备注」这类属性变更。
-- 不改名却记成 RENAME 会让变更台账失真，所以补一个枚举值。
-- =====================================================

ALTER TABLE public.t_org_change_batch
    DROP CONSTRAINT IF EXISTS chk_org_change_type;

ALTER TABLE public.t_org_change_batch
    ADD CONSTRAINT chk_org_change_type
        CHECK (
            change_type IN (
                'CREATE',
                'RENAME',
                'MOVE',
                'MERGE',
                'SPLIT',
                'CANCEL',
                'UPDATE'
            )
        );

COMMENT ON COLUMN public.t_org_change_batch.change_type IS
    '变更类型：CREATE 新建 / RENAME 更名 / MOVE 调整上级 / MERGE 合并 / SPLIT 拆分 / CANCEL 撤销 / UPDATE 属性变更（sort_no、org_type、备注等不改名的修改）';

COMMIT;
