package com.smlj.singledevice_note.org.o.req;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 组织变更请求的公共字段：写 t_org_change_batch 用。
 */
@Data
public class OrgOpReq {
    /** 变更标题；不传则按类型自动生成（如「更名：营销管理部 → 营销部」） */
    private String changeTitle;
    /** 执行人工号，落 execute_user_id */
    private String operator;
    /** 生效时间；不传取当前时间 */
    private LocalDateTime effectiveTime;
}
