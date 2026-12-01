package com.smlj.singledevice_note.logic.controller;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageSerializable;
import com.smlj.singledevice_note.core.o.dto.KV;
import com.smlj.singledevice_note.core.o.to.Result;
import com.smlj.singledevice_note.logic.o.vo.table.dao.*;
import com.smlj.singledevice_note.logic.o.vo.table.entity.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.text.SimpleDateFormat;
import java.util.*;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/x/nfcPatrol")
@Tag(name = "CNFCPatrol", description = "巡检系统")
public class CNFCPatrol {
    private final TNFCPatrolZzDao zzDao;
    private final TNFCPatrolDeptDao deptDao;
    private final TNFCPatrolPositionDao positionDao;

    private final TNFCPatrolPointDao pointDao;
    private final TNFCPatrolLineDao lineDao;
    private final TNFCPatrolRecordDao recordDao;
    private final TNFCPatrolRecordsDao recordsDao;

    @Transactional
    @GetMapping(value = "/queryDepts")
    public Result<?> queryDepts() {
        var ls = deptDao.queryAll(null);
        return Result.success(ls);
    }

    @Transactional
    @GetMapping(value = "/queryDeptsTree")
    public Result<?> queryDeptsTree(@RequestParam(name = "needChildren", required = false, defaultValue = "1") boolean needChildren) {
        var ls = zzDao.queryAll();
        if (needChildren) {
            for (TNFCPatrolDept zz : ls) {
                var depts = deptDao.queryAll(zz.getId());
                zz.setChildren(depts);
            }
        }
        return Result.success(ls);
    }

    @Transactional
    @PostMapping(value = "/queryUnusedPoints")
    public Result<?> queryUnusedPoints(@RequestParam(name = "queryByNum", required = false) String queryByNum, @RequestParam(name = "queryByName", required = false) String queryByName, @RequestParam(name = "queryByRfId", required = false) String queryByRfId, @RequestParam(name = "pageNum", required = false, defaultValue = "0") Integer pageNum, @RequestParam(name = "pageSize", required = false, defaultValue = "0") Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = pointDao.queryUnused(queryByNum, queryByName, queryByRfId);
        return Result.success(new PageSerializable<>(ls));
    }

    @Transactional
    @PostMapping(value = "/queryRelativedPoints")
    public Result<?> queryRelativedPoints(@RequestParam(name = "id", required = false) int id, @RequestParam(name = "pageNum", required = false, defaultValue = "0") Integer pageNum, @RequestParam(name = "pageSize", required = false, defaultValue = "0") Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = lineDao.queryRelativedPoints(id);
        return Result.success(new PageSerializable<>(ls));
    }

    @Transactional
    @PostMapping(value = "/queryPoints")
    public Result<?> queryPoints(@RequestParam(name = "queryByNum", required = false) String queryByNum, @RequestParam(name = "queryByName", required = false) String queryByName, @RequestParam(name = "queryByRfId", required = false) String queryByRfId, @RequestParam(name = "pageNum", required = false, defaultValue = "0") Integer pageNum, @RequestParam(name = "pageSize", required = false, defaultValue = "0") Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = pointDao.queryAll(queryByNum, queryByName, queryByRfId);
        return Result.success(new PageSerializable<>(ls));
    }

    @Transactional
    @PostMapping(value = "/deletePoint")
    public Result<?> deletePoint(@RequestParam(name = "rfid") String rfid) {
        int r1 = pointDao.deleteFromLine(rfid);
        int r2 = pointDao.delete(rfid);
        return Result.sf(r1 > 0 && r2 > 0);
    }

