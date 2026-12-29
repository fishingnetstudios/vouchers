package io.github.fishingnetstudios.vouchers.util;

import java.util.regex.Pattern;
import net.md_5.bungee.api.ChatColor;

public final class ColorUtil {
  private static final Pattern HEX = Pattern.compile("&#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})");

  public static String colorize(String text) {
    if (text == null) return null;
    return ChatColor.translateAlternateColorCodes(
        '&',
        HEX.matcher(text)
            .replaceAll(match -> {
              String hex = match.group(1);
              if (hex.length() == 3) hex += hex; // v1 expands ABC to ABCABC
              return ChatColor.of("#" + hex).toString();
            }));
  }
}
