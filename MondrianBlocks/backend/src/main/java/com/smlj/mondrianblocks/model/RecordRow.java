package com.smlj.mondrianblocks.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
public class RecordRow {

    private Integer levelId;
    private Boolean isCleared;
    private LocalDateTime firstClearedAt;
    private LocalDateTime lastClearedAt;
    private List<BlockPos> layout;
}
