package com.smlj.nfcpatrol.logic.controller;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageSerializable;
import com.smlj.nfcpatrol.core.o.to.Result;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolDeviceAttrVO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolDeviceRecordVO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolDeviceVO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolPointStatusVO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolRecordAddDTO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolRecordDetailVO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolTaskVO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.ZzDeptAbnormalStatVO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.ZzStatVO;
import com.smlj.nfcpatrol.logic.o.vo.table.dao.*;
import com.smlj.nfcpatrol.logic.o.vo.table.entity.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.*;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/x/nfcPatrol")
@Tag(name = "CNFCPatrol", description = "NFC巡检系统")
public class CNFCPatrol {
    private static final TimeZone TZ_SHANGHAI = TimeZone.getTimeZone("Asia/Shanghai");

    private final TNFCPatrolZzDao zzDao;
    private final TNFCPatrolDeptDao deptDao;
    private final TNFCPatrolAttrDao attrDao;
    private final TNFCPatrolLineDao lineDao;
    private final TNFCPatrolPointDao pointDao;
    private final TNFCPatrolPointMpDao pointMpDao;
    private final TNFCPatrolPointMpAttrDao pointMpAttrDao;
    private final TNFCPatrolRecordDao recordDao;
    private final TNFCPatrolRecordDetailDao recordDetailDao;

