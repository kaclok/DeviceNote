package com.smlj.singledevice_note.org.o.req;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 停用 / 启用组织：只切 org_status（1 正常 ↔ 2 停用），不删数据、不动人员。
 * 停用是软冻结、可逆；不可逆的是撤销（org_status = 3）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrgStatusReq extends OrgOpReq {
    private String orgCode;
    /** 原因，落批次备注 */
    private String reason;
}
