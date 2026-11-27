package com.hengx.damageguard;

import net.minecraftforge.common.ForgeConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

import java.util.List;

/**
 * 配置。
 */
public final class Config {

    public static final ForgeConfigSpec SPEC;
    public static final Config INSTANCE;

    static {
        Pair<Config, ForgeConfigSpec> pair = new ForgeConfigSpec.Builder().configure(Config::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    public final ForgeConfigSpec.BooleanValue strict;
    public final ForgeConfigSpec.BooleanValue requireServerThread;
    public final ForgeConfigSpec.BooleanValue strictThread;
    public final ForgeConfigSpec.BooleanValue playersOnly;
    public final ForgeConfigSpec.BooleanValue protectPlayers;
    public final ForgeConfigSpec.IntValue minRestoreKeys;
    public final ForgeConfigSpec.BooleanValue limitPlayerDamage;
    public final ForgeConfigSpec.DoubleValue maxHitRatio;
    public final ForgeConfigSpec.BooleanValue neverLethalSingleHit;
    public final ForgeConfigSpec.ConfigValue<List<? extends String>> damageWhitelist;
    public final ForgeConfigSpec.BooleanValue allowVanilla;
    public final ForgeConfigSpec.ConfigValue<List<? extends String>> allowlist;

    private Config(ForgeConfigSpec.Builder builder) {
        builder.push("guard");
        strict = builder
                .comment("true = 真正拦截非法写血与非法移除玩家（默认开启）；",
                        "false = 只记录不拦截（排查兼容性时用）。")
                .define("strict", true);
        playersOnly = builder
                .comment("只对玩家生效（默认 true）。生物/怪物不受影响。")
                .define("playersOnly", true);
        builder.pop();
        builder.push("damage");
        limitPlayerDamage = builder
                .comment("是否限制玩家单次受到的伤害（拦走正规 hurt 的超大伤害）。默认关闭 ——",
                        "关闭时本模组完全不碰伤害线程。")
                .define("limitPlayerDamage", false);
        maxHitRatio = builder
                .comment("玩家单次受到伤害的上限（占最大生命的比例，0~1）。0.9 = 一次最多打掉 90%。")
                .defineInRange("maxHitRatio", 0.9D, 0.0D, 1.0D);
        neverLethalSingleHit = builder
                .comment("禁止任何单次伤害直接打死玩家（最多打到剩 1 点血）。默认 false。")
                .define("neverLethalSingleHit", false);
        damageWhitelist = builder
                .comment("不受上限限制的伤害源命名空间（例如 minecraft 的虚空/命令）。")
                .defineList("damageWhitelist", List.of("minecraft"), o -> o instanceof String);
        minRestoreKeys = builder
                .comment("一次至少消失多少个数据键才触发回填（少于此数视为模组正常清理）。默认 3。")
                .defineInRange("minRestoreKeys", 3, 1, 64);
        protectPlayers = builder
                .comment("玩家数据保护：拦截非常规途径的『移除玩家实体 / 清空玩家持久化数据』。默认开启。")
                .define("protectPlayers", true);
        requireServerThread = builder
                .comment("是否要求写血必须发生在服务端主线程（异步写血一律拒绝）。默认 true。")
                .define("requireServerThread", true);
        strictThread = builder
                .comment("线程规则是否独立于 strict 强制生效：true = 只要不在主线程就一律拒绝，",
                        "即使 strict=false 也拦。默认 true。")
                .define("strictThread", true);
        allowVanilla = builder
                .comment("是否放行原版代码（net.minecraft.*）的写血。",
                        "原版在属性刷新、复活、维度切换时也会写血，关掉容易把游戏搞崩。默认 true。")
                .define("allowVanilla", true);
        allowlist = builder
                .comment("额外放行的类名前缀（例如自家模组的伤害管线）。")
                .defineList("allowlist", List.of("com.hengx.ironspellvector"), o -> o instanceof String);
        builder.pop();
    }

    public static boolean strict() {
        try {
            return INSTANCE.strict.get();
        }
        catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static boolean playersOnly() {
        try {
            return INSTANCE.playersOnly.get();
        }
        catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    public static boolean limitPlayerDamage() {
        try {
            return INSTANCE.limitPlayerDamage.get();
        }
        catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static double maxHitRatio() {
        try {
            return INSTANCE.maxHitRatio.get();
        }
        catch (RuntimeException | LinkageError e) {
            return 0.9D;
        }
    }

    public static boolean neverLethalSingleHit() {
        try {
            return INSTANCE.neverLethalSingleHit.get();
        }
        catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static List<? extends String> damageWhitelist() {
        try {
            return INSTANCE.damageWhitelist.get();
        }
        catch (RuntimeException | LinkageError e) {
            return List.of("minecraft");
        }
    }

    public static int minRestoreKeys() {
        try {
            return INSTANCE.minRestoreKeys.get();
        }
        catch (RuntimeException | LinkageError e) {
            return 3;
        }
    }

    public static boolean protectPlayers() {
        try {
            return INSTANCE.protectPlayers.get();
        }
        catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    public static boolean requireServerThread() {
        try {
            return INSTANCE.requireServerThread.get();
        }
        catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    public static boolean strictThread() {
        try {
            return INSTANCE.strictThread.get();
        }
        catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    public static boolean allowVanilla() {
        try {
            return INSTANCE.allowVanilla.get();
        }
        catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    public static boolean allowlisted(String className) {
        if (className == null) {
            return false;
        }
        try {
            for (String prefix : INSTANCE.allowlist.get()) {
                if (className.startsWith(prefix)) {
                    return true;
                }
            }
        }
        catch (RuntimeException | LinkageError ignored) {
            // 配置读不到就只按默认放行
        }
        return className.startsWith("com.hengx.ironspellvector");
    }
}
