package com.smlj.singledevice_note.org.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.smlj.singledevice_note.core.utils.PwdUtil;
import com.smlj.singledevice_note.logic.util.CbsPage;
import com.smlj.singledevice_note.org.dao.OrgDao;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.TUser;
import com.smlj.singledevice_note.org.o.TUserOrg;
import com.smlj.singledevice_note.org.o.req.OrgCreateReq;
import com.smlj.singledevice_note.org.o.req.OrgSortReq;
import com.smlj.singledevice_note.org.o.req.OrgUpdateReq;
import com.smlj.singledevice_note.org.o.req.OrgUserCreateReq;
import com.smlj.singledevice_note.org.o.req.OrgUserProfileReq;
import com.smlj.singledevice_note.org.o.req.OrgUserUpdateReq;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 组织变更（新建 / 更名等属性更新 / 调整上级 / 状态 / 排序）。
 * <p>
 * ⚠️ 事务与数据源：本类只操作 org 库，所以类上打 @DS("org")、方法上打 @Transactional。
 * 顺序必须是「先切库再开事务」——@DS 的拦截器优先级高于事务拦截器，事务开启时
 * 路由数据源取到的就是 org 的连接；若把 @DS 只留在 OrgDao 上，事务会先在默认库 main 上开连接，
 * 之后的切库就不生效（这就是项目里「@DS + @Transactional 失效」那个坑）。
 * 所以：调用方不要在别处再包事务，也不要给本类加跨库调用。
 * <p>
 * 所有校验都用 IllegalArgumentException 抛，异常冒泡即回滚，由 controller 转成 Result.fail。
 */
@Slf4j
@Service
@RequiredArgsConstructor
@DS("org")
public class OrgChangeService {
    private final OrgDao orgDao;

    private static final int STATUS_NORMAL = 1;
    private static final int STATUS_DISABLED = 2;
    private static final int STATUS_REVOKED = 3;
    /** 任职类型：1 正式 2 兼职 3 借调 4 临时 5 离职（与 t_user_org_version.employment_type 一一对应） */
    private static final int EMP_FORMAL = 1;
    private static final int EMP_TEMP = 4;
    /** 离职：选中后自动补结束时间（end_time），且不再保留主职标记 */
    private static final int EMP_LEAVE = 5;
    /** t_user.user_status：1 正常 2 禁用 3 锁定 */
    private static final int USER_NORMAL = 1;
    private static final int USER_LOCKED = 3;
    /**
     * 新建账号的初始口令（明文只在这一处出现，落库前过 PwdUtil.encrypt，用户首次登录后自行修改）。
     * 取值与 CCbsUser 新建 / 重置口令用的默认口令一致，别在两处各编一个。
     */
    private static final String INIT_PWD = "123456";
    /**
     * org_code 为层级拼接，每级 3 位：4 位根 + 3 × 8 = 28 位，即最多 9 层。
     * 取值只受列宽 varchar(30) 约束（28 留 2 位余量）；这是业务层级上限，不是库约束，
     * 改这里要同步前端 OrgStore.CODE_MAX_LEN（下拉置灰与新建页提示都用它）。
     */
    private static final int MAX_CODE_LEN = 28;
    private static final int SEQ_LEN = 3;

    /* ================= 新建 ================= */

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> create(OrgCreateReq req) {
        String parentCode = requireText(req.getParentOrgCode(), "parentOrgCode 不能为空");
        String name = requireText(req.getOrgName(), "组织名称不能为空");
        checkName(name);
        int type = req.getOrgType() == null ? 2 : req.getOrgType();
        checkType(type);

        TOrg parent = mustGet(parentCode);
        checkParentForNewChild(parent);
        if (orgDao.countSiblingName(parentCode, name, null) > 0) {
            throw err("同级下已存在同名组织：" + name);
        }

        /*
         * 编码：前端弹窗里可手填（默认值是 createDefaults 给的下一个序号）。
         * 手填也必须守住「上级编码 + 3 位序号」，否则层级编码这个不变量就散了，
         * 全称/排序/调序这些按 parent_org_code 走的地方虽然不受影响，但对账和迁移会乱。
         */
        String code;
        int seq;
        if (StringUtils.hasText(req.getOrgCode())) {
            code = checkCustomCode(parentCode, req.getOrgCode().trim());
            seq = Integer.parseInt(code.substring(parentCode.length()));
        } else {
            seq = nextSeqOf(parent);
            code = parentCode + String.format("%03d", seq);
        }

        int status = req.getOrgStatus() == null ? STATUS_NORMAL : req.getOrgStatus();
        if (status != STATUS_NORMAL && status != STATUS_DISABLED && status != STATUS_REVOKED) {
            throw err("orgStatus 只能是 1 正常 / 2 停用 / 3 撤销");
        }

        TOrg org = new TOrg();
        org.setOrgCode(code);
        org.setOrgName(name);
        org.setParentOrgCode(parentCode);
        org.setOrgType(type);
        org.setOrgStatus(status);
        // 排序号默认跟序号一致：同级第几个就排第几，前端不必再填
        org.setSortNo(req.getSortNo() == null ? seq : req.getSortNo());
        org.setRemark(req.getRemark());
        // 身份表一行 + 首版一行（版本触发器收口旧版/算版本号、按规则补全称、回写 t_org.version_no）
        org.setChangeRemark("新建组织");
        orgDao.insertOrg(org);
        orgDao.insertOrgVersion(org);

        log.info("组织新建 code={} name={} status={}", code, name, status);
        return result(code);
    }

