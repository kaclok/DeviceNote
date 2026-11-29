package com.smlj.singledevice_note.org.o;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 组织变更映射，对应 org 库 public.t_org_change_relation。
 * 只在「合并 / 拆分」时产生：合并是「多个 source → 同一个 target」，拆分是「一个 source → 多个 target」。
 * 更名、调整上级、属性变更、撤销没有映射关系，只有批次。
 */
@Data
public class TOrgChangeRelation {
    /** 自增主键（GENERATED ALWAYS AS IDENTITY，插入时不要赋值） */
    private Long id;
    private String batchNo;
    /** 原组织编码 */
    private String sourceOrgCode;
    /** 目标组织编码 */
    private String targetOrgCode;
    /** 1 合并 2 拆分 3 替换 */
    private Integer relationType;
    private LocalDateTime createTime;
    private String remark;
}
