package com.smlj.nfcpatrol.logic.o.vo.table.dao;

import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolDeviceRecordVO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolPointStatusVO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolTaskVO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.ZzDeptAbnormalStatVO;
import com.smlj.nfcpatrol.logic.o.vo.table.entity.TNFCPatrolRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;

@Mapper
@Repository
public interface TNFCPatrolRecordDao {
    int insert(@Param("item") TNFCPatrolRecord item);

    ArrayList<PatrolTaskVO> queryTaskList(@Param("zzid") String zzid,
                                          @Param("deptid") String deptid,
                                          @Param("status") Integer status,
                                          @Param("queryBegin") String queryBegin,
                                          @Param("queryEnd") String queryEnd,
                                          @Param("nowTime") String nowTime);

    ArrayList<PatrolTaskVO> queryAllTasksForStats(@Param("queryBegin") String queryBegin,
                                                  @Param("queryEnd") String queryEnd,
                                                  @Param("nowTime") String nowTime);

    ArrayList<ZzDeptAbnormalStatVO> queryZzRecordAbnormalStats(@Param("queryBegin") String queryBegin,
                                                               @Param("queryEnd") String queryEnd);

    ArrayList<PatrolPointStatusVO> queryTaskPoints(@Param("lineid") int lineid,
                                                   @Param("cycleStart") String cycleStart,
                                                   @Param("cycleEnd") String cycleEnd);

    ArrayList<PatrolDeviceRecordVO> queryRecordsByRfid(@Param("rfid") String rfid);
}
