package com.smlj.mondrianblocks.model;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * MyBatis 行对象：fixed / dynamic 由 BlockPosArrayTypeHandler 直接映射为 List&lt;BlockPos&gt;。
 */
@Getter
@Setter
public class LevelRow {

    private Integer id;
    private EDifficulty difficulty;
    private Integer boardW;
    private Integer boardH;
    private List<BlockPos> fixed;
    private List<BlockPos> dynamic;
}
