package io.github.fishingnetstudios.vouchers.storage.server;

import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.util.ConfigHelper;

import java.io.File;

public class ServerDataManager {
    private final Vouchers plugin;
    private final File file;
    private ServerDataImpl serverData;

    public ServerDataManager(Vouchers plugin) {
        this.plugin = plugin;
        File folder = new File(plugin.getDataFolder(), "data");
        folder.mkdir();
        file = new File(folder, "server.gz");
    }

    public ServerDataImpl getData() {
        return serverData;
    }

    public void loadData() {
        serverData = new ServerDataImpl(file.exists()
                ? ConfigHelper.read(file, ServerDataConfig.class) : new ServerDataConfig());
    }

    public synchronized void saveDataIfDirty() {
        if (serverData == null || !serverData.internal().dirty.getAndSet(false)) return;
        try {
            ConfigHelper.write(file, serverData.snapshot());
        } catch (RuntimeException e) {
            serverData.internal().markDirty();
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Server save failed", e);
        }
    }

    public void terminate() {
        saveDataIfDirty();
    }
}
