package com.smlj.singledevice_note.org.o.req;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 拖拽调整同级顺序（下级组织列表）。
 * <p>
 * 只提交「当前这一页的新顺序」，不提交 sort_no：同一个上级下的行可能横跨多页，
 * 前端看不到别的页，算不出全局序号。服务端按 orgCodes 把这一页插回全量序列后，
 * 再把整个同级的 sort_no 重写成 1..n —— 顺带把历史遗留的「同级全是 1」规范化掉。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrgSortReq extends OrgOpReq {
    /** 这组行的直接上级 */
    private String parentOrgCode;
    /** 提交顺序对应的页码 / 每页条数（与列表接口同一口径，服务端据此切出这一页） */
    private Integer pageNo;
    private Integer pageSize;
    /** 本页重排后的组织编码，顺序即新顺序；必须与本页原有成员完全一致 */
    private List<String> orgCodes;
}
