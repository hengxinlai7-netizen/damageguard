package com.hengx.damageguard;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * 玩家持久化数据的"缺失键回填"（纯逻辑，便于自检）。
 *
 * <p>只补<b>消失</b>的键，不动新增/被修改的键 —— 这样不会跟正常模组的数据读写打架。</p>
 */
public final class PlayerDataMerge {

    /**
     * 把 {@code previous} 里有、而 {@code current} 里没有的键补回去。
     *
     * @return 补回的键数量
     */
    public static int restoreMissing(CompoundTag previous, CompoundTag current) {
        if (previous == null || current == null) {
            return 0;
        }
        int restored = 0;
        for (String key : previous.getAllKeys()) {
            if (current.contains(key)) {
                continue;
            }
            Tag value = previous.get(key);
            if (value == null) {
                continue;
            }
            current.put(key, value.copy());
            restored++;
        }
        return restored;
    }

    /** 计算缺失的键数量（不修改任何东西）。 */
    public static int missingCount(CompoundTag previous, CompoundTag current) {
        if (previous == null || current == null) {
            return 0;
        }
        int missing = 0;
        for (String key : previous.getAllKeys()) {
            if (!current.contains(key)) {
                missing++;
            }
        }
        return missing;
    }
}
