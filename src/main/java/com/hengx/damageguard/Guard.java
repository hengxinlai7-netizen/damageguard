package com.hengx.damageguard;

import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Damage Guard：让"写血"只能发生在真正的伤害流程里。
 *
 * <p>目标：把 {@code setHealth} / 同步数据写血这两条路，限制在</p>
 * <ol>
 *   <li>服务端主线程；</li>
 *   <li>且处于伤害 / 治疗 / 死亡 / 存档加载 / 复活等合法流程内；</li>
 *   <li>或者被显式授权（{@link #authorize(Runnable)}）／原版代码／白名单模组。</li>
 * </ol>
 *
 * <p>其它情况（例如某个模组在 tick 里直接把玩家血量写成 999）会被拒绝并记录调用方。</p>
 */
@Mod(Guard.MOD_ID)
public final class Guard {

    public static final String MOD_ID = "damageguard";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** 合法流程深度（>0 表示在伤害/治疗/死亡/加载链里）。 */
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);
    /** 显式授权作用域。 */
    private static final ThreadLocal<Integer> AUTH = ThreadLocal.withInitial(() -> 0);

    private static volatile MinecraftServer server;

    /** 本 tick 内走过伤害线程的实体（uuid）。 */
    private static final java.util.Set<UUID> DAMAGE_TOUCHED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 伤害流程入口调用：标记"这个实体的掉血是合法的"。 */
    public static void markDamaged(net.minecraft.world.entity.Entity entity) {
        if (entity != null) {
            DAMAGE_TOUCHED.add(entity.getUUID());
        }
    }

    public static boolean wasDamagedInPipeline(UUID id) {
        return DAMAGE_TOUCHED.contains(id);
    }

    public static void clearTickMarks() {
        DAMAGE_TOUCHED.clear();
    }

    /** 安全取实体名（FakePlayer 可能没有 profile）。 */
    public static String safeName(net.minecraft.world.entity.Entity entity) {
        try {
            String name = entity.getName().getString();
            return name == null ? entity.getUUID().toString() : name;
        }
        catch (Throwable t) {
            return entity.getUUID().toString();
        }
    }

    /** 违规记录（用于日志限流）。 */
    private static final Map<String, Long> LAST_WARN = new ConcurrentHashMap<>();

    public Guard() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(SelfTest.class);
        MinecraftForge.EVENT_BUS.register(PlayerDataBackup.class);
        MinecraftForge.EVENT_BUS.register(PlayerDamageShaperListener.class);
        LOGGER.info("[伤害闸] 已加载：mode={} 主线程={} 原版放行={}",
                Config.strict() ? "BLOCK" : "LOG_ONLY",
                Config.requireServerThread(), Config.allowVanilla());
    }

    // ------------------------------------------------------------ 上下文

    public static void enterPipeline() {
        DEPTH.set(DEPTH.get() + 1);
    }

    public static void exitPipeline() {
        int depth = DEPTH.get() - 1;
        DEPTH.set(Math.max(0, depth));
    }

    public static boolean inPipeline() {
        return DEPTH.get() > 0;
    }

    public static void authorize(Runnable action) {
        AUTH.set(AUTH.get() + 1);
        try {
            action.run();
        }
        finally {
            AUTH.set(Math.max(0, AUTH.get() - 1));
        }
    }

    public static boolean authorized() {
        return AUTH.get() > 0;
    }

    public static boolean sameThread() {
        MinecraftServer current = server;
        if (current == null) {
            return true;   // 还没开服（加载阶段）不做线程判定
        }
        return current.isSameThread();
    }

    // ------------------------------------------------------------ 判定

    /**
     * 判断这次写血是否被允许。
     *
     * @param target 目标实体（可为 null，用于日志）
     * @param source 写入来源描述（"setHealth" / "synchedData"）
     */
    public static boolean allow(LivingEntity target, float newHealth, String source) {
        if (target == null || !isGuarded(target)) {
            return true;
        }
        Caller caller = Caller.of();
        WriteRule.Decision decision = WriteRule.decide(
                Config.strict(),
                inPipeline(),
                authorized(),
                callernameIsVanilla(caller),
                Config.allowlisted(caller.className),
                sameThread(),
                Config.requireServerThread(),
                Config.strictThread()
        );
        if (decision == WriteRule.Decision.ALLOW) {
            return true;
        }
        report(target, newHealth, source, caller, decision);
        return decision == WriteRule.Decision.LOG_ONLY;
    }

    /**
     * 原版放行只针对"血量维护"这几个方法。
     *
     * <p>不能按包名放行：mixin 注入到 {@code LivingEntity} 里的模组代码，
     * 在栈上看到的调用方同样是 {@code net.minecraft.*}，按包放行等于给它们开绿灯。
     * 这里改成按<b>方法名</b>白名单。</p>
     */
    private static boolean callernameIsVanilla(Caller caller) {
        if (!Config.allowVanilla()) {
            return false;
        }
        if (!caller.className.startsWith("net.minecraft.")) {
            return false;
        }
        return VANILLA_HEALTH_METHODS.contains(caller.methodName);
    }

    /** 原版里合法的"血维护"入口（属性刷新/读档/复活/夹取）。 */
    private static final java.util.Set<String> VANILLA_HEALTH_METHODS = java.util.Set.of(
            "refreshDimensions", "m_6210_",
            "onAttributeUpdated", "m_6866_",
            "readAdditionalSaveData", "m_7378_",
            "load", "m_7217_",
            "restoreFrom", "m_9017_",
            "setHealth", "m_21153_"
    );

    private static void report(LivingEntity target, float newHealth, String source,
                               Caller caller, WriteRule.Decision decision) {
        String key = target.getUUID() + "|" + caller.className;
        long now = System.currentTimeMillis();
        Long last = LAST_WARN.get(key);
        if (last != null && now - last < 5000L) {
            return;
        }
        LAST_WARN.put(key, now);
        LOGGER.warn("[伤害闸] {} 写血 {}({} -> {}) 来自 {}#{} [{}]",
                decision == WriteRule.Decision.DENY ? "拒绝" : "记录",
                safeName(target), target.getHealth(), newHealth,
                caller.className, caller.methodName, source);
    }

    // ------------------------------------------------------------ 事件

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public void onServerAboutToStart(ServerAboutToStartEvent event) {
        server = event.getServer();
    }

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        server = null;
    }

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (LAST_WARN.size() > 4096) {
            LAST_WARN.clear();
        }
        MinecraftServer current = server;
        if (current != null) {
            PlayerGuard.tick(current.getPlayerList().getPlayers(), current.overworld().getGameTime());
        }
    }

    /** 这个实体是否受本模组管辖（默认只对玩家生效）。 */
    public static boolean isGuarded(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        if (!Config.playersOnly()) {
            return true;
        }
        return entity instanceof net.minecraft.world.entity.player.Player;
    }

    /** 调用方快照：跳过本模组与 mixin 自身的栈帧。 */
    public record Caller(String className, String methodName) {

        public static Caller of() {
            try {
                return StackWalker.getInstance().walk(frames -> frames
                        .filter(f -> !f.getClassName().startsWith("com.hengx.damageguard"))
                        .filter(f -> !f.getClassName().startsWith("org.spongepowered"))
                        .filter(f -> !f.getClassName().startsWith("java."))
                        .filter(f -> !f.getClassName().startsWith("jdk."))
                        .findFirst()
                        .map(f -> new Caller(f.getClassName(), f.getMethodName()))
                        .orElse(new Caller("unknown", "unknown")));
            }
            catch (Throwable t) {
                return new Caller("unknown", "unknown");
            }
        }
    }
}
