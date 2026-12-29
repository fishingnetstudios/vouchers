package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.meta.Discriminator;
import io.github.fishingnetstudios.config.meta.Optional;
import io.github.fishingnetstudios.config.meta.Validate;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

public abstract class VoucherConfig {
    static final String DEFAULT_SCHEMA = "LEGACY";

    @Validate("not-null")
    public String name;

    @Optional
    public String[] description = new String[0];

    @Optional
    @Nullable
    public Material icon;

    @Validate("not-null")
    public String[] rewards;

    @Discriminator
    @Optional
    public String customItemSchema = DEFAULT_SCHEMA;

    public abstract @Nullable ItemStack buildCustomItem(Material icon);

    @Optional
    @Nullable
    public Map<String, Integer> usageLimit;

    @Optional
    @Nullable
    public Map<String, Integer> cooldown;

    @Optional
    @Nullable
    public String condition;

    @Optional
    public boolean doubleCheck;

    @Optional
    public boolean physicalId;

    @Optional
    @Nullable
    public String[] useMessage;
}
