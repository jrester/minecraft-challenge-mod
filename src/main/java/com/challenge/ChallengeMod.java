package com.challenge;

import com.challenge.challenges.BaseChallenge;
import com.challenge.challenges.DeleteBlocksOnBreak;
import com.challenge.challenges.HardcoreChallenge;
import com.challenge.challenges.NoCraftingTableChallenge;
import com.challenge.challenges.RandomBlockDropsChallenge;
import com.challenge.challenges.RandomItemsOnDamageChallenge;
import com.challenge.challenges.RandomMobDropsChallenge;
import com.challenge.challenges.RandomMobSpeedChallenge;
import com.challenge.challenges.RandomMobsOnDamageChallenge;
import com.challenge.challenges.ScrambledBlockDropsChallenge;
import com.challenge.challenges.ScrambledMobDropsChallenge;
import com.challenge.challenges.ScrambledMobsOnDamageChallenge;
import com.challenge.challenges.SlayEnderDragonChallenge;
import com.challenge.challenges.SlayWardenChallenge;
import com.challenge.challenges.SlayWitherChallenge;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.SimpleMenuProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ChallengeMod implements DedicatedServerModInitializer {
  public static final String MOD_ID = "challenge";

  // This logger is used to write text to the console and the log file.
  // It is considered best practice to use your mod id as the logger's name.
  // That way, it's clear which mod wrote info, warnings, and errors.
  public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

  private final ChallengeTimeController challengeTimeController = new ChallengeTimeController();
  private final ChallengeCollection challengeCollection = new ChallengeCollection();
  private List<ServerPlayer> players = new LinkedList<>();

  public int startChallengeCommand(CommandContext<CommandSourceStack> ctx) {
    CommandSourceStack source = ctx.getSource();

    startChallenge();
    source.sendSuccess(() -> Component.literal("Challenge started"), true);

    return 1;
  }

  public void startChallenge() {
    this.challengeCollection.start();
    this.challengeTimeController.start();
  }

  public int stopChallengeCommand(CommandContext<CommandSourceStack> ctx) {
    CommandSourceStack source = ctx.getSource();
    stopChallenge(true);
    source.sendSuccess(() -> Component.literal("Challenge stopped"), true);
    return 1;
  }

  public void stopChallenge(boolean success) {
    this.challengeCollection.stop();
    this.challengeTimeController.stop();

    String elapsedTime = this.challengeTimeController.getElapsedTimeFormated();
    MutableComponent message;
    if (success) {
      TextColor green = TextColor.parseColor("green").getOrThrow();
      message =
          Component.literal(
              String.format("You completed the challenge! Your final time is: %s", elapsedTime));
      message = message.setStyle(Style.EMPTY.withColor(green).withBold(true));
    } else {
      TextColor red = TextColor.parseColor("red").getOrThrow();
      message =
          Component.literal(
              String.format(
                  "You failed to complete the challenge! Your final time is: %s", elapsedTime));
      message = message.setStyle(Style.EMPTY.withColor(red).withBold(true));
    }

    for (ServerPlayer player : this.players) {
      player.sendSystemMessage(message);
    }
  }

  public int pauseChallengeCommand(CommandContext<CommandSourceStack> ctx) {
    CommandSourceStack source = ctx.getSource();

    pauseChallenge();
    source.sendSystemMessage(Component.literal("Challenge paused"));

    return 1;
  }

  public void pauseChallenge() {
    for (BaseChallenge challenge : this.challengeCollection.getEnabledChallenges()) {
      challenge.stop();
    }
    this.challengeTimeController.pause();
  }

  public int resumeChallengeCommand(CommandContext<CommandSourceStack> ctx) {
    CommandSourceStack source = ctx.getSource();

    this.resumeChallenge();

    source.sendSuccess(() -> Component.literal("Challenge resumed"), true);

    return 1;
  }

  public void resumeChallenge() {
    for (BaseChallenge challenge : this.challengeCollection.getEnabledChallenges()) {
      challenge.start();
    }
    this.challengeTimeController.resume();
  }

  public int configChallengeCommand(CommandContext<CommandSourceStack> ctx) {
    CommandSourceStack source = ctx.getSource();
    ServerPlayer player = source.getPlayer();
    if (player == null) {
      source.sendFailure(Component.literal("/challenge config must be run by a player"));
      return 0;
    }

    player.openMenu(
        new SimpleMenuProvider(
            (containerId, inventory, p) ->
                new ChallengeConfigManager(containerId, p, this.challengeCollection),
            Component.literal("Challenge Config")));

    return 1;
  }

  public int setTimeCommand(CommandContext<CommandSourceStack> ctx) {
    CommandSourceStack source = ctx.getSource();
    String raw = StringArgumentType.getString(ctx, "duration");
    long millis;
    try {
      millis = parseDuration(raw);
    } catch (IllegalArgumentException e) {
      source.sendFailure(
          Component.literal(
              "Invalid duration: " + raw + " (use e.g. 2h, 90m, 30s, or 0 to disable)"));
      return 0;
    }

    this.challengeTimeController.setLimitMillis(millis);
    if (millis == 0) {
      source.sendSuccess(() -> Component.literal("Time limit disabled (counting up)"), true);
    } else {
      String formatted = ChallengeTimeController.formatElapsedTime(millis);
      source.sendSuccess(() -> Component.literal("Time limit set to " + formatted), true);
    }
    return 1;
  }

  private static final Pattern DURATION_PATTERN = Pattern.compile("(\\d+)([hms])");

  // Parses durations like "2h", "90m", "30s" or a combination ("1h30m"). "0"/"off"
  // disables the limit. Throws IllegalArgumentException on anything else.
  static long parseDuration(String raw) {
    String s = raw.trim().toLowerCase(Locale.ROOT);
    if (s.equals("0") || s.equals("off")) return 0;

    Matcher m = DURATION_PATTERN.matcher(s);
    long total = 0;
    int matchedEnd = 0;
    boolean any = false;
    while (m.find()) {
      // Reject gaps between matches so garbage like "2h!5m" doesn't parse.
      if (m.start() != matchedEnd) throw new IllegalArgumentException(raw);
      any = true;
      long value = Long.parseLong(m.group(1));
      switch (m.group(2)) {
        case "h" -> total += TimeUnit.HOURS.toMillis(value);
        case "m" -> total += TimeUnit.MINUTES.toMillis(value);
        case "s" -> total += TimeUnit.SECONDS.toMillis(value);
        default -> throw new IllegalArgumentException(raw);
      }
      matchedEnd = m.end();
    }
    if (!any || matchedEnd != s.length()) throw new IllegalArgumentException(raw);
    return total;
  }

  public void onChallengeFinished(BaseChallenge challenge, boolean success) {
    stopChallenge(success);
  }

  private void addChallenge(BaseChallenge challenge, MinecraftServer server) {
    challenge.setFinishedCallback(this::onChallengeFinished);
    challenge.setServer(server);
    challengeCollection.addChallenge(challenge);
  }

  @Override
  public void onInitializeServer() {
    ServerPlayConnectionEvents.JOIN.register(
        (handler, sender, server) -> {
          ServerPlayer newPlayer = handler.getPlayer();
          this.players.add(newPlayer);
        });

    ServerPlayConnectionEvents.DISCONNECT.register(
        (handler, server) -> {
          ServerPlayer oldPlayer = handler.getPlayer();
          this.players.remove(oldPlayer);
        });

    this.challengeTimeController.setOnTimeout(() -> this.stopChallenge(false));
    ServerTickEvents.END_SERVER_TICK.register(this.challengeTimeController::tick);

    ServerLifecycleEvents.SERVER_STARTED.register(
        (server) -> {
          this.addChallenge(new HardcoreChallenge(), server);
          this.addChallenge(new SlayEnderDragonChallenge(), server);
          this.addChallenge(new SlayWitherChallenge(), server);
          this.addChallenge(new SlayWardenChallenge(), server);
          this.addChallenge(new RandomMobDropsChallenge(), server);
          this.addChallenge(new ScrambledMobDropsChallenge(), server);
          this.addChallenge(new ScrambledBlockDropsChallenge(), server);
          this.addChallenge(new RandomBlockDropsChallenge(), server);
          this.addChallenge(new RandomMobsOnDamageChallenge(), server);
          this.addChallenge(new ScrambledMobsOnDamageChallenge(), server);
          this.addChallenge(new RandomItemsOnDamageChallenge(), server);
          this.addChallenge(new NoCraftingTableChallenge(), server);
          this.addChallenge(new RandomMobSpeedChallenge(), server);
          this.addChallenge(new DeleteBlocksOnBreak(), server);
        });

    CommandRegistrationCallback.EVENT.register(
        (dispatcher, registryAccess, environment) -> {
          dispatcher.register(
              Commands.literal("challenge")
                  // The command must have a permission check, otherwise the mod initialization
                  // fails on the prod server.
                  .requires(
                      source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                  .then(Commands.literal("config").executes(this::configChallengeCommand))
                  .then(Commands.literal("start").executes(this::startChallengeCommand))
                  .then(Commands.literal("stop").executes(this::stopChallengeCommand))
                  .then(Commands.literal("pause").executes(this::pauseChallengeCommand))
                  .then(Commands.literal("resume").executes(this::resumeChallengeCommand))
                  .then(
                      Commands.literal("time")
                          .then(
                              Commands.argument("duration", StringArgumentType.word())
                                  .executes(this::setTimeCommand))));
        });
  }
}
