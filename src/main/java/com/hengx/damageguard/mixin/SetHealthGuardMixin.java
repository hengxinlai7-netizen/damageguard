package com.hengx.damageguard.mixin;

import com.hengx.damageguard.Guard;

import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 写血守卫：不在伤害流程内、或不在主线程的 {@code setHealth} 一律拒绝。
 */
@Mixin(LivingEntity.class)
public abstract class SetHealthGuardMixin {

    @Inject(method = "setHealth", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void dg$guardDev(float health, CallbackInfo ci) {
        if (!Guard.allow((LivingEntity) (Object) this, health, "setHealth")) {
            ci.cancel();
        }
    }

    @Inject(method = "m_21153_", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void dg$guardSrg(float health, CallbackInfo ci) {
        if (!Guard.allow((LivingEntity) (Object) this, health, "setHealth")) {
            ci.cancel();
        }
    }
}