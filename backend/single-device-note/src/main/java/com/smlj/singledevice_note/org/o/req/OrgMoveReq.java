package com.smlj.singledevice_note.org.o.req;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 调整所属上级。org_code 不随移动改变（编码永久唯一），只改 parent_org_code + 整棵子树的 org_full_name。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrgMoveReq extends OrgOpReq {
    private String orgCode;
    /** 新的上级组织编码 */
    private String newParentOrgCode;
    /** 新上级下的排序号，不传保持原值 */
    private Integer sortNo;
}
