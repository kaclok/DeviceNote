package com.smlj.singledevice_note.org.dao;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.TUser;
import com.smlj.singledevice_note.org.o.TUserOrg;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 组织架构库（10.8.54.24:5432/org，public 模式）。
 * ⚠️ 类级 @DS 切库：只读调用安全；若要包事务，事务必须由同样打了 @DS("org") 的外层开启
 * （见 OrgChangeService 类级注解），否则事务会拿到默认库 main 的连接，把数据写到别的库去。
 */
@DS("org")
@Mapper
@Repository
public interface OrgDao {

    /* ================= 查询 ================= */

    /** 直系子组织一页（含在任人数 userCount），排除已撤销；as_of 非空时取该时刻历史快照 */
    List<TOrg> queryChildOrgsPage(@Param("org_code") String orgCode,
                                  @Param("offset") int offset,
                                  @Param("page_size") int pageSize,
                                  @Param("as_of") String asOf);

    /** 与 queryChildOrgsPage 同条件的总数（口径共用 XML 里的 <sql>） */
    int countChildOrgs(@Param("org_code") String orgCode,
                       @Param("as_of") String asOf);

    /**
     * 拖拽排序用：该上级下**全部**未撤销直系子部门的编码与 sort_no，
     * 顺序与列表页完全一致（sort_no, org_code）—— 拖拽提交的是「第几页的新顺序」，
     * 服务端要按同一口径把这一页插回全量序列后再整体重排。
     */
    List<TOrg> queryChildOrgsForSort(@Param("org_code") String orgCode,
                                     @Param("as_of") String asOf);

    /** 与 queryUsersPage 同一条件，只取一页（limit/offset）；initial 为姓名首字母（A~Z / # / null=不筛） */
    List<TUserOrg> queryUsersPage(@Param("org_code") String orgCode,
                                  @Param("is_direct") boolean isDirect,
                                  @Param("is_need_history") boolean isNeedHistory,
                                  @Param("kw") String kw,
                                  @Param("initial") String initial,
                                  @Param("offset") int offset,
                                  @Param("page_size") int pageSize,
                                  @Param("as_of") String asOf);

    /** 与 queryUsersPage 同条件的总数，供分页器使用（口径共用 XML 里的 <sql>） */
    int countUsers(@Param("org_code") String orgCode,
                   @Param("is_direct") boolean isDirect,
                   @Param("is_need_history") boolean isNeedHistory,
                   @Param("kw") String kw,
                   @Param("initial") String initial,
                   @Param("as_of") String asOf);

    /** 单条任职（人员列表行内编辑的基线：拿它比对改了什么、判主职离任） */
    TUserOrg queryUserOrg(@Param("uo_id") String uoId);

    /**
     * 某个工号的全部任职（含历史、含跨部门的兼岗），人员资料页「账号信息」用。
     * 与人员列表同一份列口径（userOrgSelect），排序：在任优先 → 主职优先 → 开始时间倒序。
     */
    List<TUserOrg> queryUserPosts(@Param("user_id") String userId);

    /** 账号主数据（新增人员时判断「工号是否已存在」，存在就沿用、不覆盖） */
    TUser queryUser(@Param("user_id") String userId);

    /** 该人除本条之外的在任主职数；为 0 说明这条是唯一主职，不能直接结束 */
    int countOtherActivePrimary(@Param("user_id") String userId,
                                @Param("uo_id") String uoId);

    TOrg queryOrg(@Param("org_code") String orgCode);

    /** 全量组织（默认排除已撤销），供前端一次建树 */
    /**
     * 全量组织：as_of 为空走当前态 v_org_current；非空走库函数 org_current_at(as_of) 取该时刻的历史快照。
     */
    List<TOrg> queryAll(@Param("is_need_revoked") boolean isNeedRevoked,
                        @Param("as_of") String asOf);

    /** 同一上级下的重名数（已撤销的不算），excludeCode 用于改名时排除自己 */
    int countSiblingName(@Param("parent_org_code") String parentOrgCode,
                         @Param("org_name") String orgName,
                         @Param("exclude_code") String excludeCode);

    /** 某上级下已有的最大 3 位子序号，无下级返回 0 */
    int nextChildSeq(@Param("parent_org_code") String parentOrgCode);

    /** 未撤销的直接下级数（撤销前置校验） */
    int countChildren(@Param("org_code") String orgCode);

    /** 子树命中数：descendant 是 ancestor 的后代或自身时 >= 1（移动防环用，递归查当前版本） */
    int countSubtreeHits(@Param("ancestor_code") String ancestorCode,
                         @Param("descendant_code") String descendantCode);

    /** 本组织及全部下级在任人数 */
    int countActiveUsersInTree(@Param("org_code") String orgCode);

