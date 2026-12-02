package com.smlj.singledevice_note.logic.controller;

import com.smlj.singledevice_note.core.o.to.Result;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.TUser;
import com.smlj.singledevice_note.org.o.TUserOrg;
import com.smlj.singledevice_note.org.o.req.OrgCreateReq;
import com.smlj.singledevice_note.org.o.req.OrgMergeReq;
import com.smlj.singledevice_note.org.o.req.OrgMoveReq;
import com.smlj.singledevice_note.org.o.req.OrgRenameReq;
import com.smlj.singledevice_note.org.o.req.OrgRevokeReq;
import com.smlj.singledevice_note.org.o.req.OrgSortReq;
import com.smlj.singledevice_note.org.o.req.OrgSplitReq;
import com.smlj.singledevice_note.org.o.req.OrgStatusReq;
import com.smlj.singledevice_note.org.o.req.OrgUpdateReq;
import com.smlj.singledevice_note.org.o.req.OrgUserCreateReq;
import com.smlj.singledevice_note.org.o.req.OrgUserProfileReq;
import com.smlj.singledevice_note.org.o.req.OrgUserUpdateReq;
import com.smlj.singledevice_note.org.service.OrgChangeService;
import com.smlj.singledevice_note.org.service.OrgService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 组织架构接口。数据来自 org 库（orgDao 上 @DS("org")）。
 * ⚠️ 本类不要加 @Transactional：事务开在 OrgChangeService（类级 @DS("org")）里，
 * 由「切库在外、事务在内」保证事务连接落在 org 库；在这里套事务会让 @DS 失效。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/x")
@Tag(name = "CUserOrg", description = "组织架构相关操作")
public class CUserOrg {
    private final OrgService orgService;
    private final OrgChangeService orgChangeService;

    /* ================= 查询 ================= */

    /**
     * 直系子组织列表（分页）。
     * 只含 parent_org_code = 该组织，排除已撤销；每行带 userCount（该组织在任人数，不含下级）。
     * 返回 {rows,total,pageNo,pageSize}（与其它列表接口同一结构）。
     */
    @GetMapping("/org/childrenPage")
    public Result<Map<String, Object>> childrenPage(
            @RequestParam("org_code") String orgCode,
            @RequestParam(value = "pageNo", required = false) Integer pageNo,
            @RequestParam(value = "pageSize", required = false) Integer pageSize) {
        try {
            if (orgCode == null || orgCode.isBlank()) return Result.fail("org_code 不能为空");
            return Result.success(orgService.queryChildrenPage(orgCode.trim(), pageNo, pageSize));
        } catch (Exception e) {
            log.error("查询直系子组织分页失败 org_code={}", orgCode, e);
            return Result.fail(e.getMessage());
        }
    }

    /**
     * 全量组织（默认排除已撤销）。前端拿它一次建树，搜索/展开都在本地做。
     * is_need_revoked = true 时把已撤销的也带上（管理页需要看撤销态时用）。
     */
    @GetMapping("/org/all")
    public Result<List<TOrg>> all(
            @RequestParam(value = "is_need_revoked", defaultValue = "false") boolean isNeedRevoked) {
        try {
            return Result.success(orgService.queryAll(isNeedRevoked));
        } catch (Exception e) {
            log.error("查询组织全量失败 is_need_revoked={}", isNeedRevoked, e);
            return Result.fail(e.getMessage());
        }
    }

    /**
     * 某组织的人员列表（分页）。
     * is_direct = true（默认）→ 只要挂在本组织的人，不含子部门 / 孙部门；
     * is_direct = false       → 本组织 + 全部下级组织（闭包表展开）。
     * is_need_history = true（默认）→ 含历史任职（end_time 非空的也返回）；
     * is_need_history = false       → 只取在任。
     * kw → 姓名 / 工号模糊匹配。
     * 一条记录 = 一条任职，兼岗人员会在每个任职组织下各出现一次。
     * 返回 {rows,total,pageNo,pageSize}（与其它列表接口同一结构）。
     */
    @GetMapping("/org/users")
    public Result<Map<String, Object>> users(
            @RequestParam("org_code") String orgCode,
            @RequestParam(value = "is_direct", defaultValue = "true") boolean isDirect,
            @RequestParam(value = "is_need_history", defaultValue = "true") boolean isNeedHistory,
            @RequestParam(value = "kw", required = false) String kw,
            @RequestParam(value = "initial", required = false) String initial,
            @RequestParam(value = "pageNo", required = false) Integer pageNo,
            @RequestParam(value = "pageSize", required = false) Integer pageSize) {
        try {
            if (orgCode == null || orgCode.isBlank()) return Result.fail("org_code 不能为空");
            return Result.success(orgService.queryUsersPage(
                    orgCode.trim(), isDirect, isNeedHistory, kw == null ? null : kw.trim(),
                    initial, pageNo, pageSize));
        } catch (Exception e) {
            log.error("查询组织人员失败 org_code={} is_direct={} is_need_history={} kw={} initial={}",
                    orgCode, isDirect, isNeedHistory, kw, initial, e);
            return Result.fail(e.getMessage());
        }
    }