    @Transactional
    @PostMapping(value = "/addPoint")
    public Result<?> addPoint(@RequestParam(name = "rfid") String rfid, @RequestParam(name = "pointname") String pointname, @RequestParam(name = "pointnum") String pointnum, @RequestParam(name = "pointaddr") String pointaddr) {

        if (pointDao.exist(rfid) > 0) {
            return Result.fail("添加失败，已存在rfid为:" + rfid + "的巡检点");
        }

        var point = new TNFCPatrolPoint();
        point.setRfid(rfid);
        point.setPointname(pointname);
        point.setPointnum(pointnum);
        point.setPointaddr(pointaddr);
        point.setCreatetime(new Date());
        int r = pointDao.insert(point);
        if (r > 0) {
            return Result.success();
        }
        return Result.fail("添加失败，已存在rfid为:" + rfid + "的巡检点");
    }

    @Transactional
    @PostMapping(value = "/updatePoint")
    public Result<?> updatePoint(@RequestParam(name = "rfid") String rfid, @RequestParam(name = "pointname") String pointname, @RequestParam(name = "pointnum") String pointnum, @RequestParam(name = "pointaddr") String pointaddr) {
        var point = new TNFCPatrolPoint();
        point.setRfid(rfid);
        point.setPointname(pointname);
        point.setPointnum(pointnum);
        point.setPointaddr(pointaddr);
        int r = pointDao.updateBase(point);
        if (r > 0) {
            return Result.success();
        }
        return Result.fail("编辑失败，rfId不可修改");
    }

    @Transactional
    @PostMapping(value = "/queryLines")
    public Result<?> queryLines(@RequestParam(name = "queryByNum", required = false) String queryByNum, @RequestParam(name = "queryByName", required = false) String queryByName, @RequestParam(name = "queryByDeptIdArray", required = false) ArrayList<String> queryByDeptIdArray, @RequestParam(name = "pageNum", required = false, defaultValue = "0") Integer pageNum, @RequestParam(name = "pageSize", required = false, defaultValue = "0") Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = lineDao.queryAll(queryByNum, queryByName, queryByDeptIdArray);
        return Result.success(new PageSerializable<>(ls));
    }

    @Transactional
    @PostMapping(value = "/queryPointsByLine")
    public Result<?> queryPointsByLine(@RequestParam(name = "id", required = false) int id, @RequestParam(name = "pageNum", required = false, defaultValue = "0") Integer pageNum, @RequestParam(name = "pageSize", required = false, defaultValue = "0") Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = lineDao.queryPointsByLine(id);
        return Result.success(new PageSerializable<>(ls));
    }

    @Transactional
    @PostMapping(value = "/deleteLine")
    public Result<?> deleteLine(@RequestParam(name = "id") int id) {
        int r1 = lineDao.nullLineId(id);
        int r2 = lineDao.delete(id);
        return Result.sf(r1 > 0 && r2 > 0);
    }

    @Transactional
    protected void connectLinePoint(Integer lineid, String[] pointids, boolean incrOrUpdate) {
        if (incrOrUpdate) {
            for (String pointid : pointids) {
                pointDao.updateLineId(pointid, lineid);
            }
        } else {
            var line = lineDao.queryById(lineid);
            if (line == null) {
                return;
            }

            // 清空旧数据
            if (line.getPointids() == null || line.getPointids().length == 0) {
                return;
            }
            var ls = line.getPointids();
            for (String l : ls) {
                pointDao.updateLineId(l, null);
            }

            // 更新新数据
            ls = pointids;
            for (String l : ls) {
                pointDao.updateLineId(l, lineid);
            }
        }
    }

    @Transactional
    @PostMapping(value = "/addLine")
    public Result<?> addLine(@RequestParam(name = "linenum") String linenum, @RequestParam(name = "linename") String linename, @RequestParam(name = "deptid") String deptid, @RequestParam(name = "cycle") Float cycle, @RequestParam(name = "begintime") String begintime, @RequestParam(name = "pointids") String[] pointids) {
        var line = new TNFCPatrolLine();
        line.setLinename(linename);
        line.setLinenum(linenum);
        line.setZzid(deptid);
        line.setCycle(cycle);
        line.setPointids(pointids);
        line.setCreatetime(new Date());

        var dt = DateUtil.parse(begintime, "yyyy-MM-dd HH");
        line.setBegintime(dt);

        int r = lineDao.insert(line);
        if (r > 0) {
            connectLinePoint(line.getId(), pointids, true);
        }
        return Result.sf(r > 0);
    }

