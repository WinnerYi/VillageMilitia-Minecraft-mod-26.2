package com.example.examplemod.entity;

import javax.annotation.Nullable;
import com.example.examplemod.ai.militia.MilitiaBowRetreatGoal;
import com.example.examplemod.ai.militia.MilitiaReturnToGuardGoal;
import java.util.Optional;
import net.minecraft.world.entity.EntityReference;
import com.example.examplemod.ExampleMod;
import com.example.examplemod.ai.common.VillageBellRallyGoal;
import com.example.examplemod.ai.common.VillageGatherRestGoal;
import com.example.examplemod.ai.militia.MilitiaAreaPatrolGoal;
import com.example.examplemod.ai.militia.MilitiaAttackTargetGoal;
import com.example.examplemod.ai.militia.MilitiaEatFoodGoal;
import com.example.examplemod.ai.militia.MilitiaFollowCaptainGoal;
import com.example.examplemod.ai.militia.MilitiaPickupFoodGoal;
import com.example.examplemod.ai.militia.MilitiaSmithingMaintenanceGoal;
import com.example.examplemod.ai.militia.MilitiaSpearWithoutShieldGoal;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.level.biome.Biome;
import java.util.Set;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.animal.golem.SnowGolem;

import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.AbstractVillager;

import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.tags.ItemTags;

import com.example.examplemod.ai.militia.MilitiaFollowOwnerGoal;
import com.example.examplemod.ai.militia.MilitiaSwordAndShieldAttackGoal;
import com.example.examplemod.ai.militia.MilitiaCrossbowRetreatGoal;
import com.example.examplemod.ai.militia.MilitiaProtectOwnerGoal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import java.util.List;
import java.util.UUID;

import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import com.example.examplemod.menu.MilitiaEquipmentMenu;
import net.neoforged.neoforge.common.extensions.IMenuProviderExtension;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.MenuProvider;

public class VillageMilitiaEntity extends PathfinderMob implements CrossbowAttackMob, InventoryCarrier, VillageUnit {
    public static final int HIRE_COST_EMERALDS = 3;
    private static final Identifier RANK_HEALTH_MODIFIER_ID = Identifier.fromNamespaceAndPath(ExampleMod.MODID,
            "rank_health_bonus");
    private static final Set<String> VALID_BIOME_TYPES = Set.of(
            "plains", "desert", "jungle", "savanna", "snow", "swamp", "taiga");
    private static final int SHIELD_DISABLED_MIN_TICKS = 100;
    private static final ParticleOptions BLESSED_LEAVES = ColorParticleOption.create(
            ParticleTypes.TINTED_LEAVES,
            0.28F,
            0.82F,
            0.32F);
    private static final ParticleOptions CAPTAIN_GOLD_DUST = new DustParticleOptions(0xFFD700, 0.75F);
    private static final ParticleOptions CAPTAIN_BRIGHT_GOLD_DUST = new DustParticleOptions(0xFFF27A, 0.65F);
    private final SimpleContainer inventory = new SimpleContainer(5);
    private int emeraldDeposit = 0;
    private int celebrateTicks = 0;
    private int heroCelebrateCooldown = 0;
    private int raidVictoryCelebrateCooldown = 0;
    private int celebrationJumpCooldown = 0;
    private int blessedTicks = 0;
    private @Nullable BlockPos rallyPos = null;
    private int rallyTicks = 0;
    private int eatingAnimationTicks = 0;
    private @Nullable UUID followedCaptainUuid = null;
    private BlockPos guardPos = null;
    private boolean militiaSwinging;
    private int militiaSwingTime;
    private InteractionHand militiaSwingingArm;
    private int shieldDisabledTicks;

    public boolean isMilitiaSwinging() {
        return this.militiaSwinging;
    }

    public int getMilitiaSwingTime() {
        return this.militiaSwingTime;
    }

    public int getMilitiaSwingDuration() {
        return 6;
    }

    public boolean isShieldDisabled() {
        return this.shieldDisabledTicks > 0;
    }

    public enum MilitiaMode {
        PATROL,
        GUARD,
        FOLLOW,
        IDLE
    }

    public enum MilitiaRank {
        RECRUIT(0, 0.0D, "rank.village_militia.recruit"),
        SOLDIER(5, 2.0D, "rank.village_militia.soldier"),
        VETERAN(15, 4.0D, "rank.village_militia.veteran"),
        CAPTAIN(30, 6.0D, "rank.village_militia.captain");

        public final int requiredKills;
        public final double bonusMaxHealth;
        public final String translationKey;

        MilitiaRank(int requiredKills, double bonusMaxHealth, String translationKey) {
            this.requiredKills = requiredKills;
            this.bonusMaxHealth = bonusMaxHealth;
            this.translationKey = translationKey;
        }

        public static MilitiaRank fromKills(int kills, boolean captainPromoted) {
            if (captainPromoted && kills >= CAPTAIN.requiredKills) {
                return CAPTAIN;
            }
            if (kills >= VETERAN.requiredKills) {
                return VETERAN;
            }
            if (kills >= SOLDIER.requiredKills) {
                return SOLDIER;
            }
            return RECRUIT;
        }

        public Component getDisplayName() {
            return Component.translatable(this.translationKey);
        }
    }

    @Override
    protected void registerGoals() {
        // Priority 0: 基本生存
        this.goalSelector.addGoal(0, new FloatGoal(this));

        // Priority 1: 開門、戰場進食回復與目標選擇
        this.goalSelector.addGoal(1, new net.minecraft.world.entity.ai.goal.OpenDoorGoal(this, true));
        this.goalSelector.addGoal(1, new MilitiaEatFoodGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, VillageMilitiaEntity.class).setAlertOthers());
        this.targetSelector.addGoal(1, new MilitiaAttackTargetGoal(this));

