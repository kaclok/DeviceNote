package com.smlj.singledevice_note.org.o.req;

import lombok.Data;

/**
 * 组织统一更新（/x/org/update）：更名、调整上级、停用/启用/撤销、改排序、改全称、改类型、改备注
 * 全部走这一个接口。只传要改的字段，null = 不改；至少有一个字段真的变化才会生成新版本。
 * <p>
 * 任何改动都会在 t_org_version 插一条新版本（version_no + 1），并在 remark 记录变更说明：
 * 可传 changeRemark 自定义，不传则后端按实际改动自动生成。
 */
@Data
public class OrgUpdateReq {
    private String orgCode;
    /** 新名称，null = 不改 */
    private String orgName;
    /** 新的上级组织编码，null = 不改 */
    private String parentOrgCode;
    /** 1 公司 2 部门，null = 不改 */
    private Integer orgType;
    /** 1 正常 2 停用 3 已撤销，null = 不改（置 3 时校验无未撤销下级、子树无在任人员） */
    private Integer orgStatus;
    /** 同级排序号，null = 不改 */
    private Integer sortNo;
    /** 组织全称，null = 不改（此时若名称/上级/类型变化则按规则自动重算） */
    private String orgFullName;
    /** 组织备注（t_org.remark 当前态），null = 不改 */
    private String remark;
    /** 变更说明（写 t_org_version.remark），不传自动生成 */
    private String changeRemark;
}
