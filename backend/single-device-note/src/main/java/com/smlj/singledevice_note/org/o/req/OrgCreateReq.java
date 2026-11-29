package com.smlj.singledevice_note.org.o.req;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 新建组织：org_code 不传则服务端按「上级编码 + 3 位序号」生成；
 * 传了就用传入值，但仍必须是「上级编码 + 3 位序号」且全表唯一（见 OrgChangeService#checkCustomCode）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrgCreateReq extends OrgOpReq {
    /** 上级组织编码，必填（可选列表由前端按组织树给出，服务端只校验状态与层级） */
    private String parentOrgCode;
    /** 组织名称，同一上级下不允许重名 */
    private String orgName;
    /** 组织编码，选填；手填时必须等于「上级编码 + 3 位序号」 */
    private String orgCode;
    /** 组织类型：1 公司 2 部门 */
    private Integer orgType;
    /** 同级排序号，不传则默认等于编码里的序号（第几个就排第几） */
    private Integer sortNo;
    /** 初始状态：1 正常（默认）/ 2 停用 / 3 撤销（建好即终态，不在组织树中显示） */
    private Integer orgStatus;
    private String remark;
}
