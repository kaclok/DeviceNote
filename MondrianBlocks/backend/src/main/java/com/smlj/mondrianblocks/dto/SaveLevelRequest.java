package com.smlj.mondrianblocks.dto;

import java.util.List;

public record SaveLevelRequest(Integer levelId, Boolean cleared, List<Block> layout) {

    public record Block(Integer id, Integer r, Integer c, Boolean rot) {
    }
}
