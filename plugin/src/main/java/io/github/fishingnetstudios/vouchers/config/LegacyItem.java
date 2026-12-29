package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.vouchers.util.ColorUtil;
import io.github.fishingnetstudios.config.meta.Denormalizer;
import io.github.fishingnetstudios.config.meta.Optional;
import io.github.fishingnetstudios.ghe.config.internal.YamlNode;
import io.github.fishingnetstudios.ghe.config.model.PatternConfig;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.*;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.potion.PotionType;

import java.net.URI;
import java.net.MalformedURLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

// Wire model for Config 1.2 ItemBuilder. Keep legacy names separate from Ghe components.
public final class LegacyItem {
    @Optional public Material material;
    @Optional public String name;
    @Optional public String[] lore;
    @Optional public int damage;
    @Optional public int customModelData;
    @Optional public boolean unbreakable;
    @Optional public Map<String, Integer> enchantments = Map.of();
    @Optional public List<ItemFlag> flags = List.of();
    @Optional public List<ModifierEntry> modifiers = List.of();
    @Optional public Meta meta;

    public static final class ModifierEntry {
        public NamespacedKey attribute;
        public Modifier modifier;

        @Denormalizer("attribute")
        private NamespacedKey attributeKey(String value) {
            return key(value.toLowerCase(Locale.ROOT).replaceFirst("^(generic|player|zombie)[._]", ""));
        }
    }

    public static final class Modifier {
        public UUID id;
        public String name;
        @Optional public double amount;
        public AttributeModifier.Operation operation;
    }

    public static final class Meta {
        @Optional public String type;
        @Optional public PotionType potionType;
        @Optional public boolean potionExtended;
        @Optional public boolean potionUpgraded;
        @Optional public Color leatherColor;
        @Optional public String skullTexture;
        @Optional public String bookAuthor;
        @Optional public String bookTitle;
        @Optional public BookMeta.Generation bookGeneration;
        @Optional public String[] bookPages;
        @Optional public Map<String, Integer> storedEnchantments;
        @Optional public List<PatternConfig> bannerPatterns;
        @Optional public NamespacedKey trimMaterial;
        @Optional public NamespacedKey trimPattern;

        @Denormalizer("potionType")
        private PotionType potion(String value) {
            if (value == null) return null;
            return switch (value.toUpperCase(Locale.ROOT)) {
                case "SPEED" -> PotionType.SWIFTNESS;
                case "JUMP" -> PotionType.LEAPING;
                case "INSTANT_HEAL" -> PotionType.HEALING;
                case "INSTANT_DAMAGE" -> PotionType.HARMING;
                case "REGEN" -> PotionType.REGENERATION;
                default -> PotionType.valueOf(value.toUpperCase(Locale.ROOT));
            };
        }

        void apply(ItemMeta item) {
            if (type == null) return;
            switch (type.toUpperCase(Locale.ROOT)) {
                case "POTION" -> {
                    if (potionType == null) return;
                    PotionType base = potionType;
                    if (potionExtended && base.isExtendable()) base = PotionType.valueOf("LONG_" + base.name());
                    else if (potionUpgraded && base.isUpgradeable()) base = PotionType.valueOf("STRONG_" + base.name());
                    ((PotionMeta) item).setBasePotionType(base);
                }
                case "LEATHER" -> {
                    if (leatherColor != null) ((LeatherArmorMeta) item).setColor(leatherColor);
                }
                case "SKULL" -> {
                    if (skullTexture == null) return;
                    var profile = Bukkit.createPlayerProfile(UUID.randomUUID());
                    var textures = profile.getTextures();
                    String url = skullTexture.contains("/") ? skullTexture : "https://textures.minecraft.net/texture/" + skullTexture;
                    try {
                        textures.setSkin(URI.create(url).toURL());
                    } catch (MalformedURLException e) {
                        throw new IllegalArgumentException("Invalid skull-texture", e);
                    }
                    profile.setTextures(textures);
                    ((SkullMeta) item).setOwnerProfile(profile);
                }
                case "BOOK" -> {
                    BookMeta book = (BookMeta) item;
                    if (bookTitle != null) book.setTitle(ColorUtil.colorize(bookTitle));
                    book.setAuthor(bookAuthor);
                    if (bookGeneration != null) book.setGeneration(bookGeneration);
                    if (bookPages != null) for (String page : bookPages) book.addPage(ColorUtil.colorize(page));
                }
                case "BANNER" -> {
                    if (bannerPatterns != null) ((BannerMeta) item).setPatterns(
                            bannerPatterns.stream().map(PatternConfig::resolve).toList());
                }
                case "ENCHANTED_BOOK" -> {
                    if (storedEnchantments != null) storedEnchantments.forEach((key, level) ->
                            ((EnchantmentStorageMeta) item).addStoredEnchant(enchantment(key), level, true));
                }
                case "ARMOR" -> {
                    if (trimMaterial != null && trimPattern != null) ((ArmorMeta) item).setTrim(new ArmorTrim(
                            Registry.TRIM_MATERIAL.getOrThrow(trimMaterial), Registry.TRIM_PATTERN.getOrThrow(trimPattern)));
                }
                default -> throw new IllegalArgumentException("Unknown legacy meta.type " + type);
            }
        }
    }

