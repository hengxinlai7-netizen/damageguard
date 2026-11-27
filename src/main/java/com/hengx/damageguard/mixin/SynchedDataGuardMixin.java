package com.hengx.damageguard.mixin;

import com.hengx.damageguard.Guard;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

/**
 * 同步数据写血守卫：直接改 {@code DATA_HEALTH_ID} 的写入同样要过闸。
 */
@Mixin(SynchedEntityData.class)
public abstract class SynchedDataGuardMixin {

    private static Field dg$ownerField;
    private static boolean dg$ownerResolved;
    private static EntityDataAccessor<Float> dg$health;
    private static boolean dg$healthResolved;

    @Inject(method = "set(Lnet/minecraft/network/syncher/EntityDataAccessor;Ljava/lang/Object;Z)V",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void dg$guardDev(EntityDataAccessor<?> accessor, Object value, boolean force, CallbackInfo ci) {
        guard(this, accessor, value, ci);
    }

    @Inject(method = "m_276349_", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void dg$guardSrg(EntityDataAccessor<?> accessor, Object value, boolean force, CallbackInfo ci) {
        guard(this, accessor, value, ci);
    }

    private static void guard(Object data, Object accessor, Object value, CallbackInfo ci) {
        try {
            EntityDataAccessor<Float> health = health();
            if (health == null || accessor != health || !(value instanceof Float incoming)) {
                return;
            }
            Object owner = owner(data);
            if (!(owner instanceof LivingEntity living)) {
                return;
            }
            if (!Guard.allow(living, incoming, "synchedData")) {
                ci.cancel();
            }
        }
        catch (Throwable ignored) {
        }
    }

    private static Object owner(Object data) {
        try {
            if (!dg$ownerResolved) {
                dg$ownerResolved = true;
                for (Field field : data.getClass().getDeclaredFields()) {
                    if (Entity.class.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        dg$ownerField = field;
                        break;
                    }
                }
            }
            return dg$ownerField == null ? null : dg$ownerField.get(data);
        }
        catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static EntityDataAccessor<Float> health() {
        if (!dg$healthResolved) {
            dg$healthResolved = true;
            for (String name : new String[]{"f_20961_", "DATA_HEALTH_ID"}) {
                try {
                    Field field = LivingEntity.class.getDeclaredField(name);
                    field.setAccessible(true);
                    dg$health = (EntityDataAccessor<Float>) field.get(null);
                    break;
                }
                catch (Throwable ignored) {
                }
            }
        }
        return dg$health;
    }
}