package com.smlj.singledevice_note.org.service;

import com.smlj.singledevice_note.logic.util.CbsPage;
import com.smlj.singledevice_note.org.dao.OrgDao;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.TUserOrg;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class OrgService {
    private final OrgDao orgDao;

    /**
     * 子组织列表。
     * isDirectChildren = true  → 直接下级；
     * isDirectChildren = false → 以 orgCode 为根的全部后代（子、孙……任意层级）。
     * 两种都查闭包表，只是 distance 条件不同。
     */
    public List<TOrg> queryChildren(String orgCode, boolean isDirectChildren) {
        return orgDao.queryChildren(orgCode, isDirectChildren);
    }

    /** 全量组织（默认排除已撤销），前端一次取回建树 */
    public List<TOrg> queryAll(boolean isNeedRevoked) {
        return orgDao.queryAll(isNeedRevoked);
    }

    /**
     * 直系子组织分页（管理列表）：只含直接下级、排除已撤销，每行带在任人数。
     * 分页界值同样复用 CbsPage，返回 {rows,total,pageNo,pageSize}。
     */
    public Map<String, Object> queryChildrenPage(String orgCode, Integer pageNo, Integer pageSize) {
        int no = CbsPage.pageNo(pageNo);
        int size = CbsPage.pageSize(pageSize);
        int total = orgDao.countChildOrgs(orgCode);
        List<TOrg> rows = total == 0
                ? Collections.emptyList()
                : orgDao.queryChildOrgsPage(orgCode, CbsPage.offset(no, size), size);
        return CbsPage.pageOf(rows, total, no, size);
    }

    public TOrg queryOrg(String orgCode) {
        return orgDao.queryOrg(orgCode);
    }

    /**
     * 某组织的人员分页。
     * isDirect = true       → 只含本组织成员，不展开子部门 / 孙部门；
     * isDirect = false      → 本组织 + 全部下级组织（闭包表展开）。
     * isNeedHistory = true  → 含历史任职；false → 只取在任。
     * kw → 姓名 / 工号模糊匹配。
     * <p>
     * 分页工具沿用 logic/util/CbsPage（库内通用分页：默认 14、上限 200、offset 换算），
     * 不在这里再复制一份界值逻辑；返回结构与其它列表接口一致：{rows,total,pageNo,pageSize}。
     */
    public Map<String, Object> queryUsersPage(String orgCode, boolean isDirect, boolean isNeedHistory,
                                              String kw, Integer pageNo, Integer pageSize) {
        int no = CbsPage.pageNo(pageNo);
        int size = CbsPage.pageSize(pageSize);
        int total = orgDao.countUsers(orgCode, isDirect, isNeedHistory, kw);
        // total 为 0 时不再查行，省一次无用查询；也避免 offset 超过总数时的空结果往返
        List<TUserOrg> rows = total == 0
                ? Collections.emptyList()
                : orgDao.queryUsersPage(orgCode, isDirect, isNeedHistory, kw, CbsPage.offset(no, size), size);
        return CbsPage.pageOf(rows, total, no, size);
    }
}