    /* ================= 组织写入 =================
     * B 方案：t_org 只存身份（org_code）+ 当前版本号（version_no）+ 当前态备注（remark）。
     * org_name / parent_org_code / org_type / org_status / sort_no 都是「版本属性」：
     * 往 t_org_version 插一行 = 成为新当前版本（触发器收口旧版、算版本号/时间、回写 version_no）。
     * org_full_name 与 remark（变更说明）按版本存在 t_org_version，v_org_current 直接取当前版本。
     * 指针用 version_no（同组织内 1,2,3）而不是自增 ver_id：主键重排/迁移不影响指向。
     */

    /** 身份表一行：仅 org_code；version_no 由版本触发器回写 */
    int insertOrg(TOrg org);

    /** 新组织首版（触发器按规则补全称；changeRemark 落版本说明） */
    int insertOrgVersion(TOrg org);

    /**
     * 统一更新生成新版本：当前版本逐个字段替换（null 保留原值），remark 为变更说明。
     * 新版本由触发器收口旧版、version_no + 1，并把 t_org.version_no 指向新版。
     */
    int insertOrgVersionPatch(@Param("org_code") String orgCode,
                              @Param("org_name") String orgName,
                              @Param("parent_org_code") String parentOrgCode,
                              @Param("org_type") Integer orgType,
                              @Param("org_status") Integer orgStatus,
                              @Param("sort_no") Integer sortNo,
                              @Param("org_full_name") String orgFullName,
                              @Param("remark") String remark);

    /** 改类型 / 改排序（拖拽批量调序用）：新版本 = 当前版本替换字段，全称保持原值 */
    int insertOrgVersionAttr(@Param("org_code") String orgCode,
                             @Param("org_type") Integer orgType,
                             @Param("sort_no") Integer sortNo,
                             @Param("remark") String remark);

    /** 只改备注：更新当前版本（valid_to='infinity'）的 remark，不新增版本 */
    int updateOrgVersionRemark(@Param("org_code") String orgCode,
                               @Param("remark") String remark);

    /** 按「名称/上级/类型」预览组织全称（与库函数 org_full_name_preview 同口径） */
    String previewFullName(@Param("org_name") String orgName,
                           @Param("parent_org_code") String parentOrgCode,
                           @Param("org_type") Integer orgType);

    /** 上级/名称/全称变更后，按层序级联同步后代全称（变化的各产一个新版本，备注由库函数生成），返回新增版本数 */
    int syncDescendantFullNames(@Param("org_code") String orgCode);

    /* ================= 任职写入 ================= */

    /**
     * 只改任职四项（类型 / 开始 / 结束 / 主职）。
     * ⚠️ 不能沿用 updateOrg 那种「非 null 才拼」的 &lt;set&gt;：这里 end_time 传 null 的语义是
     * 「改回在任」，要显式把列写成 null，否则「取消离任」永远做不到。
     */
    int updateUserPost(@Param("uo_id") String uoId,
                       @Param("employment_type") Integer employmentType,
                       @Param("start_time") LocalDateTime startTime,
                       @Param("end_time") LocalDateTime endTime,
                       @Param("is_primary") Boolean isPrimary);

    /**
     * 只改任职备注（人员资料「账号信息」页签里可改的那一列）。
     * 单开一条语句而不是塞进 updateUserPost：备注的「null = 不改」语义和 end_time 的
     * 「null = 清空」正好相反，同一条 SQL 里混着两种 null 语义最容易改出事故。
     * 备注传 null 即清空（调用方已把空串归一成 null）。
     */
    int updateUserPostRemark(@Param("uo_id") String uoId,
                             @Param("remark") String remark);

    /**
     * 把某人在其它在任任职上的主职标记清掉（主职转移的前半步）。
     * 库上已没有「一人一主职」的唯一约束（11-28 重建后全丢），只能靠这条 + updateUserPost 成对执行。
     * 只动在任（end_time is null）的记录，历史任职的 is_primary 保持原样留痕。
     */
    int clearOtherPrimary(@Param("user_id") String userId,
                          @Param("uo_id") String uoId);

    /**
     * 新增人员用的两笔写入：t_user 建账号（pwd 必须是密文）+ t_user_org 建任职。
     * 任职主键由服务层显式给（user_id|org_code）—— 库上该列的默认值是 gen_random_uuid()，
     * 不显式写就会破坏「id = user|org」这个全库不变量。
     */
    int insertUser(TUser user);

    /**
     * 人员资料（t_user 主数据）更新：姓名 / 出生日期 / 账号状态 / 备注。
     * 口令不在这里改（有独立重置流程），工号是主键也不动。
     */
    int updateUser(TUser user);

    int insertUserOrg(TUserOrg post);
}
