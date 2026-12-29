package io.github.fishingnetstudios.vouchers.storage.player;

import com.google.common.base.Preconditions;
import io.github.fishingnetstudios.vouchers.api.data.PlayerData;
import io.github.fishingnetstudios.vouchers.api.event.AsyncPlayerDataLoadEvent;
import io.github.fishingnetstudios.vouchers.util.ConfigHelper;
import io.github.fishingnetstudios.vouchers.Vouchers;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

public class PlayerDataManager implements Listener {
    private final static long EXPIRATION_TIME = Duration.ofMinutes(5).toMillis();
    private final Vouchers plugin;
    private final Map<UUID, TrackedPlayerData> playerDataMap = new HashMap<>();
    private final Object LOCK = new Object();
    private final File folder;

    public PlayerDataManager(Vouchers plugin) {
        this.plugin = plugin;
        folder = new File(plugin.getDataFolder(), "data/players");
        folder.mkdirs();

        plugin.getServer().getPluginManager().registerEvents(this, plugin);

        for (Player player : plugin.getServer().getOnlinePlayers()) join(player.getUniqueId());
    }

    private final Map<UUID, CompletableFuture<PlayerData>> loading = new HashMap<>();
    private final Set<UUID> online = new HashSet<>();
    private boolean closed;

    private File file(UUID id) {
        return new File(folder, id + ".gz");
    }

    public void streamData(BiConsumer<UUID, PlayerData> consumer) {
        Map<UUID, TrackedPlayerData> snapshot;
        synchronized (LOCK) {
            snapshot = Map.copyOf(playerDataMap);
        }
        snapshot.forEach((id, tracked) -> consumer.accept(id, tracked.getPlayerData()));
    }

    @NotNull
    public Optional<PlayerData> getData(@NotNull UUID uuid) {
        synchronized (LOCK) {
            return Optional.ofNullable(playerDataMap.get(uuid)).map(TrackedPlayerData::getPlayerData);
        }
    }

    @NotNull
    public PlayerData getData(@NotNull Player player) {
        Preconditions.checkArgument(player.isOnline(), "Player must be online");

        synchronized (LOCK) {
            return Objects.requireNonNull(playerDataMap.get(player.getUniqueId())).getPlayerData();
        }
    }

    @NotNull
    public CompletableFuture<PlayerData> requireData(@NotNull UUID uuid) {
        synchronized (LOCK) {
            if (closed) return CompletableFuture.failedFuture(new IllegalStateException("Plugin disabled"));
            TrackedPlayerData existing = playerDataMap.get(uuid);
            if (existing != null) return CompletableFuture.completedFuture(existing.getPlayerData());
            if (loading.containsKey(uuid)) return loading.get(uuid);
            CompletableFuture<PlayerData> future = CompletableFuture.supplyAsync(() -> {
                File file = file(uuid);
                var data = new PlayerDataImpl(file.exists()
                        ? ConfigHelper.read(file, PlayerDataConfig.class) : new PlayerDataConfig());
                synchronized (LOCK) {
                    if (closed) throw new IllegalStateException("Plugin disabled");
                    var tracked = new TrackedPlayerData(data, System.currentTimeMillis());
                    if (online.contains(uuid)) tracked.setLongTerm();
                    playerDataMap.put(uuid, tracked);
                }
                Bukkit.getPluginManager().callEvent(new AsyncPlayerDataLoadEvent(uuid, data));
                return data;
            });
            loading.put(uuid, future);
            future.whenComplete((data, error) -> {
                synchronized (LOCK) {
                    loading.remove(uuid);
                }
                if (error != null) plugin.getLogger().log(java.util.logging.Level.SEVERE, "Cannot load " + uuid, error);
            });
            return future;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private void preLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED) requireData(event.getUniqueId());
    }

    private void join(UUID uuid) {
        synchronized (LOCK) {
            online.add(uuid);
            var tracked = playerDataMap.get(uuid);
            if (tracked != null) tracked.setLongTerm();
            else requireData(uuid);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    private void onPlayerJoin(PlayerJoinEvent event) {
        join(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    private void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        synchronized (LOCK) {
            online.remove(uuid);
            var tracked = playerDataMap.get(uuid);
            if (tracked != null) tracked.setShortTerm();
        }
    }

    // Serialize save passes, but never hold the cache lock during I/O.
    public synchronized void checkTask() {
        Map<UUID, TrackedPlayerData> entries;
        synchronized (LOCK) {
            entries = Map.copyOf(playerDataMap);
        }
        entries.forEach((id, tracked) -> {
            var data = tracked.getPlayerData();
            if (data.internal().dirty.getAndSet(false)) {
                try {
                    ConfigHelper.write(file(id), data.snapshot());
                } catch (RuntimeException e) {
                    data.internal().markDirty();
                    plugin.getLogger().log(java.util.logging.Level.SEVERE, "Cannot save " + id, e);
                }
            }
            synchronized (LOCK) {
                if (tracked.isShortTerm() && !data.isDirty()
                        && System.currentTimeMillis() - tracked.getLoadTime() > EXPIRATION_TIME) {
                    playerDataMap.remove(id, tracked);
                }
            }
        });
    }

    public void terminate() {
        synchronized (LOCK) {
            closed = true;
        }
        checkTask();
    }
}
