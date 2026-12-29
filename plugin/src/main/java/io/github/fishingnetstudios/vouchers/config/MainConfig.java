package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.meta.Denormalizer;
import io.github.fishingnetstudios.config.meta.Exclude;
import io.github.fishingnetstudios.config.meta.Optional;
import org.bukkit.Material;
import org.bukkit.Sound;

import java.time.format.DateTimeFormatter;

public class MainConfig {
    @Optional
    public boolean devMode;

    @Optional
    public int debugLevel;

    @Optional
    public Material defaultVoucherIcon = Material.PAPER;

    @Optional
    public Sound defaultUseSound = Sound.ENTITY_PLAYER_LEVELUP;

    public String[] defaultVoucherFooter;

    @Optional
    public boolean preventNoRewards;

    @Optional
    public boolean ignoreDeniedInteract;

    @Optional
    private String dateFormat;

    @Exclude
    public DateTimeFormatter dateTimeFormat;

    @Optional
    public int doubleCheckTimeout;

    @Denormalizer("dateFormat")
    private String parseDateFormat(String value) {
        String pattern = value == null ? "dd/MM/yyyy HH:mm:ss" : value;
        dateTimeFormat = DateTimeFormatter.ofPattern(pattern);
        return pattern;
    }
}
