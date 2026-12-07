package com.smlj.mondrianblocks.service;

import com.smlj.mondrianblocks.dto.ProgressDto;
import com.smlj.mondrianblocks.dto.SaveLevelRequest;
import com.smlj.mondrianblocks.dto.SaveProfileRequest;
import com.smlj.mondrianblocks.mapper.ProgressMapper;
import com.smlj.mondrianblocks.model.BlockPos;
import com.smlj.mondrianblocks.model.RecordRow;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ProgressService {

    private final ProgressMapper progressMapper;

    public ProgressService(ProgressMapper progressMapper) {
        this.progressMapper = progressMapper;
    }

    public ProgressDto getProgress(String userId) {
        Integer lastAttempt = progressMapper.findLastAttemptLevelId(userId);
        List<ProgressDto.LevelRecord> records = progressMapper.findRecords(userId).stream()
                .map(this::toRecord)
                .toList();
        return new ProgressDto(userId, lastAttempt, records);
    }

    public Map<String, Object> saveLevel(String userId, SaveLevelRequest request) {
        if (request == null || request.levelId() == null || request.levelId() < 1) {
            throw new IllegalArgumentException("levelId 必须是正整数");
        }
        boolean cleared = !Boolean.FALSE.equals(request.cleared());
        List<BlockPos> layout = toBlockPosList(request.layout());

        progressMapper.upsertLevelRecord(userId, request.levelId(), cleared, layout);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("levelId", request.levelId());
        data.put("cleared", cleared);
        return data;
    }

    public Map<String, Object> saveProfile(String userId, SaveProfileRequest request) {
        if (request == null || request.lastAttemptLevelId() == null || request.lastAttemptLevelId() < 1) {
            throw new IllegalArgumentException("lastAttemptLevelId 必须是正整数");
        }
        progressMapper.upsertProfile(userId, request.lastAttemptLevelId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("lastAttemptLevelId", request.lastAttemptLevelId());
        return data;
    }

    private ProgressDto.LevelRecord toRecord(RecordRow row) {
        return new ProgressDto.LevelRecord(
                row.getLevelId() == null ? 0 : row.getLevelId(),
                Boolean.TRUE.equals(row.getIsCleared()),
                row.getFirstClearedAt(),
                row.getLastClearedAt(),
                toLayout(row.getLayout())
        );
    }

    private List<ProgressDto.LayoutBlock> toLayout(List<BlockPos> layout) {
        if (layout == null || layout.isEmpty()) {
            return List.of();
        }
        return layout.stream()
                .map(pos -> new ProgressDto.LayoutBlock(pos.id(), pos.r(), pos.c(), pos.rot()))
                .toList();
    }

    private List<BlockPos> toBlockPosList(List<SaveLevelRequest.Block> layout) {
        if (layout == null || layout.isEmpty()) {
            return null;
        }
        return layout.stream()
                .map(block -> {
                    if (block.id() == null || block.r() == null || block.c() == null) {
                        throw new IllegalArgumentException("layout 元素缺少 id/r/c: " + block);
                    }
                    return new BlockPos(block.id(), block.r(), block.c(), Boolean.TRUE.equals(block.rot()));
                })
                .toList();
    }
}
