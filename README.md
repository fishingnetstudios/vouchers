# Vouchers
[![](https://jitpack.io/v/anhcraft/Vouchers.svg)](https://jitpack.io/#anhcraft/Vouchers)

Vouchers is a modern Minecraft plugin for creating vouchers!

## Installing 1.2.0

Use Java 21 or newer and Paper or Folia 1.21.4 or newer. Install the
[PlaceholderAPI plugin release](https://github.com/PlaceholderAPI/PlaceholderAPI/releases)
and any expansions your rewards use. On Folia, use a Folia-compatible release
such as 2.12.3 and check that your expansions and reward commands support Folia.
Vouchers includes private copies of Ghe and Config v2.

To upgrade, stop the server, back up the Vouchers folder and replace the old
plugin JAR. Keep the existing YAML files, `data/server.gz` and
`data/players/<uuid>.gz`. Existing voucher IDs, ownership tags, cooldowns,
usage limits and used physical IDs retain their formats. If a reload fails,
the previous definitions stay active. Fix the reported entry and run
`/voucher reload` again.

Delayed player commands are skipped and logged if the player disconnects.
Reconnecting does not replay them. Console commands run independently.

## Custom items

Choose a format per entry in `vouchers.yml`. Omitting `custom-item-schema`
selects `LEGACY`. Both formats inherit a missing name from the voucher and
missing lore from its description plus the configured footer.

```yaml
legacy-ticket:
  name: "&aExperience ticket"
  description: ["&fGain 50 XP"]
  rewards: ["exp give %player_name% 50"]
  custom-item:
    material: paper
    custom-model-data: 15

modern-ticket:
  name: "&aExperience ticket"
  description: ["&fGain 50 XP"]
  rewards: ["exp give %player_name% 50"]
  custom-item-schema: MODERN
  custom-item:
    material: minecraft:paper
    name: "<gold>Golden ticket"
```

The modern ticket uses Ghe’s MiniMessage name and inherits the voucher lore.
For a complete Paper item snapshot, use `custom-item.serialized` alone with
the Base64 data. Vouchers sets the template amount to one and assigns its own
identity and ownership tags when issuing an item.

## Building from source

Use JDK 21 and Maven. If the dependencies are missing from the local Maven
repository, publish Config Core 2.0.1 and Ghe 0.1.1-SNAPSHOT from their source
checkouts first. These commands assume the reference directories used for
the migration.

```powershell
mvn -f references/config-v2.0/pom.xml -pl config-core -am install
Push-Location references/ghe
./gradlew.bat publishToMavenLocal
Pop-Location
mvn clean verify
```

Deploy `plugin/target/Vouchers-1.2.0.jar`. The separate API artifact is
`api/target/VouchersApi-1.2.0.jar`.

## Features
- Fully customizable
- Cooldown and usage limit per permission
- Global usage limit
- Usage requirements
- Customize your own consumable items!
- Execute multiple rewards per item
- PlaceholderAPI support
- RGB support for items and messages
- Offline player support
- JSON logging

## Wiki
Visit the [wiki](https://anhcraft.gitbook.io/vouchers/) to know how to use the plugin

## Download

- Spigot: https://spigotmc.org/resources/vouchers.112837
- Polymart: https://polymart.org/resource/vouchers.4848
- BuiltByBit: https://builtbybit.com/resources/vouchers.32488
- Modrinth: https://modrinth.com/plugin/vouchers
- Hangar: https://hangar.papermc.io/anhcraft/Vouchers

## Community

Join my support server: https://discord.gg/HRAEKapRwx

## License

Vouchers is licensed under GNU General Public License v3.0
