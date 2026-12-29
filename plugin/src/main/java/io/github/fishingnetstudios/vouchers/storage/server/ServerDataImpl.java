package io.github.fishingnetstudios.vouchers.storage.server;

import com.google.common.base.Preconditions;
import io.github.fishingnetstudios.vouchers.api.data.ServerData;

public class ServerDataImpl implements ServerData {
    private final ServerDataConfig config;

    ServerDataImpl(ServerDataConfig config) {
        this.config = config;
    }

    synchronized ServerDataConfig snapshot() {
        ServerDataConfig copy = new ServerDataConfig();
        copy.dataVersion = config.dataVersion;
        copy.usageLimitCount.putAll(config.usageLimitCount);
        copy.usageCount.putAll(config.usageCount);
        copy.physicalIdUsed.addAll(config.physicalIdUsed);
        return copy;
    }

    @Override
    public synchronized void increaseUsageLimitCount(String id, int delta) {
        ServerData.super.increaseUsageLimitCount(id, delta);
    }

    @Override
    public synchronized void increaseUsageCount(String id) {
        ServerData.super.increaseUsageCount(id);
    }

    // Commit after event cancellation and reward selection, before any external side effects.
    public synchronized boolean claim(String id, String physicalId, int amount, int limit) {
        if (amount <= 0) return false;
        if (physicalId != null && isPhysicalIdUsed(physicalId)) return false;
        if (limit > 0 && amount > limit - getUsageLimitCount(id)) return false;
        increaseUsageLimitCount(id, amount);
        increaseUsageCount(id);
        if (physicalId != null) usePhysicalId(physicalId);
        return true;
    }

    @Override
    public synchronized boolean isDirty() {
        return config.dirty.get();
    }

    @Override
    public synchronized int getDataVersion() {
        return config.dataVersion;
    }

    ServerDataConfig internal() {
        return config;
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

    @Override
    public synchronized int getUsageCount(String voucherId) {
        return config.usageCount.getOrDefault(voucherId, 0);
    }

    @Override
    public synchronized void setUsageCount(String voucherId, int count) {
        Preconditions.checkArgument(count >= 0, "Count must not be negative");
        if (count > 0) config.usageCount.put(voucherId, count);
        else config.usageCount.remove(voucherId);
        config.markDirty();
    }

    @Override
    public synchronized void usePhysicalId(String id) {
        if (config.physicalIdUsed.add(id))
            config.markDirty();
    }

    @Override
    public synchronized boolean isPhysicalIdUsed(String id) {
        return config.physicalIdUsed.contains(id);
    }
}
