package com.hengx.damageguard;

/**
 * 死亡调用判定（纯逻辑）。
 *
 * <p>{@code die()} 是"让玩家死"的最短路径：模组只要调一次 {@code player.die(source)}
 * 就能跳过整个伤害流程。这里只允许以下情况：</p>
 * <ul>
 *   <li>处于伤害/致死流程内（{@code hurt → actuallyHurt → die}）；</li>
 *   <li>血量已经 ≤ 0（正常死亡收尾）；</li>
 *   <li>显式授权；</li>
 *   <li>原版代码调用（命令、重生等）。</li>
 * </ul>
 */
public final class DeathRule {

    public enum Verdict {
        ALLOW,
        DENY,
        LOG_ONLY
    }

    private DeathRule() {
    }

    public static Verdict decide(boolean strict,
                                 boolean insidePipeline,
                                 boolean authorized,
                                 boolean vanillaCaller,
                                 boolean alreadyDead,
                                 boolean serverThread,
                                 boolean requireServerThread,
                                 boolean strictThread) {
        if (strictThread && requireServerThread && !serverThread) {
            return Verdict.DENY;
        }
        if (!strict) {
            return Verdict.LOG_ONLY;
        }
        if (insidePipeline || authorized || vanillaCaller || alreadyDead) {
            return Verdict.ALLOW;
        }
        return Verdict.DENY;
    }
}
