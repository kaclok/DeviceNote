package com.smlj.mondrianblocks.controller;

import com.smlj.mondrianblocks.common.ApiResult;
import com.smlj.mondrianblocks.dto.ProgressDto;
import com.smlj.mondrianblocks.dto.SaveLevelRequest;
import com.smlj.mondrianblocks.dto.SaveProfileRequest;
import com.smlj.mondrianblocks.service.ProgressService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/progress")
public class ProgressController {

    private final ProgressService progressService;

    public ProgressController(ProgressService progressService) {
        this.progressService = progressService;
    }

    @GetMapping("/{userId}")
    public ApiResult<ProgressDto> get(@PathVariable String userId) {
        String uid = requireUserId(userId);
        return ApiResult.ok(progressService.getProgress(uid));
    }

    @PutMapping("/{userId}/level")
    public ApiResult<Map<String, Object>> saveLevel(@PathVariable String userId,
                                                    @RequestBody SaveLevelRequest request) {
        String uid = requireUserId(userId);
        return ApiResult.ok(progressService.saveLevel(uid, request));
    }

    @PutMapping("/{userId}/profile")
    public ApiResult<Map<String, Object>> saveProfile(@PathVariable String userId,
                                                      @RequestBody SaveProfileRequest request) {
        String uid = requireUserId(userId);
        return ApiResult.ok(progressService.saveProfile(uid, request));
    }

    private static String requireUserId(String userId) {
        String uid = userId == null ? "" : userId.trim();
        if (uid.isEmpty()) {
            throw new IllegalArgumentException("userId 不能为空");
        }
        return uid;
    }
}
