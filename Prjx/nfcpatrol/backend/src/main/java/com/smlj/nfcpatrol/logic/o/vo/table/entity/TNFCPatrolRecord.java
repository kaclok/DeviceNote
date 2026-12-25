package com.smlj.nfcpatrol.logic.o.vo.table.entity;

import lombok.Data;
import org.springframework.stereotype.Component;

import java.io.Serializable;
import java.util.Date;

@Component
@Data
public class TNFCPatrolRecord implements Serializable {
    // @Serial
    // private static final long serialVersionUID = 1;

    private Long id;
    private String rfid;
    private Date dotime; // 打卡时间
    private String userid; // 巡检人员编号
    private String username; // 巡检人员
    private String deptid;
}