        // Priority 2: 戰鬥相關走位與攻擊 AI + 緊急敲鐘集結
        this.goalSelector.addGoal(2, new MilitiaBowRetreatGoal(this));
        this.goalSelector.addGoal(2, new MilitiaCrossbowRetreatGoal(this));
        this.goalSelector.addGoal(2, new MilitiaSpearWithoutShieldGoal<>(this, 0.9, 1.0, 10.0F, 2.0F));
        this.goalSelector.addGoal(2, new MilitiaSwordAndShieldAttackGoal(this));
        this.goalSelector.addGoal(2, new VillageBellRallyGoal<>(this, 0.78D));

        this.targetSelector.addGoal(2, new MilitiaProtectOwnerGoal(this));
        this.goalSelector.addGoal(3, new MilitiaReturnToGuardGoal(this, 0.4D));
        this.goalSelector.addGoal(3, new MilitiaFollowOwnerGoal(this, 0.7D, 10.0F, 3.0F));
        this.goalSelector.addGoal(3, new MilitiaPickupFoodGoal(this, 0.62D));
        this.goalSelector.addGoal(4, new MilitiaSmithingMaintenanceGoal(this));
        this.goalSelector.addGoal(4, new VillageGatherRestGoal<>(this, 0.52D));
        this.goalSelector.addGoal(4, new MilitiaFollowCaptainGoal(this, 0.56D));
        this.goalSelector.addGoal(4, new MilitiaAreaPatrolGoal(this, 0.5D));
        this.goalSelector.addGoal(4, new MoveThroughVillageGoal(this, 0.5D, false, 4, () -> false) {
            @Override
            public boolean canUse() {
                return MilitiaMode.IDLE.equals(VillageMilitiaEntity.this.getMilitiaMode()) && super.canUse();
            }
        });

