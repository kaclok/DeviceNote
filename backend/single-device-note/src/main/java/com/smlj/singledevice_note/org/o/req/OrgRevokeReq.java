package com.smlj.singledevice_note.org.o.req;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 撤销组织：只置 org_status = 3，不删数据（保留历史与人员任职轨迹）。
 * 前置条件：无未撤销的下级组织、整棵子树无在任人员。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrgRevokeReq extends OrgOpReq {
    private String orgCode;
    /** 撤销原因，落批次备注 */
    private String reason;
}
