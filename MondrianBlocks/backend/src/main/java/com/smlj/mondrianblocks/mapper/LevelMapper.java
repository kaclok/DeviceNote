package com.smlj.mondrianblocks.mapper;

import com.smlj.mondrianblocks.model.BlockInfo;
import com.smlj.mondrianblocks.model.LevelRow;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * SQL 全部在 resources/mapper/LevelMapper.xml 中定义。
 */
@Mapper
public interface LevelMapper {

    List<LevelRow> findAll();

    List<BlockInfo> findBlocks();

    Integer ping();
}
