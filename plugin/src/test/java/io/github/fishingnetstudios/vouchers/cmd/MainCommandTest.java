package io.github.fishingnetstudios.vouchers.cmd;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.brigadier.CommandDispatcher;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.lang.reflect.Proxy;
import java.util.Set;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

class MainCommandTest {
  private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();

  MainCommandTest() {
    dispatcher.getRoot().addChild(new MainCommand(null).build());
  }

  private static CommandSourceStack console(String... permissions) {
    var allowed = Set.of(permissions);
    var loader = MainCommandTest.class.getClassLoader();
    var sender =
        Proxy.newProxyInstance(
            loader,
            new Class<?>[] {CommandSender.class},
            (proxy, method, args) -> {
              if (method.getName().equals("hasPermission")) return allowed.contains(args[0]);
              throw new AssertionError(method);
            });
    return (CommandSourceStack)
        Proxy.newProxyInstance(
            loader,
            new Class<?>[] {CommandSourceStack.class},
            (proxy, method, args) -> {
              if (method.getName().equals("getSender")) return sender;
              throw new AssertionError(method);
            });
  }

  private boolean parses(CommandSourceStack source, String args) {
    var parsed = dispatcher.parse("voucher " + args, source);
    return !parsed.getReader().canRead() && parsed.getContext().getCommand() != null;
  }

  @Test
  void giveArguments() {
    var source = console("vouchers.give");
    assertTrue(parses(source, "give Alex aid-kit"));
    assertTrue(parses(source, "give Alex aid-kit 0"));
    assertTrue(parses(source, "give Alex aid-kit 2 Steve"));
    assertTrue(parses(source, "give Alex aid-kit 256 Steve"));
    assertFalse(parses(source, "give Alex aid-kit 257"));
    assertFalse(parses(source, "give Alex aid-kit 2147483647 Steve"));
    assertFalse(parses(source, "give Alex aid-kit -1"));
    assertFalse(parses(source, "give Alex"));
    assertFalse(parses(console(), "give Alex aid-kit"));
  }

  @Test
  void resetTargetsAndPermissions() {
    var limit = console("vouchers.reset.limit");
    var cooldown = console("vouchers.reset.cooldown");
    assertTrue(parses(limit, "reset limit * aid-kit"));
    assertTrue(parses(limit, "reset limit Alex aid-kit"));
    assertFalse(parses(limit, "reset cooldown Alex aid-kit"));
    assertTrue(parses(cooldown, "reset cooldown Alex aid-kit"));
    assertFalse(parses(cooldown, "reset cooldown * aid-kit"));
    assertFalse(parses(cooldown, "reset limit * aid-kit"));
  }

  @Test
  void consoleAccess() {
    var source = console("vouchers.list", "vouchers.set.exclusivity");
    assertTrue(parses(source, "help"));
    assertTrue(parses(source, "list"));
    assertFalse(parses(source, "reload"));
    assertFalse(parses(source, "set exclusivity Alex"));
  }
}
