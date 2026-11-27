package com.hengx.damageguard.mixin;

import com.hengx.damageguard.Guard;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 标记"合法伤害流程"：hurt / actuallyHurt / heal / die。
 *
 * <p>进入这些方法时置位上下文，退出时复位。写血守卫只放行上下文内的写入。</p>
 */
@Mixin(LivingEntity.class)
public abstract class ContextMixin {

    @Inject(method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z",
            at = @At("HEAD"), require = 0, remap = false)
    private void dg$hurtEnter(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        Guard.enterPipeline();
        Guard.markDamaged((LivingEntity) (Object) this);
    }

    @Inject(method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z",
            at = @At("RETURN"), require = 0, remap = false)
    private void dg$hurtExit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        Guard.exitPipeline();
    }

    @Inject(method = "m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z",
            at = @At("HEAD"), require = 0, remap = false)
    private void dg$hurtEnterSrg(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        Guard.enterPipeline();
        Guard.markDamaged((LivingEntity) (Object) this);
    }

    @Inject(method = "m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z",
            at = @At("RETURN"), require = 0, remap = false)
    private void dg$hurtExitSrg(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        Guard.exitPipeline();
    }

    @Inject(method = "actuallyHurt", at = @At("HEAD"), require = 0, remap = false)
    private void dg$actuallyEnter(DamageSource source, float amount, CallbackInfo ci) {
        Guard.enterPipeline();
        Guard.markDamaged((LivingEntity) (Object) this);
    }

    @Inject(method = "actuallyHurt", at = @At("RETURN"), require = 0, remap = false)
    private void dg$actuallyExit(DamageSource source, float amount, CallbackInfo ci) {
        Guard.exitPipeline();
    }

    @Inject(method = "m_6475_", at = @At("HEAD"), require = 0, remap = false)
    private void dg$actuallyEnterSrg(DamageSource source, float amount, CallbackInfo ci) {
        Guard.enterPipeline();
        Guard.markDamaged((LivingEntity) (Object) this);
    }

    @Inject(method = "m_6475_", at = @At("RETURN"), require = 0, remap = false)
    private void dg$actuallyExitSrg(DamageSource source, float amount, CallbackInfo ci) {
        Guard.exitPipeline();
    }

    @Inject(method = "heal", at = @At("HEAD"), require = 0, remap = false)
    private void dg$healEnter(float amount, CallbackInfo ci) {
        Guard.enterPipeline();
    }

    @Inject(method = "heal", at = @At("RETURN"), require = 0, remap = false)
    private void dg$healExit(float amount, CallbackInfo ci) {
        Guard.exitPipeline();
    }

    @Inject(method = "m_5634_", at = @At("HEAD"), require = 0, remap = false)
    private void dg$healEnterSrg(float amount, CallbackInfo ci) {
        Guard.enterPipeline();
    }

    @Inject(method = "m_5634_", at = @At("RETURN"), require = 0, remap = false)
    private void dg$healExitSrg(float amount, CallbackInfo ci) {
        Guard.exitPipeline();
    }

    @Inject(method = "die", at = @At("HEAD"), require = 0, remap = false)
    private void dg$dieEnter(DamageSource source, CallbackInfo ci) {
        Guard.enterPipeline();
    }

    @Inject(method = "die", at = @At("RETURN"), require = 0, remap = false)
    private void dg$dieExit(DamageSource source, CallbackInfo ci) {
        Guard.exitPipeline();
    }

    @Inject(method = "m_6667_", at = @At("HEAD"), require = 0, remap = false)
    private void dg$dieEnterSrg(DamageSource source, CallbackInfo ci) {
        Guard.enterPipeline();
    }

    @Inject(method = "m_6667_", at = @At("RETURN"), require = 0, remap = false)
    private void dg$dieExitSrg(DamageSource source, CallbackInfo ci) {
        Guard.exitPipeline();
    }
}