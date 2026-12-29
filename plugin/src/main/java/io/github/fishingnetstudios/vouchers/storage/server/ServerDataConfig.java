package io.github.fishingnetstudios.vouchers.storage.server;

import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.config.meta.Exclude;
import io.github.fishingnetstudios.config.meta.Optional;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class ServerDataConfig {
    @Exclude
    public AtomicBoolean dirty = new AtomicBoolean(false);

    public void markDirty() {
        dirty.set(true);
    }

    public int dataVersion = Vouchers.LATEST_SERVER_DATA_VERSION;
    @Optional
    public Map<String, Integer> usageLimitCount = new HashMap<>(3);
    @Optional
    public Map<String, Integer> usageCount = new HashMap<>(3);
    @Optional
    public Set<String> physicalIdUsed = new HashSet<>();
}
