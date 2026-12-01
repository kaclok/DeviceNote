package com.smlj.singledevice_note.org.o;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 组织节点，对应 org 库 public.t_org。
 * 主键 org_code 是业务编码（层级拼接，4~28 位，最多 9 层），不是自增 id。
 */
@Data
public class TOrg {
    /** 组织编码，创建后永久唯一，撤销后也不允许复用 */
    private String orgCode;
    /** 组织名称 */
    private String orgName;
    /** 完整路径，用 / 拼接，如 陕西金泰化学科技集团有限公司/金泰化学本部/采购供应部 */
    private String orgFullName;
    /** 直接上级组织编码；根节点为 null */
    private String parentOrgCode;
    /** 组织类型：1 公司 2 部门 */
    private Integer orgType;
    /** 组织状态：1 正常 2 停用 3 已撤销 */
    private Integer orgStatus;
    /** 同级排序号，越小越前 */
    private Integer sortNo;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    /**
     * 与查询起点的层级距离，仅子组织列表接口返回：
     * 1 = 直接下级，2 = 孙级，依此类推。来自闭包表 t_org_relation.distance，非 t_org 字段。
     */
    private Integer distance;
    /**
     * 该组织在任人数（t_user_org 里 end_time 为空的行数），仅直系子组织列表接口返回，非 t_org 字段。
     */
    private Integer userCount;
}
