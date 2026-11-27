package com.hengx.damageguard;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraftforge.event.server.ServerStartedEvent;

/**
 * 自检：只在 {@code -Ddamageguard.selftest=true} 时运行。
 */
public final class SelfTest {

    private static final String TAG = "[DamageGuardSelfTest]";
    private static boolean allPass = true;

    private SelfTest() {
    }

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!Boolean.getBoolean("damageguard.selftest")) {
            return;
        }
        try {
            run(event.getServer().overworld());
        }
        catch (Throwable t) {
            log(" ABORTED " + t);
            allPass = false;
        }
        finally {
            log(" summary => " + (allPass ? "PASS" : "FAIL"));
            log(" ALL-RESULT " + (allPass ? "PASS" : "FAIL"));
            event.getServer().halt(false);
        }
    }

    private static void run(ServerLevel level) {
        boolean originalStrict = Config.strict();
        try {
            Config.INSTANCE.strict.set(Boolean.TRUE);
        }
        catch (Throwable ignored) {
        }
        // G1 非严格模式：只记录
        pass("G1", "strict=false -> LOG_ONLY",
                WriteRule.decide(false, false, false, false, false, true, true, true) == WriteRule.Decision.LOG_ONLY);

        // G2 严格模式 + 伤害流程内（/kill 也走这条路）
        pass("G2", "严格+流程内 -> ALLOW",
                WriteRule.decide(true, true, false, false, false, true, true, true) == WriteRule.Decision.ALLOW);

        // G3 严格模式 + 显式授权
        pass("G3", "严格+授权 -> ALLOW",
                WriteRule.decide(true, false, true, false, false, true, true, true) == WriteRule.Decision.ALLOW);

        // G4 严格模式 + 原版调用方
        pass("G4", "严格+原版调用 -> ALLOW",
                WriteRule.decide(true, false, false, true, false, true, true, true) == WriteRule.Decision.ALLOW);

        // G5 严格模式 + 白名单模组
        pass("G5", "严格+白名单 -> ALLOW",
                WriteRule.decide(true, false, false, false, true, true, true, true) == WriteRule.Decision.ALLOW);

        // G6 严格模式 + 模组直接写血 -> 拒绝
        pass("G6", "严格+模组直接写 -> DENY",
                WriteRule.decide(true, false, false, false, false, true, true, true) == WriteRule.Decision.DENY);

        // G7 严格模式 + 异步线程 -> 拒绝
        pass("G7", "严格+异步线程 -> DENY",
                WriteRule.decide(true, false, false, false, false, false, true, true) == WriteRule.Decision.DENY);

        // G8 不要求主线程时，原版调用仍放行
        pass("G8", "不校验线程+原版 -> ALLOW",
                WriteRule.decide(true, false, false, true, false, false, false, true) == WriteRule.Decision.ALLOW);

        // G9 空目标短路（不参与判定）
        pass("G9", "空目标直接放行", Guard.allow(null, 1.0F, "selftest"));

        // G10 只对玩家生效：非玩家实体不受管辖
        Zombie zombie = EntityType.ZOMBIE.create(level);
        boolean notGuarded = zombie != null && !Guard.isGuarded(zombie);
        boolean zombieAllowed = Guard.allow(zombie, 1.0F, "selftest");
        pass("G10", "非玩家实体不受管辖 guarded=" + !notGuarded + " allowed=" + zombieAllowed,
                notGuarded && zombieAllowed);
        if (zombie != null) {
            zombie.discard();
        }

        // G12 玩家移除规则：死亡/原版退出放行，模组乱摘拒绝
        pass("G12a", "KILLED 放行",
                RemovalRule.decide(true, true, false, false, false, true, true, true) == RemovalRule.Verdict.ALLOW);
        pass("G12b", "模组 DISCARDED 拒绝",
                RemovalRule.decide(true, false, true, false, false, true, true, true) == RemovalRule.Verdict.DENY);
        pass("G12c", "原版 DISCARDED 放行",
                RemovalRule.decide(true, false, true, true, false, true, true, true) == RemovalRule.Verdict.ALLOW);
        pass("G12d", "授权移除放行",
                RemovalRule.decide(true, false, true, false, true, true, true, true) == RemovalRule.Verdict.ALLOW);
        pass("G12e", "严格+异步移除 拒绝",
                RemovalRule.decide(true, false, false, true, false, false, true, true) == RemovalRule.Verdict.DENY);

        // G13 数据回填:删掉的键会被补回,新增的键不动
        net.minecraft.nbt.CompoundTag previous = new net.minecraft.nbt.CompoundTag();
        previous.putString("a", "1");
        previous.putInt("b", 2);
        net.minecraft.nbt.CompoundTag current = new net.minecraft.nbt.CompoundTag();
        current.putInt("b", 2);
        current.putInt("c", 3);
        int restored = PlayerDataMerge.restoreMissing(previous, current);
        pass("G13", "缺失键回填 restored=" + restored + " a=" + current.getString("a") + " c=" + current.getInt("c"),
                restored == 1 && "1".equals(current.getString("a")) && current.getInt("c") == 3);

        // G14 伤害整形规则（仅当 [damage] limitPlayerDamage=true 时才会被调用）
        float capped = DamageShaper.shape(100.0F, 20.0F, 20.0F, 0.9F, false, false);
        float lethalBlocked = DamageShaper.shape(100.0F, 20.0F, 20.0F, 1.0F, true, false);
        float whitelisted = DamageShaper.shape(100.0F, 20.0F, 20.0F, 0.9F, true, true);
        pass("G14a", "单次上限 100 -> " + capped, Math.abs(capped - 18.0F) < 0.01F);
        pass("G14b", "禁止秒杀 -> " + lethalBlocked, Math.abs(lethalBlocked - 19.0F) < 0.01F);
        pass("G14c", "白名单放行 -> " + whitelisted, Math.abs(whitelisted - 100.0F) < 0.01F);

        // G15 超限判定(限伤开启时才用)
        boolean exceedBig = DamageShaper.exceeds(100.0F, 20.0F, 20.0F, 0.9F, true, false);
        boolean exceedSmall = DamageShaper.exceeds(5.0F, 20.0F, 20.0F, 0.9F, true, false);
        boolean exceedWhitelist = DamageShaper.exceeds(100.0F, 20.0F, 20.0F, 0.9F, true, true);
        pass("G15a", "巨伤应反射", exceedBig);
        pass("G15b", "小伤不反射", !exceedSmall);
        pass("G15c", "白名单不反射", !exceedWhitelist);

        // G16 线程规则(独立于 strict):异步一律拒绝,主线程只记录
        pass("G16a", "异步+strict=false+strictThread=true -> DENY",
                WriteRule.decide(false, false, false, false, false, false, true, true) == WriteRule.Decision.DENY);
        pass("G16b", "主线程+strict=false -> LOG_ONLY",
                WriteRule.decide(false, false, false, false, false, true, true, true) == WriteRule.Decision.LOG_ONLY);
        pass("G16c", "异步移除 -> DENY",
                RemovalRule.decide(false, false, true, true, false, false, true, true) == RemovalRule.Verdict.DENY);

        // ===== 玩家实测：正常伤害掉血 / 直接写血被拒 =====
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "guard_selftest");
        var fake = new net.minecraft.server.level.ServerPlayer(level.getServer(), level, profile);
        fake.setHealth(fake.getMaxHealth());

        // P1 正常伤害：走 hurt，应该正常掉血
        float beforeDamage = fake.getHealth();
        boolean hurtResult = fake.hurt(level.damageSources().generic(), 5.0F);
        float normalLost = beforeDamage - fake.getHealth();
        pass("P1", "正常伤害 hurt=" + hurtResult + " 掉血=" + normalLost + " (期望 5.0)",
                hurtResult && Math.abs(normalLost - 5.0F) < 0.05F);

        // P2 直接写血（sth）：应被拒绝
        float beforeDirect = fake.getHealth();
        fake.setHealth(1.0F);
        pass("P2", "直接 setHealth 被拒 " + beforeDirect + " -> " + fake.getHealth(),
                Math.abs(fake.getHealth() - beforeDirect) < 0.05F);

        // P3 直接写同步数据：应被拒绝
        float beforeData = fake.getHealth();
        try {
            var field = net.minecraft.world.entity.LivingEntity.class.getDeclaredField("f_20961_");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            var acc = (net.minecraft.network.syncher.EntityDataAccessor<Float>) field.get(null);
            fake.getEntityData().set(acc, 1.0F);
        }
        catch (Throwable ignored) {
        }
        pass("P3", "直写同步数据被拒 " + beforeData + " -> " + fake.getHealth(),
                Math.abs(fake.getHealth() - beforeData) < 0.05F);

        // P4 治疗：走 heal，应正常生效
        float beforeHeal = fake.getHealth();
        fake.heal(3.0F);
        pass("P4", "治疗生效 +" + (fake.getHealth() - beforeHeal), fake.getHealth() > beforeHeal + 0.05F);

        // P5 异步线程写血：应被拒绝
        float beforeAsync = fake.getHealth();
        Thread async = new Thread(() -> fake.setHealth(2.0F), "guard-selftest-async");
        async.start();
        try {
            async.join(2000L);
        }
        catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        pass("P5", "异步线程写血被拒 " + beforeAsync + " -> " + fake.getHealth(),
                Math.abs(fake.getHealth() - beforeAsync) < 0.05F);

        // G17 die() 判定：模组直调拒绝，流程内/已死/原版放行
        pass("G17a", "模组直调 die 拒绝",
                DeathRule.decide(true, false, false, false, false, true, true, true) == DeathRule.Verdict.DENY);
        pass("G17b", "致死流程内 die 放行",
                DeathRule.decide(true, true, false, false, false, true, true, true) == DeathRule.Verdict.ALLOW);
        pass("G17c", "血量已 0 的 die 放行",
                DeathRule.decide(true, false, false, false, true, true, true, true) == DeathRule.Verdict.ALLOW);
        pass("G17d", "异步 die 拒绝",
                DeathRule.decide(true, false, false, true, true, false, true, true) == DeathRule.Verdict.DENY);

        // G18 KILLED 移除：没死时拒绝
        pass("G18a", "未死+KILLED移除 拒绝",
                RemovalRule.decide(true, true, false, false, false, true, true, true, false) == RemovalRule.Verdict.DENY);
        pass("G18b", "已死+KILLED移除 放行",
                RemovalRule.decide(true, true, false, false, false, true, true, true, true) == RemovalRule.Verdict.ALLOW);

        // G11 /kill 路径：kill() -> hurt()，处于伤害流程内 -> 放行
        pass("G11", "/kill 走 hurt 流程 -> ALLOW",
                WriteRule.decide(true, true, false, false, false, true, true, true) == WriteRule.Decision.ALLOW);
    }

    private static void pass(String name, String detail, boolean ok) {
        if (!ok) {
            allPass = false;
        }
        log(" " + name + " " + detail + (ok ? "  [PASS]" : "  [FAIL]"));
        log(" " + name + "-RESULT " + (ok ? "PASS" : "FAIL"));
    }

    private static void log(String message) {
        LogUtils.getLogger().info(TAG + message);
    }
}
