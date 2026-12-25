package com.smlj.nfcpatrol.logic.o.vo.table.dao;

import com.smlj.nfcpatrol.logic.o.vo.table.entity.TNFCPatrolLine;
import com.smlj.nfcpatrol.logic.o.vo.table.entity.TNFCPatrolPoint;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;

@Mapper
@Repository
public interface TNFCPatrolLineDao {
    ArrayList<TNFCPatrolLine> queryAll(@Param("queryByName") String queryByName,
                                       @Param("zzid") String zzid);

    ArrayList<TNFCPatrolPoint> queryPointsByLine(@Param("lineid") int lineid);

    TNFCPatrolLine queryById(@Param("lineid") int lineid);

    ArrayList<TNFCPatrolLine> queryByZzId(@Param("zzid") String zzid);
}
