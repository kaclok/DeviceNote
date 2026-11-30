package com.smlj.singledevice_note.org.service;

import com.smlj.singledevice_note.logic.util.CbsPage;
import com.smlj.singledevice_note.org.dao.OrgDao;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.TUser;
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
     * initial → 姓名拼音首字母（A~Z），左上字母索引栏用；口径唯一在库函数 py_initial。
     * <p>
     * 分页工具沿用 logic/util/CbsPage（库内通用分页：默认 14、上限 200、offset 换算），
     * 不在这里再复制一份界值逻辑；返回结构与其它列表接口一致：{rows,total,pageNo,pageSize}。
     * 不回吐「有哪些字母」：索引栏是固定清单，由前端常量维护；这里只按 initial 过滤。
     */
    public Map<String, Object> queryUsersPage(String orgCode, boolean isDirect, boolean isNeedHistory,
                                              String kw, String initial, Integer pageNo, Integer pageSize) {
        int no = CbsPage.pageNo(pageNo);
        int size = CbsPage.pageSize(pageSize);
        String ini = normalizeInitial(initial);
        int total = orgDao.countUsers(orgCode, isDirect, isNeedHistory, kw, ini);
        // total 为 0 时不再查行，省一次无用查询；也避免 offset 超过总数时的空结果往返
        List<TUserOrg> rows = total == 0
                ? Collections.emptyList()
                : orgDao.queryUsersPage(orgCode, isDirect, isNeedHistory, kw, ini, CbsPage.offset(no, size), size);
        return CbsPage.pageOf(rows, total, no, size);
    }

    /**
     * 首字母入参归一：只认单个 A~Z（小写转大写）与 #，其他一律当没筛。
     * 用白名单而不是直接拼进 SQL —— 这个值会进 SQL 条件，别给「随意字符串」开口子。
     */
    private String normalizeInitial(String initial) {
        if (initial == null) return null;
        String s = initial.trim().toUpperCase();
        if (s.length() != 1) return null;
        char c = s.charAt(0);
        if (c == '#') return "#";
        return c >= 'A' && c <= 'Z' ? s : null;
    }

    /** 人员资料（t_user 那一行）：口令哈希不外发，置空后再返回 */
    public TUser queryUserProfile(String userId) {
        TUser u = orgDao.queryUser(userId);
        if (u != null) u.setPwd(null);
        return u;
    }

    /**
     * 某个工号的全部任职（含历史与兼岗）。人员资料页「账号信息」页签的数据源：
     * 只读展示，改任职仍然走人员列表的行内保存（那条路径有主职/离任的整套校验）。
     */
    public List<TUserOrg> queryUserPosts(String userId) {
        return orgDao.queryUserPosts(userId);
    }

    /** 某工号在某组织下的任职（含历史），没有回 null：编辑人员「新增任职」页的「检测」按钮 */
    public TUserOrg queryUserOrg(String userId, String orgCode) {
        return orgDao.queryUserOrg(userId + "|" + orgCode);
    }
}
