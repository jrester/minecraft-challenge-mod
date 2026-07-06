package com.challenge.challenges;

import com.challenge.events.WorldEvents;
import java.util.Random;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

public class RandomMobSpeedChallenge extends BaseChallenge {
  public final String name = "Random Mob Speed";
  public final Random random = new Random();

  @Override
  public void registerEventHandlers() {
    WorldEvents.ON_SPAWN_ENTITY.register(
        (world, entity) -> {
          // An exception here would propagate into ServerLevel.addEntity and crash the server,
          // so catch everything.
          try {
            if (!this.isActive()) return;
            // Do not change the speed of players
            if (entity instanceof Player) return;
            // Only apply to mobs not e.g. dropped items
            if (!(entity instanceof LivingEntity)) return;
            int pivot = random.nextInt(100);
            double speedFactor;
            if (pivot < 20) {
              speedFactor = random.nextDouble(0.1D, 1.0D);
            } else if (pivot < 60) {
              speedFactor = random.nextDouble(1.0D, 1.5D);
            } else if (pivot < 90) {
              speedFactor = random.nextDouble(1.5D, 2.5D);
            } else {
              speedFactor = random.nextDouble(2.5D, 5.0D);
            }
            LivingEntity livingEntity = (LivingEntity) entity;
            AttributeInstance speed = livingEntity.getAttribute(Attributes.MOVEMENT_SPEED);
            // Not all living entities have a movement speed attribute
            if (speed == null) return;
            // Scale the mob's own base speed instead of overwriting it, so the factor acts as a
            // modifier (vanilla base speeds are around 0.2-0.3)
            speed.setBaseValue(speed.getBaseValue() * speedFactor);
          } catch (Exception e) {
            LOGGER.error(
                "Exception occured while randomizing speed of {}: {}", entity.toString(), e);
          }
        });
  }

  @Override
  public ItemStack getIndicatorItemStack() {
    if (isEnabled()) {
      return asEnchantedIndicatorItemStack(Items.NETHERITE_BOOTS, Enchantments.SOUL_SPEED, 1);
    } else {
      return asIndicatorItemStack(Items.LEATHER_BOOTS);
    }
  }

  @Override
  public String getName() {
    return name;
  }
}
