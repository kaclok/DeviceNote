package com.smlj.singledevice_note.org.o.req;

import lombok.Data;

/**
 * 人员资料（t_user 主数据）编辑：姓名 / 出生日期 / 账号状态 / 备注。
 * <p>
 * 与 {@link OrgUserUpdateReq}（任职调整）是两件事：
 * 那条改「在哪个组织、什么任职类型、什么时候开始结束」，这条改「这个人是谁」。
 * 工号是主键，不在这里改；口令有独立的重置流程，也不在这里改。
 * 两者都只留日志，不记组织台账。
 */
@Data
public class OrgUserProfileReq {
    /** 6 位工号（定位用，不可改） */
    private String userId;
    /** 姓名，必填 */
    private String userName;
    /** 8 位生日 yyyyMMdd（t_user.mobile 的历史口径，不是手机号）；留空 = 清空 */
    private String mobile;
    /** 1 正常 2 禁用 3 锁定；null = 不改 */
    private Integer userStatus;
    /** 备注，留空 = 清空 */
    private String remark;
    /** 操作人（工号）：解析其当前任职版本ID 记到 t_user.update_by，同时写日志 */
    private String operator;
}
