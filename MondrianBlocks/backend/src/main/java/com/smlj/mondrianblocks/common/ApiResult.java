package com.smlj.mondrianblocks.common;

/**
 * 统一业务响应体，与前端约定一致：code = 200 表示成功。
 */
public record ApiResult<T>(int code, String msg, T data) {

    public static <T> ApiResult<T> ok(T data) {
        return new ApiResult<>(200, "OK", data);
    }

    public static <T> ApiResult<T> fail(int code, String msg) {
        return new ApiResult<>(code, msg, null);
    }
}