    /**
     * 新建弹窗的默认值预览：下一条编码、同级序号、上级名称与全称。
     * 与 create 共用 nextSeqOf（规则只有这一份），保证弹窗里看到的就是落库值；
     * 并发下 create 会重算一次，最终以落库那次为准。
     */
    public Map<String, Object> createDefaults(String parentOrgCode) {
        String parentCode = requireText(parentOrgCode, "parentOrgCode 不能为空");
        TOrg parent = mustGet(parentCode);
        int seq = nextSeqOf(parent);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("parentOrgCode", parent.getOrgCode());
        m.put("parentOrgName", parent.getOrgName());
        m.put("parentOrgFullName", parent.getOrgFullName());
        m.put("nextOrgCode", parentCode + String.format("%03d", seq));
        m.put("nextSortNo", seq);
        return m;
    }

    /** 上级是否还能挂新下级：已撤销 / 已停用 / 层级到顶都不行（手填编码与自动生成共用） */
    private void checkParentForNewChild(TOrg parent) {
        if (isRevoked(parent)) throw err("上级组织已撤销，不能在其下新增");
        if (isDisabled(parent)) throw err("上级组织已停用，不能在其下新增");
        if (parent.getOrgCode().length() + SEQ_LEN > MAX_CODE_LEN) {
            throw err("组织层级已到上限（编码最长 " + MAX_CODE_LEN + " 位），不能再建下级");
        }
    }

    /** 取上级下一条序号（只有自动生成编码时才需要；手填编码不受「序号用尽」限制） */
    private int nextSeqOf(TOrg parent) {
        checkParentForNewChild(parent);
        String parentCode = parent.getOrgCode();
        int seq = orgDao.nextChildSeq(parentCode) + 1;
        if (seq > 999) throw err("同级序号已用尽（3 位）");
        return seq;
    }

    /** 校验手填编码：必须是「上级编码 + 3 位序号」，序号 001~999，且全表唯一（含已撤销的组织） */
    private String checkCustomCode(String parentCode, String code) {
        if (!code.startsWith(parentCode)) {
            throw err("组织编码必须以所选上级的编码 " + parentCode + " 开头");
        }
        String suffix = code.substring(parentCode.length());
        if (!suffix.matches("\\d{3}") || "000".equals(suffix)) {
            throw err("组织编码后 3 位必须是 001~999 的数字");
        }
        if (code.length() > MAX_CODE_LEN) {
            throw err("组织编码最长 " + MAX_CODE_LEN + " 位");
        }
        // 已撤销的组织还占着编码（主键），重复会被库里挡下来并报一段看不懂的 SQL 错，这里先给可读提示
        if (orgDao.queryOrg(code) != null) throw err("组织编码已存在：" + code);
        return code;
    }

