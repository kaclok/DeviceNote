package com.smlj.nfcpatrol.logic.o.vo.table.dao;

import com.smlj.nfcpatrol.logic.o.vo.table.entity.TNFCPatrolDept;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;

@Mapper
@Repository
public interface TNFCPatrolDeptDao {
    ArrayList<TNFCPatrolDept> queryAll(@Param("zzid") String zzid);

    TNFCPatrolDept query(@Param("id") String id);
}
