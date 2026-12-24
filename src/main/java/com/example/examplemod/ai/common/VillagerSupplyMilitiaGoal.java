package com.example.examplemod.ai.common;

import com.example.examplemod.entity.VillageDruidEntity;
import com.example.examplemod.entity.VillageMilitiaEntity;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public class VillagerSupplyMilitiaGoal extends Goal {
    private static final double RANGE = 7.5D;
    private static final int MAX_RATION_THRESHOLD = 4;
    private static final int PREPARE_TICKS = 14;
    private static final Item[] BUTCHER_MEATS = {
        Items.COOKED_BEEF,
        Items.COOKED_PORKCHOP,
        Items.COOKED_CHICKEN,
        Items.COOKED_MUTTON
    };

    private final Villager villager;
    private int cooldownTicks;
    private int prepareTicks;
    private @Nullable LivingEntity targetUnit;
    private ItemStack giftStack = ItemStack.EMPTY;

    public VillagerSupplyMilitiaGoal(Villager villager) {
        this.villager = villager;
        this.cooldownTicks = ThreadLocalRandom.current().nextInt(160, 400);
        this.setFlags(EnumSet.of(Goal.Flag.LOOK));
    }

    private boolean isFarmer() {
        return this.villager.getVillagerData().profession().is(VillagerProfession.FARMER);
    }

    private boolean isButcher() {
        return this.villager.getVillagerData().profession().is(VillagerProfession.BUTCHER);
    }

    private ItemStack rollGiftItem() {
        if (this.isFarmer()) {
            return new ItemStack(Items.BREAD);
        }
        if (this.isButcher()) {
            Item meat = BUTCHER_MEATS[this.villager.getRandom().nextInt(BUTCHER_MEATS.length)];
            return new ItemStack(meat);
        }
        return ItemStack.EMPTY;
    }

    private boolean canReceiveSupply(LivingEntity unit, ItemStack gift) {
        if (!unit.isAlive() || !this.villager.hasLineOfSight(unit)) {
            return false;
        }
        if (unit instanceof VillageMilitiaEntity militia) {
            if (militia.getTarget() != null && militia.getTarget().isAlive()) {
                return false;
            }
            ItemStack ration = militia.getRationStack();
            if (!ration.isEmpty() && ration.getCount() >= MAX_RATION_THRESHOLD) {
                return false;
            }
            return militia.canAcceptFoodIntoRation(gift);
        }
        if (unit instanceof VillageDruidEntity druid) {
            if (druid.getTarget() != null && druid.getTarget().isAlive()) {
                return false;
            }
            if (druid.getTotalFoodCount() >= MAX_RATION_THRESHOLD) {
                return false;
            }
            return druid.canAcceptFood(gift);
        }
        return false;
    }

    @Override
    public boolean canUse() {
        if (!this.villager.isAlive() || this.villager.isBaby() || this.villager.isSleeping()) {
            return false;
        }
        if (!this.isFarmer() && !this.isButcher()) {
            return false;
        }
        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
            return false;
        }

        // 機率觸發，避免過度頻繁投食
        if (this.villager.getRandom().nextFloat() > 0.45F) {
            this.cooldownTicks = ThreadLocalRandom.current().nextInt(260, 480);
            return false;
        }

        ItemStack candidateGift = this.rollGiftItem();
        if (candidateGift.isEmpty()) {
            this.cooldownTicks = 300;
            return false;
        }

        List<LivingEntity> recipients = this.villager.level().getEntitiesOfClass(
            LivingEntity.class,
            this.villager.getBoundingBox().inflate(RANGE, 3.0D, RANGE),
            unit -> (unit instanceof VillageMilitiaEntity || unit instanceof VillageDruidEntity)
                && this.canReceiveSupply(unit, candidateGift)
        );
        if (recipients.isEmpty()) {
            this.cooldownTicks = ThreadLocalRandom.current().nextInt(160, 300);
            return false;
        }

        recipients.sort((a, b) -> Double.compare(this.villager.distanceToSqr(a), this.villager.distanceToSqr(b)));
        this.targetUnit = recipients.get(0);
        this.giftStack = candidateGift;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return this.targetUnit != null
            && this.targetUnit.isAlive()
            && !this.giftStack.isEmpty()
            && this.villager.distanceToSqr(this.targetUnit) <= (RANGE + 2.0D) * (RANGE + 2.0D)
            && this.prepareTicks < PREPARE_TICKS;
    }

    @Override
    public void start() {
        this.prepareTicks = 0;
    }

    @Override
    public void stop() {
        this.targetUnit = null;
        this.giftStack = ItemStack.EMPTY;
        this.prepareTicks = 0;
        this.cooldownTicks = ThreadLocalRandom.current().nextInt(600, 1200);
    }

    @Override
    public void tick() {
        if (this.targetUnit == null || this.giftStack.isEmpty()) {
            return;
        }

        this.villager.getLookControl().setLookAt(this.targetUnit, 30.0F, 30.0F);
        this.prepareTicks++;

        if (this.prepareTicks >= PREPARE_TICKS) {
            this.tossFoodToUnit(this.targetUnit, this.giftStack.copy());
        }
    }

    private void tossFoodToUnit(LivingEntity unit, ItemStack stack) {
        if (!(this.villager.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        double startY = this.villager.getEyeY() - 0.3D;
        ItemEntity dropped = new ItemEntity(
            serverLevel,
            this.villager.getX(),
            startY,
            this.villager.getZ(),
            stack
        );

        Vec3 delta = new Vec3(
            unit.getX() - this.villager.getX(),
            (unit.getY(0.5D) - startY) + 0.35D,
            unit.getZ() - this.villager.getZ()
        );
        double horizDist = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        double speed = Math.min(0.36D, 0.18D + horizDist * 0.032D);
        Vec3 velocity = delta.normalize().scale(speed).add(0.0D, 0.14D, 0.0D);

        dropped.setDeltaMovement(velocity);
        dropped.setPickUpDelay(14);
        serverLevel.addFreshEntity(dropped);

        this.villager.playSound(SoundEvents.VILLAGER_YES, 0.85F, 1.1F);
        serverLevel.sendParticles(
            ParticleTypes.HAPPY_VILLAGER,
            this.villager.getX(),
            this.villager.getEyeY() + 0.2D,
            this.villager.getZ(),
            4,
            0.25D,
            0.2D,
            0.25D,
            0.02D
        );
    }
}
