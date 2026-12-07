package com.smlj.mondrianblocks.model;

/**
 * 块字典行：尺寸与颜色只存一份，关卡里仅保留 block_pos 引用。
 */
public class BlockInfo {

    private Integer id;
    private Integer w;
    private Integer h;
    private String color;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Integer getW() {
        return w;
    }

    public void setW(Integer w) {
        this.w = w;
    }

    public Integer getH() {
        return h;
    }

    public void setH(Integer h) {
        this.h = h;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }
}