    /* ================= 变更（一个接口 = 一次事务 = 一个变更批次） ================= */

    /**
     * 新建组织。org_code 由服务端按「上级编码 + 3 位序号」生成，不用前端传。
     * 返回 {batchNo, orgCode}。
     */
    @PostMapping("/org/create")
    public Result<Map<String, Object>> create(@RequestBody OrgCreateReq req) {
        try {
            return Result.success(orgChangeService.create(req));
        } catch (Exception e) {
            return fail("新建组织失败", e);
        }
    }

    /**
     * 新建弹窗的默认值：{parentOrgCode, parentOrgName, parentOrgFullName, nextOrgCode, nextSortNo}。
     * 编码 / 排序 / 全称的生成规则只在后端一份，前端拿来预填，不再各算一套。
     * 上级已停用 / 已撤销、层级到顶、序号用尽时直接 400，弹窗不开。
     */
    @GetMapping("/org/createDefaults")
    public Result<Map<String, Object>> createDefaults(@RequestParam("parent_org_code") String parentOrgCode) {
        try {
            return Result.success(orgChangeService.createDefaults(parentOrgCode));
        } catch (Exception e) {
            return fail("获取新建默认值失败", e);
        }
    }

    /**
     * 检测组织编码是否已被占用：新建组织页编码框的「检测」按钮用。
     * 与 /user/exists 同一思路：编码没人用是合法结果，一律 200 + exists，不拿 /org/create
     * 的「编码已存在」400 来判别。存在时回组织名与状态（已撤销的组织不在树里，但编码同样占着）。
     */
    @GetMapping("/org/code-exists")
    public Result<Map<String, Object>> orgCodeExists(@RequestParam("org_code") String orgCode) {
        String code = orgCode == null ? "" : orgCode.trim();
        if (code.isEmpty()) return Result.fail(400, "org_code 不能为空");
        try {
            TOrg o = orgService.queryOrg(code);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("exists", o != null);
            if (o != null) {
                m.put("orgName", o.getOrgName());
                m.put("orgStatus", o.getOrgStatus());
            }
            return Result.success(m);
        } catch (Exception e) {
            return fail("检测组织编码失败", e);
        }
    }

    /**
     * 组织属性更新：只改 org_type / sort_no / remark（不动名称、不动上级）。
     * 更名走 /x/org/rename，换上级走 /x/org/move —— 一个动作一个入口。
     * 只传要改的字段；一个字段都没变返回 400。
     */
    @PostMapping("/org/update")
    public Result<Map<String, Object>> update(@RequestBody OrgUpdateReq req) {
        try {
            return Result.success(orgChangeService.update(req));
        } catch (Exception e) {
            return fail("更新组织失败", e);
        }
    }

    /**
     * 组织更名：只改 org_name，重算整棵子树的 org_full_name，批次类型记 RENAME。
     * 属性（类型/排序/备注）走 /x/org/update，换上级走 /x/org/move。
     */
    @PostMapping("/org/rename")
    public Result<Map<String, Object>> rename(@RequestBody OrgRenameReq req) {
        try {
            return Result.success(orgChangeService.rename(req));
        } catch (Exception e) {
            return fail("组织更名失败", e);
        }
    }

    /**
     * 任职调整（人员列表行内编辑 / 人员资料「账号信息」页签）：类型 / 开始时间 / 结束时间 / 主职 / 备注。
     * 一条 = 一条 t_user_org（uoId 定位），不动 org_code，也不记组织变更批次。
     * endTime 传 null 表示改回「在任」；isPrimary / remark 传 null 表示不改，remark 传空串表示清空。
     * 主职置 true 会把该人其它在任主职降为兼职；取消 / 结束唯一主职会被服务层拒绝。
     */
    @PostMapping("/org/user/update")
    public Result<Map<String, Object>> updateUserPost(@RequestBody OrgUserUpdateReq req) {
        try {
            return Result.success(orgChangeService.updateUserPost(req));
        } catch (Exception e) {
            return fail("更新任职失败", e);
        }
    }

