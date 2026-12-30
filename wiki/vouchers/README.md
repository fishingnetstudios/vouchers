# 👋 Welcome to Vouchers

Vouchers is a Minecraft plugin for creating custom vouchers and consumable items. Players can redeem an item for one or more rewards.

## Features

* Set redemption requirements, assign cooldowns and usage limits by permission, and cap total uses across the server.
* Customize [items](configuration/voucher-configuration/custom-item.md) and messages with RGB colors and use PlaceholderAPI placeholders.
* Run multiple [rewards](configuration/voucher-configuration/reward.md) per item.
* Manage cooldowns and usage limits for offline players.
* Trace redemptions and rewards in [JSON logs](overview/logging.md).

## Requirements

* Paper or Folia for Minecraft 1.21.4 or later
* Java 21 or later, depending on your server version
* [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/), even if you use no placeholders

## Download

* [Spigot](https://spigotmc.org/resources/vouchers.112837)
* [BuiltByBit](https://builtbybit.com/resources/vouchers.32488)
* [Modrinth](https://modrinth.com/plugin/vouchers)
* [Hangar](https://hangar.papermc.io/FishingnetStudios/Vouchers)

## Get Started

Install Vouchers and PlaceholderAPI on your server. Review the [main configuration](configuration/main-configuration.md), then [create a voucher](configuration/voucher-configuration/README.md). Use [`/voucher give`](overview/commands.md) to give yourself a test item.

To get help from an AI assistant, follow the [AI-assisted guide](overview/ai-assisted-guide.md) to connect it to this wiki.

## Community and sponsors

Join the [Discord community](https://discord.gg/HRAEKapRwx) or visit [Build to Launch](https://buildtolaunch.org/join/6e18cb334baa1a40?k=referral).

Visit our partner [FreaksMC](https://freaksmc.com/?ref=BANHMI) *(I earn a commission if you buy through this link)*.

![](https://github.com/fishingnetstudios/vouchers/raw/main/assets/freaksmc-banner.png)

## Metrics

Vouchers reports standard server and plugin statistics to [bStats](https://bstats.org/plugin/bukkit/fns-vouchers/36366). To opt out for all plugins that use bStats, set `enabled: false` in `plugins/bStats/config.yml` and restart the server.

## License

The [Vouchers source code](https://github.com/fishingnetstudios/vouchers) is available under the GNU General Public License v3.0.
