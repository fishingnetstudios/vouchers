# FAQ

## Do I need PlaceholderAPI?

Yes. Vouchers requires PlaceholderAPI even if your configuration uses no placeholders. Install both plugins before starting the server.

## How do I use RGB colors?

Use `&#` followed by a six-digit hex color. For example, `"&#2dbd6bReward claimed!"` displays the message in green. Quote the value in YAML so the leading `&` is part of the text.

## How do I apply configuration changes?

Run `/voucher reload`. If the reload fails, Vouchers keeps the previous configuration active. Check the console for the file and setting that caused the error, fix it, and run the command again.

## How can I restrict a voucher to one player?

Hold the voucher and run `/voucher set exclusivity Alex` to make Alex the only player who can redeem it. You can also specify the exclusive player when using [`/voucher give`](commands.md).

## Why did only part of a stack redeem?

Sneak and right-click with the `vouchers.redeem.bulk` permission. Player and global limits cap the number of uses. For example, if only three global uses remain, a stack of ten can redeem at most three. A cooldown or a unique physical ID limits redemption to one item at a time. See [Bulk redeem](../configuration/voucher-configuration/bulk-redeem.md).

## Why was a voucher consumed without the expected reward?

A delayed reward can be skipped if the player disconnects. Find the redemption in the [audit log](logging.md) and use its `redemptionId` to check which rewards were selected and what happened to each one.

## Can I reset a cooldown for an offline player?

Yes. Run `/voucher reset cooldown <player> <voucher>`. To reset that player’s usage count instead, use `/voucher reset limit <player> <voucher>`.

## Does Vouchers support databases?

Vouchers stores player and server data in GZIP-compressed files. It does not support a database backend.

## Can multiple servers share voucher data?

Vouchers does not synchronize data across servers. Give each server its own data folder. Concurrent writes to a shared folder can corrupt the files.
