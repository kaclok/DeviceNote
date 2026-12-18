package com.smlj.singledevice_note.logic.controller;

import com.smlj.singledevice_note.core.o.to.Result;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.TUser;
import com.smlj.singledevice_note.org.o.TUserOrg;
import com.smlj.singledevice_note.org.o.req.OrgCreateReq;
import com.smlj.singledevice_note.org.o.req.OrgSortReq;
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

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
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
            @RequestParam(value = "pageSize", required = false) Integer pageSize,
            @RequestParam(value = "as_of", required = false) String asOf) {
        try {
            if (orgCode == null || orgCode.isBlank()) return Result.fail("org_code 不能为空");
            String ts = checkAsOf(asOf);
            return Result.success(orgService.queryChildrenPage(orgCode.trim(), pageNo, pageSize, ts));
        } catch (IllegalArgumentException e) {
            return Result.fail(400, e.getMessage());
        } catch (Exception e) {
            log.error("查询直系子组织分页失败 org_code={} as_of={}", orgCode, asOf, e);
            return Result.fail(e.getMessage());
        }
    }

    /** as_of 归一：空/空白 → null；非空必须是 yyyy-MM-ddTHH:mm:ss，否则抛 IllegalArgumentException(400) */
    private String checkAsOf(String asOf) {
        String ts = asOf == null ? "" : asOf.trim();
        if (ts.isEmpty()) return null;
        try {
            LocalDateTime.parse(ts);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("as_of 格式应为 yyyy-MM-ddTHH:mm:ss");
        }
        return ts;
    }

    /**
     * 全量组织（默认排除已撤销）。前端拿它一次建树，搜索/展开都在本地做。
     * is_need_revoked = true 时把已撤销的也带上（管理页需要看撤销态时用）。
     * as_of = 历史时刻（yyyy-MM-ddTHH:mm:ss，按 Asia/Shanghai 解释）：传了则返回该时刻的历史组织快照，
     * 不传走当前态；搜索（名称/编码）由前端在这份快照上本地过滤。
     */
    @GetMapping("/org/all")
    public Result<List<TOrg>> all(
            @RequestParam(value = "is_need_revoked", defaultValue = "false") boolean isNeedRevoked,
            @RequestParam(value = "as_of", required = false) String asOf) {
        try {
            return Result.success(orgService.queryAll(isNeedRevoked, checkAsOf(asOf)));
        } catch (IllegalArgumentException e) {
            return Result.fail(400, e.getMessage());
        } catch (Exception e) {
            log.error("查询组织全量失败 is_need_revoked={} as_of={}", isNeedRevoked, asOf, e);
            return Result.fail(e.getMessage());
        }
    }

    /**
     * 某组织的人员列表（分页）。
     * is_direct = true（默认）→ 只要挂在本组织的人，不含子部门 / 孙部门；
     * is_direct = false       → 本组织 + 全部下级组织（递归展开当前版本树）。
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
            @RequestParam(value = "pageSize", required = false) Integer pageSize,
            @RequestParam(value = "as_of", required = false) String asOf) {
        try {
            if (orgCode == null || orgCode.isBlank()) return Result.fail("org_code 不能为空");
            return Result.success(orgService.queryUsersPage(
                    orgCode.trim(), isDirect, isNeedHistory, kw == null ? null : kw.trim(),
                    initial, pageNo, pageSize, checkAsOf(asOf)));
        } catch (IllegalArgumentException e) {
            return Result.fail(400, e.getMessage());
        } catch (Exception e) {
            log.error("查询组织人员失败 org_code={} is_direct={} is_need_history={} kw={} initial={} as_of={}",
                    orgCode, isDirect, isNeedHistory, kw, initial, asOf, e);
            return Result.fail(e.getMessage());
        }
    }

    /* ================= 变更（一个接口 = 一次事务） ================= */

    /**
     * 新建组织。org_code 由服务端按「上级编码 + 3 位序号」生成，不用前端传。
     * 返回 {orgCode}。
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
     * 组织统一更新：更名、调整上级、停用/启用/撤销、改排序、改全称、改类型、改备注都在这里。
     * 只传要改的字段（null = 不改）；任何真实改动都会生成新版本（version_no+1）并写变更说明。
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
     * 任职调整（人员列表行内编辑 / 人员资料「账号信息」页签）：类型 / 开始时间 / 结束时间 / 主职 / 备注。
     * 一条 = 一条 t_user_org（uoId 定位），不动 org_code。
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
     * 工号是主键，不在这里改。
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
     * 避免前端拿页内序号写回后与其它页撞值。返回 {orgCode}。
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