    /* ================= 统一更新（更名 / 移动 / 停用启用撤销 / 排序 / 全称 / 类型 / 备注） =================
     * 所有单组织修改只走这一个方法：只传要改的字段（null = 不改），只要有任何真实改动，
     * 就插一条 t_org_version 新版本（version_no 由触发器 +1），remark 记录变更说明（可传入或自动生成）。
     * 全称可手改（orgFullName）；名称/上级/类型变化时按规则重算本组织全称并级联同步全部下级全称
     * （全称变化的下级各自生成新版本）。
     */

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> update(OrgUpdateReq req) {
        String code = requireText(req.getOrgCode(), "orgCode 不能为空");
        TOrg old = mustGet(code);
        if (isRevoked(old)) throw err("已撤销的组织不可修改");

        // 名称
        String newName = old.getOrgName();
        if (req.getOrgName() != null) {
            newName = requireText(req.getOrgName(), "组织名称不能为空").trim();
            checkName(newName);
        }
        boolean nameChanged = !Objects.equals(old.getOrgName(), newName);

        // 上级
        String newParentCode = old.getParentOrgCode();
        if (req.getParentOrgCode() != null) {
            newParentCode = requireText(req.getParentOrgCode(), "parentOrgCode 不能为空").trim();
        }
        boolean parentChanged = !Objects.equals(old.getParentOrgCode(), newParentCode);
        if (parentChanged) {
            if (newParentCode.equals(code)) throw err("不能把组织挂到自己下面");
            TOrg newParent = mustGet(newParentCode);
            if (isRevoked(newParent)) throw err("目标上级已撤销");
            if (isDisabled(newParent)) throw err("目标上级已停用，请先启用后再挂入");
            if (orgDao.countSubtreeHits(code, newParentCode) > 0) {
                throw err("目标上级是当前组织或其下级，调整后会形成环");
            }
        }
        // 重名是「同级」概念：改名或换上级都要按「新上级 + 新名称」判重（排除自己）
        if (nameChanged || parentChanged) {
            if (orgDao.countSiblingName(newParentCode, newName, code) > 0) {
                throw err("同级下已存在同名组织：" + newName);
            }
        }

        // 类型
        Integer newType = old.getOrgType();
        if (req.getOrgType() != null) {
            checkType(req.getOrgType());
            newType = req.getOrgType();
        }
        boolean typeChanged = !Objects.equals(old.getOrgType(), newType);

        // 状态（停用 / 启用 / 撤销同属改 org_status）
        Integer newStatus = old.getOrgStatus();
        if (req.getOrgStatus() != null) {
            int st = req.getOrgStatus();
            if (st != STATUS_NORMAL && st != STATUS_DISABLED && st != STATUS_REVOKED) {
                throw err("orgStatus 只能是 1 正常 / 2 停用 / 3 已撤销");
            }
            newStatus = st;
        }
        boolean statusChanged = !Objects.equals(old.getOrgStatus(), newStatus);
        if (statusChanged && newStatus == STATUS_REVOKED) {
            int children = orgDao.countChildren(code);
            if (children > 0) throw err("还有 " + children + " 个未撤销的下级组织，请先撤销或迁移下级");
            int active = orgDao.countActiveUsersInTree(code);
            if (active > 0) throw err("该组织及其下级还有 " + active + " 人在任，请先调岗或结束任职");
        }

        // 排序
        Integer newSortNo = req.getSortNo() != null ? req.getSortNo() : old.getSortNo();
        boolean sortChanged = !Objects.equals(old.getSortNo(), newSortNo);

        // 全称：显式传了就用传入值（手改）；否则名称/上级/类型有变时按规则重算；都没变保持原值
        String oldFull = old.getOrgFullName() == null ? "" : old.getOrgFullName();
        String newFull;
        if (req.getOrgFullName() != null) {
            String f = req.getOrgFullName().trim();
            if (f.isEmpty()) throw err("组织全称不能为空");
            if (f.length() > 500) throw err("组织全称不能超过 500 字");
            newFull = f;
        } else if (nameChanged || parentChanged || typeChanged) {
            newFull = orgDao.previewFullName(newName, newParentCode, newType);
        } else {
            newFull = oldFull;
        }
        boolean fullNameChanged = !Objects.equals(oldFull, newFull);

        // 当前版本备注（t_org_version.remark；只改备注不升版本，原地更新当前版本）
        String newRemark = old.getRemark() == null ? "" : old.getRemark();
        boolean remarkChanged = false;
        if (req.getRemark() != null) {
            remarkChanged = !Objects.equals(old.getRemark() == null ? "" : old.getRemark(), req.getRemark());
            newRemark = req.getRemark();
        }

        boolean versionFieldChanged = nameChanged || parentChanged || typeChanged || statusChanged
                || sortChanged || fullNameChanged;
        if (!versionFieldChanged && !remarkChanged) {
            throw err("提交值与当前一致，没有需要修改的内容");
        }

        // 仅改备注：不新增版本号，直接改当前版本 t_org_version.remark
        if (!versionFieldChanged) {
            orgDao.updateOrgVersionRemark(code, newRemark);
            log.info("组织备注更新 code={}（不升版本）", code);
            return result(code);
        }

        // 有新版本字段变化才生成新版本；变更说明统一格式「修改内容：旧值 -> 新值」，多项用「；」分隔
        String changeRemark;
        if (StringUtils.hasText(req.getChangeRemark())) {
            changeRemark = req.getChangeRemark().trim();
            // 同一请求里既有版本字段变化又改了备注：把备注变化一并保留在新版本说明里
            if (remarkChanged) changeRemark = changeRemark + "；" + pair("备注", old.getRemark(), newRemark);
        } else {
            List<String> changes = new ArrayList<>();
            if (nameChanged) changes.add(pair("组织名称", old.getOrgName(), newName));
            if (parentChanged) changes.add(pair("上级组织", orgNameOf(old.getParentOrgCode()), orgNameOf(newParentCode)));
            if (typeChanged) changes.add(pair("组织类型", typeName(old.getOrgType()), typeName(newType)));
            if (statusChanged) changes.add(pair("组织状态", statusName(old.getOrgStatus()), statusName(newStatus)));
            if (sortChanged) changes.add(pair("调整顺序", old.getSortNo(), newSortNo));
            if (fullNameChanged) changes.add(pair("组织全称", oldFull, newFull));
            if (remarkChanged) changes.add(pair("备注", old.getRemark(), newRemark));
            changeRemark = String.join("；", changes);
        }
        if (changeRemark.length() > 1000) changeRemark = changeRemark.substring(0, 1000);

        // 生成新版本（触发器收口旧版、version_no+1、回写 t_org.version_no）
        orgDao.insertOrgVersionPatch(code, newName, newParentCode, newType, newStatus, newSortNo, newFull, changeRemark);

        // 名称/上级/类型/全称变化会影响后代全称：按层序级联（全称变化的下级各产一个新版本，备注由库函数生成）
        int synced = 0;
        if (nameChanged || parentChanged || typeChanged || fullNameChanged) {
            synced = orgDao.syncDescendantFullNames(code);
        }

        log.info("组织更新 code={} {}", code, changeRemark);
        Map<String, Object> r = result(code);
        if (synced > 0) r.put("syncedDescendants", synced);
        return r;
    }