    @Transactional
    @PostMapping(value = "/updateLine")
    public Result<?> updateLine(@RequestParam(name = "id") int id, @RequestParam(name = "linenum") String linenum, @RequestParam(name = "linename") String linename, @RequestParam(name = "deptid") String deptid, @RequestParam(name = "cycle") Float cycle, @RequestParam(name = "begintime") String begintime, @RequestParam(name = "pointids") String[] pointids) {
        var line = new TNFCPatrolLine();
        line.setId(id);
        line.setLinename(linename);
        line.setLinenum(linenum);
        line.setZzid(deptid);
        line.setCycle(cycle);
        line.setPointids(pointids);
        var dt = DateUtil.parse(begintime, "yyyy-MM-dd HH");
        line.setBegintime(dt);

        connectLinePoint(id, pointids, false);
        int r = lineDao.updateBase(line);
        return Result.sf(r > 0);
    }

    @Transactional
    @PostMapping(value = "/queryRecords")
    public Result<?> queryRecords(@RequestParam(name = "queryByDeptIdArray", required = false) ArrayList<String> queryByDeptIdArray, @RequestParam(name = "queryByStatus", required = false) Integer queryByStatus, @RequestParam(name = "queryByExp", required = false) Boolean queryByExp, @RequestParam(name = "queryBegin", required = false) String queryBegin, @RequestParam(name = "queryEnd", required = false) String queryEnd, @RequestParam(name = "pageNum", required = false, defaultValue = "0") Integer pageNum, @RequestParam(name = "pageSize", required = false, defaultValue = "0") Integer pageSize) {
        Date beginDt, endDt;
        if (StrUtil.isEmpty(queryBegin)) {
            Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("GMT+8"));
            calendar.setTime(new Date());
            calendar.add(Calendar.DAY_OF_MONTH, -1);  // 减去1天
            queryBegin = new SimpleDateFormat("yyyy-MM-dd").format(calendar.getTime());
        }
        beginDt = DateUtil.parse(queryBegin, "yyyy-MM-dd");
        Calendar calendar1 = Calendar.getInstance(TimeZone.getTimeZone("GMT+8"));
        calendar1.setTime(beginDt);
        calendar1.add(Calendar.HOUR, 1);
        beginDt = calendar1.getTime();

