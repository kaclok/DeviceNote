package com.smlj.mondrianblocks.service;

import com.smlj.mondrianblocks.dto.LevelDto;
import com.smlj.mondrianblocks.mapper.LevelMapper;
import com.smlj.mondrianblocks.model.BlockInfo;
import com.smlj.mondrianblocks.model.BlockPos;
import com.smlj.mondrianblocks.model.LevelRow;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class LevelService {

    private final LevelMapper levelMapper;

    public LevelService(LevelMapper levelMapper) {
        this.levelMapper = levelMapper;
    }

    /**
     * 关卡只存 block_pos 引用，尺寸与颜色从 block 字典补齐，避免每关重复冗余。
     */
    public List<LevelDto> listLevels() {
        Map<Integer, BlockInfo> dict = levelMapper.findBlocks().stream()
                .collect(Collectors.toMap(BlockInfo::getId, info -> info, (a, b) -> a));
        return levelMapper.findAll().stream()
                .map(row -> toDto(row, dict))
                .toList();
    }

    public void ping() {
        levelMapper.ping();
    }

    private LevelDto toDto(LevelRow row, Map<Integer, BlockInfo> dict) {
        return new LevelDto(
                row.getId() == null ? 0 : row.getId(),
                difficultyName(row.getDifficulty()),
                row.getBoardW() == null ? 8 : row.getBoardW(),
                row.getBoardH() == null ? 8 : row.getBoardH(),
                toBlocks(row.getFixed(), dict),
                toBlocks(row.getDynamic(), dict)
        );
    }

    private List<LevelDto.Block> toBlocks(List<BlockPos> positions, Map<Integer, BlockInfo> dict) {
        if (positions == null || positions.isEmpty()) {
            return List.of();
        }
        return positions.stream()
                .map(pos -> {
                    BlockInfo info = dict.get(pos.id());
                    return new LevelDto.Block(
                            pos.id(),
                            pos.r(),
                            pos.c(),
                            pos.rot(),
                            info == null ? 0 : info.getW(),
                            info == null ? 0 : info.getH(),
                            info == null ? "#3b82f6" : info.getColor()
                    );
                })
                .toList();
    }

    private static String difficultyName(Integer difficulty) {
        if (difficulty == null) {
            return "easy";
        }
        return switch (difficulty) {
            case 2 -> "medium";
            case 3 -> "hard";
            default -> "easy";
        };
    }
}
