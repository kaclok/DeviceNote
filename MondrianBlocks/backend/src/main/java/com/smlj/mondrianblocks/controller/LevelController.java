package com.smlj.mondrianblocks.controller;

import com.smlj.mondrianblocks.common.ApiResult;
import com.smlj.mondrianblocks.common.ErrorMessages;
import com.smlj.mondrianblocks.dto.LevelDto;
import com.smlj.mondrianblocks.service.LevelService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class LevelController {

    private static final Logger log = LoggerFactory.getLogger(LevelController.class);

    private final LevelService levelService;

    public LevelController(LevelService levelService) {
        this.levelService = levelService;
    }

    @GetMapping("/health")
    public ApiResult<Map<String, Object>> health() {
        try {
            levelService.ping();
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("ok", true);
            return ApiResult.ok(data);
        } catch (Exception e) {
            log.warn("数据库健康检查失败: {}", e.getMessage());
            return ApiResult.fail(5001, "数据库不可用: " + ErrorMessages.rootMessage(e));
        }
    }

    @GetMapping("/levels")
    public ApiResult<List<LevelDto>> levels() {
        return ApiResult.ok(levelService.listLevels());
    }
}
