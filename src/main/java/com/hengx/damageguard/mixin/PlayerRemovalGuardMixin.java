package com.hengx.damageguard.mixin;

import com.hengx.damageguard.Guard;
import com.hengx.damageguard.PlayerGuard;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家移除守卫：拦截"非常规途径"把玩家实体摘掉。
 *
 * <p>只对玩家生效；死亡（KILLED）与原版发起的退出/换维度照常放行。</p>
 */
@Mixin(Entity.class)
public abstract class PlayerRemovalGuardMixin {

    @Inject(method = "remove", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void dg$removeDev(Entity.RemovalReason reason, CallbackInfo ci) {
        guard(this, reason, ci);
    }

    @Inject(method = "m_142687_", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void dg$removeSrg(Entity.RemovalReason reason, CallbackInfo ci) {
        guard(this, reason, ci);
    }

    @Inject(method = "setRemoved", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void dg$setRemovedDev(Entity.RemovalReason reason, CallbackInfo ci) {
        guard(this, reason, ci);
    }

    @Inject(method = "m_142467_", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void dg$setRemovedSrg(Entity.RemovalReason reason, CallbackInfo ci) {
        guard(this, reason, ci);
    }

    private static void guard(Object self, Entity.RemovalReason reason, CallbackInfo ci) {
        if (!(self instanceof Player player)) {
            return;
        }
        if (!PlayerGuard.allowRemoval(player, reason)) {
            ci.cancel();
        }
    }
}