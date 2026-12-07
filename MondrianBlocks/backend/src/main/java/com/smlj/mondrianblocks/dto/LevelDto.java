package com.smlj.mondrianblocks.dto;

import java.util.List;

/**
 * 关卡：difficulty 为 1/2/3（对应 g_modrianblocks_levels.difficulty）。
 * fixed = 固定障碍块，dynamic = 可摆放块（含解法位置）。
 */
public record LevelDto(
        int id,
        int difficulty,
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
