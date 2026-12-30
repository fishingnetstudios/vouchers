# Logging

Vouchers writes one JSON object per line to `plugins/Vouchers/logs/latest.log`. Each record includes the server’s local time (`time`) and a `scope` of `redeem` or `reward`. The plugin flushes queued records every five seconds.

## Trace a missing reward

1. Search for the player’s UUID in `player` and the voucher ID in `voucher`. Check the time to find the right `redeem` record.
2. Check `success`. If it’s false, `error: cancelled` means a plugin cancelled the redemption event. `error: empty` means no rewards were selected and the server blocks empty redemptions.
3. If the status is `committed`, Vouchers accepted the redemption. Compare `expectedBulk` (requested uses) with `actualBulk` (accepted uses). Check `selectedRewards` for the rewards chosen across all uses.
4. Search for the same `redemptionId` in `reward` records. The `rewardIndex` counts from zero, so `rewardIndex: 1` refers to the second entry in `selectedRewards`. For broadcasts, look for the individual player’s UUID in `recipient`.

## Read reward statuses

| Status | Meaning |
| --- | --- |
| `scheduled` | The server queued the reward. Look for a later outcome. |
| `broadcast_started` | Vouchers started sending the reward to online players. The `reason` field gives the recipient count. |
| `dispatched` | Vouchers sent the action. For commands, check the receiving plugin to confirm the result. |
| `skipped` | The action did not run. Check `reason` for a disconnect, a rejected task, shutdown, or zero recipients. |
| `failed` | Check `reason` for `command_not_found` or an exception name. Check the server console for details. |

For example, a `committed` redemption followed by `skipped` with `reason` set to `disconnected` means the player used the voucher but left before that reward ran.

## Manage log files

Vouchers rotates the log daily or when it reaches 1 MiB. It compresses older logs and names them by timestamp. Set your own retention schedule and remove old archives manually.

If the console reports a write failure, check disk space and write permissions. Vouchers retries queued writes, so a partial write can produce duplicate lines. If the queue fills, Vouchers drops new records and warns in the console. Check the `redemptionId` before counting repeated lines as separate uses.
