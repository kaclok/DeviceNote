import {ApiX} from "../api/ApiX.js"
import {isCanceled} from "@/framework/services/net/NetCancel.js"

/**
 * 组织架构 - 业务层
 *
 * 统一回调签名 (paras, signal, onBefore, onAfter)：
 *   onBefore()            → 请求前（置 loading）
 *   onAfter(ok, body)     → ok=true 时 body 是 axios 响应（业务体在 body.data），
 *                           ok=false 时 body 是失败体，交给 notifyError 统一提示
 * 主动取消（翻页 / 换组织 abort 上一次请求）不回调失败分支，
 * 否则过期请求的失败回调会把接管它的那次请求的列表与 loading 状态清掉。
 */
class SysX {
    /* ---------------- 查询 ---------------- */

    async getOrgAll(paras, signal, onBefore, onAfter) {
        onBefore?.()
        ApiX.getAllOrgs(paras, signal).then(succ => {
            onAfter?.(true, succ.data)
        }).catch(fail => {
            if (isCanceled(fail)) return
            onAfter?.(false, fail)
        })
    }

    async getOrg(paras, signal, onBefore, onAfter) {
        onBefore?.()
        ApiX.getOrg(paras, signal).then(succ => {
            onAfter?.(true, succ.data)
        }).catch(fail => {
            if (isCanceled(fail)) return
            onAfter?.(false, fail)
        })
    }

    async getOrgUsers(paras, signal, onBefore, onAfter) {
        onBefore?.()
        ApiX.getOrgUsers(paras, signal).then(succ => {
            onAfter?.(true, succ.data)
        }).catch(fail => {
            if (isCanceled(fail)) return
            onAfter?.(false, fail)
        })
    }

    async getChildOrgsPage(paras, signal, onBefore, onAfter) {
        onBefore?.()
        ApiX.getChildOrgsPage(paras, signal).then(succ => {
            onAfter?.(true, succ.data)
        }).catch(fail => {
            if (isCanceled(fail)) return
            onAfter?.(false, fail)
        })
    }

    /** 新建弹窗默认值（编码 / 排序 / 上级全称），规则在后端算 */
    async getCreateDefaults(paras, signal, onBefore, onAfter) {
        onBefore?.()
        ApiX.getCreateDefaults(paras, signal).then(succ => {
            onAfter?.(true, succ.data)
        }).catch(fail => {
            if (isCanceled(fail)) return
            onAfter?.(false, fail)
        })
    }

    /* ---------------- 变更 ---------------- */

    async createOrg(paras, signal, onBefore, onAfter) {
        onBefore?.()
        ApiX.createOrg(paras, signal).then(succ => {
            onAfter?.(true, succ.data)
        }).catch(fail => {
            if (isCanceled(fail)) return
            onAfter?.(false, fail)
        })
    }

    async revokeOrg(paras, signal, onBefore, onAfter) {
        onBefore?.()
        ApiX.revokeOrg(paras, signal).then(succ => {
            onAfter?.(true, succ.data)
        }).catch(fail => {
            if (isCanceled(fail)) return
            onAfter?.(false, fail)
        })
    }

    /** 组织属性更新（更名 / 类型 / 排序 / 备注）。调整上级是独立流程，走 moveOrg。 */
    async updateOrg(paras, signal, onBefore, onAfter) {
        onBefore?.()
        ApiX.updateOrg(paras, signal).then(succ => {
            onAfter?.(true, succ.data)
        }).catch(fail => {
            if (isCanceled(fail)) return
            onAfter?.(false, fail)
        })
    }

    /** 调整上级（移动）：编码不变，后端重算子树全称并重建闭包表 */
    async moveOrg(paras, signal, onBefore, onAfter) {
        onBefore?.()
        ApiX.moveOrg(paras, signal).then(succ => {
            onAfter?.(true, succ.data)
        }).catch(fail => {
            if (isCanceled(fail)) return
            onAfter?.(false, fail)
        })
    }

    /** 停用 / 启用：enable=true 恢复为正常，false 置为停用 */
    async setOrgStatus(paras, enable, signal, onBefore, onAfter) {
        onBefore?.()
        const call = enable ? ApiX.enableOrg : ApiX.disableOrg
        call(paras, signal).then(succ => {
            onAfter?.(true, succ.data)
        }).catch(fail => {
            if (isCanceled(fail)) return
            onAfter?.(false, fail)
        })
    }

    /** 拖拽调序：提交本页新顺序，后端按全量序列重写同级 sort_no */
    async sortOrgs(paras, signal, onBefore, onAfter) {
        onBefore?.()
        ApiX.sortOrgs(paras, signal).then(succ => {
            onAfter?.(true, succ.data)
        }).catch(fail => {
            if (isCanceled(fail)) return
            onAfter?.(false, fail)
        })
    }
}

export {
    SysX,
}
