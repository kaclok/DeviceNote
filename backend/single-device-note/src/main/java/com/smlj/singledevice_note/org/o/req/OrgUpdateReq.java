package com.smlj.singledevice_note.org.o.req;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 组织属性更新：只改 org_type / sort_no / remark（不牵连层级与全称）。
 * 更名走 /x/org/rename（会重算整棵子树全称），换上级走 /x/org/move —— 一个动作一个入口。
 * 只传要改的字段，null 表示不动。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrgUpdateReq extends OrgOpReq {
    private String orgCode;
    /** 1 公司 2 部门 */
    private Integer orgType;
    private Integer sortNo;
    private String remark;
}
