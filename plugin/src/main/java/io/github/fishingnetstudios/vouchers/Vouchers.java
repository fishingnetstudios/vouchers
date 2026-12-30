package io.github.fishingnetstudios.vouchers;

import com.jeff_media.updatechecker.UpdateCheckSource;
import com.jeff_media.updatechecker.UpdateChecker;
import io.github.fishingnetstudios.ghe.config.ConfigLoader;
import io.github.fishingnetstudios.ghe.config.internal.YamlNode;
import io.github.fishingnetstudios.vouchers.api.VouchersApi;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import io.github.fishingnetstudios.vouchers.cmd.MainCommand;
import io.github.fishingnetstudios.vouchers.config.MainConfig;
import io.github.fishingnetstudios.vouchers.config.MessageConfig;
import io.github.fishingnetstudios.vouchers.config.SettingsLoader;
import io.github.fishingnetstudios.vouchers.listener.PlayerListener;
import io.github.fishingnetstudios.vouchers.manager.Confirmations;
import io.github.fishingnetstudios.vouchers.manager.VoucherStore;
import io.github.fishingnetstudios.vouchers.manager.VouchersManager;
import io.github.fishingnetstudios.vouchers.storage.player.PlayerDataManager;
import io.github.fishingnetstudios.vouchers.storage.server.ServerDataManager;
import io.github.fishingnetstudios.vouchers.util.ColorUtil;
import io.github.fishingnetstudios.vouchers.util.ConfigHelper;
import io.github.fishingnetstudios.vouchers.util.PluginLogger;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import me.clip.placeholderapi.PlaceholderAPIPlugin;
import me.clip.placeholderapi.expansion.cloud.CloudExpansion;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

public final class Vouchers extends JavaPlugin {
  private static final int BSTATS_SERVICE_ID = 36366;
  public static final int LATEST_PLAYER_DATA_VERSION = 1;
  public static final int LATEST_SERVER_DATA_VERSION = 1;
  private static Vouchers INSTANCE;
  private static VouchersApiImpl API;
  private PlaceholderAPIPlugin placeholderApi;
  private Metrics metrics;
  public VouchersManager vouchersManager;
  public PlayerDataManager playerDataManager;
  public ServerDataManager serverDataManager;
  public PluginLogger pluginLogger;

  public record Settings(
      MainConfig main,
      MessageConfig messages,
      Map<String, Voucher> vouchers,
      Confirmations confirmations) {
    public Settings(MainConfig main, MessageConfig messages, Map<String, Voucher> vouchers) {
      this(main, messages, vouchers, new Confirmations());
    }
  }

  private volatile Settings settings;
  private SettingsLoader configLoader;
  private final AtomicBoolean reloading = new AtomicBoolean();

  public Settings settings() {
    return settings;
  }

  @NotNull public static Vouchers getInstance() {
    return INSTANCE;
  }

  public static VouchersApi getApi() {
    return API;
  }

  public void debug(@NotNull String format, @NotNull Object... args) {
    debug(1, format, args);
  }

  public void debug(int level, @NotNull String format, @NotNull Object... args) {
    if (settings != null && settings.main().debugLevel >= level) {
      getServer()
          .getConsoleSender()
          .sendMessage(ChatColor.GOLD + "[Vouchers#DEBUG] " + String.format(format, args));
    }
  }

  public void msg(CommandSender sender, String str) {
    if (str == null) {
      sender.sendMessage(ColorUtil.colorize(settings.messages().prefix + "&c<Empty message>"));
      return;
    }
    sender.sendMessage(ColorUtil.colorize(settings.messages().prefix + str));
  }

  public void rawMsg(CommandSender sender, String str) {
    if (str == null) {
      sender.sendMessage(ColorUtil.colorize("&c<Empty message>"));
      return;
    }
    sender.sendMessage(ColorUtil.colorize(str));
  }

  @Override
  public void onEnable() {
    INSTANCE = this;
    API = new VouchersApiImpl(this);
    vouchersManager = new VouchersManager(this);
    serverDataManager = new ServerDataManager(this);
    playerDataManager = new PlayerDataManager(this);
    pluginLogger = new PluginLogger(new File(getDataFolder(), "logs"), getLogger());

    getServer().getPluginManager().registerEvents(new PlayerListener(this), this);

    configLoader = ConfigHelper.settingsLoader();
    publish(readFiles());
    serverDataManager.loadData();

    getLifecycleManager()
        .registerEventHandler(
            LifecycleEvents.COMMANDS,
            event ->
                event
                    .registrar()
                    .register(
                        new MainCommand(this).build(), "Manage vouchers", List.of("vouchers")));

    Bukkit.getServicesManager().register(VouchersApi.class, API, this, ServicePriority.Normal);

    placeholderApi = PlaceholderAPIPlugin.getInstance();

    // The legacy updater schedules Bukkit tasks internally.
    if (!isFolia())
      new UpdateChecker(this, UpdateCheckSource.SPIGOT, "112837")
          .setDonationLink("https://paypal.me/lycheene")
          .checkEveryXHours(12)
          .checkNow();

    Bukkit.getGlobalRegionScheduler().runDelayed(this, task -> installExpansions(), 60);
    var async = Bukkit.getAsyncScheduler();
    async.runAtFixedRate(
        this, task -> settings().confirmations().removeExpired(), 30, 30, TimeUnit.SECONDS);
    async.runAtFixedRate(this, task -> pluginLogger.flush(), 3, 5, TimeUnit.SECONDS);
    async.runAtFixedRate(
        this, task -> serverDataManager.saveDataIfDirty(), 1, 10, TimeUnit.SECONDS);
    async.runAtFixedRate(this, task -> playerDataManager.checkTask(), 1, 10, TimeUnit.SECONDS);

    metrics = new Metrics(this, BSTATS_SERVICE_ID);
  }

