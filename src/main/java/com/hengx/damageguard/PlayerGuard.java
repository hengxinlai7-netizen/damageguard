package com.hengx.damageguard;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家数据 / 移除保护（只对玩家）。
 *
 * <h3>一、移除守卫</h3>
 * <p>{@code discard()} / {@code setRemoved()} / {@code remove()} 这些"把玩家摘掉"的调用，
 * 只有死亡、原版发起的退出/换维度、或显式授权才放行。判定见 {@link RemovalRule}。</p>
 *
 * <h3>二、持久化数据快照</h3>
 * <p>每 {@value #SNAPSHOT_INTERVAL} tick 给在线玩家的 {@code persistentData} 拍一份快照；
 * 下一次检查时，若某个键<b>消失了</b>且不是授权删除，就把值写回去并记录。</p>
 *
 * <p>这样即使有模组绕过所有事件直接 {@code getPersistentData().remove(...)} 或整段清空，
 * 数据也会在下一秒被恢复。</p>
 */
public final class PlayerGuard {

    /** 快照间隔（tick）：检测每 tick 做,快照本身按此间隔刷新。 */
    public static final int SNAPSHOT_INTERVAL = 1;

    /** 快照：持久化数据 + 当时的血量。 */
    public record Snapshot(CompoundTag data, float health) {}

    private static final Map<UUID, Snapshot> SNAPSHOT = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_SNAPSHOT = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> AUTHORIZED = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Map<String, Long> LAST_WARN = new ConcurrentHashMap<>();

    private PlayerGuard() {
    }

    /** 允许某段代码临时改玩家数据（例如登录初始化、我们自己写入）。 */
    public static void authorize(Runnable action) {
        AUTHORIZED.set(Boolean.TRUE);
        try {
            action.run();
        }
        finally {
            AUTHORIZED.set(Boolean.FALSE);
        }
    }

    public static boolean authorized() {
        return Boolean.TRUE.equals(AUTHORIZED.get());
    }

    /** 移除判定（供 mixin 调用）。 */
    public static boolean allowRemoval(Player player, Entity.RemovalReason reason) {
        if (player == null || reason == null) {
            return true;
        }
        Guard.Caller caller = Guard.Caller.of();
        boolean vanilla = caller.className().startsWith("net.minecraft.");
        boolean strict = Config.strict() && Config.protectPlayers();
        RemovalRule.Verdict verdict = RemovalRule.decide(
                strict,
                reason == Entity.RemovalReason.KILLED,
                reason == Entity.RemovalReason.DISCARDED,
                vanilla,
                authorized(),
                Guard.sameThread(),
                Config.requireServerThread(),
                Config.strictThread(),
                player.getHealth() <= 0.0F || player.isDeadOrDying()
        );
        if (verdict == RemovalRule.Verdict.DENY) {
            warn(player.getUUID() + "|remove",
                    "[玩家保护] 拒绝移除 " + Guard.safeName(player)
                            + " reason=" + reason + " 来自 " + caller.className() + "#" + caller.methodName());
            return false;
        }
        if (verdict == RemovalRule.Verdict.LOG_ONLY) {
            warn(player.getUUID() + "|remove",
                    "[玩家保护] 记录移除 " + Guard.safeName(player)
                            + " reason=" + reason + " 来自 " + caller.className() + "#" + caller.methodName());
        }
        return true;
    }

    /** 每 tick 调用：维护快照并在数据被删时恢复。 */
    public static void tick(java.util.List<ServerPlayer> players, long gameTime) {
        if (!Config.protectPlayers() || players.isEmpty()) {
            for (UUID id : SNAPSHOT.keySet()) {
                if (players.stream().noneMatch(p -> p.getUUID().equals(id))) {
                    SNAPSHOT.remove(id);
                    LAST_SNAPSHOT.remove(id);
                }
            }
            return;
        }
        for (ServerPlayer player : players) {
            UUID id = player.getUUID();
            CompoundTag current = player.getPersistentData();
            Snapshot previous = SNAPSHOT.get(id);
            if (previous == null) {
                SNAPSHOT.put(id, new Snapshot(current.copy(), player.getHealth()));
                LAST_SNAPSHOT.put(id, gameTime);
                continue;
            }
            restore(player, previous.data(), current);
            // 合法线程防御：没走伤害线程却掉血 -> 回滚
            if (player.getHealth() < previous.health() - 0.05F
                    && !Guard.wasDamagedInPipeline(player.getUUID())
                    && !authorized()) {
                float before = player.getHealth();
                PlayerGuard.authorize(() -> player.setHealth(previous.health()));
                warn(player.getUUID() + "|illegalhp",
                        "[玩家保护] 非常规扣血已回滚 " + Guard.safeName(player)
                                + " : " + before + " -> " + player.getHealth());
            }
            Long last = LAST_SNAPSHOT.get(id);
            if (last == null || gameTime - last >= SNAPSHOT_INTERVAL) {
                SNAPSHOT.put(id, new Snapshot(current.copy(), player.getHealth()));
                LAST_SNAPSHOT.put(id, gameTime);
            }
        }
    }

    /** 把"上一份快照里有、现在没了"的键写回去。 */
    private static void restore(ServerPlayer player, CompoundTag previous, CompoundTag current) {
        if (authorized()) {
            return;
        }
        try {
            int missing = PlayerDataMerge.missingCount(previous, current);
            if (missing <= 0) {
                return;
            }
            // 只处理"成批删除"：单个临时键被模组主动清掉属于正常行为
            int total = previous.getAllKeys().size();
            int threshold = Math.max(Config.minRestoreKeys(), total / 2);
            if (missing < threshold) {
                return;
            }
            int restored = PlayerDataMerge.restoreMissing(previous, current);
            if (restored > 0) {
                warn(player.getUUID() + "|data",
                        "[玩家保护] 恢复被删除的数据 " + Guard.safeName(player) + " 共 " + restored + " 个键");
            }
        }
        catch (Throwable ignored) {
        }
    }

    /** 快照里的血量（没有快照时返回 null）。 */
    public static Float snapshotHealth(UUID id) {
        Snapshot snapshot = SNAPSHOT.get(id);
        return snapshot == null ? null : snapshot.health();
    }

    /**
     * 反射回血：把玩家血量写回快照值（限伤开启、伤害超过上限时用）。
     *
     * @return 是否真的写回
     */
    public static boolean reflectHealth(Player player) {
        if (player == null) {
            return false;
        }
        Float snapshot = snapshotHealth(player.getUUID());
        if (snapshot == null) {
            return false;
        }
        float target = Math.max(0.0F, snapshot);
        if (Math.abs(player.getHealth() - target) < 0.05F) {
            return false;
        }
        float before = player.getHealth();
        authorize(() -> {
            player.setHealth(target);
        });
        if (Math.abs(player.getHealth() - target) > 0.05F) {
            try {
                var accessor = net.minecraft.world.entity.LivingEntity.class
                        .getDeclaredField("f_20961_");
                accessor.setAccessible(true);
                @SuppressWarnings("unchecked")
                var health = (net.minecraft.network.syncher.EntityDataAccessor<Float>) accessor.get(null);
                player.getEntityData().set(health, target);
            }
            catch (Throwable ignored) {
            }
        }
        warn(player.getUUID() + "|reflect",
                "[玩家保护] 伤害反射 " + Guard.safeName(player) + " : " + before + " -> " + target);
        return player.getHealth() >= target - 0.05F;
    }

    private static void warn(String key, String message) {
        long now = System.currentTimeMillis();
        Long last = LAST_WARN.get(key);
        if (last != null && now - last < 5000L) {
            return;
        }
        LAST_WARN.put(key, now);
        Guard.LOGGER.warn(message);
    }
}
