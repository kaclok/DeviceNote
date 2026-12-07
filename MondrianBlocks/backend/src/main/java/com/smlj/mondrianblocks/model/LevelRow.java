package com.smlj.mondrianblocks.model;

import java.util.List;

/**
 * MyBatis 行对象：fixed / dynamic 由 BlockPosArrayTypeHandler 直接映射为 List&lt;BlockPos&gt;。
 */
public class LevelRow {

    private Integer id;
    private Integer difficulty;
    private Integer boardW;
    private Integer boardH;
    private List<BlockPos> fixed;
    private List<BlockPos> dynamic;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Integer getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(Integer difficulty) {
        this.difficulty = difficulty;
    }

    public Integer getBoardW() {
        return boardW;
    }

    public void setBoardW(Integer boardW) {
        this.boardW = boardW;
    }

    public Integer getBoardH() {
        return boardH;
    }

    public void setBoardH(Integer boardH) {
        this.boardH = boardH;
    }

    public List<BlockPos> getFixed() {
        return fixed;
    }

    public void setFixed(List<BlockPos> fixed) {
        this.fixed = fixed;
    }

    public List<BlockPos> getDynamic() {
        return dynamic;
    }

    public void setDynamic(List<BlockPos> dynamic) {
        this.dynamic = dynamic;
    }
}
