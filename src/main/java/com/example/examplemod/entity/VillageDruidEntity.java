package com.example.examplemod.entity;

import com.example.examplemod.ai.common.VillageBellRallyGoal;
import com.example.examplemod.ai.common.VillageGatherRestGoal;
import com.example.examplemod.ai.druid.DruidCombatPositionGoal;
import com.example.examplemod.ai.druid.DruidEmergencyEscapeGoal;
import com.example.examplemod.ai.druid.DruidLookAtTargetGoal;
import com.example.examplemod.ai.druid.DruidPeacefulMagicGoal;
import com.example.examplemod.ai.druid.DruidSpellGoal;
import com.example.examplemod.ai.militia.MilitiaAttackTargetGoal;

import javax.annotation.Nullable;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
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
    private static final Set<String> VALID_BIOME_TYPES = Set.of(
        "plains", "desert", "jungle", "savanna", "snow", "swamp", "taiga"
    );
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

    private @Nullable BlockPos rallyPos = null;
    private int rallyTicks = 0;
    private int celebrateTicks = 0;
    private int celebrationJumpCooldown = 0;
    private int raidVictoryCelebrateCooldown = 0;
    private int heroCelebrateCooldown = 0;

    public VillageDruidEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.getNavigation().setCanOpenDoors(true);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(1, new DruidEmergencyEscapeGoal(this));
        this.goalSelector.addGoal(1, new DruidSpellGoal(this));
        this.goalSelector.addGoal(2, new DruidCombatPositionGoal(this));
        this.goalSelector.addGoal(2, new VillageBellRallyGoal<>(this, 0.72D));
        this.goalSelector.addGoal(3, new DruidLookAtTargetGoal(this));
        this.goalSelector.addGoal(4, new DruidPeacefulMagicGoal(this));
        this.goalSelector.addGoal(5, new VillageGatherRestGoal<>(this, 0.50D));
        this.goalSelector.addGoal(5, new MoveThroughVillageGoal(this, 0.5D, false, 4, () -> true));
        this.goalSelector.addGoal(6, new RandomStrollGoal(this, 0.55D));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new MilitiaAttackTargetGoal(this));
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

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store("BiomeType", com.mojang.serialization.Codec.STRING, this.getBiomeType());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        String savedBiome = input.read("BiomeType", com.mojang.serialization.Codec.STRING).orElse("plains");
        this.setBiomeType(savedBiome);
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
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Pillager.createAttributes()
            .add(Attributes.MAX_HEALTH, 16.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.38D)
            .add(Attributes.FOLLOW_RANGE, 18.0D);
    }
}