package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.meta.Optional;
import io.github.fishingnetstudios.config.meta.Validate;

public class MessageConfig {
    @Validate("not-null")
    public String prefix;

    @Validate("not-null")
    public String[] defaultUseMessage;

    @Validate("not-null")
    public String noRewardsGiven;

    @Validate("not-null")
    public String invalidVoucher;

    @Validate("not-null")
    public String globalUsageLimit;

    @Validate("not-null")
    public String playerUsageLimit;

    @Validate("not-null")
    public String inCooldown;

    @Optional
    public String conditionNotSatisfied = "&cYou do not satisfy the condition";

    @Optional
    public String exclusivityNotSatisfied = "&cThis voucher is exclusive to someone else. You cannot use it!";

    @Optional
    public String doubleCheck = "&bRight-click the voucher again to confirm!";

    @Optional
    public String physicalVoucherUsed = "&cThis voucher has been used before! Dupe?";
}
