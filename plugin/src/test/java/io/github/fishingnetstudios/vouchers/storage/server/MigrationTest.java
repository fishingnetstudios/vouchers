package io.github.fishingnetstudios.vouchers.storage.server;

import io.github.fishingnetstudios.vouchers.config.*;
import io.github.fishingnetstudios.vouchers.storage.player.PlayerDataConfig;
import io.github.fishingnetstudios.vouchers.util.CompressUtils;
import io.github.fishingnetstudios.vouchers.util.ConfigHelper;
import io.github.fishingnetstudios.config.ConfigFactory;
import io.github.fishingnetstudios.ghe.config.ConfigException;
import io.github.fishingnetstudios.ghe.config.internal.YamlNode;
import io.github.fishingnetstudios.ghe.config.ConfigLoader;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

class MigrationTest {
    @TempDir Path temp;
    private final ConfigFactory factory = ConfigHelper.settingsBuilder().build();
    private final SettingsLoader settings = new SettingsLoader(factory);
    private final ConfigLoader loader = new ConfigLoader(factory);

    @Test void roundTripOldGzip() throws Exception {
        // Written by 1.1.3 ConfigHelper with the original config.bukkit dependency.
        var server = ConfigHelper.read(Path.of("src/test/resources/legacy/Server.gz").toFile(), ServerDataConfig.class);
        var player = ConfigHelper.read(Path.of("src/test/resources/legacy/Player.gz").toFile(), PlayerDataConfig.class);
        assertEquals(2, server.usageLimitCount.get("aid-kit"));
        assertEquals(2, server.usageCount.get("aid-kit"));
        assertTrue(server.physicalIdUsed.contains("aid-kit/123/4567"));
        assertEquals(1700000000000L, player.lastUsed.get("aid-kit"));
        assertEquals(2, player.usageLimitCount.get("aid-kit"));
        server.usageLimitCount.put("aid-kit", 3);
        player.lastUsed.put("updated", 99L);
        var s = temp.resolve("server.gz").toFile();
        var p = temp.resolve("player.gz").toFile();
        ConfigHelper.write(s, server);
        ConfigHelper.write(p, player);
        String yaml = CompressUtils.readAndDecompressString(s);
        assertFalse(yaml.contains("dirty"));
        assertFalse(yaml.contains("!!"));
        var loaded = ConfigHelper.read(s, ServerDataConfig.class);
        assertEquals(server.usageLimitCount, loaded.usageLimitCount);
        assertEquals(server.physicalIdUsed, loaded.physicalIdUsed);
        assertEquals(player.lastUsed, ConfigHelper.read(p, PlayerDataConfig.class).lastUsed);
    }

    @Test void rejectUnreadableSave() throws Exception {
        var path = temp.resolve("server.gz");
        Files.writeString(path, "broken");
        assertThrows(IllegalStateException.class, () -> ConfigHelper.read(path.toFile(), ServerDataConfig.class));
        assertEquals("broken", Files.readString(path));
        String damaged = "dataVersion: 1\nusageLimitCount: {gold: broken}\n";
        CompressUtils.compressAndWriteString(damaged, path.toFile());
        assertThrows(IllegalStateException.class, () -> ConfigHelper.read(path.toFile(), ServerDataConfig.class));
        assertEquals(damaged, CompressUtils.readAndDecompressString(path.toFile()));
    }

    @Test void loadBundledFiles() {
        Path dir = Path.of("src/main/resources/config");
        var messages = loader.load(dir.resolve("messages.yml"), MessageConfig.class);
        assertNotNull(messages.prefix);
        var vouchers = YamlNode.read(dir.resolve("vouchers.yml")).section();
        var aid = settings.loadVoucher(vouchers.get("aid-kit"));
        assertNull(assertInstanceOf(LegacyVoucherConfig.class, aid).customItem);
        var bottle = settings.loadVoucher(vouchers.get("small-exp-bottle"));
        assertEquals(Material.EXPERIENCE_BOTTLE, bottle.icon);
        assertEquals(3, aid.usageLimit.get("default"));
        assertEquals(180, aid.cooldown.get("default"));
        assertTrue(aid.doubleCheck);
        assertEquals(2, aid.rewards.length);
    }

