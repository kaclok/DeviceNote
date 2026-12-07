package com.smlj.mondrianblocks.model;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 对应 PostgreSQL 枚举类型 "EDifficulty"（label 区分大小写：Easy/Normal/Hard/Expert）。
 * MyBatis 走默认 EnumTypeHandler，按 label 与 name 一一匹配。
 * 对外 JSON 输出 code（1..4），前端仍按数字处理。
 */
public enum EDifficulty {
    Easy(1, "#10b981"),
    Normal(2, "#f59e0b"),
    Hard(3, "#ef4444"),
    Expert(4, "#a855f7");

    private final int code;
    private final String color;

    EDifficulty(int code, String color) {
        this.code = code;
        this.color = color;
    }

    /**
     * 展示色，由 meta 下发给前端（前端不再硬编码难度配色）。
     */
    public String getColor() {
        return color;
    }

    @JsonValue
    public int getCode() {
        return code;
    }

    /**
     * 按 code（与 DB 枚举的 enumsortorder 一致）反查，供分页定位使用。
     */
    public static EDifficulty fromCode(int code) {
        for (EDifficulty d : values()) {
            if (d.code == code) {
                return d;
            }
        }
        return Easy;
    }
}
