package com.smlj.mondrianblocks.model;

import lombok.Getter;
import lombok.Setter;

/**
 * 按难度统计：数量与 id 区间，用于计算分页元信息。
 */
@Getter
@Setter
public class DiffStat {

    private EDifficulty difficulty;
    private Integer cnt;
    private Integer firstId;
    private Integer lastId;
}