    // Adapt only the old wire shapes. Ghe handles scalar parsing and registry checks.
    static YamlNode normalize(YamlNode node) {
        var fields = new LinkedHashMap<>(node.section());
        fields.computeIfPresent("flags", (key, flags) -> flags.with(flags.list().stream()
                .map(flag -> "HIDE_POTION_EFFECTS".equalsIgnoreCase(String.valueOf(flag.value()))
                        ? flag.with("HIDE_ADDITIONAL_TOOLTIP") : flag)
                .toList()));
        fields.computeIfPresent("meta", (key, meta) -> {
            var values = new LinkedHashMap<>(meta.section());
            values.computeIfPresent("leather-color", (field, color) -> {
                if (!color.isSection()) return color;
                var rgb = color.section();
                return color.with(String.format(Locale.ROOT, "#%02x%02x%02x",
                        channel(rgb, "red"), channel(rgb, "green"), channel(rgb, "blue")));
            });
            values.computeIfPresent("trim-material", LegacyItem::qualify);
            values.computeIfPresent("trim-pattern", LegacyItem::qualify);
            values.computeIfPresent("banner-patterns", (field, patterns) -> patterns.with(
                    patterns.list().stream().map(pattern -> {
                        var layer = new LinkedHashMap<>(pattern.section());
                        layer.computeIfPresent("pattern", LegacyItem::qualify);
                        return pattern.with(layer);
                    }).toList()));
            return meta.with(values);
        });
        return node.with(fields);
    }

    private static int channel(Map<String, YamlNode> rgb, String name) {
        YamlNode channel = rgb.get(name);
        if (channel == null) return 0;
        if (channel.value() instanceof Integer value && value >= 0 && value <= 255) return value;
        throw channel.expected("an RGB channel between 0 and 255", null);
    }

    private static YamlNode qualify(String field, YamlNode node) {
        return node.with(key(node.value().toString()).toString());
    }

    private static NamespacedKey key(String value) {
        return Objects.requireNonNull(NamespacedKey.fromString(value.toLowerCase(Locale.ROOT)), value);
    }

    static String enchantmentName(String value) {
        String name = value.trim().toLowerCase(Locale.ROOT);
        if (name.contains(":")) return name;
        name = name.replace(' ', '_').replace('-', '_');
        return switch (name.replace("_", "")) {
            case "protectionenvironmental" -> "protection";
            case "protectionfire" -> "fire_protection";
            case "protectionfall" -> "feather_falling";
            case "protectionexplosions" -> "blast_protection";
            case "protectionprojectile" -> "projectile_protection";
            case "oxygen" -> "respiration";
            case "waterworker" -> "aqua_affinity";
            case "damageall" -> "sharpness";
            case "damageundead" -> "smite";
            case "damagearthropods" -> "bane_of_arthropods";
            case "lootbonusmobs" -> "looting";
            case "digspeed" -> "efficiency";
            case "durability" -> "unbreaking";
            case "lootbonusblocks" -> "fortune";
            case "arrowdamage" -> "power";
            case "arrowknockback" -> "punch";
            case "arrowfire" -> "flame";
            case "arrowinfinite" -> "infinity";
            case "luck" -> "luck_of_the_sea";
            case "curseofbinding" -> "binding_curse";
            case "curseofvanishing" -> "vanishing_curse";
            case "sweepingedge", "sweeping" -> "sweeping_edge";
            default -> name;
        };
    }

    private static Enchantment enchantment(String value) {
        String name = enchantmentName(value);
        Enchantment exact = Registry.ENCHANTMENT.get(key(name));
        if (exact != null) return exact;
        for (Enchantment candidate : Registry.ENCHANTMENT) {
            if (candidate.getKey().getKey().replace("_", "").equals(name)) return candidate;
        }
        throw new IllegalArgumentException("Unknown enchantment " + value);
    }

    public ItemStack build(Material icon) {
        Material type = material == null ? icon : material;
        ItemStack stack = new ItemStack(type.isAir() ? icon : type);
        stack.editMeta(item -> {
            if (item instanceof Damageable target) target.setDamage(damage);
            if (name != null && !name.isEmpty()) item.setDisplayName(ColorUtil.colorize(name));
            if (lore != null) item.setLore(java.util.Arrays.stream(lore).map(ColorUtil::colorize).toList());
            item.setUnbreakable(unbreakable);
            if (customModelData != 0) item.setCustomModelData(customModelData);
            item.addItemFlags(flags.toArray(ItemFlag[]::new));
            enchantments.forEach((key, level) -> item.addEnchant(enchantment(key), level, true));
            for (ModifierEntry entry : modifiers) {
                Modifier m = entry.modifier;
                Attribute attribute = Registry.ATTRIBUTE.getOrThrow(entry.attribute);
                item.addAttributeModifier(attribute, new AttributeModifier(m.id, m.name,
                        m.amount, m.operation));
            }
            if (meta != null) meta.apply(item);
        });
        return stack;
    }
}