        this.goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 1.0D) {
            @Override
            public boolean canUse() {
                return MilitiaMode.IDLE.equals(VillageMilitiaEntity.this.getMilitiaMode()) && super.canUse();
            }
        });

        this.goalSelector.addGoal(5, new RandomStrollGoal(this, 0.5D) {
            @Override
            public boolean canUse() {
                return MilitiaMode.IDLE.equals(VillageMilitiaEntity.this.getMilitiaMode()) && super.canUse();
            }
        });

        // Priority 5: 閒置觀察
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 6.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));

    }

    private static final EntityDataAccessor<Boolean> IS_CHARGING_CROSSBOW = SynchedEntityData
            .defineId(VillageMilitiaEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(VillageMilitiaEntity.class,
            EntityDataSerializers.INT);

    private static final EntityDataAccessor<Boolean> IS_CELEBRATING = SynchedEntityData
            .defineId(VillageMilitiaEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Optional<EntityReference<LivingEntity>>> DATA_OWNER_REF = SynchedEntityData
            .defineId(VillageMilitiaEntity.class, EntityDataSerializers.OPTIONAL_LIVING_ENTITY_REFERENCE);

    private static final EntityDataAccessor<Boolean> ALLOW_MOUNTING = SynchedEntityData
            .defineId(VillageMilitiaEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Boolean> IS_EATING = SynchedEntityData.defineId(VillageMilitiaEntity.class,
            EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<ItemStack> EATING_ITEM = SynchedEntityData
            .defineId(VillageMilitiaEntity.class, EntityDataSerializers.ITEM_STACK);

    private static final EntityDataAccessor<Boolean> IS_BLESSED = SynchedEntityData.defineId(VillageMilitiaEntity.class,
            EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Integer> KILL_COUNT = SynchedEntityData.defineId(VillageMilitiaEntity.class,
            EntityDataSerializers.INT);

    private static final EntityDataAccessor<Boolean> IS_CAPTAIN = SynchedEntityData.defineId(VillageMilitiaEntity.class,
            EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<String> BIOME_TYPE = SynchedEntityData.defineId(VillageMilitiaEntity.class,
            EntityDataSerializers.STRING);

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(IS_CHARGING_CROSSBOW, false);
        builder.define(IS_CELEBRATING, false);
        builder.define(MODE, MilitiaMode.IDLE.ordinal());
        builder.define(DATA_OWNER_REF, Optional.empty());
        builder.define(ALLOW_MOUNTING, true);
        builder.define(IS_EATING, false);
        builder.define(EATING_ITEM, ItemStack.EMPTY);
        builder.define(IS_BLESSED, false);
        builder.define(KILL_COUNT, 0);
        builder.define(IS_CAPTAIN, false);
        builder.define(BIOME_TYPE, "plains");
    }

    public static String formatKillCount(int kills) {
        return kills > 100 ? "100+" : String.valueOf(Math.max(0, kills));
    }

    public int getKillCount() {
        return this.entityData.get(KILL_COUNT);
    }

    public boolean isCaptainPromoted() {
        return this.entityData.get(IS_CAPTAIN);
    }

    public boolean canPromoteToCaptain() {
        return !this.isCaptainPromoted() && this.getKillCount() >= MilitiaRank.CAPTAIN.requiredKills;
    }

    public MilitiaRank getRank() {
        return MilitiaRank.fromKills(this.getKillCount(), this.isCaptainPromoted());
    }

    public void setKillCount(int kills) {
        int safeKills = Math.max(0, kills);
        this.entityData.set(KILL_COUNT, safeKills);
        if (safeKills < MilitiaRank.CAPTAIN.requiredKills && this.isCaptainPromoted()) {
            this.entityData.set(IS_CAPTAIN, false);
        }
        this.applyRankAttributes();
    }

    public boolean promoteToCaptainFromGui(Player player) {
        if (this.level().isClientSide() || !this.isOwnedBy(player) || !this.canPromoteToCaptain()) {
            return false;
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            this.promoteToCaptain(serverLevel);
            return true;
        }
        return false;
    }

    private void promoteToCaptain(ServerLevel serverLevel) {
        this.entityData.set(IS_CAPTAIN, true);
        this.followedCaptainUuid = null;
        this.playRankUpEffects(serverLevel, MilitiaRank.CAPTAIN, this.getKillCount());
    }

    private void playRankUpEffects(ServerLevel serverLevel, MilitiaRank newRank, int kills) {
        this.applyRankAttributes();
        this.heal(4.0F);
        this.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.2F);
        serverLevel.sendParticles(
                ParticleTypes.TOTEM_OF_UNDYING,
                this.getX(),
                this.getEyeY() + 0.3D,
                this.getZ(),
                18,
                0.45D,
                0.55D,
                0.45D,
                0.15D);
        serverLevel.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                this.getX(),
                this.getY(0.7D),
                this.getZ(),
                10,
                0.4D,
                0.4D,
                0.4D,
                0.03D);
        Player owner = this.getOwner();
        if (owner != null && owner.distanceToSqr(this) <= 2304.0D) {
            owner.sendOverlayMessage(Component.translatable(
                    "message.village_militia.rank_up",
                    newRank.getDisplayName(),
                    formatKillCount(kills)));
        }
    }

    public void recordKill(ServerLevel serverLevel) {
        MilitiaRank previousRank = this.getRank();
        int nextKills = this.getKillCount() + 1;
        this.entityData.set(KILL_COUNT, nextKills);

        // 30 殺以上隊長晉升規則：
        // - 無主人：每次達標擊殺有機率（25%）自動晉升為隊長
        // - 有主人：不自動晉升，需由主人在裝備介面選擇是否晉升
        if (!this.isCaptainPromoted() && nextKills >= MilitiaRank.CAPTAIN.requiredKills) {
            if (!this.hasOwner()) {
                if (this.random.nextFloat() < 0.25F) {
                    this.promoteToCaptain(serverLevel);
                    return;
                }
            } else if (nextKills == MilitiaRank.CAPTAIN.requiredKills) {
                Player owner = this.getOwner();
                if (owner != null && owner.distanceToSqr(this) <= 2304.0D) {
                    this.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.85F, 1.25F);
                    owner.sendOverlayMessage(Component.translatable("message.village_militia.captain_eligible"));
                }
            }
        }

        MilitiaRank newRank = this.getRank();
        if (newRank != previousRank) {
            this.playRankUpEffects(serverLevel, newRank, nextKills);
        }
    }

    private void applyRankAttributes() {
        AttributeInstance maxHealthAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealthAttr == null) {
            return;
        }
        double bonus = this.getRank().bonusMaxHealth;
        if (bonus <= 0.0D) {
            maxHealthAttr.removeModifier(RANK_HEALTH_MODIFIER_ID);
        } else {
            maxHealthAttr.addOrReplacePermanentModifier(new AttributeModifier(
                    RANK_HEALTH_MODIFIER_ID,
                    bonus,
                    AttributeModifier.Operation.ADD_VALUE));
        }
    }

    public boolean isBannerBearer() {
        return this.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof BannerItem;
    }

    public @Nullable UUID getFollowedCaptainUuid() {
        return this.followedCaptainUuid;
    }

    public void setFollowedCaptainUuid(@Nullable UUID captainUuid) {
        this.followedCaptainUuid = captainUuid;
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

    public boolean isAllowMounting() {
        return this.entityData.get(ALLOW_MOUNTING);
    }

    public void setAllowMounting(boolean allowMounting) {
        this.entityData.set(ALLOW_MOUNTING, allowMounting);
        if (!allowMounting && this.isPassenger()
                && this.getVehicle() instanceof net.minecraft.world.entity.animal.equine.Horse) {
            this.stopRiding();
        }
    }

    public boolean isEatingFood() {
        return this.entityData.get(IS_EATING);
    }

    public void setEatingFood(boolean eating, ItemStack foodStack) {
        this.entityData.set(IS_EATING, eating);
        this.entityData.set(EATING_ITEM, eating ? foodStack.copyWithCount(1) : ItemStack.EMPTY);
        if (!eating) {
            this.eatingAnimationTicks = 0;
        }
    }

    public ItemStack getEatingFoodStack() {
        return this.entityData.get(EATING_ITEM);
    }

    public int getEatingAnimationTicks() {
        return this.eatingAnimationTicks;
    }

    public ItemStack getRationStack() {
        return this.inventory.getItem(0);
    }

    public void setRationStack(ItemStack stack) {
        this.inventory.setItem(0, stack);
    }

    public static boolean isSafeEdibleFood(ItemStack stack) {
        if (stack.isEmpty() || !stack.has(DataComponents.FOOD)) {
            return false;
        }
        // 避免撿起殭屍腐肉、蜘蛛眼、毒馬鈴薯、河豚或會隨機瞬移的歌萊果
        return !stack.is(Items.ROTTEN_FLESH)
                && !stack.is(Items.SPIDER_EYE)
                && !stack.is(Items.POISONOUS_POTATO)
                && !stack.is(Items.PUFFERFISH)
                && !stack.is(Items.CHORUS_FRUIT);
    }

    public boolean canAcceptFoodIntoRation(ItemStack stack) {
        if (!isSafeEdibleFood(stack)) {
            return false;
        }
        ItemStack current = this.getRationStack();
        if (current.isEmpty()) {
            return true;
        }
        return ItemStack.isSameItemSameComponents(current, stack)
                && current.getCount() < current.getMaxStackSize();
    }

    public int insertFoodIntoRation(ItemStack stack) {
        if (!this.canAcceptFoodIntoRation(stack)) {
            return 0;
        }
        ItemStack current = this.getRationStack();
        int space = current.isEmpty()
                ? stack.getMaxStackSize()
                : current.getMaxStackSize() - current.getCount();
        int taken = Math.min(space, stack.getCount());
        if (taken <= 0) {
            return 0;
        }
        if (current.isEmpty()) {
            this.setRationStack(stack.copyWithCount(taken));
        } else {
            current.grow(taken);
            this.setRationStack(current);
        }
        return taken;
    }

    private void pickupNearbyFood() {
        java.util.List<net.minecraft.world.entity.item.ItemEntity> items = this.level().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                this.getBoundingBox().inflate(1.25D, 0.75D, 1.25D),
                item -> item.isAlive()
                        && !item.hasPickUpDelay()
                        && this.canAcceptFoodIntoRation(item.getItem()));
        for (net.minecraft.world.entity.item.ItemEntity itemEntity : items) {
            ItemStack groundStack = itemEntity.getItem();
            int taken = this.insertFoodIntoRation(groundStack);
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

    public boolean isBlessed() {
        return this.entityData.get(IS_BLESSED);
    }

    public void applyDruidBlessing(int durationTicks) {
        this.blessedTicks = Math.max(this.blessedTicks, durationTicks);
        this.entityData.set(IS_BLESSED, true);
    }

    public boolean isVulnerableForDruidCover() {
        if (!this.isAlive()) {
            return false;
        }
        return this.isEatingFood()
                || this.isShieldDisabled()
                || this.getHealth() <= this.getMaxHealth() * 0.50F;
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
                    0.02D);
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
            this.playSound(SoundEvents.VILLAGER_CELEBRATE, 1.0F, 0.95F + this.random.nextFloat() * 0.2F);
        }
        if (launchFirework && this.level() instanceof ServerLevel serverLevel) {
            spawnCelebrationFirework(serverLevel, this.getX(), this.getEyeY() + 0.5D, this.getZ(), this.random);
        }
    }

    public static void spawnCelebrationFirework(
            ServerLevel serverLevel,
            double x,
            double y,
            double z,
            net.minecraft.util.RandomSource random) {
        ItemStack fireworkStack = new ItemStack(Items.FIREWORK_ROCKET);
        int[] palette = { 0x38D964, 0xFFD93D, 0x4DA6FF, 0xFF6B6B, 0xF8F9FA };
        int primary = palette[random.nextInt(palette.length)];
        int fade = palette[random.nextInt(palette.length)];
        FireworkExplosion explosion = new FireworkExplosion(
                random.nextBoolean() ? FireworkExplosion.Shape.STAR : FireworkExplosion.Shape.LARGE_BALL,
                IntList.of(primary),
                IntList.of(fade),
                true,
                true);
        fireworkStack.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(explosion)));
        FireworkRocketEntity rocket = new FireworkRocketEntity(serverLevel, x, y, z, fireworkStack);
        serverLevel.addFreshEntity(rocket);
    }

    public static Component getModeDisplayName(MilitiaMode mode) {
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
        // 優先從主手扣除，再扣背包其他格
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
        if (this.level().isClientSide()) {
            return false;
        }
        if (this.hasOwner()) {
            return false;
        }
        if (!consumeEmeralds(player, HIRE_COST_EMERALDS)) {
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.playSound(
                        null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
            }
            player.sendOverlayMessage(
                    Component.translatable("message.village_militia.not_enough_emeralds", HIRE_COST_EMERALDS));
            return false;
        }

        this.emeraldDeposit = player.getAbilities().instabuild ? 0 : HIRE_COST_EMERALDS;
        this.setOwner(player);
        this.setMilitiaMode(MilitiaMode.FOLLOW);
        this.clearBellRally();
        this.getNavigation().stop();

        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                    ParticleTypes.HAPPY_VILLAGER,
                    this.getX(), this.getY() + 1.0D, this.getZ(),
                    10, 0.35D, 0.5D, 0.35D, 0.03D);
            serverLevel.playSound(
                    null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.05F);
        }
        player.sendOverlayMessage(
                Component.translatable("message.village_militia.hired", HIRE_COST_EMERALDS));
        return true;
    }

    public boolean dismissFromPlayer(Player player) {
        if (this.level().isClientSide()) {
            return false;
        }
        if (!this.isOwnedBy(player)) {
            return false;
        }

        this.setOwner(null);
        this.setMilitiaMode(MilitiaMode.IDLE);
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
                        Component.translatable("message.village_militia.dismissed_refund", refundAmount));
            } else {
                player.sendOverlayMessage(
                        Component.translatable("message.village_militia.dismissed"));
            }
            serverLevel.sendParticles(
                    ParticleTypes.HAPPY_VILLAGER,
                    this.getX(), this.getY() + 1.0D, this.getZ(),
                    7, 0.3D, 0.45D, 0.3D, 0.02D);
            serverLevel.playSound(
                    null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.95F, 0.9F);
        }
        return true;
    }

    public void applyModeFromGui(Player player, MilitiaMode nextMode) {
        if (this.level().isClientSide()) {
            return;
        }
        if (!this.isOwnedBy(player)) {
            return;
        }
        this.setMilitiaMode(nextMode);
        this.clearBellRally();
        this.getNavigation().stop();
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                    ParticleTypes.HAPPY_VILLAGER,
                    this.getX(), this.getY() + 1.0D, this.getZ(),
                    6, 0.3D, 0.45D, 0.3D, 0.02D);
            serverLevel.playSound(
                    null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.9F, 1.0F);
        }
        player.sendOverlayMessage(
                Component.translatable("message.village_militia.mode_changed", getModeDisplayName(nextMode)));
    }

    public void toggleAllowMountingFromGui(Player player) {
        if (this.level().isClientSide()) {
            return;
        }
        if (!this.isOwnedBy(player)) {
            return;
        }
        boolean next = !this.isAllowMounting();
        this.setAllowMounting(next);
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.playSound(
                    null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.HORSE_SADDLE.value(), SoundSource.NEUTRAL, 0.7F, next ? 1.15F : 0.85F);
        }
        player.sendOverlayMessage(Component.translatable(
                next ? "message.village_militia.mount_enabled" : "message.village_militia.mount_disabled"));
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

    public MilitiaMode getMilitiaMode() {
        return MilitiaMode.values()[this.entityData.get(MODE)];
    }

    public void setMilitiaMode(MilitiaMode mode) {
        this.entityData.set(MODE, mode.ordinal());
        if (mode != MilitiaMode.IDLE) {
            this.followedCaptainUuid = null;
        }
        if (mode == MilitiaMode.GUARD) {
            // 切換成 GUARD 時，自動將當前位置設為守衛點
            this.guardPos = this.blockPosition();
        }
    }

    public BlockPos getGuardPos() {
        if (this.guardPos == null) {
            this.guardPos = this.blockPosition();
        }
        return this.guardPos;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);

        // 1. 儲存民兵模式 (使用 Codec.INT)
        output.store("MilitiaMode", com.mojang.serialization.Codec.INT, this.getMilitiaMode().ordinal());

        // 2. 儲存 Guard 座標 (使用 BlockPos.CODEC)
        if (this.guardPos != null) {
            output.store("GuardPos", net.minecraft.core.BlockPos.CODEC, this.guardPos);
        }

        Optional<EntityReference<LivingEntity>> ownerRef = this.entityData.get(DATA_OWNER_REF);
        if (ownerRef.isPresent()) {
            output.store("OwnerRef", EntityReference.codec(), ownerRef.get());
        }

        output.store("AllowMounting", com.mojang.serialization.Codec.BOOL, this.isAllowMounting());
        output.store("EmeraldDeposit", com.mojang.serialization.Codec.INT, this.emeraldDeposit);
        output.store("KillCount", com.mojang.serialization.Codec.INT, this.getKillCount());
        output.store("IsCaptain", com.mojang.serialization.Codec.BOOL, this.isCaptainPromoted());
        output.store("BiomeType", com.mojang.serialization.Codec.STRING, this.getBiomeType());

        ItemStack ration = this.getRationStack();
        if (!ration.isEmpty()) {
            output.store("RationItem", ItemStack.OPTIONAL_CODEC, ration);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        int modeOrdinal = input.read("MilitiaMode", com.mojang.serialization.Codec.INT)
                .orElse(MilitiaMode.IDLE.ordinal());
        if (modeOrdinal >= 0 && modeOrdinal < MilitiaMode.values().length) {
            this.setMilitiaMode(MilitiaMode.values()[modeOrdinal]);
        }

        input.read("GuardPos", net.minecraft.core.BlockPos.CODEC).ifPresent(pos -> {
            this.guardPos = pos;
        });

        Optional<EntityReference<LivingEntity>> ownerRef = input.read("OwnerRef", EntityReference.codec());
        this.entityData.set(DATA_OWNER_REF, ownerRef);

        boolean allowMounting = input.read("AllowMounting", com.mojang.serialization.Codec.BOOL).orElse(true);
        this.entityData.set(ALLOW_MOUNTING, allowMounting);

        this.emeraldDeposit = input.read("EmeraldDeposit", com.mojang.serialization.Codec.INT)
                .orElse(ownerRef.isPresent() ? HIRE_COST_EMERALDS : 0);

        int savedKills = input.read("KillCount", com.mojang.serialization.Codec.INT).orElse(0);
        boolean savedCaptain = input.read("IsCaptain", com.mojang.serialization.Codec.BOOL).orElse(false);
        this.entityData.set(IS_CAPTAIN, savedCaptain && savedKills >= MilitiaRank.CAPTAIN.requiredKills);
        this.setKillCount(savedKills);

        String savedBiome = input.read("BiomeType", com.mojang.serialization.Codec.STRING).orElse("plains");
        this.setBiomeType(savedBiome);

        ItemStack ration = input.read("RationItem", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
        this.setRationStack(ration);
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    public VillageMilitiaEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.getNavigation().setCanOpenDoors(true);
        this.getNavigation().setRequiredPathLength(48.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Pillager.createAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.5D)
                .add(Attributes.ATTACK_DAMAGE, 1.0D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    public boolean isHoldingBowAndCharging() {
        return this.isUsingItem() && this.getMainHandItem().getItem() instanceof net.minecraft.world.item.BowItem;
    }

    @Override
    public void performRangedAttack(LivingEntity target, float distanceFactor) {
        this.performCrossbowAttack(this, 1.6F);
    }

    public boolean isChargingCrossbow() {
        return this.entityData.get(IS_CHARGING_CROSSBOW);
    }

    @Override
    public void setChargingCrossbow(boolean isCharging) {
        this.entityData.set(IS_CHARGING_CROSSBOW, isCharging);
    }

    @Override
    public void onCrossbowAttackPerformed() {
        this.noActionTime = 0;
    }

    @Override
    public ItemStack getProjectile(ItemStack weapon) {
        if (weapon.getItem() instanceof net.minecraft.world.item.ProjectileWeaponItem) {
            return new ItemStack(net.minecraft.world.item.Items.ARROW);
        }

        return ItemStack.EMPTY;
    }

    @Override
    public SimpleContainer getInventory() {
        return this.inventory;
    }

    public boolean isCelebrating() {
        return this.entityData.get(IS_CELEBRATING);
    }

    public void setCelebrating(boolean celebrating) {
        this.entityData.set(IS_CELEBRATING, celebrating);
    }

    private boolean isHeroNearby() {
        Player nearestPlayer = this.level().getNearestPlayer(this, 3.0D);
        return nearestPlayer != null && nearestPlayer.hasEffect(MobEffects.HERO_OF_THE_VILLAGE);
    }

    public static boolean isFriendlyEntity(@javax.annotation.Nullable LivingEntity target) {
        return target != null
                && (target instanceof IronGolem
                        || target instanceof VillageDruidEntity
                        || target instanceof AbstractVillager
                        || target instanceof SnowGolem
                        || target instanceof VillageMilitiaEntity
                        || target instanceof Animal && !(target instanceof NeutralMob)
                        || target instanceof TamableAnimal tamable && tamable.isTame());
    }

    public boolean isFriendlyTarget(@javax.annotation.Nullable LivingEntity target) {
        return isFriendlyEntity(target);
    }

    @Override
    public void setTarget(@javax.annotation.Nullable net.minecraft.world.entity.LivingEntity target) {
        if (this.isFriendlyTarget(target)) {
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
    protected void populateDefaultEquipmentSlots(net.minecraft.util.RandomSource random,
            DifficultyInstance difficulty) {
        this.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
            EntitySpawnReason spawnReason, SpawnGroupData spawnData) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, spawnReason, spawnData);
        this.populateDefaultEquipmentSlots(level.getRandom(), difficulty);
        this.setBiomeFromHolder(level.getBiome(this.blockPosition()));

        return result;
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        return net.minecraft.sounds.SoundEvents.VILLAGER_AMBIENT;
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource damageSource) {
        return net.minecraft.sounds.SoundEvents.VILLAGER_HURT;
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getDeathSound() {
        return net.minecraft.sounds.SoundEvents.VILLAGER_DEATH;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        // 騎馬經過兩格高屋簷／樹葉等低矮方塊時，立刻安全下馬避免窒息傷害
        if (this.isPassenger() && source.is(DamageTypes.IN_WALL)) {
            if (this.getVehicle() instanceof net.minecraft.world.entity.Mob vehicle) {
                vehicle.getNavigation().stop();
            }
            this.stopRiding();
            return false;
        }

        boolean wasHurt = super.hurtServer(level, source, amount);

        // 如果成功造成傷害，且攻擊者是玩家（近戰或遠程）
        if (wasHurt) {
            if (source.getEntity() instanceof Player || source.getDirectEntity() instanceof Player) {
                level.sendParticles(
                        ParticleTypes.ANGRY_VILLAGER,
                        this.getX(),
                        this.getEyeY() + 0.5D,
                        this.getZ(),
                        5,
                        0.25D, 0.25D, 0.25D,
                        0.02D);
            }
        }

        return wasHurt;
    }

    @Override
    protected void blockUsingItem(
            ServerLevel level,
            LivingEntity attacker,
            DamageSource source,
            float damage,
            boolean fullyBlocked) {
        super.blockUsingItem(level, attacker, source, damage, fullyBlocked);

        ItemStack blockingItem = this.getItemBlockingWith();
        BlocksAttacks blocksAttacks = blockingItem != null
                ? blockingItem.get(DataComponents.BLOCKS_ATTACKS)
                : null;
        boolean isAxeAttack = attacker.getMainHandItem().is(ItemTags.AXES);
        boolean isRavagerAttack = attacker instanceof Ravager;
        float secondsToDisableBlocking = isRavagerAttack
                ? 5.0F
                : attacker.getSecondsToDisableBlocking();
        if ((isAxeAttack || isRavagerAttack)
                && secondsToDisableBlocking > 0.0F
                && blocksAttacks != null) {
            blocksAttacks.disable(level, this, secondsToDisableBlocking, blockingItem);
            this.shieldDisabledTicks = Math.max(
                    this.shieldDisabledTicks,
                    Math.max(
                            SHIELD_DISABLED_MIN_TICKS,
                            (int) Math.ceil(secondsToDisableBlocking * 20.0F)));
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        ItemStack itemInHand = player.getItemInHand(hand);

        // 戰鬥中不互動
        if (this.getTarget() != null && this.getTarget().isAlive()) {
            return InteractionResult.PASS;
        }

        if (hand == InteractionHand.MAIN_HAND && itemInHand.isEmpty() && player.getOffhandItem().isEmpty()
                && !player.isShiftKeyDown()) {
            if (!this.canBeAccessedBy(player)) {
                return InteractionResult.PASS;
            }
            if (this.level().isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            if (player instanceof ServerPlayer serverPlayer) {
                class MilitiaMenuProvider implements MenuProvider, IMenuProviderExtension {
                    @Override
                    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(
                            int containerId, net.minecraft.world.entity.player.Inventory playerInventory,
                            Player menuPlayer) {
                        return new MilitiaEquipmentMenu(containerId, playerInventory, VillageMilitiaEntity.this);
                    }

                    @Override
                    public Component getDisplayName() {
                        return Component.translatable("container.village_militia.equipment");
                    }

                    @Override
                    public void writeClientSideData(net.minecraft.world.inventory.AbstractContainerMenu menu,
                            RegistryFriendlyByteBuf buffer) {
                        buffer.writeVarInt(VillageMilitiaEntity.this.getId());
                    }
                }
                MenuProvider menuProvider = new MilitiaMenuProvider();
                serverPlayer.openMenu(menuProvider);
                return InteractionResult.SUCCESS_SERVER;
            }
        }

        return super.interact(player, hand, location);
    }

    private int lastHorseCheckTick = 0;

    @Override
    public void aiStep() {
        super.aiStep();
        /// important
        if (this.level().isClientSide()) {
            if (this.militiaSwinging) {
                this.militiaSwingTime++; // 強制讓 -1 變成 0, 1, 2, 3, 4, 5...

                // 原版揮手預設持續 6 個 tick
                if (this.militiaSwingTime >= this.getMilitiaSwingDuration()) {
                    this.militiaSwingTime = 0;
                    this.militiaSwinging = false;
                }
            }
            if (this.isEatingFood()) {
                this.eatingAnimationTicks++;
            } else {
                this.eatingAnimationTicks = 0;
            }
        }

        if (!this.level().isClientSide()) {

            // 1. 【原版收盾邏輯】如果 AI Goal 結束或失去目標，確保安全放下盾牌
            if (this.getTarget() == null
                    || this.getMainHandItem().getItem() instanceof net.minecraft.world.item.CrossbowItem) {
                if (this.isUsingItem() && this.getUsedItemHand() == net.minecraft.world.InteractionHand.OFF_HAND) {
                    this.stopUsingItem();
                }
            }
            if (this.shieldDisabledTicks > 0) {
                this.shieldDisabledTicks--;
            }

            // 緊急敲鐘集結計時
            if (this.rallyTicks > 0) {
                this.rallyTicks--;
                if (this.rallyTicks <= 0) {
                    this.rallyPos = null;
                }
            }

            // 德魯伊自然祝福光環演出
            if (this.blessedTicks > 0) {
                this.blessedTicks--;
                if (this.blessedTicks <= 0) {
                    this.entityData.set(IS_BLESSED, false);
                } else if (this.tickCount % 6 == 0 && this.level() instanceof ServerLevel serverLevel) {
                    double angle = this.tickCount * 0.35D;
                    serverLevel.sendParticles(
                            BLESSED_LEAVES,
                            this.getX() + Math.cos(angle) * 0.55D,
                            this.getY(0.5D),
                            this.getZ() + Math.sin(angle) * 0.55D,
                            2,
                            0.12D,
                            0.2D,
                            0.12D,
                            0.01D);
                }
            }

            // 隊長專屬金色粒子光環（頭頂環繞金塵＋星光，戰鬥時更耀眼）
            if (this.getRank() == MilitiaRank.CAPTAIN && this.level() instanceof ServerLevel serverLevel) {
                if (this.tickCount % 6 == 0) {
                    double angle = this.tickCount * 0.22D;
                    double radius = 0.52D;
                    double crownY = this.getEyeY() + 0.30D;
                    serverLevel.sendParticles(
                            CAPTAIN_GOLD_DUST,
                            this.getX() + Math.cos(angle) * radius,
                            crownY,
                            this.getZ() + Math.sin(angle) * radius,
                            1,
                            0.02D,
                            0.02D,
                            0.02D,
                            0.0D);
                    serverLevel.sendParticles(
                            CAPTAIN_BRIGHT_GOLD_DUST,
                            this.getX() - Math.cos(angle) * radius,
                            crownY,
                            this.getZ() - Math.sin(angle) * radius,
                            1,
                            0.02D,
                            0.02D,
                            0.02D,
                            0.0D);
                }

                if (this.getTarget() != null && this.getTarget().isAlive() && this.tickCount % 10 == 0) {
                    double bodyAngle = -this.tickCount * 0.30D;
                    serverLevel.sendParticles(
                            CAPTAIN_GOLD_DUST,
                            this.getX() + Math.cos(bodyAngle) * 0.65D,
                            this.getY(0.45D),
                            this.getZ() + Math.sin(bodyAngle) * 0.65D,
                            2,
                            0.08D,
                            0.12D,
                            0.08D,
                            0.01D);
                }
            }

            // 旗手隊長士氣光環：頭上插戰旗時鼓舞周圍 10 格友軍民兵
            if (this.tickCount % 40 == 0 && this.isBannerBearer() && this.level() instanceof ServerLevel serverLevel) {
                boolean captainCombat = this.getTarget() != null && this.getTarget().isAlive();
                boolean veteranBanner = this.getRank().ordinal() >= MilitiaRank.VETERAN.ordinal();
                java.util.List<VillageMilitiaEntity> squad = serverLevel.getEntitiesOfClass(
                        VillageMilitiaEntity.class,
                        this.getBoundingBox().inflate(10.0D),
                        LivingEntity::isAlive);
                boolean anyFighting = captainCombat;
                for (VillageMilitiaEntity ally : squad) {
                    if (ally.getTarget() != null && ally.getTarget().isAlive()) {
                        anyFighting = true;
                        ally.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0, true, false));
                        if (veteranBanner) {
                            ally.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 0, true, false));
                        }
                    }
                }
                if (anyFighting) {
                    serverLevel.sendParticles(
                            ParticleTypes.END_ROD,
                            this.getX(),
                            this.getEyeY() + 0.85D,
                            this.getZ(),
                            4,
                            0.3D,
                            0.2D,
                            0.3D,
                            0.02D);
                }
            }

            // 體力不足演出：戰鬥中低血量且未進食時冒出汗珠粒子
            if (this.getTarget() != null
                    && this.getTarget().isAlive()
                    && !this.isEatingFood()
                    && this.getHealth() <= this.getMaxHealth() * 0.35F
                    && this.tickCount % 14 == 0
                    && this.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(
                        ParticleTypes.FALLING_WATER,
                        this.getX(),
                        this.getEyeY() + 0.1D,
                        this.getZ(),
                        3,
                        0.22D,
                        0.12D,
                        0.22D,
                        0.01D);
            }

            // 【重裝戰馬騎乘與卸載邏輯】
            if (!this.isPassenger()) {
                // =================【 上馬邏輯 】=================
                if (this.isAllowMounting() && this.tickCount - this.lastHorseCheckTick >= 35) {
                    this.lastHorseCheckTick = this.tickCount;

                    net.minecraft.world.phys.AABB checkArea = this.getBoundingBox().inflate(2.0D);
                    java.util.List<net.minecraft.world.entity.animal.equine.Horse> nearbyHorses = this.level()
                            .getEntitiesOfClass(net.minecraft.world.entity.animal.equine.Horse.class, checkArea);

                    for (net.minecraft.world.entity.animal.equine.Horse horse : nearbyHorses) {

                        boolean hasSaddle = !horse.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.SADDLE)
                                .isEmpty();
                        boolean hasNoPassengers = horse.getPassengers().isEmpty();

                        if (horse.isAlive()
                                && hasNoPassengers
                                && hasSaddle
                                && !horse.isLeashed()
                                && VillageBellRallyGoal.hasHeadroom(this.level(), horse.blockPosition(), 3)) {
                            this.startRiding(horse);
                            break;
                        }
                    }
                }
            } else {
                // =================【 下馬邏輯 】=================

                if (this.getVehicle() instanceof net.minecraft.world.entity.animal.equine.Horse horse) {
                    if (!this.isAllowMounting()) {
                        this.stopRiding();
                    } else if (this.tickCount % 20 == 0 && !horse.isAlive()) {
                        this.stopRiding();
                    }
                }
            }

            // 3. 【非戰鬥緩慢回血】脫離戰鬥後才緩慢恢復體力，讓戰場進食更有存在感
            if (this.tickCount % 160 == 0 && this.getTarget() == null) {
                if (this.getHealth() < this.getMaxHealth()) {
                    this.heal(1.0F);
                }
            }

            // 4. 【撿起地面食物】每 5 ticks 檢查腳邊可食用的掉落食物收入糧食槽
            if (this.tickCount % 5 == 0) {
                this.pickupNearbyFood();
            }

            // 5. 【原版逃生邏輯】每 20 ticks 在水或岩漿中尋找陸地導航
            if (this.tickCount % 20 == 0 && (this.isInWater() || this.isInLava()) && this.getTarget() == null
                    && this.getNavigation().isDone()) {
                net.minecraft.world.phys.Vec3 landPos = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(this,
                        10, 7);

                if (landPos != null) {
                    // 如果在岩漿裡，逃命速度加成到 1.5D！在水裡則維持 1.0D
                    double speed = this.isInLava() ? 1.4D : 1.0D;
                    this.getNavigation().moveTo(landPos.x, landPos.y, landPos.z, speed);
                }
            }

        }
    }

    @Override
    public void rideTick() {
        super.rideTick();
        if (this.getVehicle() instanceof net.minecraft.world.entity.animal.equine.Horse) {
            this.setPos(this.getX(), this.getY() - 0.60D, this.getZ());
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 4) {
            if (this.level().isClientSide()) {

                this.stopUsingItem();
                this.swing(
                        net.minecraft.world.InteractionHand.MAIN_HAND,
                        net.minecraft.world.item.component.SwingAnimation.DEFAULT);
                this.militiaSwinging = true;
                this.militiaSwingTime = 0;
                this.militiaSwingingArm = net.minecraft.world.InteractionHand.MAIN_HAND;
            }
        } else if (id == 5) {
            if (this.level().isClientSide()) {
                this.stopUsingItem();
                this.militiaSwinging = true;
                this.militiaSwingTime = -1;
                this.militiaSwingingArm = net.minecraft.world.InteractionHand.OFF_HAND;
            }
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public void tick() {
        super.tick();

        if (!this.level().isClientSide()) {

            if (this.getMainHandItem().getItem() instanceof net.minecraft.world.item.CrossbowItem) {

                if (this.isUsingItem()) {

                    if (this.getPose() != net.minecraft.world.entity.Pose.CROUCHING) {
                        this.setPose(net.minecraft.world.entity.Pose.CROUCHING);
                        this.setShiftKeyDown(true);
                    }
                } else {
                    if (this.getPose() == net.minecraft.world.entity.Pose.CROUCHING) {
                        this.setPose(net.minecraft.world.entity.Pose.STANDING);
                        this.setShiftKeyDown(false);
                    }
                }
            } else {
                if (this.isShiftKeyDown()) {
                    this.setPose(net.minecraft.world.entity.Pose.STANDING);
                    this.setShiftKeyDown(false);
                }
            }
        }

        if (!this.level().isClientSide()) {
            if (this.heroCelebrateCooldown > 0) {
                this.heroCelebrateCooldown--;
            }
            if (this.raidVictoryCelebrateCooldown > 0) {
                this.raidVictoryCelebrateCooldown--;
            }

            if (isCelebrating()) {
                if (this.getTarget() != null && this.getTarget().isAlive()) {
                    setCelebrating(false);
                    this.celebrateTicks = 0;
                } else {
                    this.celebrateTicks--;
                    if (this.celebrationJumpCooldown > 0) {
                        this.celebrationJumpCooldown--;
                    } else if (this.onGround() && !this.isPassenger()) {
                        this.getJumpControl().jump();
                        this.celebrationJumpCooldown = 16 + this.random.nextInt(10);
                    }
                    if (this.tickCount % 10 == 0 && this.level() instanceof ServerLevel serverLevel) {
                        serverLevel.sendParticles(
                                ParticleTypes.HAPPY_VILLAGER,
                                this.getX(),
                                this.getEyeY() + 0.35D,
                                this.getZ(),
                                3,
                                0.3D,
                                0.25D,
                                0.3D,
                                0.02D);
                    }
                    if (this.celebrateTicks <= 0) {
                        setCelebrating(false);
                    }
                }
            } else if (this.tickCount % 40 == 0 && (this.getTarget() == null || !this.getTarget().isAlive())) {
                if (this.raidVictoryCelebrateCooldown <= 0 && this.level() instanceof ServerLevel serverLevel) {
                    Raid raid = serverLevel.getRaidAt(this.blockPosition());
                    if (raid != null && raid.isVictory()) {
                        this.triggerCelebration(120, this.random.nextFloat() < 0.45F);
                        this.raidVictoryCelebrateCooldown = 400;
                    }
                }
                if (!isCelebrating() && this.heroCelebrateCooldown <= 0 && isHeroNearby()) {
                    this.triggerCelebration(65, false);
                    this.heroCelebrateCooldown = 200;
                }
            }
        }

    }

    @Override
    protected void dropCustomDeathLoot(net.minecraft.server.level.ServerLevel serverLevel,
            net.minecraft.world.damagesource.DamageSource damageSource, boolean hitByPlayer) {
        super.dropCustomDeathLoot(serverLevel, damageSource, hitByPlayer);

        // 遍歷所有裝備欄位，並無條件 100% 噴在地上
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack itemStack = this.getItemBySlot(slot);
            if (!itemStack.isEmpty()) {
                this.spawnAtLocation(serverLevel, itemStack);
                this.setItemSlot(slot, ItemStack.EMPTY);
            }
        }

        // 同時掉落背包（糧食槽等）中的物品
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack stack = this.inventory.getItem(i);
            if (!stack.isEmpty()) {
                this.spawnAtLocation(serverLevel, stack);
                this.inventory.setItem(i, ItemStack.EMPTY);
            }
        }
    }

}
