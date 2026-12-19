package com.smlj.singledevice_note.org.o.req;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 新增人员（人员列表「+」）：在指定组织下给某人建一条任职。
 * <p>
 * 工号在 t_user 里不存在时顺手建账号（姓名/生日取本请求）；
 * 已存在则沿用账号，姓名与生日不覆盖 —— 账号是主数据，不在这个入口改。
 * <p>
 * 唯一性口径只有一条：t_user_org.id = userId|orgCode，已存在即「用户已存在」。
 * 只留日志，不记组织台账。
 */
@Data
public class OrgUserCreateReq {
    /** 任职挂在哪个组织下（取左侧当前选中组织） */
    private String orgCode;
    /** 6 位工号 */
    private String userId;
    /** 姓名，仅在 t_user 里没有这个工号时必填 */
    private String userName;
    /** 8 位生日 yyyyMMdd（对应 t_user.mobile 的历史口径），选填 */
    private String mobile;
    /** 账号状态 1 正常 2 禁用 3 锁定，默认 1；账号已存在（沿用原账号）时不生效 */
    private Integer userStatus;
    /** 账号备注（t_user.remark），只在新建账号时写入；不传则记「组织架构新增」 */
    private String userRemark;
    /** 1 正式 2 兼职 3 借调 4 临时，默认 1 */
    private Integer employmentType;
    /** 任职开始时间，默认当前时间 */
    private LocalDateTime startTime;
    /** 是否主职；null = 由服务端定（该人还没有主职就设为主职） */
    private Boolean isPrimary;
    /** 任职备注，选填 */
    private String remark;
    /** 操作人（工号）：解析其当前任职版本ID 记到 t_user.create_by，同时写日志 */
    private String operator;
}
