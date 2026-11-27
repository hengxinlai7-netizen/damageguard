package com.hengx.damageguard;

/**
 * 写血判定规则（纯逻辑，便于自检）。
 *
 * <p>核心思想：Minecraft 里真正的伤害结算只发生在<b>服务端主线程</b>的
 * {@code hurt → actuallyHurt → setHealth} 链上。写血必须满足：</p>
 * <ol>
 *   <li>在服务端主线程（可配置，但默认强制）；</li>
 *   <li>且处于伤害/治疗/死亡/加载流程内、或显式授权、或原版血量维护方法、或白名单模组。</li>
 * </ol>
 */
public final class WriteRule {

    public enum Decision {
        ALLOW,
        DENY,
        LOG_ONLY
    }

    private WriteRule() {
    }

    /** 兼容旧签名：线程规则默认强制生效。 */
    public static Decision decide(boolean strictMode,
                                  boolean insidePipeline,
                                  boolean authorized,
                                  boolean vanillaCaller,
                                  boolean allowlistedCaller,
                                  boolean serverThread,
                                  boolean requireServerThread) {
        return decide(strictMode, insidePipeline, authorized, vanillaCaller, allowlistedCaller,
                serverThread, requireServerThread, true);
    }

    public static Decision decide(boolean strictMode,
                                  boolean insidePipeline,
                                  boolean authorized,
                                  boolean vanillaCaller,
                                  boolean allowlistedCaller,
                                  boolean serverThread,
                                  boolean requireServerThread,
                                  boolean strictThread) {
        // 线程规则永远优先：异步线程上的写血一律拒绝，不受 strictMode 影响
        if (strictThread && requireServerThread && !serverThread) {
            return Decision.DENY;
        }
        if (!strictMode) {
            return Decision.LOG_ONLY;
        }
        if (requireServerThread && !serverThread) {
            return Decision.DENY;
        }
        if (insidePipeline || authorized || vanillaCaller || allowlistedCaller) {
            return Decision.ALLOW;
        }
        return Decision.DENY;
    }
}