    /* ================= 拖拽调序（同级重排） ================= */

    /**
     * 同级重排：前端只提交「当前这一页的新顺序」，这里把它插回全量序列，
     * 再把整个同级的 sort_no 重写成 1..n（只更新真正变化的行，每个变动的组织各生成一个新版本）。
     * <p>
     * 为什么不让前端直接算 sort_no：分页列表看不到别的页，用「页内序号」写回会与其它页撞值
     * （存量数据里同级 sort_no 大量重复为 1，撞了之后 order by 会整页跳位）。全量重排还能顺手
     * 把这些重复值规范化成连续序号，之后翻页顺序才稳定。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> sort(OrgSortReq req) {
        String parentCode = requireText(req.getParentOrgCode(), "parentOrgCode 不能为空");
        TOrg parent = mustGet(parentCode);
        if (isRevoked(parent)) throw err("已撤销的组织不能调整下级顺序");

        LinkedHashSet<String> submitted = new LinkedHashSet<>();
        if (req.getOrgCodes() != null) {
            for (String code : req.getOrgCodes()) {
                if (StringUtils.hasText(code)) submitted.add(code.trim());
            }
        }
        if (submitted.isEmpty()) throw err("orgCodes 不能为空");
        if (submitted.size() != req.getOrgCodes().size()) throw err("orgCodes 里有空值或重复的组织编码");

        int pageNo = CbsPage.pageNo(req.getPageNo());
        int pageSize = CbsPage.pageSize(req.getPageSize());

        List<TOrg> all = orgDao.queryChildOrgsForSort(parentCode, null);
        if (all.isEmpty()) throw err("「" + parent.getOrgName() + "」下没有可排序的下级组织");
        int from = CbsPage.offset(pageNo, pageSize);
        if (from >= all.size()) throw err("页码超出范围：该组织共 " + all.size() + " 个下级");
        int to = Math.min(from + pageSize, all.size());

        List<String> codes = new ArrayList<>(all.size());
        Map<String, Integer> oldSort = new LinkedHashMap<>();
        for (TOrg o : all) {
            codes.add(o.getOrgCode());
            oldSort.put(o.getOrgCode(), o.getSortNo() == null ? 0 : o.getSortNo());
        }
        // 提交的必须正好是这一页的成员：漏传 / 串页都会把别的页顺序搅乱，直接拒绝
        List<String> slice = codes.subList(from, to);
        if (submitted.size() != slice.size() || !new HashSet<>(slice).equals(submitted)) {
            throw err("提交的组织与本页内容不一致，请刷新后重试");
        }

        List<String> next = new ArrayList<>(codes);
        next.subList(from, to).clear();
        next.addAll(from, submitted);

        List<TOrg> patches = new ArrayList<>();
        for (int i = 0; i < next.size(); i++) {
            String code = next.get(i);
            int sortNo = i + 1;
            if (!Objects.equals(oldSort.get(code), sortNo)) {
                TOrg patch = new TOrg();
                patch.setOrgCode(code);
                patch.setSortNo(sortNo);
                patches.add(patch);
            }
        }
        if (patches.isEmpty()) throw err("顺序没有变化");
        // 排序已进版本：每个变动的组织各插一条新版本，remark 记「调整顺序：旧 -> 新」
        for (TOrg patch : patches) {
            String remark = pair("调整顺序", oldSort.get(patch.getOrgCode()), patch.getSortNo());
            orgDao.insertOrgVersionAttr(patch.getOrgCode(), null, patch.getSortNo(), remark);
        }

        log.info("组织调序 parent={} page={}/{} changed={}",
                parentCode, pageNo, pageSize, patches.size());
        return result(parentCode);
    }

    /* ================= 任职调整（人员列表行内编辑） ================= */

