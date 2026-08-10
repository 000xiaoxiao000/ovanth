package com.ovanth.service.platform.tenant;

/**
 * 租户上下文唯一来源（设计 §8.3，修复 P8）。
 *
 * <p>规则：</p>
 * <ul>
 *   <li>唯一来源 = {@code X-Tenant-Id} 请求头，由 {@link TenantContextFilter} 解析写入</li>
 *   <li>「缺省为 default」的兜底只允许发生在 Filter / {@link RequestScope#from} 一处</li>
 *   <li>Controller 通过 {@link #currentTenant()} 取出后显式传参给 Service，Service 不再自行兜底</li>
 *   <li>异步链路统一用 {@link #propagate(Runnable)} 传播</li>
 * </ul>
 */
public final class TenantContext {

    private static final ThreadLocal<RequestScope> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static RequestScope current() {
        RequestScope scope = CURRENT.get();
        return scope == null ? RequestScope.from(null, null) : scope;
    }

    public static String currentTenant() {
        return current().tenantId();
    }

    public static void set(RequestScope scope) {
        CURRENT.set(scope == null ? RequestScope.from(null, null) : scope);
    }

    public static void clear() {
        CURRENT.remove();
    }

    /**
     * 供异步任务传播上下文，替代 AgentRunner 里手写的 set/clear。
     * 在提交任务的线程调用，返回的 Runnable 在任意线程执行时都能看到提交时的上下文。
     */
    public static Runnable propagate(Runnable task) {
        RequestScope captured = current();
        return () -> {
            set(captured);
            try {
                task.run();
            } finally {
                clear();
            }
        };
    }
}
