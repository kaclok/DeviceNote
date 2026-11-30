package com.smlj.singledevice_note.org.o.req;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 人员任职调整（人员列表行内编辑 / 人员资料的「账号信息」页签）：任职类型 / 开始时间 / 结束时间 / 主职 / 备注。
 * <p>
 * 定位到一条 t_user_org 靠 uoId（即该行 id，形如 userId|orgCode）。
 * org_code 不在这里动（调组织走组织移动），也不写 t_org_change_batch
 * —— 人员任职变动不是组织结构变更，混进组织台账会让批次查不清。
 * <p>
 * 主职是「一人一主职」的唯一写入口：把某条设为 true 时，服务层会把他其它在任主职降为兼职；
 * 传 null 表示这一项不动（老前端只提交三项时行为不变）。
 * <p>
 * 不继承 OrgOpReq：那套是组织变更单的公共上下文（changeTitle / effectiveTime），这里没有批次。
 */
@Data
public class OrgUserUpdateReq {
    /** 任职记录 id（t_user_org.id） */
    private String uoId;
    /** 1 正式 2 兼职 3 借调 4 临时 */
    private Integer employmentType;
    /** 任职开始时间，必填 */
    private LocalDateTime startTime;
    /** 任职结束时间；传 null 表示改回「在任」 —— 这是唯一能把 end_time 清空的口径 */
    private LocalDateTime endTime;
    /** 主职标记；null = 不改。设 true 会把他其它在任主职降为兼职 */
    private Boolean isPrimary;
    /** 任职备注；null = 不改（老前端只提交四项时行为不变），空串 = 清空这一条任职的备注 */
    private String remark;
    /** 操作人（工号），只用于日志 */
    private String operator;
}
