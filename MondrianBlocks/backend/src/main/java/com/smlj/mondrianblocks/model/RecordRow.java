package com.smlj.mondrianblocks.model;

import java.util.List;

public class RecordRow {

    private Integer levelId;
    private Boolean isCleared;
    private String firstClearedAt;
    private String lastClearedAt;
    private List<BlockPos> layout;

    public Integer getLevelId() {
        return levelId;
    }

    public void setLevelId(Integer levelId) {
        this.levelId = levelId;
    }

    public Boolean getIsCleared() {
        return isCleared;
    }

    public void setIsCleared(Boolean isCleared) {
        this.isCleared = isCleared;
    }

    public String getFirstClearedAt() {
        return firstClearedAt;
    }

    public void setFirstClearedAt(String firstClearedAt) {
        this.firstClearedAt = firstClearedAt;
    }

    public String getLastClearedAt() {
        return lastClearedAt;
    }

    public void setLastClearedAt(String lastClearedAt) {
        this.lastClearedAt = lastClearedAt;
    }

    public List<BlockPos> getLayout() {
        return layout;
    }

    public void setLayout(List<BlockPos> layout) {
        this.layout = layout;
    }
}
