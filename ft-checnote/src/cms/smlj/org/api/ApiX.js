import {axiosInst as axiosR} from "@/framework/services/net/AxiosInst.js"

/**
 * 组织架构 - 后端接口层（对接 CUserOrg，controller 前缀 /x）
 *
 * 注意：axios.get / axios.post 的第三参 config 里放 params（query）与 signal。
 * - 查询类接口全部是 @RequestParam → 走 params
 * - 变更类接口是 @RequestBody → 第二参传 body，第三参只放 signal
 */
export class ApiX {
    /* ---------------- 查询 ---------------- */
    // 全量组织（默认不含已撤销），前端一次建树
    static getAllOrgs(paras, signal) {
        return axiosR.get("x/org/all", {params: paras, signal})
    }

    // 单个组织详情（编辑面板回显）
    static getOrg(paras, signal) {
        return axiosR.get("x/org/get", {params: paras, signal})
    }

    // 子组织列表（is_direct_children 默认 true）
    static getChildren(paras, signal) {
        return axiosR.get("x/org/children", {params: paras, signal})
    }

    // 直系子组织分页：{org_code, pageNo, pageSize} → {rows,total,pageNo,pageSize}，行内带 userCount
    static getChildOrgsPage(paras, signal) {
        return axiosR.get("x/org/childrenPage", {params: paras, signal})
    }

    // 人员分页：{org_code, is_direct, is_need_history, kw, pageNo, pageSize}
    static getOrgUsers(paras, signal) {
        return axiosR.get("x/org/users", {params: paras, signal})
    }

    // 新建弹窗默认值：{parent_org_code} → {parentOrgName, parentOrgFullName, nextOrgCode, nextSortNo}
    static getCreateDefaults(paras, signal) {
        return axiosR.get("x/org/createDefaults", {params: paras, signal})
    }

    /* ---------------- 变更（一次调用 = 一个事务 = 一个变更批次） ---------------- */
    static createOrg(paras, signal) {
        return axiosR.post("x/org/create", paras, {signal})
    }

    static updateOrg(paras, signal) {
        return axiosR.post("x/org/update", paras, {signal})
    }

    static moveOrg(paras, signal) {
        return axiosR.post("x/org/move", paras, {signal})
    }

    // 拖拽调序：只提交本页新顺序 {parentOrgCode, pageNo, pageSize, orgCodes}，sort_no 由后端全量重排
    static sortOrgs(paras, signal) {
        return axiosR.post("x/org/sort", paras, {signal})
    }

    // 停用 / 启用：只切 org_status（2 ↔ 1），不动人员、不级联下级
    static enableOrg(paras, signal) {
        return axiosR.post("x/org/enable", paras, {signal})
    }

    static disableOrg(paras, signal) {
        return axiosR.post("x/org/disable", paras, {signal})
    }

    static revokeOrg(paras, signal) {
        return axiosR.post("x/org/revoke", paras, {signal})
    }
}