  private boolean isFolia() {
    try {
      Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
      return true;
    } catch (ClassNotFoundException ignored) {
      return false;
    }
  }

  @Override
  public void onDisable() {
    if (metrics != null) {
      metrics.shutdown();
      metrics = null;
    }
    if (vouchersManager != null) vouchersManager.shutdownRewards();
    Bukkit.getAsyncScheduler().cancelTasks(this);
    Bukkit.getGlobalRegionScheduler().cancelTasks(this);
    if (playerDataManager != null) playerDataManager.terminate();
    if (serverDataManager != null) serverDataManager.terminate();
    if (pluginLogger != null) pluginLogger.shutdown();
  }

  private record ConfigFiles(YamlNode main, YamlNode messages, YamlNode vouchers) {}

  private ConfigFiles readFiles() {
    return new ConfigFiles(
        requestConfig("config.yml"), requestConfig("messages.yml"), requestConfig("vouchers.yml"));
  }

  public void reloadAsync(CommandSender sender) {
    if (!reloading.compareAndSet(false, true)) {
      sender.sendMessage(ChatColor.YELLOW + "A reload is already in progress");
      return;
    }
    Bukkit.getAsyncScheduler()
        .runNow(
            this,
            ignored -> {
              try {
                ConfigFiles files = readFiles();
                if (!isEnabled()) return;
                Bukkit.getGlobalRegionScheduler()
                    .execute(
                        this,
                        () -> {
                          try {
                            publish(files);
                            reloading.set(false);
                            reply(sender, ChatColor.GREEN + "Reloaded the plugin!");
                          } catch (RuntimeException e) {
                            failedReload(sender, e);
                          }
                        });
              } catch (RuntimeException e) {
                failedReload(sender, e);
              }
            });
  }

  private void failedReload(CommandSender sender, RuntimeException e) {
    reloading.set(false);
    getLogger()
        .log(java.util.logging.Level.SEVERE, "Reload failed, keeping previous configuration", e);
    reply(sender, ChatColor.RED + "Reload failed: " + e.getMessage());
  }

  public void reply(CommandSender sender, String text) {
    if (sender instanceof org.bukkit.entity.Player player) {
      player.getScheduler().run(this, ignored -> player.sendMessage(text), null);
    } else {
      Bukkit.getGlobalRegionScheduler().execute(this, () -> sender.sendMessage(text));
    }
  }

  private void publish(ConfigFiles files) {
    MainConfig main = configLoader.load(files.main(), MainConfig.class);
    MessageConfig messages = configLoader.load(files.messages(), MessageConfig.class);
    var vouchers = VoucherStore.prepare(configLoader, files.vouchers(), main);
    settings = new Settings(main, messages, vouchers);
    getLogger().info("Loaded " + vouchers.size() + " vouchers");
  }

  private YamlNode requestConfig(String path) {
    File f = new File(getDataFolder(), path);
    ConfigLoader.copyDefault(f.toPath(), () -> getResource("config/" + path));
    return YamlNode.read(f.toPath());
  }

  private void installExpansions() {
    List<CompletableFuture<File>> completableFutures = new ArrayList<>();

    for (String expansion : new String[] {"player"}) {
      if (placeholderApi
          .getCloudExpansionManager()
          .getCloudExpansionsInstalled()
          .containsKey(expansion)) continue;
      completableFutures.add(installExpansion(expansion));
    }

    if (completableFutures.isEmpty()) return;

    getLogger().info("Installing required PlaceholderAPI expansions...");

    CompletableFuture.allOf(completableFutures.toArray(CompletableFuture[]::new))
        .whenComplete((unused, throwable) -> {
          if (throwable != null) {
            try {
              throw throwable;
            } catch (Throwable e) {
              throw new RuntimeException(e);
            }
          }

          getLogger().info("Expansions are installed. Trying reloading PlaceholderAPI...");

          if (isEnabled())
            Bukkit.getGlobalRegionScheduler()
                .execute(this, () -> placeholderApi.reloadConf(Bukkit.getConsoleSender()));
        });
  }

  private CompletableFuture<File> installExpansion(String name) {
    return placeholderApi
        .getCloudExpansionManager()
        .findCloudExpansionByName(name)
        .map(
            (Function<CloudExpansion, CompletableFuture<File>>)
                expansion -> {
                  CloudExpansion.Version version = expansion.getVersion();
                  if (version == null || !version.isVerified())
                    return CompletableFuture.failedFuture(
                        new IllegalStateException(
                            "Missing or unverified expansion version: " + name));
                  return placeholderApi
                      .getCloudExpansionManager()
                      .downloadExpansion(expansion, version);
                })
        .orElseGet(
            () -> CompletableFuture.failedFuture(new RuntimeException("Expansion not exists")));
  }
}