    private SimpleDateFormat dateTimeFmt() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        sdf.setTimeZone(TZ_SHANGHAI);
        return sdf;
    }

    private SimpleDateFormat dateFmt() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
        sdf.setTimeZone(TZ_SHANGHAI);
        return sdf;
    }

    private String normalizeDateTime(String raw, boolean isEnd) {
        String s = raw.trim();
        if (s.length() == 10) {
            return isEnd ? s + " 23:59:59" : s + " 00:00:00";
        }
        if (s.length() == 16) {
            return isEnd ? s + ":59" : s + ":00";
        }
        return s;
    }

    private String[] resolveDateRange(String queryBegin, String queryEnd) {
        Calendar nowCal = Calendar.getInstance(TZ_SHANGHAI);

        String beginDt;
        if (StrUtil.isBlank(queryBegin)) {
            beginDt = dateFmt().format(nowCal.getTime()) + " 00:00:00";
        } else {
            beginDt = normalizeDateTime(queryBegin, false);
        }

        String endDt;
        if (StrUtil.isBlank(queryEnd)) {
            endDt = dateFmt().format(nowCal.getTime()) + " 23:59:59";
        } else {
            endDt = normalizeDateTime(queryEnd, true);
        }

        String nowDt = dateTimeFmt().format(nowCal.getTime());
        return new String[]{beginDt, endDt, nowDt};
    }

    private boolean evaluateAbnormal(float measureValue, float standValue, String compareMethod) {
        return switch (compareMethod) {
            case ">" -> measureValue > standValue;
            case ">=" -> measureValue >= standValue;
            case "<" -> measureValue < standValue;
            case "<=" -> measureValue <= standValue;
            case "=" -> Float.compare(measureValue, standValue) == 0;
            case "!=" -> Float.compare(measureValue, standValue) != 0;
            default -> false;
        };
    }

    private double round1(double v) {
        return BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * 查询所有班组（可按装置id筛选）
     */
    @PostMapping(value = "/queryDepts")
    public Result<List<TNFCPatrolDept>> queryDepts(@RequestParam(name = "zzid", required = false) String zzid) {
        var ls = deptDao.queryAll(zzid);
        return Result.success(ls);
    }

    /**
     * 查询装置树（装置 -> 班组）
     */
    @PostMapping(value = "/queryDeptsTree")
    public Result<List<TNFCPatrolDept>> queryDeptsTree(
            @RequestParam(name = "needChildren", required = false, defaultValue = "true") boolean needChildren) {
        var ls = zzDao.queryAll();
        if (needChildren) {
            for (TNFCPatrolDept zz : ls) {
                var depts = deptDao.queryAll(zz.getId());
                zz.setChildren(depts);
            }
        }
        return Result.success(ls);
    }

    /**
     * 查询属性字典配置（温度、振动、油位、异响、漏点等）
     */
    @PostMapping(value = "/queryAttrs")
    public Result<List<TNFCPatrolAttr>> queryAttrs() {
        return Result.success(attrDao.queryAll());
    }

    /**
     * 分页查询巡检路线基础列表
     */
    @PostMapping(value = "/queryLines")
    public Result<PageSerializable<TNFCPatrolLine>> queryLines(
            @RequestParam(name = "queryByName", required = false) String queryByName,
            @RequestParam(name = "zzid", required = false) String zzid,
            @RequestParam(name = "pageNum", required = false, defaultValue = "1") Integer pageNum,
            @RequestParam(name = "pageSize", required = false, defaultValue = "20") Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = lineDao.queryAll(queryByName, zzid);
        return Result.success(new PageSerializable<>(ls));
    }

    /**
     * 分页查询设备点位基础列表
     */
    @PostMapping(value = "/queryPoints")
    public Result<PageSerializable<TNFCPatrolPoint>> queryPoints(
            @RequestParam(name = "queryByName", required = false) String queryByName,
            @RequestParam(name = "queryByRfId", required = false) String queryByRfId,
            @RequestParam(name = "lineid", required = false) Integer lineid,
            @RequestParam(name = "pageNum", required = false, defaultValue = "1") Integer pageNum,
            @RequestParam(name = "pageSize", required = false, defaultValue = "20") Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = pointDao.queryAll(queryByName, queryByRfId, lineid);
        return Result.success(new PageSerializable<>(ls));
    }

    /**
     * 查询某条路线下的所有设备点位
     */
    @PostMapping(value = "/queryPointsByLine")
    public Result<PageSerializable<TNFCPatrolPoint>> queryPointsByLine(
            @RequestParam(name = "lineid") int lineid,
            @RequestParam(name = "pageNum", required = false, defaultValue = "1") Integer pageNum,
            @RequestParam(name = "pageSize", required = false, defaultValue = "50") Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = lineDao.queryPointsByLine(lineid);
        return Result.success(new PageSerializable<>(ls));
    }

    /**
     * 查询设备下的测点及属性配置
     */
    @PostMapping(value = "/queryPointMps")
    public Result<List<Map<String, Object>>> queryPointMps(@RequestParam(name = "rfid") String rfid) {
        var mps = pointMpDao.queryByRfid(rfid);
        var attrList = attrDao.queryAll();
        Map<String, TNFCPatrolAttr> attrMap = new HashMap<>();
        for (var a : attrList) {
            attrMap.put(a.getAttrid(), a);
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (var mp : mps) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("mpid", mp.getMpid());
            row.put("rfid", mp.getRfid());
            row.put("mpName", mp.getMp_name());
            var mpAttrs = pointMpAttrDao.queryByMpid(mp.getMpid());
            List<Map<String, Object>> attrs = new ArrayList<>();
            for (var ma : mpAttrs) {
                var defAttr = attrMap.get(ma.getAttrid());
                Map<String, Object> aRow = new LinkedHashMap<>();
                aRow.put("id", ma.getId());
                aRow.put("attrid", ma.getAttrid());
                aRow.put("attrName", defAttr != null ? defAttr.getAttr_name() : ma.getAttrid());
                aRow.put("uiType", defAttr != null ? defAttr.getUi_type() : null);
                aRow.put("unit", defAttr != null ? defAttr.getUnit() : null);
                aRow.put("compareMethod", defAttr != null ? defAttr.getDefault_compare_method() : null);
                aRow.put("standValue", ma.getStand_value() != null
                        ? ma.getStand_value()
                        : (defAttr != null ? defAttr.getDefault_stand_value() : null));
                attrs.add(aRow);
            }
            row.put("attrs", attrs);
            result.add(row);
        }
        return Result.success(result);
    }

    /**
     * 核心接口1：巡检路线周期任务分页查询（对应左侧菜单“巡检路线”下各装置的右侧列表）
     */
    @PostMapping(value = "/queryTaskList")
    public Result<PageSerializable<PatrolTaskVO>> queryTaskList(
            @RequestParam(name = "zzid", required = false) String zzid,
            @RequestParam(name = "deptid", required = false) String deptid,
            @RequestParam(name = "status", required = false) Integer status,
            @RequestParam(name = "queryBegin", required = false) String queryBegin,
            @RequestParam(name = "queryEnd", required = false) String queryEnd,
            @RequestParam(name = "pageNum", required = false, defaultValue = "1") Integer pageNum,
            @RequestParam(name = "pageSize", required = false, defaultValue = "12") Integer pageSize) {
        String[] range = resolveDateRange(queryBegin, queryEnd);
        Date beginDt = DateUtil.parse(range[0], "yyyy-MM-dd HH:mm:ss");
        Date endDt = DateUtil.parse(range[1], "yyyy-MM-dd HH:mm:ss");
        if (beginDt.getTime() > endDt.getTime()) {
            return Result.success(new PageSerializable<>(Collections.emptyList()));
        }

        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = recordDao.queryTaskList(zzid, deptid, status, range[0], range[1], range[2]);
        return Result.success(new PageSerializable<>(ls));
    }

    /**
     * 核心接口2：查看某条路线周期下各个设备点位的巡检情况（对应点击“查看”弹窗/抽屉）
     */
    @PostMapping(value = "/queryTaskPoints")
    public Result<List<PatrolPointStatusVO>> queryTaskPoints(
            @RequestParam(name = "lineid") int lineid,
            @RequestParam(name = "cycleStart") String cycleStart,
            @RequestParam(name = "cycleEnd") String cycleEnd) {
        var ls = recordDao.queryTaskPoints(lineid, cycleStart, cycleEnd);
        return Result.success(ls);
    }

    /**
     * 核心接口3：查询测点实测明细与异常信息（支持 recordId / lineid / zzid / rfid 查询）
     */
    @PostMapping(value = "/queryRecordDetails")
    public Result<List<PatrolRecordDetailVO>> queryRecordDetails(
            @RequestParam(name = "recordId", required = false) Long recordId,
            @RequestParam(name = "lineid", required = false) Integer lineid,
            @RequestParam(name = "zzid", required = false) String zzid,
            @RequestParam(name = "rfid", required = false) String rfid,
            @RequestParam(name = "cycleStart", required = false) String cycleStart,
            @RequestParam(name = "cycleEnd", required = false) String cycleEnd,
            @RequestParam(name = "onlyAbnormal", required = false, defaultValue = "false") boolean onlyAbnormal) {
        if (recordId == null && lineid == null && StrUtil.isBlank(zzid) && StrUtil.isBlank(rfid)) {
            return Result.fail("请提供 recordId、lineid、zzid 或 rfid");
        }
        String start = StrUtil.isNotBlank(cycleStart) ? normalizeDateTime(cycleStart, false) : null;
        String end = StrUtil.isNotBlank(cycleEnd) ? normalizeDateTime(cycleEnd, true) : null;
        var ls = recordDetailDao.queryDetails(recordId, lineid, zzid, rfid, start, end, onlyAbnormal);
        return Result.success(ls);
    }

    /**
     * 核心接口3-分页：分页查询测点实测明细与异常信息（支持 recordId / lineid / zzid / rfid 查询）
     */
    @PostMapping(value = "/queryRecordDetailsPage")
    public Result<PageSerializable<PatrolRecordDetailVO>> queryRecordDetailsPage(
            @RequestParam(name = "recordId", required = false) Long recordId,
            @RequestParam(name = "lineid", required = false) Integer lineid,
            @RequestParam(name = "zzid", required = false) String zzid,
            @RequestParam(name = "rfid", required = false) String rfid,
            @RequestParam(name = "cycleStart", required = false) String cycleStart,
            @RequestParam(name = "cycleEnd", required = false) String cycleEnd,
            @RequestParam(name = "onlyAbnormal", required = false, defaultValue = "false") boolean onlyAbnormal,
            @RequestParam(name = "pageNum", required = false, defaultValue = "1") Integer pageNum,
            @RequestParam(name = "pageSize", required = false, defaultValue = "10") Integer pageSize) {
        if (recordId == null && lineid == null && StrUtil.isBlank(zzid) && StrUtil.isBlank(rfid)) {
            return Result.fail("请提供 recordId、lineid、zzid 或 rfid");
        }
        String start = StrUtil.isNotBlank(cycleStart) ? normalizeDateTime(cycleStart, false) : null;
        String end = StrUtil.isNotBlank(cycleEnd) ? normalizeDateTime(cycleEnd, true) : null;
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = recordDetailDao.queryDetails(recordId, lineid, zzid, rfid, start, end, onlyAbnormal);
        return Result.success(new PageSerializable<>(ls));
    }

    /**
     * 核心接口4：按分厂与班组统计指定时间范围内的漏检率、异常率及分布（并按漏检率降序排列）
     */
    @PostMapping(value = "/queryStatistics")
    public Result<List<ZzStatVO>> queryStatistics(
            @RequestParam(name = "queryBegin", required = false) String queryBegin,
            @RequestParam(name = "queryEnd", required = false) String queryEnd) {
        String[] range = resolveDateRange(queryBegin, queryEnd);
        var zzList = zzDao.queryAll();
        var allDepts = deptDao.queryAll(null);
        var allTasks = recordDao.queryAllTasksForStats(range[0], range[1], range[2]);
        var abnormalRows = recordDao.queryZzRecordAbnormalStats(range[0], range[1]);

        Map<String, List<TNFCPatrolDept>> deptsByZz = new LinkedHashMap<>();
        for (var d : allDepts) {
            deptsByZz.computeIfAbsent(d.getZzid(), k -> new ArrayList<>()).add(d);
        }

        Map<String, List<PatrolTaskVO>> tasksByZz = new HashMap<>();
        for (var t : allTasks) {
            tasksByZz.computeIfAbsent(t.getZzid(), k -> new ArrayList<>()).add(t);
        }

        Map<String, Map<String, ZzDeptAbnormalStatVO>> abByZzDept = new HashMap<>();
        for (var row : abnormalRows) {
            if (row == null || StrUtil.isBlank(row.getZzid())) {
                continue;
            }
            String dKey = StrUtil.blankToDefault(row.getDeptid(), "");
            abByZzDept.computeIfAbsent(row.getZzid(), k -> new HashMap<>()).put(dKey, row);
        }

        List<ZzStatVO> result = new ArrayList<>();
        for (var zz : zzList) {
            ZzStatVO stat = new ZzStatVO();
            stat.setZzid(zz.getId());
            stat.setZzname(zz.getName());
            stat.setParentId(zz.getParentId());

            var tasks = tasksByZz.getOrDefault(zz.getId(), Collections.emptyList());
            Map<String, int[]> deptCounters = new HashMap<>(); // [completed, inProgress, missed]
            Map<String, int[]> deptDeviceCounters = new HashMap<>(); // [totalDevices, missedDevices]
            int unassignedMissed = 0;

            for (var t : tasks) {
                stat.setTotalCycles(stat.getTotalCycles() + 1);
                int st = t.getStatus() == null ? 1 : t.getStatus();
                String deptid = t.getDeptid();
                int totalCnt = t.getTotalCnt() == null ? 0 : Math.max(0, t.getTotalCnt());
                int checkedCnt = t.getCheckedCnt() == null ? 0 : Math.max(0, Math.min(totalCnt, t.getCheckedCnt()));
                int missedDeviceCnt = 0;

                stat.setTotalDevices(stat.getTotalDevices() + totalCnt);

                if (st == 3) {
                    stat.setCompletedCycles(stat.getCompletedCycles() + 1);
                    if (StrUtil.isNotBlank(deptid)) {
                        deptCounters.computeIfAbsent(deptid, k -> new int[3])[0]++;
                    }
                } else if (st == 2) {
                    stat.setInProgressCycles(stat.getInProgressCycles() + 1);
                    if (StrUtil.isNotBlank(deptid)) {
                        deptCounters.computeIfAbsent(deptid, k -> new int[3])[1]++;
                    }
                } else if (st == 4) {
                    stat.setMissedCycles(stat.getMissedCycles() + 1);
                    missedDeviceCnt = Math.max(0, totalCnt - checkedCnt);
                    if (StrUtil.isNotBlank(deptid)) {
                        deptCounters.computeIfAbsent(deptid, k -> new int[3])[2]++;
                    } else {
                        unassignedMissed++;
                    }
                } else {
                    stat.setPendingCycles(stat.getPendingCycles() + 1);
                }

                stat.setMissedDevices(stat.getMissedDevices() + missedDeviceCnt);
                if (StrUtil.isNotBlank(deptid)) {
                    int[] dev = deptDeviceCounters.computeIfAbsent(deptid, k -> new int[2]);
                    dev[0] += totalCnt;
                    dev[1] += missedDeviceCnt;
                }
            }

            stat.setUnassignedMissedCycles(unassignedMissed);
            if (stat.getTotalDevices() > 0) {
                stat.setOverallMissedRate(round1(stat.getMissedDevices() * 100.0 / stat.getTotalDevices()));
            }

            // 汇总分厂级异常统计
            var zzAbMap = abByZzDept.getOrDefault(zz.getId(), Collections.emptyMap());
            int zzTotalRecords = 0;
            int zzAbnormalRecords = 0;
            int zzTotalDetails = 0;
            int zzAbnormalDetails = 0;
            for (var ab : zzAbMap.values()) {
                zzTotalRecords += ab.getTotalRecords() == null ? 0 : ab.getTotalRecords();
                zzAbnormalRecords += ab.getAbnormalRecords() == null ? 0 : ab.getAbnormalRecords();
                zzTotalDetails += ab.getTotalDetailCnt() == null ? 0 : ab.getTotalDetailCnt();
                zzAbnormalDetails += ab.getAbnormalDetailCnt() == null ? 0 : ab.getAbnormalDetailCnt();
            }
            stat.setTotalRecords(zzTotalRecords);
            stat.setAbnormalRecords(zzAbnormalRecords);
            stat.setNormalRecords(Math.max(0, zzTotalRecords - zzAbnormalRecords));
            stat.setTotalDetailCnt(zzTotalDetails);
            stat.setAbnormalDetailCnt(zzAbnormalDetails);
            if (zzTotalRecords > 0) {
                stat.setAbnormalRate(round1(zzAbnormalRecords * 100.0 / zzTotalRecords));
            }

            var depts = deptsByZz.getOrDefault(zz.getId(), Collections.emptyList());
            for (var dept : depts) {
                ZzStatVO.DeptMissedStatVO ds = new ZzStatVO.DeptMissedStatVO();
                ds.setDeptid(dept.getId());
                ds.setDeptname(dept.getName());

                int[] c = deptCounters.getOrDefault(dept.getId(), new int[3]);
                int completed = c[0];
                int inProgress = c[1];
                int missed = c[2] + unassignedMissed;
                int total = completed + inProgress + missed;

                ds.setCompletedCycles(completed);
                ds.setInProgressCycles(inProgress);
                ds.setMissedCycles(missed);
                ds.setTotalCycles(total);

                int[] deptDev = deptDeviceCounters.getOrDefault(dept.getId(), new int[2]);
                ds.setTotalDevices(deptDev[0]);
                ds.setMissedDevices(deptDev[1]);
                ds.setMissedRate(deptDev[0] > 0 ? round1(deptDev[1] * 100.0 / deptDev[0]) : 0.0);

                var ab = zzAbMap.get(dept.getId());
                int dTotalRec = ab != null && ab.getTotalRecords() != null ? ab.getTotalRecords() : 0;
                int dAbRec = ab != null && ab.getAbnormalRecords() != null ? ab.getAbnormalRecords() : 0;
                int dTotalDet = ab != null && ab.getTotalDetailCnt() != null ? ab.getTotalDetailCnt() : 0;
                int dAbDet = ab != null && ab.getAbnormalDetailCnt() != null ? ab.getAbnormalDetailCnt() : 0;
                ds.setTotalRecords(dTotalRec);
                ds.setAbnormalRecords(dAbRec);
                ds.setTotalDetailCnt(dTotalDet);
                ds.setAbnormalDetailCnt(dAbDet);
                ds.setAbnormalRate(dTotalRec > 0 ? round1(dAbRec * 100.0 / dTotalRec) : 0.0);

                stat.getDeptStats().add(ds);
            }

            result.add(stat);
        }

        // 按漏检率降序、异常率降序、分厂id升序排列
        result.sort(Comparator
                .comparing(ZzStatVO::getOverallMissedRate, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ZzStatVO::getAbnormalRate, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ZzStatVO::getZzid, Comparator.nullsLast(String::compareTo)));

        return Result.success(result);
    }

    /**
     * 核心接口5：按分厂分页查询设备列表（含设备状态、最近巡检信息与计数）
     */
    @PostMapping(value = "/queryDevices")
    public Result<PageSerializable<PatrolDeviceVO>> queryDevices(
            @RequestParam(name = "zzid") String zzid,
            @RequestParam(name = "lineid", required = false) Integer lineid,
            @RequestParam(name = "queryByName", required = false) String queryByName,
            @RequestParam(name = "queryByRfId", required = false) String queryByRfId,
            @RequestParam(name = "deviceStatus", required = false) String deviceStatus,
            @RequestParam(name = "pageNum", required = false, defaultValue = "1") Integer pageNum,
            @RequestParam(name = "pageSize", required = false, defaultValue = "12") Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = pointDao.queryDevicesByZz(zzid, lineid, queryByName, queryByRfId, deviceStatus);
        return Result.success(new PageSerializable<>(ls));
    }

    /**
     * 核心接口6：查询单个设备的概览状态与最新测点属性
     */
    @PostMapping(value = "/queryDeviceDetail")
    public Result<Map<String, Object>> queryDeviceDetail(@RequestParam(name = "rfid") String rfid) {
        PatrolDeviceVO device = pointDao.queryDeviceSummary(rfid);
        if (device == null) {
            return Result.fail("设备不存在");
        }
        List<PatrolDeviceAttrVO> latestAttrs = pointDao.queryDeviceLatestAttrs(rfid);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("device", device);
        resp.put("latestAttrs", latestAttrs);
        return Result.success(resp);
    }

    /**
     * 核心接口7：分页查询某个设备的巡检打卡记录
     */
    @PostMapping(value = "/queryDeviceRecords")
    public Result<PageSerializable<PatrolDeviceRecordVO>> queryDeviceRecords(
            @RequestParam(name = "rfid") String rfid,
            @RequestParam(name = "pageNum", required = false, defaultValue = "1") Integer pageNum,
            @RequestParam(name = "pageSize", required = false, defaultValue = "10") Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = recordDao.queryRecordsByRfid(rfid);
        return Result.success(new PageSerializable<>(ls));
    }

    /**
     * 新增一条 NFC 巡检打卡记录：自动将设备标签 scancount + 1，并校验写入测点属性明细
     */
    @Transactional
    @PostMapping(value = "/addRecord")
    public Result<Map<String, Object>> addRecord(@RequestBody PatrolRecordAddDTO dto) {
        if (dto == null || StrUtil.isBlank(dto.getRfid())) {
            return Result.fail("设备 rfid 不能为空");
        }
        if (pointDao.exist(dto.getRfid()) <= 0) {
            return Result.fail("添加失败，该巡检设备 rfid 不存在");
        }
        if (StrUtil.isBlank(dto.getDeptid())) {
            return Result.fail("巡检班组 deptid 不能为空");
        }

        // 1. NFC 标签自动计数 +1
        pointDao.incrementScanCount(dto.getRfid());

        // 2. 插入巡检主记录
        TNFCPatrolRecord record = new TNFCPatrolRecord();
        record.setRfid(dto.getRfid());
        record.setDotime(new Date());
        record.setUserid(StrUtil.blankToDefault(dto.getUserid(), "unknown"));
        record.setUsername(StrUtil.blankToDefault(dto.getUsername(), "未知人员"));
        record.setDeptid(dto.getDeptid());
        recordDao.insert(record);

        // 3. 插入测点实测明细并按 compare_method 自动判定异常
        int abnormalCnt = 0;
        if (dto.getDetails() != null && !dto.getDetails().isEmpty()) {
            for (var item : dto.getDetails()) {
                if (StrUtil.isBlank(item.getMpid()) || StrUtil.isBlank(item.getAttrid()) || item.getMeasureValue() == null) {
                    continue;
                }
                TNFCPatrolAttr attr = attrDao.queryById(item.getAttrid());
                if (attr == null) {
                    continue;
                }
                TNFCPatrolPointMpAttr mpAttr = pointMpAttrDao.queryByMpAndAttr(item.getMpid(), item.getAttrid());
                float standValue = (mpAttr != null && mpAttr.getStand_value() != null)
                        ? mpAttr.getStand_value()
                        : attr.getDefault_stand_value();
                String compareMethod = attr.getDefault_compare_method();
                boolean isAbnormal = evaluateAbnormal(item.getMeasureValue(), standValue, compareMethod);
                if (isAbnormal) {
                    abnormalCnt++;
                }

                TNFCPatrolRecordDetail detail = new TNFCPatrolRecordDetail();
                detail.setRecord_id(record.getId());
                detail.setMpid(item.getMpid());
                detail.setAttrid(item.getAttrid());
                detail.setMeasure_value(item.getMeasureValue());
                detail.setStand_value(standValue);
                detail.setCompare_method(compareMethod);
                detail.setIs_abnormal(isAbnormal);
                recordDetailDao.insert(detail);
            }
        }

        TNFCPatrolPoint updatedPoint = pointDao.queryById(dto.getRfid());
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("recordId", record.getId());
        resp.put("rfid", dto.getRfid());
        resp.put("scancount", updatedPoint != null ? updatedPoint.getScancount() : null);
        resp.put("abnormalCnt", abnormalCnt);
        return Result.success(resp);
    }
}
