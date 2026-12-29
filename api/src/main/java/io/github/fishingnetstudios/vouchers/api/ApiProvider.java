package io.github.fishingnetstudios.vouchers.api;

import org.bukkit.Bukkit;
import org.jetbrains.annotations.NotNull;

public class ApiProvider {
    @NotNull
    public static VouchersApi getApi() {
        VouchersApi api = Bukkit.getServicesManager().load(VouchersApi.class);
        if (api == null) {
            throw new IllegalStateException("Api is not initialized");
        }
        return api;
    }
}
