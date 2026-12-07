package com.smlj.mondrianblocks.dto;

import com.smlj.mondrianblocks.model.EDifficulty;

import java.util.List;

/**
 * 关卡分页元信息：首屏只拉这一个接口，用于渲染难度筛选项、算每难度页数、缩略图配色。
 */
public record LevelMetaDto(
        int totalLevels,
        List<DiffRange> difficulties,
        List<BlockMeta> blocks
) {
    /**
     * difficulty 为数据库枚举 EDifficulty（JSON 输出 1..4），label 为其英文名，供前端 i18n 缺失时兜底。
     */
    public record DiffRange(EDifficulty difficulty, String label, String color, int first, int last) {
    }

    public record BlockMeta(int id, int w, int h, String color) {
    }
}
