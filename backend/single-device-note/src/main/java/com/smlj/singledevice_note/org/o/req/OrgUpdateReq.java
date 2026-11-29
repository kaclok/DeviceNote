package com.smlj.singledevice_note.org.o.req;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 组织属性更新：更名 / 调整 sort_no / 调整 org_type / 改备注。
 * 只传要改的字段，null 表示不动；改名会同步刷新整棵子树的 org_full_name。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrgUpdateReq extends OrgOpReq {
    private String orgCode;
    /** 新名称；与原名相同视为未改 */
    private String orgName;
    /** 1 公司 2 部门 */
    private Integer orgType;
    private Integer sortNo;
    private String remark;
}
