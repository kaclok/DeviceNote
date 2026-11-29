package com.smlj.singledevice_note.logic.controller;

import com.smlj.singledevice_note.core.o.to.Result;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.req.OrgCreateReq;
import com.smlj.singledevice_note.org.o.req.OrgMergeReq;
import com.smlj.singledevice_note.org.o.req.OrgMoveReq;
import com.smlj.singledevice_note.org.o.req.OrgRevokeReq;
import com.smlj.singledevice_note.org.o.req.OrgSortReq;
import com.smlj.singledevice_note.org.o.req.OrgSplitReq;
import com.smlj.singledevice_note.org.o.req.OrgStatusReq;
import com.smlj.singledevice_note.org.o.req.OrgUpdateReq;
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
     * 子组织列表。
     * is_direct_children = true（默认）→ 只要直接下级；
     * is_direct_children = false       → 以该 org_code 为根的全部后代（子、孙……任意层级）。
     * 实现走闭包表 t_org_relation，一条 join 出结果，不做递归。
     * 返回按层级分层、层内按 sort_no 排序，父节点一定排在其子节点之前。
     */
    @GetMapping("/org/children")
    public Result<List<TOrg>> children(
            @RequestParam("org_code") String orgCode,
            @RequestParam(value = "is_direct_children", defaultValue = "true") boolean isDirectChildren) {
        try {
            if (orgCode == null || orgCode.isBlank()) return Result.fail("org_code 不能为空");
            return Result.success(orgService.queryChildren(orgCode.trim(), isDirectChildren));
        } catch (Exception e) {
            log.error("查询子组织失败 org_code={} is_direct_children={}", orgCode, isDirectChildren, e);
            return Result.fail(e.getMessage());
        }
    }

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

    /** 单个组织详情（编辑面板回显用）。不存在返回空 data。 */
    @GetMapping("/org/get")
    public Result<TOrg> get(@RequestParam("org_code") String orgCode) {
        try {
            if (orgCode == null || orgCode.isBlank()) return Result.fail("org_code 不能为空");
            return Result.success(orgService.queryOrg(orgCode.trim()));
        } catch (Exception e) {
            log.error("查询组织详情失败 org_code={}", orgCode, e);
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
            @RequestParam(value = "pageNo", required = false) Integer pageNo,
            @RequestParam(value = "pageSize", required = false) Integer pageSize) {
        try {
            if (orgCode == null || orgCode.isBlank()) return Result.fail("org_code 不能为空");
            return Result.success(orgService.queryUsersPage(
                    orgCode.trim(), isDirect, isNeedHistory, kw == null ? null : kw.trim(), pageNo, pageSize));
        } catch (Exception e) {
            log.error("查询组织人员失败 org_code={} is_direct={} is_need_history={} kw={}",
                    orgCode, isDirect, isNeedHistory, kw, e);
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
     * 组织属性更新：更名 / 调整 sort_no / 调整 org_type / 改备注。
     * 只传要改的字段；改名会重算整棵子树的 org_full_name，批次类型记 RENAME，否则记 UPDATE。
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
