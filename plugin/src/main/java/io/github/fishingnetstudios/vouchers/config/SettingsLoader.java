package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.ConfigFactory;
import io.github.fishingnetstudios.ghe.config.ConfigLoader;
import io.github.fishingnetstudios.ghe.config.internal.YamlNode;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class SettingsLoader {
    private static final String SCHEMA_KEY = "custom-item-schema";
    private final ConfigLoader loader;
    private final Map<String, Class<?>> voucherShapes;

    public SettingsLoader(ConfigFactory factory) {
        var shapes = factory.getShapeRegistry();
        shapes.register(LegacyVoucherConfig.class);
        shapes.register(ModernVoucherConfig.class);
        voucherShapes = shapes.mappings(factory.getSchema(VoucherConfig.class)).get(SCHEMA_KEY);
        loader = new ConfigLoader(factory);
    }

    public <T> T load(YamlNode node, Class<T> type) {
        return loader.prepare(node, type).validate();
    }

    public VoucherConfig loadVoucher(YamlNode node) {
        // Config 2.0.1 instantiates the base before resolving a shape. Resolve from
        // the registry first so Ghe also validates the concrete custom-item schema.
        var fields = new LinkedHashMap<>(node.section());
        YamlNode discriminator = fields.getOrDefault(SCHEMA_KEY, node.child(SCHEMA_KEY).with(VoucherConfig.DEFAULT_SCHEMA));
        String token = discriminator.value().toString().strip().toUpperCase(Locale.ROOT);
        Class<?> shape = voucherShapes.get(token);
        if (shape == null) throw discriminator.expected(String.join(" or ", voucherShapes.keySet()), null);
        fields.put(SCHEMA_KEY, discriminator.with(token));
        if (shape == LegacyVoucherConfig.class) {
            fields.computeIfPresent("custom-item", (key, item) -> LegacyItem.normalize(item));
        }
        return load(node.with(fields), shape.asSubclass(VoucherConfig.class));
    }
}
