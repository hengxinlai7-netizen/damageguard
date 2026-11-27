package com.hengx.damageguard;

/**
 * 玩家移除判定（纯逻辑，便于自检）。
 *
 * <p>「清玩家数据」这类非常规手段最常见的两步是：</p>
 * <ol>
 *   <li>把玩家实体从世界里摘掉（{@code discard()} / {@code setRemoved()} / {@code remove()}）；</li>
 *   <li>顺手清空玩家的持久化数据（NBT/persistentData）。</li>
 * </ol>
 *
 * <p>这里给出"这次移除是否合法"的判定：死亡（KILLED）、退出/切换维度（DISCARDED 由原版发起）、
 * 以及显式授权，才允许；模组在主线程以外或非死亡流程里摘玩家，一律拒绝。</p>
 */
public final class RemovalRule {

    public enum Verdict {
        ALLOW,
        DENY,
        LOG_ONLY
    }

    private RemovalRule() {
    }

    /** 兼容旧签名：线程规则默认强制生效，视为"已死"。 */
    public static Verdict decide(boolean strict,
                                 boolean reasonDeath,
                                 boolean reasonDiscarded,
                                 boolean vanillaCaller,
                                 boolean authorized,
                                 boolean serverThread,
                                 boolean requireServerThread,
                                 boolean strictThread) {
        return decide(strict, reasonDeath, reasonDiscarded, vanillaCaller, authorized,
                serverThread, requireServerThread, strictThread, reasonDeath);
    }

    /** 兼容旧签名：线程规则默认强制生效。 */
    public static Verdict decide(boolean strict,
                                 boolean reasonDeath,
                                 boolean reasonDiscarded,
                                 boolean vanillaCaller,
                                 boolean authorized,
                                 boolean serverThread,
                                 boolean requireServerThread) {
        return decide(strict, reasonDeath, reasonDiscarded, vanillaCaller, authorized,
                serverThread, requireServerThread, true);
    }

    /**
     * @param strict           是否拦截模式
     * @param reasonDeath      RemovalReason 是否为 KILLED
     * @param reasonDiscarded  RemovalReason 是否为 DISCARDED
     * @param vanillaCaller    调用方是否原版
     * @param authorized       是否显式授权
     * @param serverThread     是否服务端主线程
     * @param requireServerThread 是否要求主线程
     */
    public static Verdict decide(boolean strict,
                                 boolean reasonDeath,
                                 boolean reasonDiscarded,
                                 boolean vanillaCaller,
                                 boolean authorized,
                                 boolean serverThread,
                                 boolean requireServerThread,
                                 boolean strictThread,
                                 boolean alreadyDead) {
        // 线程规则永远优先
        if (strictThread && requireServerThread && !serverThread) {
            return Verdict.DENY;
        }
        if (!strict) {
            return Verdict.LOG_ONLY;
        }
        if (authorized) {
            return Verdict.ALLOW;
        }
        // 死亡移除：只有"真的死了 / 在致死流程里 / 授权 / 原版"才允许
        if (reasonDeath) {
            if (alreadyDead || authorized || vanillaCaller) {
                return Verdict.ALLOW;
            }
            return Verdict.DENY;
        }
        // 退出/换维度：只允许原版发起
        if (reasonDiscarded) {
            return vanillaCaller ? Verdict.ALLOW : Verdict.DENY;
        }
        // 其它原因（CHANGED_DIMENSION / UNLOADED_TO_CHUNK / UNLOADED_WITH_PLAYER 等）
        return vanillaCaller ? Verdict.ALLOW : Verdict.DENY;
    }
}
