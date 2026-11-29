package com.smlj.singledevice_note.org.dao;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.TOrgChangeBatch;
import com.smlj.singledevice_note.org.o.TOrgChangeRelation;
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

    /** 与 queryUsersPage 同一条件，只取一页（limit/offset） */
    List<TUserOrg> queryUsersPage(@Param("org_code") String orgCode,
                                  @Param("is_direct") boolean isDirect,
                                  @Param("is_need_history") boolean isNeedHistory,
                                  @Param("kw") String kw,
                                  @Param("offset") int offset,
                                  @Param("page_size") int pageSize);

    /** 与 queryUsersPage 同条件的总数，供分页器使用（口径共用 XML 里的 <sql>） */
    int countUsers(@Param("org_code") String orgCode,
                   @Param("is_direct") boolean isDirect,
                   @Param("is_need_history") boolean isNeedHistory,
                   @Param("kw") String kw);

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
