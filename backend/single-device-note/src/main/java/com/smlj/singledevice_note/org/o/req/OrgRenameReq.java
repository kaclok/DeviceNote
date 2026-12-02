package com.smlj.singledevice_note.org.o.req;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 组织更名（独立入口 /x/org/rename）。
 * <p>
 * 只改 org_name，并重算整棵子树的 org_full_name —— 更名会牵连子树，和「改排序/类型/备注」
 * 那种不动层级、不动全称的属性更新不是一类事，所以拆成两个接口：
 * 属性 → /x/org/update，换上级 → /x/org/move，更名 → 这里。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrgRenameReq extends OrgOpReq {
    private String orgCode;
    /** 新名称（必填，且不能与原名相同） */
    private String orgName;
}
