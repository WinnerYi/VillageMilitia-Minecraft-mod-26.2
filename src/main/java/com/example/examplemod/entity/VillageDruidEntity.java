package com.example.examplemod.entity;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.ai.common.VillageBellRallyGoal;
import com.example.examplemod.ai.common.VillageGatherRestGoal;
import com.example.examplemod.ai.druid.DruidAreaPatrolGoal;
import com.example.examplemod.ai.druid.DruidCombatPositionGoal;
import com.example.examplemod.ai.druid.DruidEatFoodGoal;
import com.example.examplemod.ai.druid.DruidEmergencyEscapeGoal;
import com.example.examplemod.ai.druid.DruidFollowOwnerGoal;
import com.example.examplemod.ai.druid.DruidLookAtTargetGoal;
import com.example.examplemod.ai.druid.DruidPeacefulMagicGoal;
import com.example.examplemod.ai.druid.DruidPickupFoodGoal;
import com.example.examplemod.ai.druid.DruidProtectOwnerGoal;
import com.example.examplemod.ai.druid.DruidReturnToGuardGoal;
import com.example.examplemod.ai.druid.DruidSpellGoal;
import com.example.examplemod.ai.militia.MilitiaAttackTargetGoal;
import com.example.examplemod.menu.DruidCommandMenu;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.extensions.IMenuProviderExtension;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveThroughVillageGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;

public class VillageDruidEntity extends PathfinderMob implements VillageUnit {
    public static final int HIRE_COST_EMERALDS = 5;
    public static final int ELDER_REQUIRED_CASTS = 60;
    private static final double ELDER_BONUS_MAX_HEALTH = 8.0D;
    private static final Identifier ELDER_HEALTH_MODIFIER_ID = Identifier.fromNamespaceAndPath(
        ExampleMod.MODID,
        "elder_druid_health_bonus"
    );
    private static final ParticleOptions ELDER_EMERALD_DUST = new DustParticleOptions(0x38D98A, 0.72F);
    private static final ParticleOptions ELDER_AMETHYST_DUST = new DustParticleOptions(0xC084FC, 0.65F);
    private static final Set<String> VALID_BIOME_TYPES = Set.of(
        "plains", "desert", "jungle", "savanna", "snow", "swamp", "taiga"
    );

    public enum DruidMode {
        PATROL,
        GUARD,
        FOLLOW,
        IDLE
    }

