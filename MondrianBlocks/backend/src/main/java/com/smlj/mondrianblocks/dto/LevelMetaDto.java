package com.smlj.mondrianblocks.dto;

import java.util.List;

/**
 * 关卡分页元信息：首屏只拉这一个接口，用于算页码、难度跳页、缩略图配色。
 */
public record LevelMetaDto(
        int totalLevels,
        int pageSize,
        int totalPages,
        int maxLevelId,
        List<DiffRange> difficulties,
        List<BlockMeta> blocks
) {
    /**
     * difficulty 使用 1/2/3，与 levels 表保持一致。
     */
    public record DiffRange(int difficulty, int first, int last, int startPage) {
    }

    public record BlockMeta(int id, int w, int h, String color) {
    }
}
