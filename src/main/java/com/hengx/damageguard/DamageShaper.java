package com.hengx.damageguard;

import net.minecraft.world.damagesource.DamageSource;

import java.util.List;

/**
 * 玩家单次伤害整形（纯逻辑，便于自检）。
 *
 * <p><b>默认关闭</b>：只有 {@code [damage] limitPlayerDamage = true} 时才会生效。
 * 开启后对玩家做单次伤害上限，拦"走正规 hurt 的超大伤害"。</p>
 */
public final class DamageShaper {

    private DamageShaper() {
    }

    /**
     * @param original    原始伤害
     * @param maxHealth   玩家最大生命
     * @param current     玩家当前生命
     * @param ratio       单次上限比例（0~1）
     * @param neverLethal 是否禁止单次致死
     * @param whitelisted 伤害源是否在白名单命名空间
     * @return 整形后的伤害
     */
    public static float shape(float original, float maxHealth, float current,
                              float ratio, boolean neverLethal, boolean whitelisted) {
        if (original <= 0.0F) {
            return 0.0F;
        }
        if (whitelisted) {
            return original;
        }
        float result = original;
        float cap = maxHealth * Math.max(0.0F, Math.min(1.0F, ratio));
        if (cap > 0.0F && result > cap) {
            result = cap;
        }
        if (neverLethal) {
            float maxAllowed = Math.max(0.0F, current - 1.0F);
            if (result > maxAllowed) {
                result = maxAllowed;
            }
        }
        return Math.max(0.0F, result);
    }

    /** 这次伤害是否"超过上限"（超过就该反射回血）。 */
    public static boolean exceeds(float original, float maxHealth, float current,
                                  float ratio, boolean neverLethal, boolean whitelisted) {
        float shaped = shape(original, maxHealth, current, ratio, neverLethal, whitelisted);
        return shaped < original - 1.0E-3F;
    }

    /** 伤害源是否在白名单命名空间里。 */
    public static boolean whitelisted(DamageSource source, List<? extends String> namespaces) {
        if (source == null) {
            return false;
        }
        try {
            String id = source.getMsgId();
            if (id == null) {
                return false;
            }
            int colon = id.indexOf(':');
            String namespace = colon > 0 ? id.substring(0, colon) : "minecraft";
            for (String allowed : namespaces) {
                if (allowed.equals(namespace)) {
                    return true;
                }
            }
        }
        catch (Throwable ignored) {
            // 判定失败按"不在白名单"处理
        }
        return false;
    }
}
