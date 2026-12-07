package com.smlj.mondrianblocks.mapper;

import com.smlj.mondrianblocks.model.BlockPos;
import com.smlj.mondrianblocks.model.RecordRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * SQL 全部在 resources/mapper/ProgressMapper.xml 中定义。
 */
@Mapper
public interface ProgressMapper {

    Integer findLastAttemptLevelId(@Param("userId") String userId);

    List<RecordRow> findRecords(@Param("userId") String userId);

    int upsertLevelRecord(@Param("userId") String userId,
                          @Param("levelId") int levelId,
                          @Param("cleared") boolean cleared,
                          @Param("layout") List<BlockPos> layout);

    int upsertProfile(@Param("userId") String userId, @Param("levelId") int levelId);
}
