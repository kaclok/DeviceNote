package com.smlj.mondrianblocks.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ProgressDto(
                String userId,
                Integer lastAttemptLevelId,
                List<LevelRecord> records) {
        public record LevelRecord(
                        int levelId,
                        boolean cleared,
                        LocalDateTime firstClearedAt,
                        LocalDateTime lastClearedAt,
                        List<LayoutBlock> layout) {
        }

        /**
         * 玩家摆放：id 为 g_modrianblocks_block.id，r/c 为行列号，rot 表示是否旋转 90°。
         */
        public record LayoutBlock(
                        int id,
                        int r,
                        int c,
                        boolean rot) {
        }
}
