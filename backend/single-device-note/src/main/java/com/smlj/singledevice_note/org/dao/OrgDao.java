package com.smlj.singledevice_note.org.dao;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.TOrgChangeBatch;
import com.smlj.singledevice_note.org.o.TOrgChangeRelation;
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

    List<TOrg> queryChildren(@Param("org_code") String orgCode,
                             @Param("is_direct_children") boolean isDirectChildren);

    /** 直系子组织一页（含在任人数 userCount），排除已撤销 */
    List<TOrg> queryChildOrgsPage(@Param("org_code") String orgCode,
                                  @Param("offset") int offset,
                                  @Param("page_size") int pageSize);

    /** 与 queryChildOrgsPage 同条件的总数（口径共用 XML 里的 <sql>） */
    int countChildOrgs(@Param("org_code") String orgCode);

    /**
     * 拖拽排序用：该上级下**全部**未撤销直系子部门的编码与 sort_no，
     * 顺序与列表页完全一致（sort_no, org_code）—— 拖拽提交的是「第几页的新顺序」，
     * 服务端要按同一口径把这一页插回全量序列后再整体重排。
     */
    List<TOrg> queryChildOrgsForSort(@Param("org_code") String orgCode);

    /** 与 queryUsersPage 同一条件，只取一页（limit/offset）；initial 为姓名首字母（A~Z / # / null=不筛） */
    List<TUserOrg> queryUsersPage(@Param("org_code") String orgCode,
                                  @Param("is_direct") boolean isDirect,
                                  @Param("is_need_history") boolean isNeedHistory,
                                  @Param("kw") String kw,
                                  @Param("initial") String initial,
                                  @Param("offset") int offset,
                                  @Param("page_size") int pageSize);

    /** 与 queryUsersPage 同条件的总数，供分页器使用（口径共用 XML 里的 <sql>） */
    int countUsers(@Param("org_code") String orgCode,
                   @Param("is_direct") boolean isDirect,
                   @Param("is_need_history") boolean isNeedHistory,
                   @Param("kw") String kw,
                   @Param("initial") String initial);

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
    List<TOrg> queryAll(@Param("is_need_revoked") boolean isNeedRevoked);

    /** 同一上级下的重名数（已撤销的不算），excludeCode 用于改名时排除自己 */
    int countSiblingName(@Param("parent_org_code") String parentOrgCode,
                         @Param("org_name") String orgName,
                         @Param("exclude_code") String excludeCode);

    /** 某上级下已有的最大 3 位子序号，无下级返回 0 */
    int nextChildSeq(@Param("parent_org_code") String parentOrgCode);

    /** 某组织的全部直接下级编码（含已撤销，保证合并后树不脱节） */
    List<String> queryChildCodes(@Param("parent_org_code") String parentOrgCode);

    /** 未撤销的直接下级数（撤销前置校验） */
    int countChildren(@Param("org_code") String orgCode);

    /** 闭包表命中数：descendant 是 ancestor 的后代或自身时 >= 1（移动防环用） */
    int countSubtreeHits(@Param("ancestor_code") String ancestorCode,
                         @Param("descendant_code") String descendantCode);

    /** 本组织在任人数（不含下级） */
    int countActiveUsersInOrg(@Param("org_code") String orgCode);

    /** 本组织及全部下级在任人数 */
    int countActiveUsersInTree(@Param("org_code") String orgCode);

    /* ================= 组织写入 ================= */

    int insertOrg(TOrg org);

    /** 只更新非 null 字段：org_name / org_type / sort_no / remark */
    int updateOrg(TOrg org);

    int updateParent(@Param("org_code") String orgCode,
                     @Param("parent_org_code") String parentOrgCode,
                     @Param("sort_no") Integer sortNo);

    /**
     * 以 orgCode 为根重算整棵子树的 org_full_name：
     * 根节点 = prefix + '/' + org_name（prefix 为空则只取 org_name），子节点依次向下拼接。
     */
    int refreshFullNameTree(@Param("org_code") String orgCode,
                            @Param("prefix_full_name") String prefixFullName);

    int updateStatus(@Param("org_code") String orgCode,
                     @Param("org_status") Integer orgStatus);

    /** 全量重建闭包表：调库里的 rebuild_org_relation()，不在 Java 侧复制一份递归逻辑 */
    int rebuildRelation();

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

    /* ================= 合并 / 拆分的人员迁移 ================= */

    /**
     * 合并冲突预检：在 source 有在任任职、在 target 只有历史任职（无一在任）的人。
     * 这批人若把 id 改成 user|target 会和历史行撞车，必须先人工处理。
     */
    List<String> queryMergeIdCollisions(@Param("source_org_code") String sourceOrgCode,
                                        @Param("target_org_code") String targetOrgCode);

    /** 合并：结束「该人在 target 已有在任任职」的 source 在任任职（保留历史轨迹） */
    int endConflictPosts(@Param("source_org_code") String sourceOrgCode,
                         @Param("target_org_code") String targetOrgCode,
                         @Param("execute_time") LocalDateTime executeTime);

    /** 合并：上一步结束的若是主职，把该人在 target 的在任任职提为主职，避免出现「有任职却无主职」 */
    int promoteTargetPrimary(@Param("source_org_code") String sourceOrgCode,
                             @Param("target_org_code") String targetOrgCode,
                             @Param("execute_time") LocalDateTime executeTime);

    /** 合并：source 剩余在任任职整条迁到 target（org_code 与 id 一起改） */
    int movePosts(@Param("source_org_code") String sourceOrgCode,
                  @Param("target_org_code") String targetOrgCode);

    /** 拆分：把指定人员的在任任职从 source 迁到 target */
    int moveUserPosts(@Param("source_org_code") String sourceOrgCode,
                      @Param("target_org_code") String targetOrgCode,
                      @Param("user_ids") List<String> userIds);

    /** 拆分校验：这批人里在 source 有在任任职的人数（应等于去重后的人数） */
    int countActivePostsOfUsers(@Param("org_code") String orgCode,
                                @Param("user_ids") List<String> userIds);

    /* ================= 变更单 ================= */

    int insertChangeBatch(TOrgChangeBatch batch);

    int insertChangeRelations(@Param("list") List<TOrgChangeRelation> list);
}
