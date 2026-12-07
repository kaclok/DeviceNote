package com.smlj.mondrianblocks.service;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageSerializable;
import com.smlj.mondrianblocks.dto.LevelDto;
import com.smlj.mondrianblocks.dto.LevelMetaDto;
import com.smlj.mondrianblocks.mapper.LevelMapper;
import com.smlj.mondrianblocks.model.BlockInfo;
import com.smlj.mondrianblocks.model.BlockPos;
import com.smlj.mondrianblocks.model.DiffStat;
import com.smlj.mondrianblocks.model.EDifficulty;
import com.smlj.mondrianblocks.model.LevelRow;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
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
     * 首屏元信息：关卡总数、难度区间（渲染筛选器/算每难度页数/配色，页大小由前端决定）、块字典。
     */
    public LevelMetaDto getMeta() {
        List<DiffStat> stats = levelMapper.countByDifficulty();
        List<BlockInfo> blocks = levelMapper.findBlocks();

        int total = 0;
        List<LevelMetaDto.DiffRange> difficulties = new ArrayList<>();

        for (DiffStat stat : stats) {
            int count = stat.getCnt() == null ? 0 : stat.getCnt();
            if (count <= 0) {
                continue;
            }
            EDifficulty difficulty = stat.getDifficulty() == null ? EDifficulty.Easy : stat.getDifficulty();
            total += count;
            difficulties.add(new LevelMetaDto.DiffRange(
                    difficulty,
                    difficulty.name(),
                    difficulty.getColor(),
                    stat.getFirstId(),
                    stat.getLastId()
            ));
        }

        return new LevelMetaDto(
                total,
                difficulties,
                blocks.stream()
                        .map(b -> new LevelMetaDto.BlockMeta(b.getId(), b.getW(), b.getH(), b.getColor()))
                        .toList()
        );
    }

    /**
     * 难度作为筛选条件：pageNum 是该难度内的页码（从 1 开始），total 为该难度关卡数。
     * PageHelper 负责改写 SQL 与 count。
     */
    @SuppressWarnings("unchecked")
    public PageSerializable<LevelDto> getPage(int pageNum, int pageSize, int difficultyCode) {
        int size = Math.max(1, pageSize);
        int page = Math.max(1, pageNum);
        EDifficulty difficulty = EDifficulty.fromCode(difficultyCode);
        Map<Integer, BlockInfo> dict = blockDict();

        PageHelper.startPage(page, size);
        List<LevelRow> rows = levelMapper.findPageByDifficulty(difficulty);
        Page<LevelRow> srcPage = (Page<LevelRow>) rows;

        Page<LevelDto> dtoPage = new Page<>(page, size);
        dtoPage.setTotal(srcPage.getTotal());
        for (LevelRow row : srcPage) {
            dtoPage.add(toDto(row, dict));
        }
        return new PageSerializable<>(dtoPage);
    }

    /**
     * 单关：不存在返回 null，由 Controller 转成业务错误码。
     */
    public LevelDto getLevel(int levelId) {
        LevelRow row = levelMapper.findById(levelId);
        return row == null ? null : toDto(row, blockDict());
    }

    public void ping() {
        levelMapper.ping();
    }

    private Map<Integer, BlockInfo> blockDict() {
        return levelMapper.findBlocks().stream()
                .collect(Collectors.toMap(BlockInfo::getId, info -> info, (a, b) -> a));
    }

    private LevelDto toDto(LevelRow row, Map<Integer, BlockInfo> dict) {
        return new LevelDto(
                row.getId() == null ? 0 : row.getId(),
                row.getDifficulty() == null ? EDifficulty.Easy : row.getDifficulty(),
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
}
