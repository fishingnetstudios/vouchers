package io.github.fishingnetstudios.vouchers.storage.player;

import com.google.common.base.Preconditions;
import io.github.fishingnetstudios.vouchers.api.data.PlayerData;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

public class PlayerDataImpl implements PlayerData {
    private final PlayerDataConfig config;

    PlayerDataImpl(@NotNull PlayerDataConfig config) {
        this.config = config;
    }

    synchronized PlayerDataConfig snapshot() {
        PlayerDataConfig copy = new PlayerDataConfig();
        copy.dataVersion = config.dataVersion;
        copy.usageLimitCount.putAll(config.usageLimitCount);
        copy.lastUsed.putAll(config.lastUsed);
        return copy;
    }

    @Override
    public synchronized void increaseUsageLimitCount(String id, int delta) {
        PlayerData.super.increaseUsageLimitCount(id, delta);
    }

    @Override
    public synchronized int getDataVersion() {
        return config.dataVersion;
    }

    @Override
    public synchronized boolean isDirty() {
        return config.dirty.get();
    }

    @ApiStatus.Internal
    PlayerDataConfig internal() {
        return config;
    }

    @Override
    public synchronized long getLastUsed(String voucherId) {
        return config.lastUsed.getOrDefault(voucherId, 0L);
    }

    @Override
    public synchronized void setLastUsed(String voucherId, long timestamp) {
        Preconditions.checkArgument(timestamp >= 0, "Timestamp must not be negative");
        if (timestamp > 0) config.lastUsed.put(voucherId, timestamp);
        else config.lastUsed.remove(voucherId);
        config.markDirty();
    }

    @Override
    public synchronized int getUsageLimitCount(String voucherId) {
        return config.usageLimitCount.getOrDefault(voucherId, 0);
    }

    @Override
    public synchronized void setUsageLimitCount(String voucherId, int count) {
        Preconditions.checkArgument(count >= 0, "Count must not be negative");
        if (count > 0) config.usageLimitCount.put(voucherId, count);
        else config.usageLimitCount.remove(voucherId);
        config.markDirty();
    }
}
