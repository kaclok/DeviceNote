package com.smlj.singledevice_note.logic.o.vo.logic_entity.nfcpatrol;

import lombok.Data;

import java.util.Date;

/**
 * 单条巡检路线的当前周期统计。
 * 由 TNFCPatrolRecordsDao.queryLineStatByZzId 一次聚合返回，
 * 替代原先「每条路线各查一次 count」的 N+1 写法。
 */
@Data
public class VNFCPatrolLineStat {
    private int lineid;      // 路线 id
    private Date preTime;    // 当前周期的开始时间（与客户端展示的“xx时开始”一致）
    private int cnt;         // 当前周期内已巡检的位号数
}
