package com.ovanth.service.service;

/**
 * 业务线当日 token 配额已用尽。由 {@link com.ovanth.service.platform.web.GlobalExceptionHandler}
 * 统一转为 HTTP 429，便于业务线识别限流而非服务器错误。
 */
public class QuotaExceededException extends RuntimeException {

    public QuotaExceededException(String applicationId, long used, long limit) {
        super("业务线「" + applicationId + "」今日 token 配额已用尽（已用 " + used + " / 限额 " + limit
                + "），请次日重试或联系平台提升配额");
    }
}
