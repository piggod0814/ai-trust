package com.aitrust.dto;

/**
 * 统一响应包。
 *
 * 所有接口（成功、失败、异常）都返回这个结构：
 * {
 *   "code": 0,          // 0 = 成功；非 0 见下方说明
 *   "message": "ok",
 *   "data": { ... }     // 业务数据，失败时也保留现场，便于前端展示具体原因
 * }
 *
 * 【为什么用 code 而不是 HTTP 状态码表达业务结果】
 * 因为浏览器一旦看到 4xx/5xx，开发者工具里全是红色，容易误判成"服务挂了"。
 * 更重要的是：前端必须能区分「这张图没存证过」（正常）和「链不可用」（故障），
 * 两者都发生在 HTTP 200 之下，靠 code 才能分辨。
 *
 * 【code 取值】
 *   0   成功
 *   400 参数错误（缺文件、文件过大等，客户端问题）
 *   500 服务内部异常（后端逻辑问题）
 *   503 外部依赖不可用（链连不上 / 指纹服务连不上）
 *
 * 【约定：业务上的"没有"不是错误】
 * 「没查到存证记录」返回 code=0 + data.found=false，不要用 404。
 * 否则前端无法区分"真没存证"和"查询失败"。
 */
public class ApiResponse {

    private int code;
    private String message;
    private Object data;

    public ApiResponse() {
    }

    public ApiResponse(int code, String message, Object data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static ApiResponse ok(Object data) {
        return new ApiResponse(0, "ok", data);
    }

    public static ApiResponse ok(Object data, String message) {
        return new ApiResponse(0, message, data);
    }

    public static ApiResponse error(int code, String message) {
        return new ApiResponse(code, message, null);
    }

    /** 失败但保留业务现场，方便前端把 stage 等信息展示出来 */
    public static ApiResponse error(int code, String message, Object data) {
        return new ApiResponse(code, message, data);
    }

    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Object getData() {
        return data;
    }

    public void setData(Object data) {
        this.data = data;
    }
}
