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
import com.smlj.mondrianblocks.model.LevelRow;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class LevelService {

    private static final int PAGE_SIZE = 16;

    private final LevelMapper levelMapper;

    public LevelService(LevelMapper levelMapper) {
        this.levelMapper = levelMapper;
    }

    /**
     * 首屏元信息：总关卡数、页数、每难度区间与起始页、块字典（缩略图配色/尺寸用）。
     * 页数按“难度分组 + 组内 id”累计，与 findPage 的 order by difficulty, id 保持一致。
     */
    public LevelMetaDto getMeta() {
        List<DiffStat> stats = levelMapper.countByDifficulty();
        List<BlockInfo> blocks = levelMapper.findBlocks();

        int startPage = 1;
        int total = 0;
        int maxLevelId = 1;
        List<LevelMetaDto.DiffRange> difficulties = new ArrayList<>();

        for (DiffStat stat : stats) {
            int count = stat.getCnt() == null ? 0 : stat.getCnt();
            if (count <= 0) {
                continue;
            }
            total += count;
            maxLevelId = Math.max(maxLevelId, stat.getLastId() == null ? 1 : stat.getLastId());
            difficulties.add(new LevelMetaDto.DiffRange(
                    stat.getDifficulty() == null ? 1 : stat.getDifficulty(),
                    stat.getFirstId(),
                    stat.getLastId(),
                    startPage
            ));
            startPage += (count + PAGE_SIZE - 1) / PAGE_SIZE;
        }

        return new LevelMetaDto(
                total,
                PAGE_SIZE,
                startPage - 1,
                maxLevelId,
                difficulties,
                blocks.stream()
                        .map(b -> new LevelMetaDto.BlockMeta(b.getId(), b.getW(), b.getH(), b.getColor()))
                        .toList()
        );
    }

    /**
     * PageHelper 分页：XML 里不写 limit/offset，由拦截器按 pageNum/pageSize 改写 SQL。
     * 返回 PageSerializable（{total, list}）。
     */
    @SuppressWarnings("unchecked")
    public PageSerializable<LevelDto> getPage(int pageNum, int pageSize) {
        Map<Integer, BlockInfo> dict = blockDict();

        PageHelper.startPage(pageNum, pageSize);
        List<LevelRow> rows = levelMapper.findPage();
        Page<LevelRow> srcPage = (Page<LevelRow>) rows;

        Page<LevelDto> dtoPage = new Page<>(srcPage.getPageNum(), srcPage.getPageSize());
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
                row.getDifficulty() == null ? 1 : row.getDifficulty(),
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
