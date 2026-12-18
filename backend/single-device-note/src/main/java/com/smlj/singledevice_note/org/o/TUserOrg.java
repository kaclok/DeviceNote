package com.smlj.singledevice_note.org.o;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 人员任职视图：t_user_org 关联 t_user / t_org 后的查询结果，对应「某组织下的人员列表」。
 * 一条记录 = 一条任职，所以同一人兼岗时会出现在多个组织下；
 * 带历史任职时同一人在同一组织也可能出现多条（职务变更留痕）。
 */
@Data
public class TUserOrg {
    /** 任职记录主键 = user_id|org_code，调岗/离岗用它定位 */
    private String uoId;
    /** 工号 */
    private String userId;
    /** 姓名 */
    private String userName;
    /** 手机号 */
    private String mobile;
    /** 用户状态：1 正常 2 禁用 3 锁定 */
    private Integer userStatus;
    /** 任职组织编码 */
    private String orgCode;
    /** 任职组织名称 */
    private String orgName;
    /** 任职组织全称（层级全路径，列表里做主职提示 / 组织列 tooltip 用） */
    private String orgFullName;
    /** 是否主组织 */
    private Boolean isPrimary;
    /** 任职类型：1 正式 2 兼职 3 借调 4 临时 */
    private Integer employmentType;
    /** 任职开始时间 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime startTime;
    /** 任职结束时间；null = 在任。带历史任职时用它区分是否已离岗 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime endTime;
    /** 姓名拼音首字母（A~Z，非汉字为 #），由库函数 py_initial 算好带出来，前端字母索引栏用 */
    private String nameInitial;
    /** 任职备注（新增人员时可填；列表不展示） */
    private String remark;
}
