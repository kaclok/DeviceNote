package com.smlj.singledevice_note.org.service;

import com.smlj.singledevice_note.org.dao.OrgDao;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.TUserOrg;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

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

    /**
     * 某组织的人员列表。
     * isDirect = true       → 只含本组织成员，不展开子部门 / 孙部门；
     * isDirect = false      → 本组织 + 全部下级组织（闭包表展开）。
     * isNeedHistory = true  → 含历史任职；false → 只取在任。
     */
    public List<TUserOrg> queryUsers(String orgCode, boolean isDirect, boolean isNeedHistory) {
        return orgDao.queryUsers(orgCode, isDirect, isNeedHistory);
    }
}
