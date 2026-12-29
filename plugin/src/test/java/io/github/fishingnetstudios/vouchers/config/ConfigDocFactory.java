package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.ConfigFactory;
import io.github.fishingnetstudios.vouchers.util.ConfigHelper;

public final class ConfigDocFactory {
    public static ConfigFactory create() {
        // Sound constants require a running server. SettingsLoader registers both voucher shapes.
        var factory = ConfigHelper.settingsBuilder().build();
        new SettingsLoader(factory);
        return factory;
    }
}
