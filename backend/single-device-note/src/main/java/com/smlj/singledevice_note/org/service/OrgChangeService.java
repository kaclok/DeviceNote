package com.smlj.singledevice_note.org.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.smlj.singledevice_note.core.utils.PwdUtil;
import com.smlj.singledevice_note.logic.util.CbsPage;
import com.smlj.singledevice_note.org.dao.OrgDao;
import com.smlj.singledevice_note.org.o.OrgChangeType;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.TOrgChangeBatch;
import com.smlj.singledevice_note.org.o.TOrgChangeRelation;
import com.smlj.singledevice_note.org.o.TUser;
import com.smlj.singledevice_note.org.o.TUserOrg;
import com.smlj.singledevice_note.org.o.req.OrgCreateReq;
import com.smlj.singledevice_note.org.o.req.OrgMergeReq;
import com.smlj.singledevice_note.org.o.req.OrgMoveReq;
import com.smlj.singledevice_note.org.o.req.OrgOpReq;
import com.smlj.singledevice_note.org.o.req.OrgRenameReq;
import com.smlj.singledevice_note.org.o.req.OrgRevokeReq;
import com.smlj.singledevice_note.org.o.req.OrgSortReq;
import com.smlj.singledevice_note.org.o.req.OrgSplitReq;
import com.smlj.singledevice_note.org.o.req.OrgStatusReq;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 组织变更（新建 / 更名等属性更新 / 调整上级 / 合并 / 拆分 / 撤销）。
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
    /** 任职类型：1 正式 2 兼职 3 借调 4 临时（与 t_user_org.employment_type 一一对应） */
    private static final int EMP_FORMAL = 1;
    private static final int EMP_TEMP = 4;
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
    private static final DateTimeFormatter BATCH_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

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
        // 全称先按名称占位：插完由 refreshFullNameTree 统一按库函数口径算（见下），
        // Java 侧不再拼「上级全称 + '/'」，否则就是第二份规则，改一处必漏另一处
        org.setOrgFullName(name);
        org.setParentOrgCode(parentCode);
        org.setOrgType(type);
        org.setOrgStatus(status);
        // 排序号默认跟序号一致：同级第几个就排第几，前端不必再填
        org.setSortNo(req.getSortNo() == null ? seq : req.getSortNo());
        org.setRemark(req.getRemark());
        orgDao.insertOrg(org);
        // 口径：从所属公司（org_type=1）起用 / 拼到本节点；公司节点就是它自己的名字
        orgDao.refreshFullNameTree(code);

        String batchNo = record(OrgChangeType.CREATE, req,
                "新建：" + parent.getOrgName() + " / " + name
                        + (status == STATUS_REVOKED ? "（撤销状态）" : ""), req.getRemark());
        orgDao.rebuildRelation();
        log.info("组织新建 code={} name={} status={} batch={}", code, name, status, batchNo);
        return result(batchNo, code);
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

    /* ================= 属性更新（sort_no / org_type / 备注） =================
     * 只改「不牵连子树」的字段：更名会重算整棵子树全称、换上级会改层级，各自走独立入口
     * （rename / move）。一个动作一个入口，避免同一次提交里既改名又动层级、回滚边界说不清。
     */

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> update(OrgUpdateReq req) {
        String code = requireText(req.getOrgCode(), "orgCode 不能为空");
        TOrg old = mustGet(code);
        if (isRevoked(old)) throw err("已撤销的组织不可修改");

        Integer type = req.getOrgType();
        Integer sortNo = req.getSortNo();
        String remark = req.getRemark();
        if (type != null) checkType(type);
        if (type == null && sortNo == null && remark == null) {
            throw err("没有要更新的字段（org_type / sort_no / remark）；"
                    + "更名请走 /x/org/rename，调整上级请走 /x/org/move");
        }

        /*
         * 只把「真的变了」的字段放进 patch：updateOrg 的 <set> 靠「字段非 null」拼 SQL，
         * 一个字段都没变就会拼出 `update public.t_org where org_code = ?`（缺 SET，库直接报语法错误 500）。
         * 前端虽有脏检查，但同名重复提交、页面拿着旧值再提交（别处/别的标签页已改过）都会走到这里，必须在这一层兜住。
         */
        TOrg patch = new TOrg();
        patch.setOrgCode(code);
        if (type != null && !type.equals(old.getOrgType())) patch.setOrgType(type);
        if (sortNo != null && !sortNo.equals(old.getSortNo())) patch.setSortNo(sortNo);
        if (remark != null && !remark.equals(old.getRemark())) patch.setRemark(remark);

        if (patch.getOrgType() == null && patch.getSortNo() == null && patch.getRemark() == null) {
            throw err("提交值与当前一致，没有需要修改的内容");
        }

        orgDao.updateOrg(patch);

        String batchNo = record(OrgChangeType.UPDATE, req, "属性变更：" + old.getOrgName(), null);
        log.info("组织属性更新 code={} batch={}", code, batchNo);
        return result(batchNo, code);
    }

    /* ================= 更名（独立入口） ================= */

    /**
     * 更名：只改 org_name + 重算整棵子树的 org_full_name，记 RENAME 批次。
     * 不处理 org_type / sort_no / remark（那是 update 的事），也不动 parent_org_code（那是 move 的事）。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> rename(OrgRenameReq req) {
        String code = requireText(req.getOrgCode(), "orgCode 不能为空");
        String name = requireText(req.getOrgName(), "组织名称不能为空").trim();
        checkName(name);

        TOrg old = mustGet(code);
        if (isRevoked(old)) throw err("已撤销的组织不可更名");
        if (name.equals(old.getOrgName())) throw err("名称没有变化");
        // 重名是「同级」概念：只在未撤销的兄弟里判
        if (orgDao.countSiblingName(old.getParentOrgCode(), name, code) > 0) {
            throw err("同级下已存在同名组织：" + name);
        }

        TOrg patch = new TOrg();
        patch.setOrgCode(code);
        patch.setOrgName(name);
        orgDao.updateOrg(patch);

        // 改名会让整棵子树的 org_full_name 失效，必须从本节点往下按口径重算
        orgDao.refreshFullNameTree(code);

        String batchNo = record(OrgChangeType.RENAME, req, "更名：" + old.getOrgName() + " → " + name, null);
        log.info("组织更名 code={} {} -> {} batch={}", code, old.getOrgName(), name, batchNo);
        return result(batchNo, code);
    }

    /* ================= 调整上级 ================= */

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> move(OrgMoveReq req) {
        String code = requireText(req.getOrgCode(), "orgCode 不能为空");
        String newParentCode = requireText(req.getNewParentOrgCode(), "newParentOrgCode 不能为空");
        TOrg org = mustGet(code);
        if (isRevoked(org)) throw err("已撤销的组织不可调整上级");
        if (newParentCode.equals(code)) throw err("不能把组织挂到自己下面");

        TOrg newParent = mustGet(newParentCode);
        if (isRevoked(newParent)) throw err("目标上级已撤销");
        // 停用 = 冻结：与新建下级同一口径，停用的组织不接收新挂进来的下级
        if (isDisabled(newParent)) throw err("目标上级已停用，请先启用后再挂入");
        // 闭包表：newParent 是 org 的后代（含自身）就会成环
        if (orgDao.countSubtreeHits(code, newParentCode) > 0) {
            throw err("目标上级是当前组织或其下级，调整后会形成环");
        }
        if (newParentCode.equals(org.getParentOrgCode()) && req.getSortNo() == null) {
            throw err("上级没有变化");
        }
        if (orgDao.countSiblingName(newParentCode, org.getOrgName(), code) > 0) {
            throw err("目标上级下已存在同名组织：" + org.getOrgName());
        }

        orgDao.updateParent(code, newParentCode, req.getSortNo());
        // 换了上级，整棵子树的所属公司/层级都可能变 —— 按口径重算（不能只换前缀：
        // 公司挪到公司下面时它自己的全称就该只剩自己的名字，靠拼字符串做不到）
        orgDao.refreshFullNameTree(code);
        orgDao.rebuildRelation();

        String batchNo = record(OrgChangeType.MOVE, req,
                "调整上级：" + org.getOrgName() + " → " + newParent.getOrgName(), null);
        log.info("组织调整上级 code={} {} -> {} batch={}", code, org.getParentOrgCode(), newParentCode, batchNo);
        return result(batchNo, code);
    }

    /* ================= 合并 ================= */

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> merge(OrgMergeReq req) {
        String targetCode = requireText(req.getTargetOrgCode(), "targetOrgCode 不能为空");
        LinkedHashSet<String> sources = new LinkedHashSet<>();
        if (req.getSourceOrgCodes() != null) {
            for (String s : req.getSourceOrgCodes()) {
                if (StringUtils.hasText(s)) sources.add(s.trim());
            }
        }
        if (sources.isEmpty()) throw err("sourceOrgCodes 不能为空");
        if (sources.contains(targetCode)) throw err("被合并的组织不能包含目标组织本身");

        TOrg target = mustGet(targetCode);
        if (isRevoked(target)) throw err("目标组织已撤销，不能作为合并目标");
        for (String s : sources) {
            TOrg o = mustGet(s);
            if (isRevoked(o)) throw err("组织已撤销，不能参与合并：" + s);
        }
        // 先做全量预检，避免改了一半才发现冲突（虽然有事务能回滚，但报错更准确）
        for (String s : sources) {
            List<String> bad = orgDao.queryMergeIdCollisions(s, targetCode);
            if (!bad.isEmpty()) {
                throw err("组织 " + s + " 有 " + bad.size() + " 人在目标组织只有历史任职，迁移后会与历史记录编码冲突，"
                        + "请先处理这些人的任职：" + joinLimit(bad, 10));
            }
        }

        // end_time 用同一个执行时间，promoteTargetPrimary 靠它精确定位「本次被结束的主职」
        LocalDateTime execTime = LocalDateTime.now();
        for (String s : sources) {
            orgDao.endConflictPosts(s, targetCode, execTime);
            orgDao.promoteTargetPrimary(s, targetCode, execTime);
            orgDao.movePosts(s, targetCode);
            // 下级组织整体上挂到目标组织，并重算子树全名
            for (String child : orgDao.queryChildCodes(s)) {
                orgDao.updateParent(child, targetCode, null);
                orgDao.refreshFullNameTree(child);
            }
            orgDao.updateStatus(s, STATUS_REVOKED);
        }

        String title = "合并：" + target.getOrgName() + " ← " + String.join("、", nameOf(sources));
        String batchNo = record(OrgChangeType.MERGE, req, title, null);
        List<TOrgChangeRelation> relations = new ArrayList<>();
        for (String s : sources) {
            relations.add(relation(batchNo, s, targetCode, 1, "合并入 " + target.getOrgName()));
        }
        orgDao.insertChangeRelations(relations);
        orgDao.rebuildRelation();

        log.info("组织合并 sources={} target={} batch={}", sources, targetCode, batchNo);
        return result(batchNo, targetCode);
    }

    /* ================= 拆分 ================= */

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> split(OrgSplitReq req) {
        String sourceCode = requireText(req.getSourceOrgCode(), "sourceOrgCode 不能为空");
        TOrg source = mustGet(sourceCode);
        if (isRevoked(source)) throw err("已撤销的组织不可拆分");
        if (!StringUtils.hasText(source.getParentOrgCode())) throw err("根组织不能拆分");
        if (req.getTargets() == null || req.getTargets().size() < 2) {
            throw err("拆分至少需要 2 个目标组织");
        }
        if (orgDao.countChildren(sourceCode) > 0) {
            throw err("该组织还有未撤销的下级组织，请先迁移或撤销下级再拆分");
        }
        TOrg parent = mustGet(source.getParentOrgCode());

        // ① 预检：名称、类型、人员归属（不落库）
        LinkedHashSet<String> assigned = new LinkedHashSet<>();
        List<String> names = new ArrayList<>();
        List<List<String>> userGroups = new ArrayList<>();
        for (OrgSplitReq.Target t : req.getTargets()) {
            String name = requireText(t.getOrgName(), "目标组织名称不能为空");
            checkName(name);
            if (names.contains(name)) throw err("目标组织名称重复：" + name);
            names.add(name);
            checkType(t.getOrgType() == null ? source.getOrgType() : t.getOrgType());
            if (orgDao.countSiblingName(parent.getOrgCode(), name, null) > 0) {
                throw err("同级下已存在同名组织：" + name);
            }
            List<String> uids = new ArrayList<>();
            if (t.getUserIds() != null) {
                for (String u : t.getUserIds()) {
                    if (!StringUtils.hasText(u)) continue;
                    String uid = u.trim();
                    if (!assigned.add(uid)) throw err("工号 " + uid + " 被分配到多个目标组织");
                    uids.add(uid);
                }
            }
            if (!uids.isEmpty() && orgDao.countActivePostsOfUsers(sourceCode, uids) != uids.size()) {
                throw err("目标组织「" + name + "」指定的人里有人在原组织没有在任任职，请刷新后重试");
            }
            userGroups.add(uids);
        }

        // ② 建组织 + 迁人
        int seq = orgDao.nextChildSeq(parent.getOrgCode());
        List<String> created = new ArrayList<>();
        for (int i = 0; i < req.getTargets().size(); i++) {
            OrgSplitReq.Target t = req.getTargets().get(i);
            String name = t.getOrgName().trim();
            if (++seq > 999) throw err("同级序号已用尽（3 位）");
            String code = parent.getOrgCode() + String.format("%03d", seq);

            TOrg org = new TOrg();
            org.setOrgCode(code);
            org.setOrgName(name);
            // 同 create：先占位，落库后由 refreshFullNameTree 按唯一口径算全称
            org.setOrgFullName(name);
            org.setParentOrgCode(parent.getOrgCode());
            org.setOrgType(t.getOrgType() == null ? source.getOrgType() : t.getOrgType());
            org.setOrgStatus(STATUS_NORMAL);
            org.setSortNo(t.getSortNo() == null ? 0 : t.getSortNo());
            org.setRemark(t.getRemark());
            orgDao.insertOrg(org);
            orgDao.refreshFullNameTree(code);

            List<String> uids = userGroups.get(i);
            if (!uids.isEmpty()) orgDao.moveUserPosts(sourceCode, code, uids);
            created.add(code);
        }

        // ③ 原组织必须清空，否则不是真正的拆分（人员的离职/调岗不在本接口职责内）
        int remain = orgDao.countActiveUsersInOrg(sourceCode);
        if (remain > 0) {
            throw err("还有 " + remain + " 人未分配到任何目标组织，拆分要求把在任人员全部分配完");
        }
        orgDao.updateStatus(sourceCode, STATUS_REVOKED);

        String title = "拆分：" + source.getOrgName() + " → " + String.join("、", names);
        String batchNo = record(OrgChangeType.SPLIT, req, title, null);
        List<TOrgChangeRelation> relations = new ArrayList<>();
        for (String code : created) {
            relations.add(relation(batchNo, sourceCode, code, 2, "拆分为 " + code));
        }
        orgDao.insertChangeRelations(relations);
        orgDao.rebuildRelation();

        log.info("组织拆分 source={} → {} batch={}", sourceCode, created, batchNo);
        Map<String, Object> r = result(batchNo, sourceCode);
        r.put("createdOrgCodes", created);
        return r;
    }

    /* ================= 撤销 ================= */

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> revoke(OrgRevokeReq req) {
        String code = requireText(req.getOrgCode(), "orgCode 不能为空");
        TOrg org = mustGet(code);
        if (isRevoked(org)) throw err("该组织已经是撤销状态");
        int children = orgDao.countChildren(code);
        if (children > 0) throw err("还有 " + children + " 个未撤销的下级组织，请先撤销或迁移下级");
        int active = orgDao.countActiveUsersInTree(code);
        if (active > 0) throw err("该组织及其下级还有 " + active + " 人在任，请先调岗或结束任职");

        orgDao.updateStatus(code, STATUS_REVOKED);
        String batchNo = record(OrgChangeType.CANCEL, req, "撤销：" + org.getOrgName(), req.getReason());
        log.info("组织撤销 code={} batch={}", code, batchNo);
        return result(batchNo, code);
    }

    /* ================= 停用 / 启用 ================= */

    /**
     * 停用 / 启用：只切 org_status，不级联、不动人员（下级组织状态各自独立）。
     * 停用是可逆的软冻结；撤销是终态，已撤销的不能再改。
     * 停用后不能再在其下新增下级（create 里校验），但本组织仍可改名/改属性。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> setStatus(OrgStatusReq req, boolean enable) {
        String code = requireText(req.getOrgCode(), "orgCode 不能为空");
        TOrg org = mustGet(code);
        if (isRevoked(org)) throw err("已撤销的组织不能再改状态");
        int target = enable ? STATUS_NORMAL : STATUS_DISABLED;
        if (org.getOrgStatus() != null && org.getOrgStatus() == target) {
            throw err(enable ? "该组织已经是正常状态" : "该组织已经是停用状态");
        }
        orgDao.updateStatus(code, target);
        String batchNo = record(OrgChangeType.UPDATE, req,
                (enable ? "启用：" : "停用：") + org.getOrgName(), req.getReason());
        log.info("组织状态变更 code={} status={} batch={}", code, target, batchNo);
        return result(batchNo, code);
    }

    /* ================= 拖拽调序（同级重排） ================= */

    /**
     * 同级重排：前端只提交「当前这一页的新顺序」，这里把它插回全量序列，
     * 再把整个同级的 sort_no 重写成 1..n（只更新真正变化的行，一个批次）。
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

        List<TOrg> all = orgDao.queryChildOrgsForSort(parentCode);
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
        for (TOrg patch : patches) orgDao.updateOrg(patch);

        String batchNo = record(OrgChangeType.UPDATE, req,
                "调整顺序：" + parent.getOrgName() + "（第 " + pageNo + " 页）",
                "重写 " + patches.size() + " 条 sort_no");
        log.info("组织调序 parent={} page={}/{} changed={} batch={}",
                parentCode, pageNo, pageSize, patches.size(), batchNo);
        return result(batchNo, parentCode);
    }

    /* ================= 任职调整（人员列表行内编辑） ================= */

    /**
     * 改一条任职：类型 / 开始时间 / 结束时间 / 主职标记 / 备注。
     * <p>
     * 与组织变更的区别：不写 t_org_change_batch —— 人员任职变动不是组织结构变更，
     * 塞进组织台账会让「这个组织是怎么来的」这类追溯变糊。变更靠日志留痕。
     * <p>
     * 后端不信任前端的脏检查：五项都跟库里一致时直接 400，避免一次无意义的写。
     * 主职是「一人一主职」的唯一写入口（库上已无唯一约束 / 触发器）：
     * 置为主职 → 同一事务里把该人其它在任主职降为兼职；取消主职 → 必须另有在任主职兜底。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateUserPost(OrgUserUpdateReq req) {
        String uoId = requireText(req.getUoId(), "uoId 不能为空");
        TUserOrg cur = orgDao.queryUserOrg(uoId);
        if (cur == null) throw err("任职记录不存在：" + uoId);

        Integer type = req.getEmploymentType();
        if (type == null || type < EMP_FORMAL || type > EMP_TEMP) {
            throw err("任职类型只能是 1 正式 / 2 兼职 / 3 借调 / 4 临时");
        }
        LocalDateTime start = req.getStartTime();
        if (start == null) throw err("开始时间不能为空");
        LocalDateTime end = req.getEndTime();
        if (end != null && !end.isAfter(start)) throw err("结束时间必须晚于开始时间");

        // 备注的 null 语义与 end_time 相反：这里 null = 不改（老前端只提交四项，行为不变），空串 = 清空
        boolean remarkGiven = req.getRemark() != null;
        String remark = remarkGiven && StringUtils.hasText(req.getRemark()) ? req.getRemark().trim() : null;
        if (remark != null && remark.length() > 200) throw err("任职备注不能超过 200 字");

        // 前端没传主职就按库里的原值（老版本只提交三项，行为保持不变）
        boolean wasPrimary = Boolean.TRUE.equals(cur.getIsPrimary());
        boolean primary = req.getIsPrimary() == null ? wasPrimary : req.getIsPrimary();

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
        if (endsPrimaryPost && orgDao.countOtherActivePrimary(cur.getUserId(), uoId) == 0) {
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

        orgDao.updateUserPost(uoId, type, start, end, primary);
        // 备注单独写：那条语句里 null = 清空，与上面四项的 null 语义不同，不能并进去
        if (remarkGiven) orgDao.updateUserPostRemark(uoId, remark);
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
     * 主职沿用 updateUserPost 的口径（置为主职就把该人其它在任主职降为兼职），
     * 但不写 t_org_change_batch —— 人员任职变动不是组织结构变更。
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
        if (type < EMP_FORMAL || type > EMP_TEMP) {
            throw err("任职类型只能是 1 正式 / 2 兼职 / 3 借调 / 4 临时");
        }
        // mobile 列是 HR 口径的 8 位生日（yyyyMMdd），不是手机号；填了就必须是这个形态
        String mobile = StringUtils.hasText(req.getMobile()) ? req.getMobile().trim() : null;
        if (mobile != null && !mobile.matches("\\d{8}")) {
            throw err("出生日期应为 8 位数字（yyyyMMdd），留空则不填");
        }
        LocalDateTime start = req.getStartTime() == null ? LocalDateTime.now() : req.getStartTime();

        // ① 同一组织下只能有一条任职：id 就是主键，撞了直接给「用户已存在」
        String uoId = userId + "|" + orgCode;
        TUserOrg exists = orgDao.queryUserOrg(uoId);
        if (exists != null) {
            throw err(exists.getEndTime() == null
                    ? "用户已存在"
                    : "用户已存在：该工号在此组织下有一条已离任的历史任职（"
                    + exists.getEndTime().toLocalDate() + "），不能重复添加");
        }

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
            orgDao.insertUser(user);
            userCreated = true;
        }

        // ③ 主职：没显式指定时按「他还没有主职」推断，避免悄悄把别人已有的主职降掉
        boolean hasOtherPrimary = orgDao.countOtherActivePrimary(userId, uoId) > 0;
        boolean primary = req.getIsPrimary() == null ? !hasOtherPrimary : req.getIsPrimary();
        if (!primary && !hasOtherPrimary) {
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
        post.setRemark(StringUtils.hasText(req.getRemark()) ? req.getRemark().trim() : null);
        orgDao.insertUserOrg(post);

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

    private String newBatchNo() {
        return "OB" + LocalDateTime.now().format(BATCH_FMT)
                + String.format("%02d", ThreadLocalRandom.current().nextInt(100));
    }

    /** 写一条变更批次，返回批次号 */
    private String record(OrgChangeType type, OrgOpReq req, String defaultTitle, String remark) {
        LocalDateTime now = LocalDateTime.now();
        String title = StringUtils.hasText(req.getChangeTitle()) ? req.getChangeTitle().trim() : defaultTitle;
        if (title.length() > 200) title = title.substring(0, 200);

        TOrgChangeBatch batch = new TOrgChangeBatch();
        batch.setBatchNo(newBatchNo());
        batch.setChangeType(type.getCode());
        batch.setChangeTitle(title);
        batch.setBatchStatus("EXECUTED");
        batch.setExecuteUserId(StringUtils.hasText(req.getOperator()) ? req.getOperator().trim() : null);
        batch.setEffectiveTime(req.getEffectiveTime() == null ? now : req.getEffectiveTime());
        batch.setExecuteTime(now);
        batch.setRemark(remark != null && remark.length() > 1000 ? remark.substring(0, 1000) : remark);
        orgDao.insertChangeBatch(batch);
        return batch.getBatchNo();
    }

    private TOrgChangeRelation relation(String batchNo, String source, String target, int type, String remark) {
        TOrgChangeRelation rel = new TOrgChangeRelation();
        rel.setBatchNo(batchNo);
        rel.setSourceOrgCode(source);
        rel.setTargetOrgCode(target);
        rel.setRelationType(type);
        rel.setRemark(remark);
        return rel;
    }

    private Map<String, Object> result(String batchNo, String orgCode) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("batchNo", batchNo);
        m.put("orgCode", orgCode);
        return m;
    }

    private List<String> nameOf(Iterable<String> codes) {
        List<String> names = new ArrayList<>();
        for (String c : codes) {
            TOrg o = orgDao.queryOrg(c);
            names.add(o == null ? c : o.getOrgName());
        }
        return names;
    }

    private String joinLimit(List<String> list, int limit) {
        if (list.size() <= limit) return String.join("、", list);
        return String.join("、", list.subList(0, limit)) + " 等";
    }

    private String requireText(String v, String message) {
        if (!StringUtils.hasText(v)) throw err(message);
        return v.trim();
    }

    private IllegalArgumentException err(String message) {
        return new IllegalArgumentException(message);
    }
}
