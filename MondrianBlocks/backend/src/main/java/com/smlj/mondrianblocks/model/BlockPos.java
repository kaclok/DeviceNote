package com.smlj.mondrianblocks.model;

/**
 * 对应 PostgreSQL 的 composite 类型 block_pos(id, r, c, rot)。
 * r 为行号（纵），c 为列号（横），rot=true 表示相对 block 基础尺寸旋转 90°。
 */
public record BlockPos(int id, int r, int c, boolean rot) {
}
