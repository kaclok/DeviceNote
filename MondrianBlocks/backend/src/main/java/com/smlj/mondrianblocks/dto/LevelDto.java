package com.smlj.mondrianblocks.dto;

import com.smlj.mondrianblocks.model.EDifficulty;

import java.util.List;

/**
 * 关卡：difficulty 为数据库枚举 EDifficulty（JSON 输出 1..4）。
 * fixed = 固定障碍块，dynamic = 可摆放块（含解法位置）。
 */
public record LevelDto(
        int id,
        EDifficulty difficulty,
        int boardW,
        int boardH,
        List<Block> fixed,
        List<Block> dynamic
) {
    /**
     * rot = true 表示该块相对 block 基础尺寸旋转 90°（w/h 互换）。
     */
    public record Block(
            int blockId,
            int r,
            int c,
            boolean rot,
            int w,
            int h,
            String color
    ) {
    }
}
