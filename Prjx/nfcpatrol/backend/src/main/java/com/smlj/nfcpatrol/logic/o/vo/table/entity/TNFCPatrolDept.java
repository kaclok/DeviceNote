package com.smlj.nfcpatrol.logic.o.vo.table.entity;

import lombok.Data;
import org.springframework.stereotype.Component;

import java.io.Serializable;
import java.util.ArrayList;

@Component
@Data
public class TNFCPatrolDept implements Serializable {
    // @Serial
    // private static final long serialVersionUID = 1;

    private String id; // 自增id
    private String name;
    private String zzid;
    private String parentId; // 分厂父级id（t_nfcpatrol_zz.parent_id）
    private ArrayList<TNFCPatrolDept> children;
}

