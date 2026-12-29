package io.github.fishingnetstudios.vouchers.util;

import io.github.fishingnetstudios.vouchers.config.SettingsLoader;
import io.github.fishingnetstudios.config.ConfigFactory;
import io.github.fishingnetstudios.config.NamingPolicy;
import io.github.fishingnetstudios.config.SchemalessDictionary;
import io.github.fishingnetstudios.ghe.config.adapter.GheAdapters;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.potion.PotionType;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;

public final class ConfigHelper {
    private static final ConfigFactory STORAGE = ConfigFactory.create().build();

    public static ConfigFactory.Builder settingsBuilder() {
        var builder = GheAdapters.register(ConfigFactory.create()).useNamingPolicy(NamingPolicy.KEBAB_CASE);
        GheAdapters.registerConstants(builder, Material.class);
        GheAdapters.registerConstants(builder, PotionType.class);
        return builder;
    }

    // Sound constants require the server registry. Capture them once during enable.
    public static SettingsLoader settingsLoader() {
        return new SettingsLoader(GheAdapters.registerConstants(settingsBuilder(), Sound.class).build());
    }

    public static <T> T read(File file, Class<T> type) {
        try {
            LoaderOptions options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            Object root = new Yaml(new SafeConstructor(options)).load(CompressUtils.readAndDecompressString(file));
            if (!(root instanceof Map<?, ?> map) || !Integer.valueOf(1).equals(map.get("dataVersion"))) {
                throw new IllegalArgumentException("Missing or unsupported dataVersion");
            }
            // Optional Config fields may fall back to empty values. Reject damaged saves first.
            for (var entry : map.entrySet()) {
                switch (entry.getKey().toString()) {
                    case "usageCount", "usageLimitCount", "lastUsed" -> {
                        if (!(entry.getValue() instanceof Map<?, ?> counts)) {
                            throw new IllegalArgumentException("Invalid " + entry.getKey());
                        }
                        for (var count : counts.entrySet()) {
                            if (!(count.getKey() instanceof String) || !(count.getValue() instanceof Integer
                                    || ("lastUsed".equals(entry.getKey()) && count.getValue() instanceof Long))) {
                                throw new IllegalArgumentException("Invalid " + entry.getKey() + "." + count.getKey());
                            }
                        }
                    }
                    case "physicalIdUsed" -> {
                        if (!(entry.getValue() instanceof List<?> ids) || !ids.stream().allMatch(String.class::isInstance)) {
                            throw new IllegalArgumentException("Invalid physicalIdUsed");
                        }
                    }
                }
            }
            return type.cast(Objects.requireNonNull(STORAGE.getDenormalizer().denormalize(convert(map, true), type)));
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Cannot read " + file, e);
        }
    }

    // Config uses dictionaries for nested mappings. Only plain YAML maps/lists belong on disk.
    private static Object convert(Object value, boolean reading) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, child) -> result.put((String) key, convert(child, reading)));
            return reading ? SchemalessDictionary.copyOf(result) : result;
        }
        if (value instanceof Object[] array) value = Arrays.asList(array);
        if (value instanceof Collection<?> values) {
            var children = values.stream().map(child -> convert(child, reading));
            return reading ? children.toArray() : children.toList();
        }
        return value;
    }

    public static void write(File file, Object snapshot) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        Object data = convert(STORAGE.getNormalizer().normalize(snapshot), false);
        try {
            CompressUtils.compressAndWriteString(new Yaml(options).dump(data), file);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot save " + file, e);
        }
    }
}