    @Test void requireNonNullMessages() throws Exception {
        var schema = factory.getSchema(MessageConfig.class);
        var source = YamlNode.read(Path.of("src/main/resources/config/messages.yml"));
        for (String key : java.util.List.of("prefix", "default-use-message", "no-rewards-given",
                "invalid-voucher", "global-usage-limit", "player-usage-limit", "in-cooldown")) {
            assertFalse(schema.property(key).validator().check(null), key);
            var fields = new java.util.LinkedHashMap<>(source.section());
            fields.remove(key);
            var missing = assertThrows(ConfigException.class,
                    () -> loader.prepare(source.with(fields), MessageConfig.class).validate());
            assertEquals(key, missing.propertyPath());
        }
        var path = temp.resolve("messages.yml");
        Files.writeString(path, Files.readString(source.file()).replaceFirst("prefix: [^\\n]*", "prefix: null"));
        assertEquals("prefix", assertThrows(ConfigException.class,
                () -> loader.load(path, MessageConfig.class)).propertyPath());

        var fields = new java.util.LinkedHashMap<>(source.section());
        fields.remove("double-check");
        assertEquals(new MessageConfig().doubleCheck,
                loader.prepare(source.with(fields), MessageConfig.class).validate().doubleCheck);
    }

    @Test void mixedSchemas() throws Exception {
        var path = temp.resolve("vouchers.yml");
        Files.writeString(path, """
                old:
                  name: Old
                  rewards: []
                  custom-item:
                    material: leather_chestplate
                    flags: [HIDE_POTION_EFFECTS, hide_attributes]
                    custom-model-data: 15
                    meta: {type: leather, leather-color: {red: 20}}
                new:
                  name: New
                  rewards: []
                  custom-item-schema: MODERN
                explicit:
                  name: Explicit
                  rewards: []
                  custom-item-schema: legacy
                  custom-item: {material: potion, meta: {type: potion, potion-type: speed}}
                """);
        var root = YamlNode.read(path).section();
        var old = settings.loadVoucher(root.get("old"));
        assertEquals("LEGACY", old.customItemSchema);
        assertEquals(0, old.description.length);
        var item = assertInstanceOf(LegacyVoucherConfig.class, old).customItem;
        assertEquals(Material.LEATHER_CHESTPLATE, item.material);
        assertEquals(org.bukkit.inventory.ItemFlag.HIDE_ADDITIONAL_TOOLTIP, item.flags.getFirst());
        assertEquals(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES, item.flags.getLast());
        assertEquals(15, item.customModelData);
        assertEquals(20, item.meta.leatherColor.getRed());
        var modern = assertInstanceOf(ModernVoucherConfig.class, settings.loadVoucher(root.get("new")));
        assertEquals("MODERN", modern.customItemSchema);
        assertNull(modern.customItem);
        var explicit = assertInstanceOf(LegacyVoucherConfig.class, settings.loadVoucher(root.get("explicit")));
        assertEquals(org.bukkit.potion.PotionType.SWIFTNESS, explicit.customItem.meta.potionType);
        Files.writeString(path, "name: Test\nrewards: []\ncustom-item-schema: WRONG");
        var failure = assertThrows(ConfigException.class,
                () -> settings.loadVoucher(YamlNode.read(path)));
        assertEquals("custom-item-schema", failure.propertyPath());
    }

    @Test void validateModernItemAgainstConcreteShape() throws Exception {
        var path = temp.resolve("vouchers.yml");
        Files.writeString(path, """
                name: Test
                rewards: []
                custom-item-schema: MODERN
                custom-item:
                  material: minecraft:paper
                  unknown: 1
                """);
        var failure = assertThrows(ConfigException.class, () -> settings.loadVoucher(YamlNode.read(path)));
        assertEquals("custom-item.unknown", failure.propertyPath());
    }

    @Test void oversizedClaimLeavesCapacity() {
        var data = new ServerDataImpl(new ServerDataConfig());
        assertFalse(data.claim("gold", "id", 3, 2));
        assertFalse(data.isPhysicalIdUsed("id"));
        assertTrue(data.claim("gold", "id", 2, 2));
        assertEquals(1, data.getUsageCount("gold"));
        assertEquals(2, data.getUsageLimitCount("gold"));
    }

    @Test void concurrentClaims() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int limit : new int[]{0, 1}) {
                var data = new ServerDataImpl(new ServerDataConfig());
                var barrier = new CyclicBarrier(2);
                Callable<Boolean> claim = () -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return data.claim("id", limit == 0 ? "shared" : null, 1, limit);
                };
                var first = pool.submit(claim);
                var second = pool.submit(claim);
                assertNotEquals(first.get(), second.get());
                assertEquals(1, data.getUsageLimitCount("id"));
                assertEquals(1, data.getUsageCount("id"));
            }
        }
    }
}
