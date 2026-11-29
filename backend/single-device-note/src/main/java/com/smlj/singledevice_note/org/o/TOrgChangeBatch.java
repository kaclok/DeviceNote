package com.smlj.singledevice_note.org.o;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 组织变更批次，对应 org 库 public.t_org_change_batch。
 * 一次接口调用 = 一个批次；本模块的所有变更都即时执行，所以落库状态直接是 EXECUTED。
 */
@Data
public class TOrgChangeBatch {
    /** 批次号，主键；OB + yyyyMMddHHmmss + 3 位随机 */
    private String batchNo;
    /** CREATE / RENAME / MOVE / MERGE / SPLIT / CANCEL / UPDATE */
    private String changeType;
    /** 变更标题，如「合并：营销管理部 ← 营销一部」 */
    private String changeTitle;
    /** DRAFT / APPROVED / EXECUTED / CANCELLED */
    private String batchStatus;
    /** 执行人工号 */
    private String executeUserId;
    /** 生效时间 */
    private LocalDateTime effectiveTime;
    private LocalDateTime createTime;
    /** 实际执行时间 */
    private LocalDateTime executeTime;
    private String remark;
}
