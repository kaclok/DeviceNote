-- ============================================================
-- org_type 收敛为两类：1 公司 / 2 部门
-- 背景：原「3 小组」已并入部门，存量数据也全部是 1/2，库里的
--       chk_org_type 还留着 1~4（含无意义的 4），需要一起收回。
-- 执行前自查（必须无 3/4 才能直接收紧）：
--   select org_type, count(*) from public.t_org group by 1 order by 1;
-- 若查出 3/4，先按业务确认后 update 成 2，再执行本脚本。
-- ============================================================

begin;

alter table public.t_org drop constraint if exists chk_org_type;

alter table public.t_org
    add constraint chk_org_type check (org_type in (1, 2));

comment on column public.t_org.org_type is '组织类型：1公司 2部门';

commit;
