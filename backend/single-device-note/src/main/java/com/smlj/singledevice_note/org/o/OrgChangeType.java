package com.smlj.singledevice_note.org.o;

/**
 * 组织变更类型，与 t_org_change_batch.change_type 的 CHECK 取值一一对应。
 * ⚠️ UPDATE 是 2026-11-28 为「不改名的属性变更（sort_no / org_type / remark）」补的，
 * 原设计枚举只有 CREATE/RENAME/MOVE/MERGE/SPLIT/CANCEL，见 backend/db/org/查询/10 组织变更类型补充UPDATE.sql。
 */
public enum OrgChangeType {
    CREATE("新建"),
    RENAME("更名"),
    MOVE("调整上级"),
    MERGE("合并"),
    SPLIT("拆分"),
    CANCEL("撤销"),
    UPDATE("属性变更");

    private final String title;

    OrgChangeType(String title) {
        this.title = title;
    }

    public String getTitle() {
        return title;
    }

    public String getCode() {
        return name();
    }
}