    /**
     * 改一条任职：类型 / 开始时间 / 结束时间 / 主职标记 / 备注。
     * <p>
     * 与组织变更的区别：人员任职变动不是组织结构变更，只留日志，不写组织台账。
     * <p>
     * 后端不信任前端的脏检查：五项都跟库里一致时直接 400，避免一次无意义的写。
     * 主职是「一人一主职」的唯一写入口（库上已无唯一约束 / 触发器）：
     * 置为主职 → 同一事务里把该人其它在任主职降为兼职；取消主职 → 必须另有在任主职兜底。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateUserPost(OrgUserUpdateReq req) {
        String uoId = requireText(req.getUoId(), "uoId 不能为空");
        TUserOrg cur = orgDao.queryUserOrg(uoId, null);
        if (cur == null) throw err("任职记录不存在：" + uoId);

        Integer type = req.getEmploymentType();
        if (type == null || type < EMP_FORMAL || type > EMP_LEAVE) {
            throw err("任职类型只能是 1 正式 / 2 兼职 / 3 借调 / 4 临时 / 5 离职");
        }
        boolean leave = type == EMP_LEAVE;
        boolean wasLeave = Objects.equals(cur.getEmploymentType(), EMP_LEAVE);
        boolean backFromLeave = !leave && wasLeave;
        LocalDateTime start = req.getStartTime();
        // 复职（离职改回其他类型）：开始时间后端统一重置为当前时刻，表示这段任职从现在重新开始
        if (backFromLeave) {
            start = LocalDateTime.now().withNano(0);
        } else if (start == null) {
            throw err("开始时间不能为空");
        }
        LocalDateTime end = req.getEndTime();
        // 离职：后端兜底自动填充结束时间（前端已填则沿用；未填按当前时刻，不晚于开始时间时取开始时间后 1 分钟）
        if (leave && end == null) {
            LocalDateTime now = LocalDateTime.now().withNano(0);
            end = now.isAfter(start) ? now : start.plusMinutes(1);
        }
        // 复职：结束时间后端强制置空（恢复在任），不采用前端传来的旧结束时间
        if (backFromLeave) {
            end = null;
        }
        if (end != null && !end.isAfter(start)) throw err("结束时间必须晚于开始时间");

        // 备注的 null 语义与 end_time 相反：这里 null = 不改（老前端只提交四项，行为不变），空串 = 清空
        boolean remarkGiven = req.getRemark() != null;
        String remark = remarkGiven && StringUtils.hasText(req.getRemark()) ? req.getRemark().trim() : null;
        if (remark != null && remark.length() > 200) throw err("任职备注不能超过 200 字");

        // 前端没传主职就按库里的原值（老版本只提交三项，行为保持不变）；离职记录不再保留主职
        boolean wasPrimary = Boolean.TRUE.equals(cur.getIsPrimary());
        boolean primary = leave ? false : (req.getIsPrimary() == null ? wasPrimary : req.getIsPrimary());

        if (Objects.equals(cur.getEmploymentType(), type)
                && sameTime(cur.getStartTime(), start)
                && sameTime(cur.getEndTime(), end)
                && primary == wasPrimary
                && (!remarkGiven || Objects.equals(cur.getRemark(), remark))) {
            throw err("提交值与当前一致，没有需要修改的内容");
        }

        /*
         * 主职离任 = 这个人失去唯一的主职任职。只有同人另有在任主职（存量脏数据）时才允许结束这一条。
         * 正常流程是先把另一条任职设为主职（那条会把这条降为兼职），再来结束它。
         */
        boolean endsPrimaryPost = wasPrimary && cur.getEndTime() == null && end != null;
        // 离职允许直接结束主职（人已离岗）；普通任职调整仍要求先有另一条在任主职兜底
        if (!leave && endsPrimaryPost && orgDao.countOtherActivePrimary(cur.getUserId(), uoId) == 0) {
            throw err("不能直接结束主职任职：该人将没有在任主职，请先把另一条在任任职设为主职");
        }

