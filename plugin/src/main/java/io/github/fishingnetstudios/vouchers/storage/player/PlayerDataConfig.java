package io.github.fishingnetstudios.vouchers.storage.player;

import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.config.meta.Exclude;
import io.github.fishingnetstudios.config.meta.Optional;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.HashMap;
import java.util.Map;

public class PlayerDataConfig {
    @Exclude
    public AtomicBoolean dirty = new AtomicBoolean(false);

    public void markDirty() {
        dirty.set(true);
    }

    public int dataVersion = Vouchers.LATEST_PLAYER_DATA_VERSION;
    @Optional
    public Map<String, Long> lastUsed = new HashMap<>(3);
    @Optional
    public Map<String, Integer> usageLimitCount = new HashMap<>(3);
}
