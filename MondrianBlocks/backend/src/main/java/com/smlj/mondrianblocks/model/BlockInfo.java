package com.smlj.mondrianblocks.model;

import lombok.Getter;
import lombok.Setter;

/**
 * 块字典行：尺寸与颜色只存一份，关卡里仅保留 block_pos 引用。
 */
@Getter
@Setter
public class BlockInfo {

    private Integer id;
    private Integer w;
    private Integer h;
    private String color;
}
