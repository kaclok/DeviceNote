package com.smlj.singledevice_note.org.o;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户账号，对应 org 库 public.t_user。主键 user_id 就是 6 位工号，不是自增 id。
 * <p>
 * ⚠️ mobile 存的是 HR 口径的 8 位生日（如 19811128），不是手机号 ——
 * 迁移时从 train.t_user.idCard 灌进来，2921 行全部是 8 位数字。
 */
@Data
public class TUser {
    /** 工号（6 位） */
    private String userId;
    /** BCrypt 密文；库里不允许明文，写入前一律过 PwdUtil.encrypt */
    private String pwd;
    /** 姓名 */
    private String userName;
    /** 8 位生日 yyyyMMdd（历史口径，非手机号） */
    private String mobile;
    /** 1 正常 2 禁用 3 锁定 */
    private Integer userStatus;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime pwdUpdateTime;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime lastLoginTime;
    /** 创建人当时任职的版本ID（t_user_org_version.ver_id，优先在任主职；不是 user_id，也不是 t_user_org.id） */
    private Long createBy;
    /** 最近更新人当时任职的版本ID（t_user_org_version.ver_id，优先在任主职） */
    private Long updateBy;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createTime;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updateTime;
    private String remark;
}
