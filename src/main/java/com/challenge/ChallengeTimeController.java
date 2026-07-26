package com.challenge;

import java.util.concurrent.TimeUnit;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

class ChallengeTimeController {
  // Update the overlay every 10 ticks (500ms), matching the old timer interval.
  private static final int DISPLAY_INTERVAL_TICKS = 10;

  private long startTime = 0;
  private long alreadyElapsed = 0;
  private boolean paused = false;
  private boolean running = false;
  private int ticksSinceDisplay = 0;
  // Time limit in ms for countdown mode. 0 = disabled, i.e. count up as before.
  private long limitMillis = 0;
  // Fired once when a countdown reaches zero, so the run can end as a loss.
  private Runnable onTimeout = () -> {};

  // Called from the server tick event, so all state stays on the server thread.
  public void tick(MinecraftServer server) {
    if (!running) return;
    if (++this.ticksSinceDisplay < DISPLAY_INTERVAL_TICKS) return;
    this.ticksSinceDisplay = 0;

    TextColor red = TextColor.parseColor("red").getOrThrow();
    boolean timedOut = false;
    Component message;
    if (paused) {
      message = Component.literal("Challenge Paused").setStyle(Style.EMPTY.withColor(red));
    } else {
      long elapsedTime = System.currentTimeMillis() - this.startTime + this.alreadyElapsed;
      long displayMillis = elapsedTime;
      if (limitMillis > 0) {
        long remaining = limitMillis - elapsedTime;
        timedOut = remaining <= 0;
        displayMillis = timedOut ? 0 : remaining;
      }
      String timeFormated = ChallengeTimeController.formatElapsedTime(displayMillis);
      message = Component.literal(timeFormated).setStyle(Style.EMPTY.withColor(red).withBold(true));
    }
    for (ServerPlayer player : server.getPlayerList().getPlayers()) {
      player.sendOverlayMessage(message);
    }
    if (timedOut) {
      this.onTimeout.run();
    }
  }

  public static String formatElapsedTime(long elapsedTime) {
    long hours = TimeUnit.MILLISECONDS.toHours(elapsedTime) % 24;
    long minutes = TimeUnit.MILLISECONDS.toMinutes(elapsedTime) % 60;
    long seconds = TimeUnit.MILLISECONDS.toSeconds(elapsedTime) % 60;

    return String.format("%02d:%02d:%02d", hours, minutes, seconds);
  }

  public void start() {
    if (running) return;
    this.alreadyElapsed = 0;
    this.startTime = System.currentTimeMillis();
    this.ticksSinceDisplay = 0;
    this.running = true;
  }

  public void pause() {
    if (!running) return;
    if (paused) return;
    long currentTime = System.currentTimeMillis();
    this.alreadyElapsed += currentTime - this.startTime;
    this.startTime = 0;
    this.paused = true;
  }

  public void resume() {
    if (!running) return;
    if (!paused) return;
    this.startTime = System.currentTimeMillis();
    this.paused = false;
  }

  public void stop() {
    if (!running) return;

    long totalElapsedTime = this.alreadyElapsed;
    if (!this.paused) {
      long currentTime = System.currentTimeMillis();
      totalElapsedTime = totalElapsedTime + (currentTime - this.startTime);
      this.alreadyElapsed = totalElapsedTime;
    }

    this.startTime = 0;
    this.paused = false;
    this.running = false;
  }

  public void setLimitMillis(long limitMillis) {
    this.limitMillis = limitMillis;
  }

  public long getLimitMillis() {
    return limitMillis;
  }

  public void setOnTimeout(Runnable onTimeout) {
    this.onTimeout = onTimeout;
  }

  public boolean isRunning() {
    return running;
  }

  public boolean isPaused() {
    return paused;
  }

  public String getElapsedTimeFormated() {
    return ChallengeTimeController.formatElapsedTime(this.alreadyElapsed);
  }
}
