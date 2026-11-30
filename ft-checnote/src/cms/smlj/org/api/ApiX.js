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

    // 人员分页：{org_code, is_direct, is_need_history, kw, initial, pageNo, pageSize}
    // → {rows,total,pageNo,pageSize}；initial 是单个字母（A~Z），索引栏点哪个就筛哪个
    static getOrgUsers(paras, signal) {
        return axiosR.get("x/org/users", {params: paras, signal})
    }

    // 人员资料（t_user 那一行）：{user_id} → {userId,userName,mobile,userStatus,remark,createTime,...}
    static getUserProfile(paras, signal) {
        return axiosR.get("x/user/get", {params: paras, signal})
    }

    // 检测工号在 t_user 里有没有账号（新增人员页工号框的「检测」）：
    //   {user_id} → {exists:false} 或 {exists:true, userId, userName, userStatus, postCount}
    // 不存在也是 200（合法结果），别拿 getUserProfile 的「账号不存在」失败来判别
    static checkUserExists(paras, signal) {
        return axiosR.get("x/user/exists", {params: paras, signal})
    }

    // 检测某工号是否已在某组织下有任职（含历史）：编辑人员「新增任职」页的「检测」按钮：
    //   {user_id, org_code} → {exists:false} 或 {exists:true, endTime, isPrimary}
    // 没有任职也是 200（合法结果），别拿 createUserPost 的 400「用户已存在」来判别
    static checkUserPostExists(paras, signal) {
        return axiosR.get("x/user/post-exists", {params: paras, signal})
    }

    // 检测组织编码是否已被占用（新建组织页编码框的「检测」）：
    //   {org_code} → {exists:false} 或 {exists:true, orgName, orgStatus}
    // 没被占用也是 200（合法结果），别拿 createOrg 的「编码已存在」400 来判别
    static checkOrgCodeExists(paras, signal) {
        return axiosR.get("x/org/code-exists", {params: paras, signal})
    }

    // 该工号的全部任职（含历史 / 兼岗，在任优先）：{user_id} → [TUserOrg]
    // 人员资料页「任职列表」页签用（页内就地改，提交走 updateUserPost）
    static getUserPosts(paras, signal) {
        return axiosR.get("x/user/orgs", {params: paras, signal})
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

    // 任职调整：{uoId, employmentType, startTime, endTime}，endTime 传 null = 改回在任
    static updateUserPost(paras, signal) {
        return axiosR.post("x/org/user/update", paras, {signal})
    }

    // 新增人员 / 新增任职共用：{orgCode, userId, userName, mobile, userStatus, employmentType, startTime, isPrimary, remark}
    // 新增人员页在提交前会先查工号（checkUserExists），已存在的在这里走不到；
    // 新增任职（编辑模式）工号必然已有账号，后端沿用原账号、不覆盖姓名/生日/状态/备注，只加这一条任职。
    // user_id + org_code 已有任职（含已离任）→ 400，所以同组织不会出现第二条
    static createUserPost(paras, signal) {
        return axiosR.post("x/org/user/create", paras, {signal})
    }

    // 人员资料更新：{userId, userName, mobile, userStatus, remark}
    static updateUserProfile(paras, signal) {
        return axiosR.post("x/user/update", paras, {signal})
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
