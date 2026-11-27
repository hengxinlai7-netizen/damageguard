package com.hengx.damageguard;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * 玩家数据落盘备份（第二层，冷备份）。
 *
 * <ul>
 *   <li>玩家存档写盘后（{@link PlayerEvent.SaveToFile}）把 {@code persistentData} 另存一份到
 *       {@code config/damageguard/backups/<uuid>.nbt}；</li>
 *   <li>玩家登录时，如果线上的数据比备份<b>少键</b>，就把缺的补回去。</li>
 * </ul>
 *
 * <p>它和内存快照（{@link PlayerGuard}）互补：内存层管"运行中被清"，落盘层管"停机/崩溃/删档"。</p>
 */
public final class PlayerDataBackup {

    private static Path directory;

    private PlayerDataBackup() {
    }

    private static Path dir() {
        if (directory == null) {
            directory = net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve("damageguard").resolve("backups");
            try {
                Files.createDirectories(directory);
            }
            catch (IOException ignored) {
            }
        }
        return directory;
    }

    private static Path file(UUID id) {
        return dir().resolve(id + ".nbt");
    }

    /** 写盘备份。 */
    public static void save(ServerPlayer player) {
        try {
            CompoundTag tag = player.getPersistentData().copy();
            Files.writeString(file(player.getUUID()), tag.toString());
        }
        catch (Throwable ignored) {
        }
    }

    /** 登录时合并：把备份里缺失的键补回线上数据。 */
    public static void mergeOnLogin(ServerPlayer player) {
        try {
            Path path = file(player.getUUID());
            if (!Files.isRegularFile(path)) {
                return;
            }
            CompoundTag backup = net.minecraft.nbt.TagParser.parseTag(Files.readString(path));
            CompoundTag current = player.getPersistentData();
            int restored = 0;
            PlayerGuard.authorize(() -> {
                // 借用同一个纯函数，避免两套逻辑
            });
            restored = PlayerDataMerge.restoreMissing(backup, current);
            if (restored > 0) {
                Guard.LOGGER.warn("[玩家保护] 登录时从备份恢复 {} 个数据键: {}",
                        restored, player.getName().getString());
            }
        }
        catch (Throwable ignored) {
        }
    }

    @SubscribeEvent
    public static void onSave(PlayerEvent.SaveToFile event) {
        if (!Config.protectPlayers()) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            save(player);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!Config.protectPlayers()) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            mergeOnLogin(player);
        }
    }
}
