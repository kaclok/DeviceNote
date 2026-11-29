package com.smlj.singledevice_note.org.o.req;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 拆分：一个组织拆成多个平级新组织。
 * 新组织建在 source 的上级下（同级）；人员按每个 target 的 userIds 分配，
 * 拆分后 source 必须不再有在任人员，否则整体失败并回滚。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrgSplitReq extends OrgOpReq {
    /** 被拆分的组织编码 */
    private String sourceOrgCode;
    /** 拆出的新组织，至少 2 个 */
    private List<Target> targets;

    @Data
    public static class Target {
        private String orgName;
        /** 1 公司 2 部门，默认沿用 source 的 org_type */
        private Integer orgType;
        private Integer sortNo;
        /** 分配到该组织的人员工号；同一人不能出现在两个 target 里 */
        private List<String> userIds;
        private String remark;
    }
}
