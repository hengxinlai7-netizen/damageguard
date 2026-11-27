package com.hengx.damageguard;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * 玩家单次伤害上限（<b>默认关闭</b>）。
 *
 * <p>由 {@code [damage] limitPlayerDamage} 控制。关闭时本监听器直接返回，
 * 完全不碰伤害线程。</p>
 */
public final class PlayerDamageShaperListener {

    private PlayerDamageShaperListener() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHurt(LivingHurtEvent event) {
        if (!Config.limitPlayerDamage()) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        float original = event.getAmount();
        float ratio = (float) Config.maxHitRatio();
        boolean neverLethal = Config.neverLethalSingleHit();
        boolean whitelisted = DamageShaper.whitelisted(event.getSource(), Config.damageWhitelist());

        if (DamageShaper.exceeds(original, player.getMaxHealth(), player.getHealth(), ratio, neverLethal, whitelisted)) {
            // 超过限伤：取消这一脚，并按快照血量反射回去
            event.setCanceled(true);
            PlayerGuard.reflectHealth(player);
            Guard.LOGGER.warn("[玩家保护] 伤害反射 {} : {} (上限比例 {}) 来源 {}",
                    player.getName().getString(), original, ratio, event.getSource().getMsgId());
            return;
        }
        float shaped = DamageShaper.shape(original, player.getMaxHealth(), player.getHealth(),
                ratio, neverLethal, whitelisted);
        if (shaped < original - 1.0E-3F) {
            event.setAmount(shaped);
        }
    }
}