    /**
     * 新增人员：在 orgCode 下给 userId 建一条任职；工号在 t_user 里不存在时连带建账号（初始口令 123456）。
     * 工号 + 组织已经有一条任职（含历史）时返回 400「用户已存在」。
     * 返回 {uoId, userId, userName, userCreated, isPrimary, demoted, initPwd?}。
     */
    @PostMapping("/org/user/create")
    public Result<Map<String, Object>> createUserPost(@RequestBody OrgUserCreateReq req) {
        try {
            return Result.success(orgChangeService.createUserPost(req));
        } catch (Exception e) {
            return fail("新增人员失败", e);
        }
    }

    /* ================= 人员资料（t_user 主数据） ================= */

    /**
     * 人员资料详情：t_user 那一行（工号 / 姓名 / 出生日期 / 账号状态 / 备注 + 几个时间戳）。
     * 口令哈希不外发（OrgService 里置空），编辑页也不提供改口令 —— 那是独立的重置流程。
     */
    @GetMapping("/user/get")
    public Result<TUser> userGet(@RequestParam("user_id") String userId) {
        try {
            if (userId == null || userId.isBlank()) return Result.fail("user_id 不能为空");
            TUser u = orgService.queryUserProfile(userId.trim());
            if (u == null) return Result.fail("账号不存在：" + userId.trim());
            return Result.success(u);
        } catch (Exception e) {
            log.error("查询人员资料失败 user_id={}", userId, e);
            return Result.fail(e.getMessage());
        }
    }

    /**
     * 检测工号在 t_user 里有没有账号：新增人员页工号框后面的「检测」按钮用。
     * 不是错误场景（不存在是合法结果），所以一律 200 + `exists`，不要用 /user/get 的「账号不存在」失败来判别。
     * 存在时顺带回姓名 / 账号状态 / 名下任职数（含历史），用来让人确认「是这个人」再提交。
     */
    @GetMapping("/user/exists")
    public Result<Map<String, Object>> userExists(@RequestParam("user_id") String userId) {
        String uid = userId == null ? "" : userId.trim();
        if (uid.isEmpty()) return Result.fail(400, "user_id 不能为空");
        try {
            TUser u = orgService.queryUserProfile(uid);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("exists", u != null);
            if (u != null) {
                m.put("userId", u.getUserId());
                m.put("userName", u.getUserName());
                m.put("userStatus", u.getUserStatus());
                m.put("postCount", orgService.queryUserPosts(uid).size());
            }
            return Result.success(m);
        } catch (Exception e) {
            return fail("检测工号失败", e);
        }
    }

    /**
     * 检测某工号是否已在某组织下有任职（含历史）：编辑人员「新增任职」页的「检测」按钮用。
     * 与 /user/exists 同一思路：没有任职是合法结果，一律 200 + exists，不拿 /org/user/create
     * 的 400「用户已存在」来判别。存在时回这条任职的在任状态与主职标记，方便提示里说清。
     */
    @GetMapping("/user/post-exists")
    public Result<Map<String, Object>> userPostExists(@RequestParam("user_id") String userId,
                                                      @RequestParam("org_code") String orgCode) {
        String uid = userId == null ? "" : userId.trim();
        String code = orgCode == null ? "" : orgCode.trim();
        if (uid.isEmpty() || code.isEmpty()) return Result.fail(400, "user_id 与 org_code 不能为空");
        try {
            TUserOrg uo = orgService.queryUserOrg(uid, code);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("exists", uo != null);
            if (uo != null) {
                m.put("endTime", uo.getEndTime());
                m.put("isPrimary", Boolean.TRUE.equals(uo.getIsPrimary()));
            }
            return Result.success(m);
        } catch (Exception e) {
            return fail("检测任职失败", e);
        }
    }

    /**
     * 某个工号的全部任职（含历史与跨部门兼岗），人员资料页「账号信息」页签用。
     * 编辑模式下这一页可改主职 / 任职类型 / 结束时间 / 备注，保存走 /org/user/update 逐条提交；
     * 开始时间与所属组织在这里只读（调岗走组织移动，不靠改任职）。
     */
    @GetMapping("/user/orgs")
    public Result<List<TUserOrg>> userOrgs(@RequestParam("user_id") String userId) {
        try {
            if (userId == null || userId.isBlank()) return Result.fail("user_id 不能为空");
            return Result.success(orgService.queryUserPosts(userId.trim()));
        } catch (Exception e) {
            log.error("查询人员任职失败 user_id={}", userId, e);
            return Result.fail(e.getMessage());
        }
    }

