package com.tlm.storecollab.common;


import lombok.Getter;

/**
 * 错误码
 *

 */
@Getter
public enum ErrorCode {

    SUCCESS(0, "ok", ""),
    PARAMS_ERROR(40000, "请求参数错误", ""),
    NULL_ERROR(40001, "请求数据为空", ""),
    FILE_TOO_BIG_ERROR(40002, "文件过大", ""),
    PRIVATE_SPACE_HAS_EXISTS(40003, "用户私人空间已存在", ""),
    REQUEST_TOO_FREQUENT(40004, "请求太过频繁", ""),
    /**
     * 未登录
     */
    NOT_LOGIN(40100, "未登录", ""),
    NO_AUTH(40101, "无权限", ""),
    SYSTEM_ERROR(50000, "系统内部异常", ""),
    OPERATION_ERROR(50001, "操作错误", "");

    private final int code;

    /**
     * 状态码信息
     */
    private final String message;

    /**
     * 状态码描述（详情）
     */
    private final String description;

    ErrorCode(int code, String message, String description) {
        this.code = code;
        this.message = message;
        this.description = description;
    }


}
