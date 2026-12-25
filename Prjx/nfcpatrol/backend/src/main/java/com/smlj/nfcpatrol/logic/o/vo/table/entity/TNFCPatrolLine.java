package com.smlj.nfcpatrol.logic.o.vo.table.entity;

import lombok.Data;
import org.springframework.stereotype.Component;

import java.io.Serializable;
import java.util.Date;

@Component
@Data
public class TNFCPatrolLine implements Serializable {
    // @Serial
    // private static final long serialVersionUID = 1;

    private Integer lineid; // 巡检路线id
    private String linename;

    private String zzid; // 所属分厂id
    private Integer cycle; // 巡检周期(单位h)
    private Boolean is_deleted;
}