    /**
     * 编辑人员资料：姓名 / 出生日期 / 账号状态 / 备注。
     * 与 /org/user/update（任职调整）分工不同：这里改「他是谁」，那里改「他挂在哪个组织」，
     * 两者都不写组织变更批次。工号是主键，不在这里改。
     */
    @PostMapping("/user/update")
    public Result<Map<String, Object>> userUpdate(@RequestBody OrgUserProfileReq req) {
        try {
            return Result.success(orgChangeService.updateUserProfile(req));
        } catch (Exception e) {
            return fail("更新人员资料失败", e);
        }
    }

    /**
     * 拖拽调整同级顺序。只收「这一页的新顺序」（orgCodes），sort_no 由服务端按全量序列重排，
     * 避免前端拿页内序号写回后与其它页撞值。返回 {batchNo, orgCode}。
     */
    @PostMapping("/org/sort")
    public Result<Map<String, Object>> sort(@RequestBody OrgSortReq req) {
        try {
            return Result.success(orgChangeService.sort(req));
        } catch (Exception e) {
            return fail("调整组织顺序失败", e);
        }
    }

    /**
     * 调整所属上级。编码不变（org_code 永久唯一），只改 parent_org_code 与子树全名。
     * 会校验目标上级不是自己或自己的下级（防环）。
     */
    @PostMapping("/org/move")
    public Result<Map<String, Object>> move(@RequestBody OrgMoveReq req) {
        try {
            return Result.success(orgChangeService.move(req));
        } catch (Exception e) {
            return fail("调整上级失败", e);
        }
    }

    /**
     * 合并：多个组织并进 target。
     * 下级组织改挂 target、在任人员迁到 target、source 置为已撤销，并写 MERGE 映射。
     */
    @PostMapping("/org/merge")
    public Result<Map<String, Object>> merge(@RequestBody OrgMergeReq req) {
        try {
            return Result.success(orgChangeService.merge(req));
        } catch (Exception e) {
            return fail("合并组织失败", e);
        }
    }

    /**
     * 拆分：一个组织拆成多个平级新组织（建在 source 的上级下）。
     * 每个 target 指定分配的人员；拆分后 source 必须无在任人员，否则整体回滚。
     */
    @PostMapping("/org/split")
    public Result<Map<String, Object>> split(@RequestBody OrgSplitReq req) {
        try {
            return Result.success(orgChangeService.split(req));
        } catch (Exception e) {
            return fail("拆分组织失败", e);
        }
    }

    /**
     * 撤销：只置 org_status = 3，不删数据。
     * 前置条件：无未撤销下级、整棵子树无在任人员。
     */
    @PostMapping("/org/revoke")
    public Result<Map<String, Object>> revoke(@RequestBody OrgRevokeReq req) {
        try {
            return Result.success(orgChangeService.revoke(req));
        } catch (Exception e) {
            return fail("撤销组织失败", e);
        }
    }

    /**
     * 停用：置 org_status = 2。不删数据、不动人员、不级联下级（下级状态各自独立），可再启用。
     * 停用后不能再在其下新增下级，但本组织仍可改名/改属性。
     */
    @PostMapping("/org/disable")
    public Result<Map<String, Object>> disable(@RequestBody OrgStatusReq req) {
        try {
            return Result.success(orgChangeService.setStatus(req, false));
        } catch (Exception e) {
            return fail("停用组织失败", e);
        }
    }

    /** 启用：把停用态（org_status = 2）恢复为正常（1）。 */
    @PostMapping("/org/enable")
    public Result<Map<String, Object>> enable(@RequestBody OrgStatusReq req) {
        try {
            return Result.success(orgChangeService.setStatus(req, true));
        } catch (Exception e) {
            return fail("启用组织失败", e);
        }
    }

    /**
     * 参数/业务校验失败给 400 语义的提示，其余按 500（异常已由 service 的事务回滚）。
     * 系统异常不回吐原文：SQL 报错里带着表结构、SQL 片段与连接信息，对用户没意义还可能泄露；
     * 明细只写日志，前端拿到的是可读的一句。
     */
    private Result<Map<String, Object>> fail(String action, Exception e) {
        String msg = e.getMessage();
        if (e instanceof IllegalArgumentException) {
            log.warn("{}：{}", action, msg);
            return Result.fail(400, msg);
        }
        log.error(action, e);
        return Result.fail(action + "：服务器内部错误，请稍后重试");
    }
}
