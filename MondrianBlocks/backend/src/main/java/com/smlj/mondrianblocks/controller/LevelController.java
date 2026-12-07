package com.smlj.mondrianblocks.controller;

import com.github.pagehelper.PageSerializable;
import com.smlj.mondrianblocks.common.ApiResult;
import com.smlj.mondrianblocks.common.ErrorMessages;
import com.smlj.mondrianblocks.dto.LevelDto;
import com.smlj.mondrianblocks.dto.LevelMetaDto;
import com.smlj.mondrianblocks.service.LevelService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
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

    @GetMapping("/levels/meta")
    public ApiResult<LevelMetaDto> meta() {
        return ApiResult.ok(levelService.getMeta());
    }

    /**
     * 难度作为筛选条件：pageNum 是该难度内的页码（从 1 开始）。
     */
    @GetMapping("/levels/page")
    public ApiResult<PageSerializable<LevelDto>> page(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "16") int pageSize,
            @RequestParam(defaultValue = "1") int difficulty) {
        return ApiResult.ok(levelService.getPage(pageNum, pageSize, difficulty));
    }

    @GetMapping("/levels/{id}")
    public ApiResult<LevelDto> level(@PathVariable int id) {
        LevelDto level = levelService.getLevel(id);
        if (level == null) {
            return ApiResult.fail(4041, "关卡不存在: " + id);
        }
        return ApiResult.ok(level);
    }
}
