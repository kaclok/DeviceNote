package com.smlj.singledevice_note.org.o.req;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 合并：多个组织并进 target。
 * 处理内容：上级组织改挂 target、在任人员迁到 target、source 置为已撤销、写 MERGE 映射。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrgMergeReq extends OrgOpReq {
    /** 被合并的组织编码，可多个；不能包含 target 自身 */
    private List<String> sourceOrgCodes;
    /** 合并后的目标组织编码 */
    private String targetOrgCode;
}