        if (StrUtil.isEmpty(queryEnd)) {
            Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("GMT+8"));
            calendar.setTime(new Date());
            queryEnd = new SimpleDateFormat("yyyy-MM-dd").format(calendar.getTime());
        }

        endDt = DateUtil.parse(queryEnd, "yyyy-MM-dd");
        endDt.setTime(endDt.getTime() + 24 * 3600 * 1000 - 1);

        if (beginDt.getTime() >= endDt.getTime()) {
            var ls = new ArrayList<>();
            return Result.success(new PageSerializable<>(ls));
        }

        var sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        var begin = sdf.format(beginDt);
        var end = sdf.format(endDt);

        ArrayList<String> ids = new ArrayList<>();
        if (queryByDeptIdArray != null && !queryByDeptIdArray.isEmpty()) {
            for (String s : queryByDeptIdArray) {
                var queryByDeptId = s.substring(0, 1);
                if (!ids.contains(queryByDeptId)) {
                    ids.add(queryByDeptId);
                }
            }
        }

        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = recordsDao.querySeries(ids, queryByDeptIdArray, queryByStatus, queryByExp, begin, end);
        return Result.success(new PageSerializable<>(ls));
    }

    @Data
    @NoArgsConstructor
    public static class RecordInfo {
        private TNFCPatrolPoint point;
        private TNFCPatrolRecords record;
        private boolean hasExp; // 是否存在异常
    }

    @EqualsAndHashCode(callSuper = false)
    @Data
    @NoArgsConstructor
    public static class LineInfo {
        private TNFCPatrolLine line;
        private Date time;
        private int finishCnt;
    }

    // 查询queryTime附近某个deptid的巡检路线列表
    @Transactional
    @PostMapping(value = "/queryLinesByDept")
    public Result<?> queryLinesByDept(@RequestParam(name = "deptid") String deptid, @RequestParam(name = "queryTime", required = false) String queryTime) {
        ArrayList<LineInfo> ls = new ArrayList<>();

        var sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        var now = new Date();
        if (StrUtil.isEmpty(queryTime)) {
            Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("GMT+8"));
            calendar.setTime(now);
            queryTime = sdf.format(calendar.getTime());
        }
        var aimDt = DateUtil.parse(queryTime, sdf);
        var lines = lineDao.queryByZzId(deptid);
        if (lines != null && !lines.isEmpty()) {
            for (var line : lines) {
                LineInfo one = new LineInfo();
                ls.add(one);

                one.setLine(line);
                var preDt = _getPreDt(line, aimDt);
                one.setTime(preDt);
                var begin = sdf.format(preDt);
                var end = sdf.format(aimDt);
                one.setFinishCnt(recordsDao.queryPointRecordCntOfLine(line.getId(), begin, end));
            }
        }

        return Result.success(ls);
    }

    // 查询某个巡检点位的pointnum查询所有位号
    @Transactional
    @PostMapping(value = "/queryPositions")
    public Result<?> queryPositions(@RequestParam(name = "rfid") String rfid, @RequestParam(name = "pageNum", required = false, defaultValue = "0") Integer pageNum, @RequestParam(name = "pageSize", required = false, defaultValue = "0") Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize, true, true, true);
        var ls = positionDao.query(rfid);
        return Result.success(new PageSerializable<>(ls));
    }

    @Transactional
    @PostMapping(value = "/queryPointsInfoByLine")
    public Result<?> queryPointsInfoByLine(@RequestParam(name = "lineid") int lineid, @RequestParam(name = "queryBegin") String queryBegin) {
        ArrayList<RecordInfo> ls = new ArrayList<>();

        var sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        Date beginDt = DateUtil.parse(queryBegin, sdf);
        var line = lineDao.queryById(lineid);
        if (line != null && line.getPointids() != null) {
            Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("GMT+8"));
            calendar.setTime(beginDt);
            calendar.add(Calendar.HOUR_OF_DAY, (int) line.getCycle());
            Date endDt = calendar.getTime();

            for (var pointId : line.getPointids()) {
                RecordInfo one = new RecordInfo();
                ls.add(one);

                TNFCPatrolPoint point = pointDao.queryById(pointId);
                one.setPoint(point);

                TNFCPatrolRecords record = null;
                var begin = sdf.format(beginDt);
                var end = sdf.format(endDt);
                var records = recordsDao.queryAll(null, pointId, begin, end);
                boolean hasExp = false;
                if (records != null && !records.isEmpty()) {
                    record = records.get(0);
                    var deptid = record.getDeptid();
                    var deptName = deptDao.query(deptid) == null ? "/" : deptDao.query(deptid).getName();
                    record.setDeptname(deptName);
                    // hasexp 是 Boolean，mapper 没查到值时可能为 null，避免自动拆箱 NPE
                    hasExp = Boolean.TRUE.equals(record.getHasexp());
                }
                one.setRecord(record);
                one.setHasExp(hasExp);
            }
        }

        return Result.success(ls);
    }

    @Transactional
    @PostMapping(value = "/addRecord")
    public Result<?> addRecord(@RequestParam(name = "rfid") String rfid, @RequestParam(name = "person") String person, @RequestParam(name = "content") String content, @RequestParam(name = "errornum") int errornum, @RequestParam(name = "deptid") String deptid) {
        if (pointDao.exist(rfid) <= 0) {
            return Result.fail("添加失败，该巡检点id不存在");
        }

        TNFCPatrolRecord record = new TNFCPatrolRecord();
        record.setRfid(rfid);
        record.setPerson(person);
        record.setContent(content);
        record.setErrornum(errornum);
        record.setDotime(new Date());
        record.setDeptid(deptid);

        int r = recordDao.insert(record);
        return Result.sf(r > 0);
    }

    @Transactional
    @PostMapping(value = "/addRecord2")
    public Result<?> addRecord2(@RequestParam(name = "rfid") String rfid, @RequestParam(name = "person") String person, @RequestParam(name = "deptid") String deptid, @RequestParam(name = "json") String json) {
        // 旧路径，保留兼容；实际逻辑与 addRecord3 完全一致
        return saveDetailRecord(rfid, person, deptid, json);
    }

    /**
     * 保存一条带位号明细的巡检记录，写入 nfcpatrol.t_nfcpatrol_records_1。
     * <p>
     * 移动端提交的 json 是 PositionForm 数组，例如：
     * [{"positionId":"1","pos":"01-1-05","vibration":1.2,...},{"positionId":"2",...}]
     * 这里按 positionId 建索引后落库，detail 列存 {"1":{...},"2":{...}}，
     * 方便 queryExp 直接按键取值，也避免同一 positionId 重复提交时产生重复项。
     */
    private Result<?> saveDetailRecord(String rfid, String person, String deptid, String json) {
        if (pointDao.exist(rfid) <= 0) {
            return Result.fail("添加失败，该巡检点id不存在");
        }
        if (StrUtil.isEmpty(json)) {
            return Result.fail("提交失败，未提交任何位号数据");
        }

        Map<String, PositionForm> detail = new LinkedHashMap<>();
        boolean hasexp = false;
        try {
            for (var one : JSONUtil.parseArray(json)) {
                var form = JSONUtil.toBean(one.toString(), PositionForm.class);
                if (form == null || StrUtil.isEmpty(form.getPositionId())) {
                    continue;
                }
                detail.put(form.getPositionId(), form);
                if (form.isOilAbNormal() || form.isAbnormalNoise() || form.isMissingPoint()) {
                    hasexp = true;
                }
            }
        } catch (Exception e) {
            log.error("解析巡检位号明细失败 json={}", json, e);
            return Result.fail("提交失败，位号数据格式不正确");
        }

        if (detail.isEmpty()) {
            return Result.fail("提交失败，未提交任何位号数据");
        }

        TNFCPatrolRecords record = new TNFCPatrolRecords();
        record.setRfid(rfid);
        record.setPerson(person);
        record.setDeptid(deptid);
        record.setDotime(new Date());
        record.setHasexp(hasexp);
        record.setDetail(detail);

        int r = recordsDao.insert(record);
        return Result.sf(r > 0);
    }

    private Date _getPreDt(TNFCPatrolLine line, Date targetTime) {
        var diff = targetTime.getTime() - line.getBegintime().getTime();
        if (diff > 0) {
            long seconds = diff / 1000;
            long hours = seconds / 3600;
            int cycle = (int) (line.getCycle());
            long cycleSegment = hours / cycle;
            return new Date(line.getBegintime().getTime() + cycleSegment * cycle * 3600 * 1000);
        }
        return null;
    }

    // 提交某个巡检点的位号录入结果（带 detail，写 t_nfcpatrol_records_1）
    @Transactional
    @PostMapping(value = "/addRecord3")
    public Result<?> addRecord3(@RequestParam(name = "rfid") String rfid, @RequestParam(name = "person") String person, @RequestParam(name = "deptid") String deptid, @RequestParam(name = "json") String json) {
        return saveDetailRecord(rfid, person, deptid, json);
    }

    @Data
    public static class VExp {
        private TNFCPatrolRecords records;
        private ArrayList<KV<String, PositionForm>> detail = new ArrayList<>();
    }

    @Transactional
    @PostMapping(value = "/queryExp")
    public Result<?> queryExp(@RequestParam(name = "recordid") int recordid) {
        var r = recordsDao.query(recordid);
        if (r == null) {
            return Result.fail("未找到该巡检记录：" + recordid);
        }

        VExp exp = new VExp();
        exp.setRecords(r);

        ArrayList<KV<String, PositionForm>> list = new ArrayList<>();
        var detail = r.getDetail() != null ? r.getDetail() : Collections.emptyMap();
        for (var entry : detail.entrySet()) {
            var one = new KV(entry.getKey(), entry.getValue());
            list.add(one);
        }
        exp.setDetail(list);
        return Result.success(exp);
    }

    @Transactional
    @PostMapping(value = "/testArray")
    public Result<?> testArray() {
        ArrayList<String> ls = new ArrayList<>();
        ls.add("1");
        ls.add("2");
        int r = lineDao.updatePoints(11, ls);
        return Result.success(r > 0);
    }

    @Transactional
    @PostMapping(value = "/testArray1")
    public Result<?> testArray1() {
        var r = lineDao.queryById(11);
        return Result.success(r);
    }

    @Transactional
    @PostMapping(value = "/getStat")
    public Result<?> getStat(@RequestParam(name = "zzId", required = false) String zzId, @RequestParam(name = "queryByStatus", required = false, defaultValue = "4") Integer queryByStatus, @RequestParam(name = "queryBegin", required = false) String queryBegin, @RequestParam(name = "queryEnd", required = false) String queryEnd) {
        Date beginDt, endDt;
        if (StrUtil.isEmpty(queryBegin)) {
            Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("GMT+8"));
            calendar.setTime(new Date());
            calendar.add(Calendar.DAY_OF_MONTH, -1);  // 减去1天
            queryBegin = new SimpleDateFormat("yyyy-MM-dd").format(calendar.getTime());
        }
        beginDt = DateUtil.parse(queryBegin, "yyyy-MM-dd");
        Calendar calendar1 = Calendar.getInstance(TimeZone.getTimeZone("GMT+8"));
        calendar1.setTime(beginDt);
        calendar1.add(Calendar.HOUR, 1);
        beginDt = calendar1.getTime();

        if (StrUtil.isEmpty(queryEnd)) {
            Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("GMT+8"));
            calendar.setTime(new Date());
            queryEnd = new SimpleDateFormat("yyyy-MM-dd").format(calendar.getTime());
        }

        endDt = DateUtil.parse(queryEnd, "yyyy-MM-dd");
        endDt.setTime(endDt.getTime() + 24 * 3600 * 1000 - 1);

        var sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        var begin = sdf.format(beginDt);
        var end = sdf.format(endDt);

        ArrayList<String> zzIds = new ArrayList<>();
        zzIds.add(zzId);

        List<KV<String, Long>> kvList1 = new ArrayList<>();
        var idArray = new ArrayList<String>();
        var allIdArray = new ArrayList<String>();
        var depts = deptDao.queryAll(zzId);
        for (var dept : depts) {
            idArray.clear();
            idArray.add(dept.getId());
            allIdArray.add(dept.getId());

            long total = recordsDao.querySeriesCount(zzIds, idArray, queryByStatus, begin, end);
            kvList1.add(new KV<>(dept.getName(), total));
        }

        List<KV<Integer, String>> statusList = new ArrayList<>();
        statusList.add(new KV<>(2, "巡检中"));
        statusList.add(new KV<>(3, "已完成"));
        statusList.add(new KV<>(4, "漏检"));
        // todo 状态为5的未完成其实应该也算作漏检，这里未做处理

        List<KV<String, Long>> kvList2 = new ArrayList<>();
        for (var st : statusList) {
            long total = recordsDao.querySeriesCount(zzIds, allIdArray, st.key, begin, end);
            kvList2.add(new KV<>(st.value, total));
        }

        Map<String, List<KV<String, Long>>> map = new HashMap<>();
        map.put("left", kvList1);
        map.put("right", kvList2);
        return Result.success(map);
    }
}