        // 反向同理：把唯一在任主职降为兼职，同样会留下「有任职却无主职」的人
        if (wasPrimary && !primary && cur.getEndTime() == null && end == null
                && orgDao.countOtherActivePrimary(cur.getUserId(), uoId) == 0) {
            throw err("不能直接取消主职：该人没有其他在任主职，请先把另一条任职设为主职");
        }

        // 已离任的任职不能当主职：主职代表「他现在在哪」，历史任职只留痕
        if (primary && !wasPrimary && end != null) {
            throw err("已离任的任职不能设为主职，请先清空结束时间");
        }

        // 主职转移：先降旧的，再升新的（库上虽无唯一约束，顺序仍按这个来，避免中间态出现两个主职）
        int demoted = 0;
        if (primary && !wasPrimary) {
            demoted = orgDao.clearOtherPrimary(cur.getUserId(), uoId);
        }

        // 任职属性全部走版本：追加一条新版本（is_primary/类型/起止/备注），旧版本由库触发器收口
        TUserOrg post = new TUserOrg();
        post.setUoId(uoId);
        post.setUserId(cur.getUserId());
        post.setOrgCode(cur.getOrgCode());
        post.setIsPrimary(primary);
        post.setEmploymentType(type);
        post.setStartTime(start);
        post.setEndTime(end);
        // 备注 null = 不改时沿用当前版本原值；显式传空串则清空（上面已归一成 null）
        post.setRemark(remarkGiven ? remark : cur.getRemark());
        orgDao.insertUserOrgVersion(post);
        log.info("任职调整 uoId={} user={} org={} type={} start={} end={} primary={} demoted={} remarkGiven={} operator={}",
                uoId, cur.getUserId(), cur.getOrgCode(), type, start, end, primary, demoted, remarkGiven, req.getOperator());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("uoId", uoId);
        m.put("isPrimary", primary);
        m.put("demoted", demoted);
        return m;
    }

    /* ================= 新增人员（人员列表「+」） ================= */

    /**
     * 在某个组织下新增一名人员：工号在 t_user 里没有就顺手建账号，然后插一条任职。
     * <p>
     * 唯一性只有一条口径：t_user_org.id = userId|orgCode 已存在就拒绝 ——
     * 这是主键，不是业务判断，所以「在任」和「已离任」都会挡下来（历史任职同样占着这个 id，
     * 想再回来只能把那条的 end_time 清空，而不是插一条新的）。
     * <p>
     * 账号是主数据：工号已存在时一律沿用库里的姓名/生日，不用本次提交的值覆盖。
     * 主职沿用 updateUserPost 的口径（置为主职就把该人其它在任主职降为兼职）。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createUserPost(OrgUserCreateReq req) {
        String orgCode = requireText(req.getOrgCode(), "orgCode 不能为空");
        TOrg org = mustGet(orgCode);
        // 与「新建下级」同一口径：停用 = 冻结、撤销 = 终态，都不接收新人
        if (isRevoked(org)) throw err("已撤销的组织不能新增人员");
        if (isDisabled(org)) throw err("已停用的组织不能新增人员，请先启用");

        String userId = requireText(req.getUserId(), "工号不能为空");
        if (!userId.matches("\\d{6}")) throw err("工号必须是 6 位数字（与 HR 工号一致）");
        int type = req.getEmploymentType() == null ? EMP_FORMAL : req.getEmploymentType();
        if (type < EMP_FORMAL || type > EMP_LEAVE) {
            throw err("任职类型只能是 1 正式 / 2 兼职 / 3 借调 / 4 临时 / 5 离职");
        }
        boolean leave = type == EMP_LEAVE;
        // mobile 列是 HR 口径的 8 位生日（yyyyMMdd），不是手机号；填了就必须是这个形态
        String mobile = StringUtils.hasText(req.getMobile()) ? req.getMobile().trim() : null;
        if (mobile != null && !mobile.matches("\\d{8}")) {
            throw err("出生日期应为 8 位数字（yyyyMMdd），留空则不填");
        }
        LocalDateTime start = req.getStartTime() == null ? LocalDateTime.now() : req.getStartTime();
        // 离职：后端自动补结束时间；离职记录不设主职
        LocalDateTime end = null;
        if (leave) {
            LocalDateTime now = LocalDateTime.now().withNano(0);
            end = now.isAfter(start) ? now : start.plusMinutes(1);
        }

        // ① 同一组织下只能有一条任职：id 就是主键，撞了直接给「用户已存在」
        String uoId = userId + "|" + orgCode;
        TUserOrg exists = orgDao.queryUserOrg(uoId, null);
        if (exists != null) {
            throw err(exists.getEndTime() == null
                    ? "用户已存在"
                    : "用户已存在：该工号在此组织下有一条已离任的历史任职（"
                    + exists.getEndTime().toLocalDate() + "），不能重复添加");
        }

        // 操作人当前任职版本ID：记录在新建账号的 create_by（创建人之后调岗/离任仍指向当时版本）
        Long createByVerId = resolveOperatorPostVersion(req.getOperator());

        // ② 账号：没有才建，有就沿用（不覆盖姓名 / 生日 / 状态 / 备注，也不重置口令）
        TUser user = orgDao.queryUser(userId);
        boolean userCreated = false;
        if (user == null) {
            String name = requireText(req.getUserName(), "姓名不能为空");
            if (name.length() > 50) throw err("姓名不能超过 50 字");
            int status = req.getUserStatus() == null ? USER_NORMAL : req.getUserStatus();
            if (status < USER_NORMAL || status > USER_LOCKED) {
                throw err("账号状态只能是 1 正常 / 2 禁用 / 3 锁定");
            }
            String userRemark = StringUtils.hasText(req.getUserRemark()) ? req.getUserRemark().trim() : "组织架构新增";
            if (userRemark.length() > 500) throw err("账号备注不能超过 500 字");
            user = new TUser();
            user.setUserId(userId);
            user.setUserName(name);
            user.setMobile(mobile);
            user.setUserStatus(status);
            user.setPwd(PwdUtil.encrypt(INIT_PWD));
            user.setRemark(userRemark);
            user.setCreateBy(createByVerId);
            orgDao.insertUser(user);
            userCreated = true;
        }

        // ③ 主职：没显式指定时按「他还没有主职」推断，避免悄悄把别人已有的主职降掉；离职记录固定非主职
        boolean hasOtherPrimary = orgDao.countOtherActivePrimary(userId, uoId) > 0;
        boolean primary = leave ? false : (req.getIsPrimary() == null ? !hasOtherPrimary : req.getIsPrimary());
        if (!leave && !primary && !hasOtherPrimary) {
            // 有在任任职却一条主职都没有，是这套模型不允许的状态
            throw err("该人还没有主职任职，本次任职必须设为主职");
        }
        // 与 updateUserPost 同一顺序：先降旧的、再插新的，事务内不出现两条主职
        int demoted = primary && hasOtherPrimary ? orgDao.clearOtherPrimary(userId, uoId) : 0;

        TUserOrg post = new TUserOrg();
        post.setUoId(uoId);
        post.setUserId(userId);
        post.setOrgCode(orgCode);
        post.setIsPrimary(primary);
        post.setEmploymentType(type);
        post.setStartTime(start);
        post.setEndTime(end);
        post.setRemark(StringUtils.hasText(req.getRemark()) ? req.getRemark().trim() : null);
        // 身份表 + 首版（版本表）：首版 valid_from 取任职开始时间，属性变更都往后追加版本
        orgDao.insertUserOrg(post);
        orgDao.insertUserOrgInitial(post);

        log.info("新增人员 user={} org={} type={} start={} primary={} userCreated={} demoted={} operator={}",
                userId, orgCode, type, start, primary, userCreated, demoted, req.getOperator());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("uoId", uoId);
        m.put("userId", userId);
        m.put("userName", user.getUserName());
        m.put("userCreated", userCreated);
        m.put("isPrimary", primary);
        m.put("demoted", demoted);
        // 只有刚建的账号才有初始口令，已有账号绝不重置 —— 前端据此提示
        if (userCreated) m.put("initPwd", INIT_PWD);
        return m;
    }

    /* ================= 内部工具 ================= */

    /* ================= 人员资料（t_user 主数据） ================= */

    /**
     * 改账号主数据：姓名 / 出生日期 / 账号状态 / 备注。
     * <p>
     * 与 updateUserPost 的分工：那条管「他挂在哪个组织、什么任职类型」，这条管「他是谁」。
     * 姓名改完，人员列表（t_user join t_user_org）与字母索引栏会一起跟着变，
     * 首字母是库函数 py_initial 现算的，不需要额外维护缓存列。
     * <p>
     * 与其它更新接口同一口径：四项都跟库里一致时直接 400，不做无意义的写。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateUserProfile(OrgUserProfileReq req) {
        String userId = requireText(req.getUserId(), "工号不能为空");
        TUser cur = orgDao.queryUser(userId);
        if (cur == null) throw err("账号不存在：" + userId);

        String name = requireText(req.getUserName(), "姓名不能为空").trim();
        if (name.length() > 50) throw err("姓名不能超过 50 字");
        // mobile 列是 HR 口径的 8 位生日（yyyyMMdd），不是手机号
        String mobile = StringUtils.hasText(req.getMobile()) ? req.getMobile().trim() : null;
        if (mobile != null && !mobile.matches("\\d{8}")) {
            throw err("出生日期应为 8 位数字（yyyyMMdd），留空则不填");
        }
        int status = req.getUserStatus() == null ? cur.getUserStatus() : req.getUserStatus();
        if (status < USER_NORMAL || status > USER_LOCKED) {
            throw err("账号状态只能是 1 正常 / 2 禁用 / 3 锁定");
        }
        String remark = StringUtils.hasText(req.getRemark()) ? req.getRemark().trim() : null;
        if (remark != null && remark.length() > 500) throw err("备注不能超过 500 字");

        if (Objects.equals(cur.getUserName(), name)
                && Objects.equals(cur.getMobile(), mobile)
                && Objects.equals(cur.getUserStatus(), status)
                && Objects.equals(cur.getRemark(), remark)) {
            throw err("提交值与当前一致，没有需要修改的内容");
        }

        TUser upd = new TUser();
        upd.setUserId(userId);
        upd.setUserName(name);
        upd.setMobile(mobile);
        upd.setUserStatus(status);
        upd.setRemark(remark);
        // 操作人当前任职版本ID：记录为最近更新人（之后调岗/离任仍指向当时版本；未传操作人则保留原值）
        upd.setUpdateBy(resolveOperatorPostVersion(req.getOperator()));
        orgDao.updateUser(upd);
        log.info("人员资料更新 user={} name={} status={} operator={}", userId, name, status, req.getOperator());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", userId);
        m.put("userName", name);
        m.put("mobile", mobile);
        m.put("userStatus", status);
        m.put("remark", remark);
        return m;
    }

    /**
     * 把操作人工号解析成其当前任职版本ID（t_user_org_version.ver_id）：
     * 优先在任主职，其次最近开始的在任任职；未传或查不到返回 null。
     */
    private Long resolveOperatorPostVersion(String operator) {
        if (!StringUtils.hasText(operator)) return null;
        return orgDao.queryCurrentPostVersionId(operator.trim());
    }

    private TOrg mustGet(String code) {
        TOrg org = orgDao.queryOrg(code);
        if (org == null) throw err("组织不存在：" + code);
        return org;
    }

    private boolean isRevoked(TOrg org) {
        return org.getOrgStatus() != null && org.getOrgStatus() == STATUS_REVOKED;
    }

    private boolean isDisabled(TOrg org) {
        return org.getOrgStatus() != null && org.getOrgStatus() == STATUS_DISABLED;
    }

    /** 库里的时间只到秒，前端也只到分钟；比较前抹掉纳秒，免得 10:00:00.123 与 10:00:00 判成不同 */
    private boolean sameTime(LocalDateTime a, LocalDateTime b) {
        if (a == null || b == null) return a == null && b == null;
        return a.withNano(0).equals(b.withNano(0));
    }

    private void checkType(Integer type) {
        // 组织类型现只有两类：1 公司 / 2 部门（原「3 小组」已并入部门）
        if (type == null || type < 1 || type > 2) {
            throw err("orgType 只能是 1 公司 / 2 部门");
        }
    }

    private void checkName(String name) {
        if (name.length() > 100) throw err("组织名称不能超过 100 字");
    }

    /** 版本备注统一写法：「修改内容：旧值 -> 新值」，空值写「空」 */
    private String pair(String label, Object oldVal, Object newVal) {
        return label + "：" + remarkVal(oldVal) + " -> " + remarkVal(newVal);
    }

    private String remarkVal(Object v) {
        if (v == null) return "空";
        String s = String.valueOf(v);
        return s.isBlank() ? "空" : s;
    }

    private String typeName(Integer type) {
        return type != null && type == 1 ? "公司" : "部门";
    }

    private String statusName(Integer status) {
        if (status == null) return "";
        if (status == STATUS_NORMAL) return "正常";
        if (status == STATUS_DISABLED) return "停用";
        if (status == STATUS_REVOKED) return "已撤销";
        return String.valueOf(status);
    }

    private String orgNameOf(String orgCode) {
        if (!StringUtils.hasText(orgCode)) return "无";
        TOrg o = orgDao.queryOrg(orgCode);
        return o == null ? orgCode : o.getOrgName();
    }

    private Map<String, Object> result(String orgCode) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("orgCode", orgCode);
        return m;
    }

    private String requireText(String v, String message) {
        if (!StringUtils.hasText(v)) throw err(message);
        return v.trim();
    }

    private IllegalArgumentException err(String message) {
        return new IllegalArgumentException(message);
    }
}