    private static final EntityDataAccessor<Boolean> IS_CASTING =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> CAST_TICKS =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SPELL_TYPE =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> IS_CELEBRATING =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> BIOME_TYPE =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> MODE =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<EntityReference<LivingEntity>>> DATA_OWNER_REF =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.OPTIONAL_LIVING_ENTITY_REFERENCE);
    private static final EntityDataAccessor<Boolean> ALLOW_SUMMON =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> IS_EATING =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> EATING_OFFHAND =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> SPELL_CAST_COUNT =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> IS_ELDER =
        SynchedEntityData.defineId(VillageDruidEntity.class, EntityDataSerializers.BOOLEAN);

    private int emeraldDeposit = 0;
    private @Nullable BlockPos guardPos = null;
    private @Nullable BlockPos rallyPos = null;
    private int rallyTicks = 0;
    private int celebrateTicks = 0;
    private int celebrationJumpCooldown = 0;
    private int raidVictoryCelebrateCooldown = 0;
    private int heroCelebrateCooldown = 0;
    private int eatingAnimationTicks = 0;

    public VillageDruidEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.getNavigation().setCanOpenDoors(true);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(1, new DruidEmergencyEscapeGoal(this));
        this.goalSelector.addGoal(2, new DruidEatFoodGoal(this));
        this.goalSelector.addGoal(3, new DruidSpellGoal(this));
        this.goalSelector.addGoal(4, new DruidCombatPositionGoal(this));
        this.goalSelector.addGoal(4, new VillageBellRallyGoal<>(this, 0.72D));
        this.goalSelector.addGoal(5, new DruidLookAtTargetGoal(this));
        this.goalSelector.addGoal(5, new DruidReturnToGuardGoal(this, 0.55D));
        this.goalSelector.addGoal(5, new DruidFollowOwnerGoal(this, 0.72D, 9.0F, 3.5F));
        this.goalSelector.addGoal(5, new DruidPickupFoodGoal(this, 0.62D));
        this.goalSelector.addGoal(6, new DruidPeacefulMagicGoal(this));
        this.goalSelector.addGoal(6, new DruidAreaPatrolGoal(this, 0.55D));
        this.goalSelector.addGoal(7, new VillageGatherRestGoal<>(this, 0.50D));
        this.goalSelector.addGoal(7, new MoveThroughVillageGoal(this, 0.5D, false, 4, () -> true) {
            @Override
            public boolean canUse() {
                return DruidMode.IDLE.equals(VillageDruidEntity.this.getDruidMode()) && super.canUse();
            }
        });
        this.goalSelector.addGoal(8, new RandomStrollGoal(this, 0.55D) {
            @Override
            public boolean canUse() {
                return DruidMode.IDLE.equals(VillageDruidEntity.this.getDruidMode()) && super.canUse();
            }
        });
        this.goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(10, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new MilitiaAttackTargetGoal(this));
        this.targetSelector.addGoal(2, new DruidProtectOwnerGoal(this));
    }

    public boolean isCasting() {
        return this.entityData.get(IS_CASTING);
    }

    public void setCasting(boolean casting) {
        this.entityData.set(IS_CASTING, casting);
        if (!casting) {
            this.entityData.set(CAST_TICKS, 0);
        }
    }

    public void setCastTicks(int castTicks) {
        this.entityData.set(CAST_TICKS, castTicks);
    }

    public int getSpellType() {
        return this.entityData.get(SPELL_TYPE);
    }

    public void setSpellType(int spellType) {
        this.entityData.set(SPELL_TYPE, spellType);
    }

    public float getCastProgress(float partialTick) {
        return Math.min(1.0F, (this.entityData.get(CAST_TICKS) + partialTick) / (float) DruidSpellGoal.CAST_TIME);
    }

    public boolean isEatingFood() {
        return this.entityData.get(IS_EATING);
    }

    public boolean isEatingOffhand() {
        return this.entityData.get(EATING_OFFHAND);
    }

    public void setEatingFood(boolean eating, InteractionHand hand) {
        this.entityData.set(IS_EATING, eating);
        this.entityData.set(EATING_OFFHAND, hand == InteractionHand.OFF_HAND);
        if (!eating) {
            this.eatingAnimationTicks = 0;
        }
    }

    public int getEatingAnimationTicks() {
        return this.eatingAnimationTicks;
    }

    public int getSpellCastCount() {
        return this.entityData.get(SPELL_CAST_COUNT);
    }

    public static String formatCastCount(int casts) {
        return casts > 100 ? "100+" : String.valueOf(casts);
    }

    public boolean isElder() {
        return this.entityData.get(IS_ELDER);
    }

    public boolean canPromoteToElder() {
        return !this.isElder() && this.getSpellCastCount() >= ELDER_REQUIRED_CASTS;
    }

    public Component getTitleDisplayName() {
        return Component.translatable(
            this.isElder() ? "rank.village_militia.druid.elder" : "rank.village_militia.druid.regular"
        );
    }

    public void recordSpellCast() {
        if (this.level().isClientSide()) {
            return;
        }
        int newCount = this.getSpellCastCount() + 1;
        this.entityData.set(SPELL_CAST_COUNT, newCount);

        if (this.isElder() || newCount < ELDER_REQUIRED_CASTS) {
            return;
        }

        if (this.hasOwner()) {
            if (newCount == ELDER_REQUIRED_CASTS) {
                Player owner = this.getOwner();
                if (owner != null) {
                    owner.sendOverlayMessage(Component.translatable(
                        "message.village_militia.druid.elder_eligible",
                        ELDER_REQUIRED_CASTS
                    ));
                }
            }
        } else if (this.random.nextFloat() < 0.20F && this.level() instanceof ServerLevel serverLevel) {
            this.ascendToElder(serverLevel, null);
        }
    }

    public boolean promoteToElderFromGui(Player player) {
        if (this.level().isClientSide() || !this.isOwnedBy(player) || !this.canPromoteToElder()) {
            return false;
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            this.ascendToElder(serverLevel, player);
            return true;
        }
        return false;
    }

    private void ascendToElder(ServerLevel serverLevel, @Nullable Player promoter) {
        this.entityData.set(IS_ELDER, true);
        this.applyElderHealthBonus(true);

        serverLevel.playSound(
            null,
            this.getX(),
            this.getY(),
            this.getZ(),
            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
            SoundSource.NEUTRAL,
            0.85F,
            1.15F
        );
        serverLevel.playSound(
            null,
            this.getX(),
            this.getY(),
            this.getZ(),
            SoundEvents.AMETHYST_BLOCK_CHIME,
            SoundSource.NEUTRAL,
            1.0F,
            1.25F
        );
        serverLevel.sendParticles(
            ParticleTypes.TOTEM_OF_UNDYING,
            this.getX(),
            this.getY(0.65D),
            this.getZ(),
            28,
            0.45D,
            0.65D,
            0.45D,
            0.12D
        );
        serverLevel.sendParticles(
            ELDER_EMERALD_DUST,
            this.getX(),
            this.getY(0.7D),
            this.getZ(),
            20,
            0.55D,
            0.55D,
            0.55D,
            0.03D
        );
        serverLevel.sendParticles(
            ELDER_AMETHYST_DUST,
            this.getX(),
            this.getY(0.7D),
            this.getZ(),
            16,
            0.55D,
            0.55D,
            0.55D,
            0.03D
        );

        Player notifyTarget = promoter != null ? promoter : this.getOwner();
        if (notifyTarget != null) {
            notifyTarget.sendOverlayMessage(Component.translatable(
                "message.village_militia.druid.elder_promoted",
                formatCastCount(this.getSpellCastCount())
            ));
        }
    }

    private void applyElderHealthBonus(boolean healDifference) {
        AttributeInstance maxHealthAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealthAttr == null) {
            return;
        }
        double previousMax = maxHealthAttr.getValue();
        maxHealthAttr.removeModifier(ELDER_HEALTH_MODIFIER_ID);
        if (this.isElder()) {
            maxHealthAttr.addPermanentModifier(new AttributeModifier(
                ELDER_HEALTH_MODIFIER_ID,
                ELDER_BONUS_MAX_HEALTH,
                AttributeModifier.Operation.ADD_VALUE
            ));
        }
        double newMax = maxHealthAttr.getValue();
        if (healDifference && newMax > previousMax) {
            this.heal((float) (newMax - previousMax));
        } else if (this.getHealth() > newMax) {
            this.setHealth((float) newMax);
        }
    }

    public int getTotalFoodCount() {
        int total = 0;
        ItemStack main = this.getMainHandItem();
        if (!main.isEmpty() && main.has(DataComponents.FOOD)) {
            total += main.getCount();
        }
        ItemStack off = this.getOffhandItem();
        if (!off.isEmpty() && off.has(DataComponents.FOOD)) {
            total += off.getCount();
        }
        return total;
    }

    public boolean hasSpaceForFood() {
        ItemStack main = this.getMainHandItem();
        if (main.isEmpty() || (main.has(DataComponents.FOOD) && main.getCount() < main.getMaxStackSize())) {
            return true;
        }
        ItemStack off = this.getOffhandItem();
        return off.isEmpty() || (off.has(DataComponents.FOOD) && off.getCount() < off.getMaxStackSize());
    }

    private @Nullable EquipmentSlot findFoodTargetSlot(ItemStack stack) {
        if (!VillageMilitiaEntity.isSafeEdibleFood(stack)) {
            return null;
        }
        ItemStack main = this.getMainHandItem();
        if (!main.isEmpty()
            && ItemStack.isSameItemSameComponents(main, stack)
            && main.getCount() < main.getMaxStackSize()) {
            return EquipmentSlot.MAINHAND;
        }
        ItemStack off = this.getOffhandItem();
        if (!off.isEmpty()
            && ItemStack.isSameItemSameComponents(off, stack)
            && off.getCount() < off.getMaxStackSize()) {
            return EquipmentSlot.OFFHAND;
        }
        if (main.isEmpty()) {
            return EquipmentSlot.MAINHAND;
        }
        if (off.isEmpty()) {
            return EquipmentSlot.OFFHAND;
        }
        return null;
    }

    public boolean canAcceptFood(ItemStack stack) {
        return this.findFoodTargetSlot(stack) != null;
    }

    public int insertFood(ItemStack stack) {
        EquipmentSlot targetSlot = this.findFoodTargetSlot(stack);
        if (targetSlot == null) {
            return 0;
        }
        ItemStack current = this.getItemBySlot(targetSlot);
        int space = current.isEmpty()
            ? stack.getMaxStackSize()
            : current.getMaxStackSize() - current.getCount();
        int taken = Math.min(space, stack.getCount());
        if (taken <= 0) {
            return 0;
        }
        if (current.isEmpty()) {
            this.setItemSlot(targetSlot, stack.copyWithCount(taken));
        } else {
            current.grow(taken);
            this.setItemSlot(targetSlot, current);
        }
        return taken;
    }

    private void pickupNearbyFood() {
        java.util.List<net.minecraft.world.entity.item.ItemEntity> items = this.level().getEntitiesOfClass(
            net.minecraft.world.entity.item.ItemEntity.class,
            this.getBoundingBox().inflate(1.25D, 0.75D, 1.25D),
            item -> item.isAlive()
                && !item.hasPickUpDelay()
                && this.canAcceptFood(item.getItem())
        );
        for (net.minecraft.world.entity.item.ItemEntity itemEntity : items) {
            ItemStack groundStack = itemEntity.getItem();
            int taken = this.insertFood(groundStack);
            if (taken > 0) {
                this.take(itemEntity, taken);
                groundStack.shrink(taken);
                if (groundStack.isEmpty()) {
                    itemEntity.discard();
                } else {
                    itemEntity.setItem(groundStack);
                }
                this.playSound(SoundEvents.ITEM_PICKUP, 0.45F, 1.0F + this.random.nextFloat() * 0.25F);
            }
        }
    }

    @Override
    public boolean isCelebrating() {
        return this.entityData.get(IS_CELEBRATING);
    }

    public void setCelebrating(boolean celebrating) {
        this.entityData.set(IS_CELEBRATING, celebrating);
    }

    @Override
    public void triggerBellRally(BlockPos bellPos, int durationTicks) {
        this.rallyPos = bellPos.immutable();
        this.rallyTicks = Math.max(this.rallyTicks, durationTicks);
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                ParticleTypes.GLOW,
                this.getX(),
                this.getEyeY() + 0.3D,
                this.getZ(),
                8,
                0.35D,
                0.35D,
                0.35D,
                0.02D
            );
        }
    }

    @Override
    public @Nullable BlockPos getRallyPos() {
        return this.rallyPos;
    }

    @Override
    public int getRallyTicks() {
        return this.rallyTicks;
    }

    @Override
    public void clearBellRally() {
        this.rallyPos = null;
        this.rallyTicks = 0;
    }

    @Override
    public void triggerCelebration(int durationTicks, boolean launchFirework) {
        if (this.getTarget() != null && this.getTarget().isAlive()) {
            return;
        }
        boolean wasCelebrating = this.isCelebrating();
        this.setCelebrating(true);
        this.celebrateTicks = Math.max(this.celebrateTicks, durationTicks);
        if (!wasCelebrating) {
            this.playSound(SoundEvents.VILLAGER_CELEBRATE, 1.0F, 1.1F + this.random.nextFloat() * 0.15F);
        }
        if (launchFirework && this.level() instanceof ServerLevel serverLevel) {
            VillageMilitiaEntity.spawnCelebrationFirework(
                serverLevel,
                this.getX(),
                this.getEyeY() + 0.5D,
                this.getZ(),
                this.random
            );
        }
    }

    private boolean isHeroNearby() {
        Player nearestPlayer = this.level().getNearestPlayer(this, 4.0D);
        return nearestPlayer != null && nearestPlayer.hasEffect(MobEffects.HERO_OF_THE_VILLAGE);
    }

    @Override
    public void aiStep() {
        super.aiStep();

        if (this.level().isClientSide()) {
            if (this.isEatingFood()) {
                this.eatingAnimationTicks++;
            } else {
                this.eatingAnimationTicks = 0;
            }
        }

        if (!this.level().isClientSide()) {
            if (this.rallyTicks > 0) {
                this.rallyTicks--;
                if (this.rallyTicks <= 0) {
                    this.rallyPos = null;
                }
            }

            if (this.heroCelebrateCooldown > 0) {
                this.heroCelebrateCooldown--;
            }
            if (this.raidVictoryCelebrateCooldown > 0) {
                this.raidVictoryCelebrateCooldown--;
            }

            if (this.tickCount % 5 == 0) {
                this.pickupNearbyFood();
            }

            if (this.isCelebrating()) {
                if (this.getTarget() != null && this.getTarget().isAlive()) {
                    this.setCelebrating(false);
                    this.celebrateTicks = 0;
                } else {
                    this.celebrateTicks--;
                    if (this.celebrationJumpCooldown > 0) {
                        this.celebrationJumpCooldown--;
                    } else if (this.onGround()) {
                        this.getJumpControl().jump();
                        this.celebrationJumpCooldown = 18 + this.random.nextInt(12);
                    }
                    if (this.tickCount % 8 == 0 && this.level() instanceof ServerLevel serverLevel) {
                        serverLevel.sendParticles(
                            ParticleTypes.CHERRY_LEAVES,
                            this.getX(),
                            this.getEyeY() + 0.3D,
                            this.getZ(),
                            4,
                            0.35D,
                            0.25D,
                            0.35D,
                            0.02D
                        );
                    }
                    if (this.celebrateTicks <= 0) {
                        this.setCelebrating(false);
                    }
                }
            } else if (this.tickCount % 40 == 0 && (this.getTarget() == null || !this.getTarget().isAlive())) {
                if (this.raidVictoryCelebrateCooldown <= 0 && this.level() instanceof ServerLevel serverLevel) {
                    Raid raid = serverLevel.getRaidAt(this.blockPosition());
                    if (raid != null && raid.isVictory()) {
                        this.triggerCelebration(120, this.random.nextFloat() < 0.35F);
                        this.raidVictoryCelebrateCooldown = 400;
                    }
                }
                if (!this.isCelebrating() && this.heroCelebrateCooldown <= 0 && this.isHeroNearby()) {
                    this.triggerCelebration(65, false);
                    this.heroCelebrateCooldown = 200;
                }
            }
        }
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (VillageMilitiaEntity.isFriendlyEntity(target)) {
            return;
        }
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return;
        }
        super.setTarget(target);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayerSq) {
        return false;
    }
    @Override
    protected SoundEvent getAmbientSound() { return SoundEvents.VILLAGER_AMBIENT; }
    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) { return SoundEvents.VILLAGER_HURT; }
    @Override
    protected SoundEvent getDeathSound() { return SoundEvents.VILLAGER_DEATH; }

    @Override
    public void die(DamageSource source) {
        DruidSpellGoal.removeSummonedAllies(this);
        super.die(source);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel serverLevel, DamageSource damageSource, boolean hitByPlayer) {
        for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND }) {
            ItemStack itemStack = this.getItemBySlot(slot);
            if (!itemStack.isEmpty()) {
                this.spawnAtLocation(serverLevel, itemStack);
                this.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
        super.dropCustomDeathLoot(serverLevel, damageSource, hitByPlayer);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
         boolean wasHurt = super.hurtServer(level, source, amount);
        if (wasHurt) {
            if (source.getEntity() instanceof Player || source.getDirectEntity() instanceof Player) {
                level.sendParticles(
                    ParticleTypes.ANGRY_VILLAGER,
                    this.getX(), 
                    this.getEyeY() + 0.5D, 
                    this.getZ(),
                    5,                    
                    0.25D, 0.25D, 0.25D,  
                    0.02D                  
                );
            }
        }
        return wasHurt;
    }

    public String getBiomeType() {
        return this.entityData.get(BIOME_TYPE);
    }

    public void setBiomeType(String biomeType) {
        String normalized = biomeType != null && VALID_BIOME_TYPES.contains(biomeType) ? biomeType : "plains";
        this.entityData.set(BIOME_TYPE, normalized);
    }

    public void setBiomeFromHolder(Holder<Biome> biome) {
        String path = VillagerType.byBiome(biome).identifier().getPath();
        this.setBiomeType(path);
    }

    public DruidMode getDruidMode() {
        return DruidMode.values()[this.entityData.get(MODE)];
    }

    public void setDruidMode(DruidMode mode) {
        this.entityData.set(MODE, mode.ordinal());
        if (mode == DruidMode.GUARD) {
            this.guardPos = this.blockPosition();
        }
    }

    public BlockPos getGuardPos() {
        if (this.guardPos == null) {
            this.guardPos = this.blockPosition();
        }
        return this.guardPos;
    }

    public boolean isAllowSummon() {
        return this.entityData.get(ALLOW_SUMMON);
    }

    public void setAllowSummon(boolean allowSummon) {
        this.entityData.set(ALLOW_SUMMON, allowSummon);
        if (!allowSummon && !this.level().isClientSide()) {
            DruidSpellGoal.removeSummonedAllies(this);
        }
    }

    public void setOwner(@Nullable LivingEntity entity) {
        if (entity != null) {
            this.entityData.set(DATA_OWNER_REF, Optional.of(EntityReference.of(entity)));
        } else {
            this.entityData.set(DATA_OWNER_REF, Optional.empty());
        }
    }

    public boolean hasOwner() {
        return this.entityData.get(DATA_OWNER_REF).isPresent();
    }

    public boolean isOwnedBy(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        Optional<EntityReference<LivingEntity>> ownerRef = this.entityData.get(DATA_OWNER_REF);
        return ownerRef.isPresent() && ownerRef.get().matches(player);
    }

    public boolean canBeAccessedBy(@Nullable Player player) {
        return !this.hasOwner() || this.isOwnedBy(player);
    }

    public @Nullable Player getOwner() {
        Optional<EntityReference<LivingEntity>> ownerRef = this.entityData.get(DATA_OWNER_REF);
        if (ownerRef.isPresent()) {
            LivingEntity entity = ownerRef.get().getEntity(this.level(), LivingEntity.class);
            if (entity instanceof Player player) {
                return player;
            }
        }
        return null;
    }

    public static Component getModeDisplayName(DruidMode mode) {
        return switch (mode) {
            case IDLE -> Component.translatable("gui.village_militia.mode.idle");
            case GUARD -> Component.translatable("gui.village_militia.mode.guard");
            case FOLLOW -> Component.translatable("gui.village_militia.mode.follow");
            case PATROL -> Component.translatable("gui.village_militia.mode.patrol");
        };
    }

    private static int countEmeralds(Player player) {
        int total = 0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.is(Items.EMERALD)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static boolean consumeEmeralds(Player player, int amount) {
        if (player.getAbilities().instabuild) {
            return true;
        }
        if (countEmeralds(player) < amount) {
            return false;
        }
        int remaining = amount;
        var inv = player.getInventory();
        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.is(Items.EMERALD) && remaining > 0) {
            int take = Math.min(remaining, mainHand.getCount());
            mainHand.shrink(take);
            remaining -= take;
        }
        for (int i = 0; i < inv.getContainerSize() && remaining > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.is(Items.EMERALD)) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
        inv.setChanged();
        return remaining == 0;
    }

    public boolean hireFromPlayer(Player player) {
        if (this.level().isClientSide() || this.hasOwner()) {
            return false;
        }
        if (!consumeEmeralds(player, HIRE_COST_EMERALDS)) {
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.playSound(
                    null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F
                );
            }
            player.sendOverlayMessage(
                Component.translatable("message.village_militia.not_enough_emeralds", HIRE_COST_EMERALDS)
            );
            return false;
        }

        this.emeraldDeposit = player.getAbilities().instabuild ? 0 : HIRE_COST_EMERALDS;
        this.setOwner(player);
        this.setDruidMode(DruidMode.FOLLOW);
        this.clearBellRally();
        this.getNavigation().stop();

        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                this.getX(), this.getY() + 1.0D, this.getZ(),
                10, 0.35D, 0.5D, 0.35D, 0.03D
            );
            serverLevel.playSound(
                null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.1F
            );
        }
        player.sendOverlayMessage(
            Component.translatable("message.village_militia.druid.hired", HIRE_COST_EMERALDS)
        );
        return true;
    }

    public boolean dismissFromPlayer(Player player) {
        if (this.level().isClientSide() || !this.isOwnedBy(player)) {
            return false;
        }
        this.setOwner(null);
        this.setDruidMode(DruidMode.IDLE);
        this.clearBellRally();
        this.getNavigation().stop();

        int refundAmount = this.emeraldDeposit;
        this.emeraldDeposit = 0;

        if (this.level() instanceof ServerLevel serverLevel) {
            if (refundAmount > 0 && !player.getAbilities().instabuild) {
                ItemStack refund = new ItemStack(Items.EMERALD, refundAmount);
                if (!player.getInventory().add(refund)) {
                    this.spawnAtLocation(serverLevel, refund);
                }
                player.sendOverlayMessage(
                    Component.translatable("message.village_militia.druid.dismissed_refund", refundAmount)
                );
            } else {
                player.sendOverlayMessage(
                    Component.translatable("message.village_militia.druid.dismissed")
                );
            }
            serverLevel.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                this.getX(), this.getY() + 1.0D, this.getZ(),
                7, 0.3D, 0.45D, 0.3D, 0.02D
            );
            serverLevel.playSound(
                null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.95F, 0.95F
            );
        }
        return true;
    }

    public void applyModeFromGui(Player player, DruidMode nextMode) {
        if (this.level().isClientSide() || !this.isOwnedBy(player)) {
            return;
        }
        this.setDruidMode(nextMode);
        this.clearBellRally();
        this.getNavigation().stop();
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                this.getX(), this.getY() + 1.0D, this.getZ(),
                6, 0.3D, 0.45D, 0.3D, 0.02D
            );
            serverLevel.playSound(
                null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.9F, 1.05F
            );
        }
        player.sendOverlayMessage(
            Component.translatable("message.village_militia.druid.mode_changed", getModeDisplayName(nextMode))
        );
    }

    public void toggleAllowSummonFromGui(Player player) {
        if (this.level().isClientSide() || !this.isOwnedBy(player)) {
            return;
        }
        boolean next = !this.isAllowSummon();
        this.setAllowSummon(next);
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.playSound(
                null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.7F, next ? 1.2F : 0.8F
            );
        }
        player.sendOverlayMessage(Component.translatable(
            next ? "message.village_militia.druid.summon_enabled" : "message.village_militia.druid.summon_disabled"
        ));
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        ItemStack itemInHand = player.getItemInHand(hand);

        if (this.getTarget() != null && this.getTarget().isAlive()) {
            return InteractionResult.PASS;
        }

        if (hand == InteractionHand.MAIN_HAND
            && itemInHand.isEmpty()
            && player.getOffhandItem().isEmpty()
            && !player.isShiftKeyDown()) {
            if (!this.canBeAccessedBy(player)) {
                return InteractionResult.PASS;
            }
            if (this.level().isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            if (player instanceof ServerPlayer serverPlayer) {
                MenuProvider menuProvider = new MenuProvider() {
                    @Override
                    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(
                        int containerId,
                        net.minecraft.world.entity.player.Inventory playerInventory,
                        Player menuPlayer
                    ) {
                        return new DruidCommandMenu(containerId, playerInventory, VillageDruidEntity.this);
                    }

                    @Override
                    public Component getDisplayName() {
                        return Component.translatable("container.village_militia.druid_command");
                    }
                };
                class DruidMenuProvider implements MenuProvider, IMenuProviderExtension {
                    @Override
                    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(
                        int containerId,
                        net.minecraft.world.entity.player.Inventory playerInventory,
                        Player menuPlayer
                    ) {
                        return menuProvider.createMenu(containerId, playerInventory, menuPlayer);
                    }

                    @Override
                    public Component getDisplayName() {
                        return menuProvider.getDisplayName();
                    }

                    @Override
                    public void writeClientSideData(
                        net.minecraft.world.inventory.AbstractContainerMenu menu,
                        RegistryFriendlyByteBuf buffer
                    ) {
                        buffer.writeVarInt(VillageDruidEntity.this.getId());
                    }
                }
                serverPlayer.openMenu(new DruidMenuProvider());
                return InteractionResult.SUCCESS_SERVER;
            }
        }

        return super.interact(player, hand, location);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store("BiomeType", com.mojang.serialization.Codec.STRING, this.getBiomeType());
        output.store("DruidMode", com.mojang.serialization.Codec.INT, this.getDruidMode().ordinal());
        if (this.guardPos != null) {
            output.store("GuardPos", BlockPos.CODEC, this.guardPos);
        }
        Optional<EntityReference<LivingEntity>> ownerRef = this.entityData.get(DATA_OWNER_REF);
        if (ownerRef.isPresent()) {
            output.store("OwnerRef", EntityReference.codec(), ownerRef.get());
        }
        output.store("AllowSummon", com.mojang.serialization.Codec.BOOL, this.isAllowSummon());
        output.store("EmeraldDeposit", com.mojang.serialization.Codec.INT, this.emeraldDeposit);
        output.store("SpellCastCount", com.mojang.serialization.Codec.INT, this.getSpellCastCount());
        output.store("IsElder", com.mojang.serialization.Codec.BOOL, this.isElder());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        String savedBiome = input.read("BiomeType", com.mojang.serialization.Codec.STRING).orElse("plains");
        this.setBiomeType(savedBiome);

        int modeOrdinal = input.read("DruidMode", com.mojang.serialization.Codec.INT).orElse(DruidMode.IDLE.ordinal());
        if (modeOrdinal >= 0 && modeOrdinal < DruidMode.values().length) {
            this.setDruidMode(DruidMode.values()[modeOrdinal]);
        }

        input.read("GuardPos", BlockPos.CODEC).ifPresent(pos -> this.guardPos = pos);

        Optional<EntityReference<LivingEntity>> ownerRef = input.read("OwnerRef", EntityReference.codec());
        this.entityData.set(DATA_OWNER_REF, ownerRef);

        boolean allowSummon = input.read("AllowSummon", com.mojang.serialization.Codec.BOOL).orElse(true);
        this.entityData.set(ALLOW_SUMMON, allowSummon);

        this.emeraldDeposit = input.read("EmeraldDeposit", com.mojang.serialization.Codec.INT)
            .orElse(ownerRef.isPresent() ? HIRE_COST_EMERALDS : 0);

        int savedCasts = Math.max(0, input.read("SpellCastCount", com.mojang.serialization.Codec.INT).orElse(0));
        this.entityData.set(SPELL_CAST_COUNT, savedCasts);

        boolean savedElder = input.read("IsElder", com.mojang.serialization.Codec.BOOL).orElse(false);
        this.entityData.set(IS_ELDER, savedElder);
        this.applyElderHealthBonus(false);
    }

    @Override
    public SpawnGroupData finalizeSpawn(
        ServerLevelAccessor level,
        DifficultyInstance difficulty,
        EntitySpawnReason spawnReason,
        SpawnGroupData spawnData
    ) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, spawnReason, spawnData);
        this.setBiomeFromHolder(level.getBiome(this.blockPosition()));
        return result;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(IS_CASTING, false);
        builder.define(CAST_TICKS, 0);
        builder.define(SPELL_TYPE, 0);
        builder.define(IS_CELEBRATING, false);
        builder.define(BIOME_TYPE, "plains");
        builder.define(MODE, DruidMode.IDLE.ordinal());
        builder.define(DATA_OWNER_REF, Optional.empty());
        builder.define(ALLOW_SUMMON, true);
        builder.define(IS_EATING, false);
        builder.define(EATING_OFFHAND, false);
        builder.define(SPELL_CAST_COUNT, 0);
        builder.define(IS_ELDER, false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Pillager.createAttributes()
            .add(Attributes.MAX_HEALTH, 16.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.38D)
            .add(Attributes.FOLLOW_RANGE, 18.0D);
    }
}