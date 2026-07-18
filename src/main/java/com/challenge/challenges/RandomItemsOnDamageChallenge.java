package com.challenge.challenges;

import com.challenge.utils.CategorizedItemSelector;
import com.challenge.utils.Randomizer;
import java.util.Random;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

public class RandomItemsOnDamageChallenge extends BaseChallenge {
  private final String name = "Random Items on Damage";
  private final Random random = new Random();
  private Randomizer<ItemStack> itemRandomizer;

  @Override
  public void enable() {
    super.enable();
    this.itemRandomizer = new Randomizer<>(CategorizedItemSelector.create(getServer()));
  }

  @Override
  public void registerEventHandlers() {
    ServerLivingEntityEvents.AFTER_DAMAGE.register(
        (entity, source, baseDamageTaken, damageTaken, blocked) -> {
          try {
            if (!this.isActive()) return;
            if (!(entity instanceof Player player)) return;

            ItemStack itemStack = this.itemRandomizer.getRandom();
            // Random stack: a count between 1 and the item's max stack size.
            itemStack.setCount(1 + this.random.nextInt(itemStack.getMaxStackSize()));

            ItemEntity itemEntity =
                new ItemEntity(
                    player.level(), player.getX(), player.getY(), player.getZ(), itemStack);
            itemEntity.setDefaultPickUpDelay();
            player.level().addFreshEntity(itemEntity);
          } catch (Exception e) {
            LOGGER.error(
                "Exception occured while giving random items on damage to {}: {}",
                entity.toString(),
                e);
            return;
          }
        });
  }

  @Override
  public ItemStack getIndicatorItemStack() {
    if (isEnabled()) {
      return asEnchantedIndicatorItemStack(Items.CHEST, Enchantments.FORTUNE, 3);
    } else {
      return asIndicatorItemStack(Items.CHEST);
    }
  }

  @Override
  public String getName() {
    return name;
  }
}
