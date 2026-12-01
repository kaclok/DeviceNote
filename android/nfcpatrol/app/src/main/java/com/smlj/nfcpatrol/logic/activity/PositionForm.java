package com.smlj.nfcpatrol.logic.activity;

import java.io.Serializable;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 单个位号的巡检录入数据。
 * <p>
 * 提交时整体序列化为 JSON 数组上传，字段名即接口字段名。
 * vibration / temperature 在移动端保持用户输入的字符串，后端对应字段是 Float，
 * Hutool 会在反序列化时自动把 "1.2" 转成 1.2f，空串转成 null。
 */
@Data
@NoArgsConstructor
public class PositionForm implements Serializable {
    private String positionId;   // t_nfcpatrol_position.id
    private String pos;          // 位号
    private String posName;      // 位号名称

    private String vibration;    // 振动，单位 mm/s（必填）
    private String temperature;  // 温度，单位 ℃（必填）

    private boolean oilAbNormal;  // 是否油位异常（必填）：true=是 false=否
    private boolean abnormalNoise;   // 是否异响（必填）：true=是 false=否
    private boolean missingPoint;    // 是否漏点（必填）：true=是 false=否

    private String other;        // 其他情况（选填）
}
