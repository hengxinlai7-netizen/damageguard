package com.hengx.damageguard.mixin;

import com.hengx.damageguard.Config;
import com.hengx.damageguard.DeathRule;
import com.hengx.damageguard.Guard;
import com.hengx.damageguard.PlayerGuard;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 死亡调用守卫：拦住"模组直接调 {@code die()} 让玩家死"。
 *
 * <p>{@code die()} 是跳过整个伤害流程的最短路径。只允许在致死流程内、
 * 血量已为 0、原版调用或显式授权时执行。</p>
 */
@Mixin(LivingEntity.class)
public abstract class PlayerDieGuardMixin {

    @Inject(method = "die", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void dg$dieDev(DamageSource source, CallbackInfo ci) {
        guard(this, source, ci);
    }

    @Inject(method = "m_6667_", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void dg$dieSrg(DamageSource source, CallbackInfo ci) {
        guard(this, source, ci);
    }

    private static void guard(Object self, DamageSource source, CallbackInfo ci) {
        if (!(self instanceof Player player)) {
            return;
        }
        if (!Config.protectPlayers()) {
            return;
        }
        Guard.Caller caller = Guard.Caller.of();
        boolean vanilla = caller.className().startsWith("net.minecraft.");
        DeathRule.Verdict verdict = DeathRule.decide(
                Config.strict(),
                Guard.inPipeline(),
                PlayerGuard.authorized(),
                vanilla,
                player.getHealth() <= 0.0F || player.isDeadOrDying(),
                Guard.sameThread(),
                Config.requireServerThread(),
                Config.strictThread()
        );
        if (verdict == DeathRule.Verdict.DENY) {
            ci.cancel();
            Guard.LOGGER.warn("[玩家保护] 拒绝 die() {} 来自 {}#{}",
                    Guard.safeName(player), caller.className(), caller.methodName());
        }
    }
}
