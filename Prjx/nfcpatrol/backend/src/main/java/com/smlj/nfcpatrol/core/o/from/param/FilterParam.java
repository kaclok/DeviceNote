package com.smlj.nfcpatrol.core.o.from.param;

import com.smlj.nfcpatrol.core.o.dto.EOperator;
import lombok.Data;

@Data
public class FilterParam {
    private String field;              // 字段名
    private EOperator operator;         // 操作符
    private Object left;               // 值
    private Object right;              // 第二个值（用于BETWEEN）
}
