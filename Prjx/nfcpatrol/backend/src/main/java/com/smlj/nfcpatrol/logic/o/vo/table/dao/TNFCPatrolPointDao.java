package com.smlj.nfcpatrol.logic.o.vo.table.dao;

import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolDeviceAttrVO;
import com.smlj.nfcpatrol.logic.o.vo.logic_entity.nfcpatrol.PatrolDeviceVO;
import com.smlj.nfcpatrol.logic.o.vo.table.entity.TNFCPatrolPoint;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;

@Mapper
@Repository
public interface TNFCPatrolPointDao {
    int exist(@Param("rfid") String rfid);

    int incrementScanCount(@Param("rfid") String rfid);

    ArrayList<TNFCPatrolPoint> queryAll(@Param("queryByName") String queryByName,
                                        @Param("queryByRfId") String queryByRfId,
                                        @Param("lineid") Integer lineid);

    TNFCPatrolPoint queryById(@Param("rfid") String rfid);

    ArrayList<PatrolDeviceVO> queryDevicesByZz(@Param("zzid") String zzid,
                                               @Param("lineid") Integer lineid,
                                               @Param("queryByName") String queryByName,
                                               @Param("queryByRfId") String queryByRfId,
                                               @Param("deviceStatus") String deviceStatus);

    PatrolDeviceVO queryDeviceSummary(@Param("rfid") String rfid);

    ArrayList<PatrolDeviceAttrVO> queryDeviceLatestAttrs(@Param("rfid") String rfid);
}
