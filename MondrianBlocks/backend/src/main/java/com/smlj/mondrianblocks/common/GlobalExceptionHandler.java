package com.smlj.mondrianblocks.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常兜底：把异常转成 {code, msg}，避免前端拿到 HTML 错误页。
 * 数据库异常只回最内层原因，避免把 MyBatis 的堆栈模板丢给前端。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ApiResult<Void> handleBadBody(HttpMessageNotReadableException e) {
        return ApiResult.fail(4000, "请求体格式错误: " + e.getMostSpecificCause().getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ApiResult<Void> handleBadArg(IllegalArgumentException e) {
        return ApiResult.fail(4001, e.getMessage());
    }

    @ExceptionHandler(DataAccessException.class)
    public ApiResult<Void> handleDb(DataAccessException e) {
        log.error("数据库访问失败", e);
        return ApiResult.fail(5002, "数据库访问失败: " + ErrorMessages.rootMessage(e));
    }

    @ExceptionHandler(Exception.class)
    public ApiResult<Void> handleOther(Exception e) {
        log.error("未处理异常", e);
        return ApiResult.fail(5000, ErrorMessages.rootMessage(e));
    }
}
