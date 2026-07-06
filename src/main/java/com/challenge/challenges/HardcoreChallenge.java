package com.challenge.challenges;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

public class HardcoreChallenge extends BaseChallenge {
  private final String name = "Hardcore";

  // Killing the other players below fires AFTER_DEATH again while the challenge is still
  // active; without this guard every nested death would finish the challenge again and
  // spam the failure message.
  private boolean finishing = false;

  @Override
  public void registerEventHandlers() {
    ServerLivingEntityEvents.AFTER_DEATH.register(
        (entity, damageSource) -> {
          if (!this.isActive()) return;
          if (!(entity instanceof Player)) return;
          if (this.finishing) return;
          this.finishing = true;

          try {
            for (ServerPlayer player : this.getServer().getPlayerList().getPlayers()) {
              player.kill(player.level());
              player.setGameMode(GameType.SPECTATOR);
            }

            this.challengeFinished(false);
          } finally {
            this.finishing = false;
          }
        });
  }

  @Override
  public String getName() {
    return name;
  }

  @Override
  public ItemStack getIndicatorItemStack() {
    if (this.isEnabled()) {
      return asIndicatorItemStack(Items.ENCHANTED_GOLDEN_APPLE);
    } else {
      return asIndicatorItemStack(Items.APPLE);
    }
  }
}
