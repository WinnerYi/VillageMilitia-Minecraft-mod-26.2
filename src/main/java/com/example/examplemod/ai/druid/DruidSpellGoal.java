package com.example.examplemod.ai.druid;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.entity.VillageDruidEntity;
import com.example.examplemod.entity.VillageMilitiaEntity;

import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class DruidSpellGoal extends Goal {
    public static final int CAST_TIME = 25;
    private static final String SUMMON_TAG_PREFIX = "village_druid_summon_";
    private static final String IDLE_TAG_SUFFIX = "_idle";
    private static final float SELF_HEAL_THRESHOLD = 0.35F;
    private static final float COMBAT_HEAL_THRESHOLD = 0.30F;
    private static final float IDLE_HEAL_THRESHOLD = 0.75F;
    private static final double CLOSE_TARGET_RANGE = 6.0D;
    private static final double MAX_RANGE = 14.0D;
    private static final double CASTING_MOVE_SPEED = 0.24D;
    private static final int WOLF_COUNT = 2;
    private static final double SUMMON_RANGE = 32.0D;
    private static final int SUMMON_COOLDOWN_MIN = 800;
    private static final int SUMMON_COOLDOWN_MAX = 1000;
    private static final int NO_TARGET_DISMISS_DELAY = 100;
    private static final int IDLE_COMPANION_MIN_LIFETIME = 600;
    private static final int IDLE_COMPANION_DISMISS_CHANCE = 200;
    private static final int IDLE_COMPANION_SUMMON_CHANCE = 80;
    private static final ParticleOptions JUNGLE_LEAVES = ColorParticleOption.create(
        ParticleTypes.TINTED_LEAVES,
        0.25F,
        0.65F,
        0.20F
    );

    private final VillageDruidEntity druid;
    private int castTicks;
    private int cooldownTicks;
    private int summonCooldownTicks;
    private int blessingCooldownTicks;
    private int noTargetTicks;
    private int idleCompanionTicks;
    private boolean isCoverBinding;
    private LivingEntity spellTarget;
    private SpellType spellType;

    private enum SpellType {
        THORN_BINDING,
        NATURE_BURST,
        ARCANE_RAY,
        POISON_BLOOM,
        HEALING_LIGHT,
        NATURE_SUMMON,
        NATURE_BLESSING
    }

    public DruidSpellGoal(VillageDruidEntity druid) {
        this.druid = druid;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity currentTarget = this.druid.getTarget();
        this.updateIdleCompanion(currentTarget != null && currentTarget.isAlive());
        if (currentTarget == null || !currentTarget.isAlive()) {
            this.noTargetTicks++;
            if (this.noTargetTicks >= NO_TARGET_DISMISS_DELAY) {
                this.removeSummonedAllies();
            }
        } else {
            this.noTargetTicks = 0;
        }

        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
        }
        if (this.summonCooldownTicks > 0) {
            this.summonCooldownTicks--;
        }
        if (this.blessingCooldownTicks > 0) {
            this.blessingCooldownTicks--;
        }

        if (this.cooldownTicks > 0) {
            return false;
        }
        this.isCoverBinding = false;

        LivingEntity target = this.druid.getTarget();
        if (target != null
            && target.isAlive()
            && this.druid.isAllowSummon()
            && this.summonCooldownTicks <= 0
            && this.countSummonedAllies() == 0
            && this.druid.distanceTo(target) <= MAX_RANGE
            && this.druid.hasLineOfSight(target)) {
            this.spellTarget = target;
            this.spellType = SpellType.NATURE_SUMMON;
            return true;
        }

        if (this.druid.getHealth() <= this.druid.getMaxHealth() * SELF_HEAL_THRESHOLD) {
            this.spellTarget = this.druid;
            this.spellType = SpellType.HEALING_LIGHT;
            return true;
        }

        if (target != null && target.isAlive()) {
            LivingEntity criticalAlly = this.findInjuredAlly(COMBAT_HEAL_THRESHOLD);
            if (criticalAlly != null) {
                this.spellTarget = criticalAlly;
                this.spellType = SpellType.HEALING_LIGHT;
                return true;
            }

            // 默契連動 A：優先束縛追擊殘血/進食/破盾民兵的敵人，掩護隊友撤退
            LivingEntity coverThreat = this.findEnemyThreateningVulnerableMilitia();
            if (coverThreat != null) {
                this.spellTarget = coverThreat;
                this.spellType = SpellType.THORN_BINDING;
                this.isCoverBinding = true;
                return true;
            }

            // 默契連動 B：幫前線激戰中的民兵施加「自然祝福」
            if (this.blessingCooldownTicks <= 0) {
                VillageMilitiaEntity frontlineMilitia = this.findCombatMilitiaForBlessing();
                if (frontlineMilitia != null) {
                    this.spellTarget = frontlineMilitia;
                    this.spellType = SpellType.NATURE_BLESSING;
                    return true;
                }
            }
        }

        if (target == null || !target.isAlive()) {
            LivingEntity injuredAlly = this.findInjuredAlly(IDLE_HEAL_THRESHOLD);
            if (injuredAlly != null) {
                this.spellTarget = injuredAlly;
                this.spellType = SpellType.HEALING_LIGHT;
                return true;
            }
            return false;
        }

        double distance = this.druid.distanceTo(target);
        if (distance <= CLOSE_TARGET_RANGE && this.druid.hasLineOfSight(target)) {
            this.spellTarget = target;
            this.spellType = SpellType.NATURE_BURST;
            return true;
        }

        if (distance <= MAX_RANGE && this.druid.hasLineOfSight(target)) {
            this.spellTarget = target;
            int attackType = ThreadLocalRandom.current().nextInt(4);
            this.spellType = switch (attackType) {
                case 0 -> SpellType.THORN_BINDING;
                case 1 -> SpellType.NATURE_BURST;
                case 2 -> SpellType.ARCANE_RAY;
                default -> SpellType.POISON_BLOOM;
            };
            return true;
        }

        return false;
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = this.spellTarget;
        if (this.spellType == SpellType.HEALING_LIGHT && target == this.druid) {
            return this.castTicks < CAST_TIME && this.cooldownTicks <= 0;
        }

        return target != null
            && target.isAlive()
            && this.castTicks < CAST_TIME
            && this.cooldownTicks <= 0
            && this.druid.distanceTo(target) <= MAX_RANGE
            && this.druid.hasLineOfSight(target);
    }

    @Override
    public void start() {
        this.castTicks = 0;
        this.druid.setSpellType(this.spellType.ordinal());
        this.druid.setCasting(true);
    }

    @Override
    public void tick() {
        LivingEntity target = this.spellTarget;
        if (target == null) {
            return;
        }

        this.druid.getLookControl().setLookAt(target, 30.0F, 30.0F);
        this.updateCastingMovement(target);
        this.castTicks++;
        this.druid.setCastTicks(this.castTicks);
        this.sendCastingCircle();
        

        if (this.druid.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                this.getCastingParticles(),
                this.druid.getX(),
                this.druid.getEyeY(),
                this.druid.getZ(),
                this.spellType == SpellType.NATURE_SUMMON ? 8 : 2,
                0.45D,
                0.7D,
                0.45D,
                0.02D
            );
        }

        if (this.castTicks >= CAST_TIME) {
            this.castSpell(target);
            if (this.spellType == SpellType.NATURE_SUMMON) {
                this.summonCooldownTicks = ThreadLocalRandom.current().nextInt(
                    SUMMON_COOLDOWN_MIN,
                    SUMMON_COOLDOWN_MAX + 1
                );
                this.cooldownTicks = 20;
            } else if (this.spellType == SpellType.NATURE_BLESSING) {
                this.blessingCooldownTicks = ThreadLocalRandom.current().nextInt(180, 260);
                this.cooldownTicks = 24;
            } else {
                this.cooldownTicks = this.getCooldownTicks();
            }
        }
    }

    @Override
    public void stop() {
        this.castTicks = 0;
        this.druid.setCasting(false);
        this.druid.setSpellType(0);
        this.druid.getNavigation().stop();
        this.spellTarget = null;
        this.spellType = null;
        this.isCoverBinding = false;
    }

    private void castSpell(LivingEntity target) {
        this.druid.recordSpellCast();

        if (this.spellType == SpellType.NATURE_SUMMON) {
            this.summonNatureAllies(target);
            return;
        }

        if (this.spellType == SpellType.NATURE_BLESSING) {
            this.castNatureBlessing(target);
            return;
        }

        if (this.spellType == SpellType.HEALING_LIGHT) {
            this.castHealingLight(target);
            return;
        }

        if (!(this.druid.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        if (this.spellType == SpellType.THORN_BINDING) {
            target.hurtServer(serverLevel, this.druid.damageSources().indirectMagic(this.druid, this.druid), 4.0F);
            int slowDuration = this.isCoverBinding ? 140 : 120;
            int slowAmplifier = this.isCoverBinding ? 2 : 1;
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, slowDuration, slowAmplifier));
            if (this.isCoverBinding) {
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
            }
            this.druid.playSound(SoundEvents.EVOKER_FANGS_ATTACK, 1.0F, 1.15F);
            this.sendThornSpiral(serverLevel, target);
            this.sendParticles(target, ParticleTypes.CRIT, 18);
            this.sendParticles(target, ParticleTypes.FALLING_SPORE_BLOSSOM, 12);
            return;
        }

        if (this.spellType == SpellType.ARCANE_RAY) {
            target.hurtServer(serverLevel, this.druid.damageSources().indirectMagic(this.druid, this.druid), 6.0F);
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
            this.druid.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2F, 1.4F);
            this.sendParticleBeam(target, ParticleTypes.END_ROD, 24);
            this.sendParticles(target, ParticleTypes.END_ROD, 18);
            this.sendParticles(target, ParticleTypes.ENCHANTED_HIT, 10);
            return;
        }

        if (this.spellType == SpellType.POISON_BLOOM) {
            target.hurtServer(serverLevel, this.druid.damageSources().indirectMagic(this.druid, this.druid), 2.0F);
            target.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0));
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 1));
            this.druid.playSound(
                SoundEvents.SPORE_BLOSSOM.stepSound().map(net.minecraft.core.Holder::value).orElse(SoundEvents.WITCH_THROW),
                1.0F,
                0.7F
            );
            this.sendParticles(target, ParticleTypes.CRIMSON_SPORE, 20);
            this.sendParticles(target, ParticleTypes.POOF, 8);
            return;
        }

        target.hurtServer(serverLevel, this.druid.damageSources().indirectMagic(this.druid, this.druid), 3.0F);
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));

        Vec3 knockbackDirection = target.position().subtract(this.druid.position()).normalize();
        target.push(knockbackDirection.x * 1.15D, 0.28D, knockbackDirection.z * 1.15D);
        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 1));
        this.druid.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.2F, 0.75F);
        this.damageNearbyEnemies(serverLevel, target);
        this.sendParticles(target, ParticleTypes.EXPLOSION_EMITTER, 1);
        this.sendParticles(target, ParticleTypes.EXPLOSION, 4);
        this.sendParticles(target, ParticleTypes.ENCHANTED_HIT, 16);
    }

    private void castHealingLight(LivingEntity primaryTarget) {
        boolean isElder = this.druid.isElder();
        primaryTarget.heal(isElder ? 6.0F : 5.0F);
        primaryTarget.addEffect(new MobEffectInstance(MobEffects.REGENERATION, isElder ? 100 : 80, 0));
        this.druid.playSound(SoundEvents.PLAYER_LEVELUP, 0.8F, 1.35F);
        if (primaryTarget != this.druid) {
            this.sendParticleBeam(primaryTarget, ParticleTypes.CHERRY_LEAVES, 16);
        }
        this.sendParticles(primaryTarget, ParticleTypes.HEART, 10);
        this.sendParticles(primaryTarget, ParticleTypes.CHERRY_LEAVES, 10);

        if (!isElder) {
            return;
        }

        // 長老升級：治療之光額外波及附近至多 2 名受傷友軍
        net.minecraft.world.entity.player.Player owner = this.druid.getOwner();
        AABB splashArea = primaryTarget.getBoundingBox().inflate(5.0D);
        List<LivingEntity> splashAllies = this.druid.level().getEntitiesOfClass(
            LivingEntity.class,
            splashArea,
            entity -> entity != primaryTarget
                && entity.isAlive()
                && entity.getHealth() < entity.getMaxHealth()
                && (entity instanceof VillageDruidEntity
                    || entity instanceof VillageMilitiaEntity
                    || entity instanceof AbstractVillager
                    || entity instanceof IronGolem
                    || (owner != null && entity == owner && !owner.isSpectator()))
        );
        splashAllies.sort((first, second) -> Float.compare(
            first.getHealth() / first.getMaxHealth(),
            second.getHealth() / second.getMaxHealth()
        ));
        int extraHealed = 0;
        for (LivingEntity ally : splashAllies) {
            if (extraHealed >= 2) {
                break;
            }
            ally.heal(4.0F);
            ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0));
            this.sendParticles(ally, ParticleTypes.HEART, 6);
            this.sendParticles(ally, ParticleTypes.CHERRY_LEAVES, 8);
            extraHealed++;
        }
    }

    private void castNatureBlessing(LivingEntity primaryTarget) {
        boolean isElder = this.druid.isElder();
        AABB splashArea = primaryTarget.getBoundingBox().inflate(isElder ? 6.5D : 4.5D);
        List<VillageMilitiaEntity> militias = this.druid.level().getEntitiesOfClass(
            VillageMilitiaEntity.class,
            splashArea,
            LivingEntity::isAlive
        );
        if (primaryTarget instanceof VillageMilitiaEntity primaryMilitia && !militias.contains(primaryMilitia)) {
            militias.add(primaryMilitia);
        }

        int speedDuration = isElder ? 160 : 120;
        int strengthDuration = isElder ? 120 : 80;
        int resistanceDuration = isElder ? 140 : 100;
        for (VillageMilitiaEntity militia : militias) {
            militia.addEffect(new MobEffectInstance(MobEffects.SPEED, speedDuration, 0));
            militia.addEffect(new MobEffectInstance(MobEffects.STRENGTH, strengthDuration, 0));
            militia.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, resistanceDuration, 0));
            militia.applyDruidBlessing(speedDuration);
            this.sendParticles(militia, ParticleTypes.HAPPY_VILLAGER, 10);
            this.sendParticles(militia, JUNGLE_LEAVES, 16);
        }

        if (isElder) {
            net.minecraft.world.entity.player.Player owner = this.druid.getOwner();
            if (owner != null && owner.isAlive() && !owner.isSpectator()
                && splashArea.intersects(owner.getBoundingBox())) {
                owner.addEffect(new MobEffectInstance(MobEffects.SPEED, 120, 0));
                owner.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 0));
                this.sendParticles(owner, ParticleTypes.HAPPY_VILLAGER, 10);
            }
        }

        this.sendParticleBeam(primaryTarget, ParticleTypes.HAPPY_VILLAGER, 18);
        this.druid.playSound(SoundEvents.ENCHANTMENT_TABLE_USE, 0.9F, 1.25F);
    }

    private LivingEntity findEnemyThreateningVulnerableMilitia() {
        AABB searchArea = this.druid.getBoundingBox().inflate(MAX_RANGE);
        List<VillageMilitiaEntity> vulnerableMilitias = this.druid.level().getEntitiesOfClass(
            VillageMilitiaEntity.class,
            searchArea,
            VillageMilitiaEntity::isVulnerableForDruidCover
        );
        if (vulnerableMilitias.isEmpty()) {
            return null;
        }

        LivingEntity bestThreat = null;
        double bestDistSq = Double.MAX_VALUE;
        for (VillageMilitiaEntity militia : vulnerableMilitias) {
            List<Monster> nearbyEnemies = this.druid.level().getEntitiesOfClass(
                Monster.class,
                militia.getBoundingBox().inflate(7.0D),
                enemy -> enemy.isAlive()
                    && !enemy.hasEffect(MobEffects.SLOWNESS)
                    && this.druid.distanceTo(enemy) <= MAX_RANGE
                    && this.druid.hasLineOfSight(enemy)
            );
            for (Monster enemy : nearbyEnemies) {
                boolean targetingMilitia = enemy.getTarget() == militia;
                double distSq = enemy.distanceToSqr(militia) * (targetingMilitia ? 0.5D : 1.0D);
                if (distSq < bestDistSq) {
                    bestDistSq = distSq;
                    bestThreat = enemy;
                }
            }
        }
        return bestThreat;
    }

    private VillageMilitiaEntity findCombatMilitiaForBlessing() {
        AABB searchArea = this.druid.getBoundingBox().inflate(MAX_RANGE);
        List<VillageMilitiaEntity> militias = this.druid.level().getEntitiesOfClass(
            VillageMilitiaEntity.class,
            searchArea,
            militia -> militia.isAlive()
                && !militia.isBlessed()
                && militia.getTarget() != null
                && militia.getTarget().isAlive()
                && this.druid.hasLineOfSight(militia)
        );
        if (militias.isEmpty()) {
            return null;
        }
        militias.sort((a, b) -> Double.compare(this.druid.distanceToSqr(a), this.druid.distanceToSqr(b)));
        return militias.get(0);
    }

    private void sendParticleBeam(LivingEntity target, ParticleOptions particle, int steps) {
        if (!(this.druid.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 start = new Vec3(this.druid.getX(), this.druid.getEyeY() - 0.15D, this.druid.getZ());
        Vec3 end = new Vec3(target.getX(), target.getY(0.55D), target.getZ());
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double x = start.x + (end.x - start.x) * t;
            double y = start.y + (end.y - start.y) * t;
            double z = start.z + (end.z - start.z) * t;
            serverLevel.sendParticles(particle, x, y, z, 1, 0.03D, 0.03D, 0.03D, 0.0D);
        }
    }

    private void sendThornSpiral(ServerLevel serverLevel, LivingEntity target) {
        double radius = Math.max(0.55D, target.getBbWidth() * 0.75D);
        for (int i = 0; i < 24; i++) {
            double angle = i * 0.65D;
            double y = target.getY() + (i / 24.0D) * target.getBbHeight();
            serverLevel.sendParticles(
                JUNGLE_LEAVES,
                target.getX() + Math.cos(angle) * radius,
                y,
                target.getZ() + Math.sin(angle) * radius,
                1,
                0.02D,
                0.02D,
                0.02D,
                0.0D
            );
        }
    }

    private void updateCastingMovement(LivingEntity target) {
        if ((this.spellType == SpellType.HEALING_LIGHT && target == this.druid)
            || this.spellType == SpellType.NATURE_BLESSING) {
            this.druid.getNavigation().stop();
            return;
        }

        if (this.castTicks % 6 != 0) {
            return;
        }

        double distance = this.druid.distanceTo(target);
        if (distance < 7.0D) {
            Vec3 retreatPosition = DefaultRandomPos.getPosAway(
                this.druid,
                5,
                3,
                target.position()
            );

            if (retreatPosition != null) {
                this.druid.getNavigation().moveTo(
                    retreatPosition.x,
                    retreatPosition.y,
                    retreatPosition.z,
                    CASTING_MOVE_SPEED
                );
            }
        } else if (distance > 11.0D) {
            this.druid.getNavigation().moveTo(target, CASTING_MOVE_SPEED);
        } else {
            this.moveSidewaysAroundTarget(target);
        }
    }

    private void moveSidewaysAroundTarget(LivingEntity target) {
        Vec3 offset = this.druid.position().subtract(target.position());
        Vec3 horizontalOffset = new Vec3(offset.x, 0.0D, offset.z);
        if (horizontalOffset.lengthSqr() < 0.01D) {
            return;
        }

        Vec3 radialDirection = horizontalOffset.normalize();
        double direction = (this.castTicks / 6) % 2 == 0 ? 1.0D : -1.0D;
        Vec3 sidewaysDirection = new Vec3(
            -radialDirection.z * direction,
            0.0D,
            radialDirection.x * direction
        );
        Vec3 strafePosition = this.druid.position().add(sidewaysDirection.scale(3.0D));

        this.druid.getNavigation().moveTo(
            strafePosition.x,
            strafePosition.y,
            strafePosition.z,
            CASTING_MOVE_SPEED
        );
    }

    private LivingEntity findInjuredAlly(float healthThreshold) {
        net.minecraft.world.entity.player.Player owner = this.druid.getOwner();
        AABB searchArea = this.druid.getBoundingBox().inflate(MAX_RANGE);
        List<LivingEntity> allies = this.druid.level().getEntitiesOfClass(
            LivingEntity.class,
            searchArea,
            entity -> entity != this.druid
                && entity.isAlive()
                && entity.getHealth() < entity.getMaxHealth() * healthThreshold
                && (entity instanceof VillageDruidEntity
                    || entity instanceof VillageMilitiaEntity
                    || entity instanceof AbstractVillager
                    || entity instanceof IronGolem
                    || (owner != null && entity == owner && !owner.isSpectator()))
                && this.druid.hasLineOfSight(entity)
        );

        allies.sort((first, second) -> Float.compare(
            first.getHealth() / first.getMaxHealth(),
            second.getHealth() / second.getMaxHealth()
        ));

        return allies.isEmpty() ? null : allies.get(0);
    }

    private int countSummonedAllies() {
        AABB searchArea = this.druid.getBoundingBox().inflate(SUMMON_RANGE);
        return this.druid.level().getEntitiesOfClass(
            LivingEntity.class,
            searchArea,
            ally -> ally.isAlive() && ally.entityTags().contains(this.getCombatSummonTag())
        ).size();
    }

    private void summonNatureAllies(LivingEntity target) {
        if (!(this.druid.level() instanceof ServerLevel serverLevel)
            || this.countSummonedAllies() > 0) {
            return;
        }

        for (int index = 0; index < WOLF_COUNT; index++) {
            int offsetX = index == 0 ? -1 : 1;
            Wolf wolf = EntityTypes.WOLF.create(
                serverLevel,
                null,
                this.druid.blockPosition().offset(offsetX, 0, -1),
                EntitySpawnReason.SPAWNER,
                false,
                false
            );
            if (wolf != null) {
                this.prepareSummonedWolf(wolf);
                this.addSummonedTargetGoal(wolf);
                serverLevel.addFreshEntity(wolf);
            }
        }

        this.druid.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.0F, 0.8F);
        this.sendParticles(this.druid, JUNGLE_LEAVES, 80);
    }

    private void prepareSummonedWolf(Wolf wolf) {
        wolf.addTag(this.getCombatSummonTag());
        wolf.setTame(true, true);
        wolf.setOwner(this.druid);
        wolf.setComponent(DataComponents.WOLF_COLLAR, DyeColor.GREEN);
        wolf.setPersistenceRequired();
    }

    private void updateIdleCompanion(boolean hasTarget) {
        List<LivingEntity> companions = this.findTaggedAllies(this.getIdleCompanionTag());
        if (hasTarget || !this.druid.isAllowSummon()) {
            this.removeTaggedAllies(this.getIdleCompanionTag());
            this.idleCompanionTicks = 0;
            return;
        }

        if (companions.isEmpty()) {
            this.idleCompanionTicks = 0;
            if (ThreadLocalRandom.current().nextInt(IDLE_COMPANION_SUMMON_CHANCE) == 0) {
                this.summonIdleCompanion();
            }
            return;
        }

        this.idleCompanionTicks++;
        for (LivingEntity companion : companions) {
            if (companion instanceof Allay allay) {
                if (this.idleCompanionTicks % 20 == 0 && allay.distanceToSqr(this.druid) > 12.25D) {
                    double angle = this.druid.getRandom().nextDouble() * Math.PI * 2.0D;
                    double targetX = this.druid.getX() + Math.cos(angle) * 2.2D;
                    double targetY = this.druid.getEyeY() + 0.7D;
                    double targetZ = this.druid.getZ() + Math.sin(angle) * 2.2D;
                    allay.getNavigation().moveTo(targetX, targetY, targetZ, 1.05D);
                }
                if (this.idleCompanionTicks % 16 == 0 && this.druid.level() instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(
                        ParticleTypes.END_ROD,
                        allay.getX(),
                        allay.getY(0.5D),
                        allay.getZ(),
                        1,
                        0.15D,
                        0.15D,
                        0.15D,
                        0.01D
                    );
                }
            }
        }
        if (this.idleCompanionTicks >= IDLE_COMPANION_MIN_LIFETIME
            && ThreadLocalRandom.current().nextInt(IDLE_COMPANION_DISMISS_CHANCE) == 0) {
            this.removeTaggedAllies(this.getIdleCompanionTag());
            this.idleCompanionTicks = 0;
        }
    }

    private void summonIdleCompanion() {
        if (!(this.druid.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        // 長老平時非戰鬥狀態下固定召喚悅靈在身旁飛舞陪伴
        if (this.druid.isElder()) {
            Allay allay = EntityTypes.ALLAY.create(
                serverLevel,
                null,
                this.druid.blockPosition().offset(0, 1, 0),
                EntitySpawnReason.SPAWNER,
                false,
                false
            );
            if (allay == null) {
                return;
            }

            allay.addTag(this.getIdleCompanionTag());
            allay.setData(ExampleMod.SUMMONED_IDLE_COMPANION, true);
            allay.setPos(this.druid.getX(), this.druid.getEyeY() + 0.65D, this.druid.getZ());
            allay.setPersistenceRequired();
            serverLevel.addFreshEntity(allay);
            this.druid.playSound(SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM, 0.75F, 1.15F);
            this.druid.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.45F, 1.35F);
            this.sendParticles(allay, ParticleTypes.END_ROD, 12);
            this.sendParticles(allay, JUNGLE_LEAVES, 16);
            return;
        }

        Wolf wolf = EntityTypes.WOLF.create(
            serverLevel,
            null,
            this.druid.blockPosition().offset(0, 1, 0),
            EntitySpawnReason.SPAWNER,
            false,
            false
        );
        if (wolf == null) {
            return;
        }

        wolf.addTag(this.getIdleCompanionTag());
        wolf.setData(ExampleMod.SUMMONED_IDLE_COMPANION, true);
        wolf.setTame(true, true);
        wolf.setOwner(this.druid);
        wolf.setComponent(DataComponents.WOLF_COLLAR, DyeColor.GREEN);
        wolf.setPersistenceRequired();
        serverLevel.addFreshEntity(wolf);
        this.sendParticles(wolf, JUNGLE_LEAVES, 24);
    }

    public static boolean isIdleSummonedCompanion(LivingEntity entity) {
        return Boolean.TRUE.equals(entity.getData(ExampleMod.SUMMONED_IDLE_COMPANION))
            || entity.entityTags().stream().anyMatch(
                tag -> tag.startsWith(SUMMON_TAG_PREFIX) && tag.endsWith(IDLE_TAG_SUFFIX)
            );
    }

    public static boolean isCombatSummonedAlly(LivingEntity entity) {
        return entity.entityTags().stream().anyMatch(
            tag -> tag.startsWith(SUMMON_TAG_PREFIX) && !tag.endsWith(IDLE_TAG_SUFFIX)
        );
    }

    public static void attachSummonedTargetGoal(Mob summonedAlly) {
        boolean alreadyAttached = summonedAlly.targetSelector.getAvailableGoals().stream()
            .anyMatch(wrapped -> wrapped.getGoal() instanceof SummonedTargetGoal);
        if (!alreadyAttached) {
            summonedAlly.targetSelector.addGoal(0, new SummonedTargetGoal(summonedAlly));
        }
    }

    private void addSummonedTargetGoal(Mob summonedAlly) {
        attachSummonedTargetGoal(summonedAlly);
    }

    private static final class SummonedTargetGoal extends Goal {
        private final Mob summonedAlly;
        private int retargetCooldown;

        private SummonedTargetGoal(Mob summonedAlly) {
            this.summonedAlly = summonedAlly;
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            return this.summonedAlly.isAlive()
                && (isInvalidTarget(this.summonedAlly.getTarget())
                    || this.findAttackTarget() != null);
        }

        @Override
        public boolean canContinueToUse() {
            if (!this.summonedAlly.isAlive()) {
                return false;
            }
            LivingEntity current = this.summonedAlly.getTarget();
            if (current != null && current.isAlive() && !isInvalidTarget(current)) {
                return true;
            }
            return isInvalidTarget(current) || this.findAttackTarget() != null;
        }

        @Override
        public void start() {
            this.retargetCooldown = 0;
        }

        @Override
        public void stop() {
            this.summonedAlly.setTarget(null);
            this.retargetCooldown = 0;
        }

        @Override
        public void tick() {
            LivingEntity current = this.summonedAlly.getTarget();
            if (isInvalidTarget(current)) {
                this.summonedAlly.setTarget(null);
                this.retargetCooldown = 0;
            }
            if (this.retargetCooldown > 0) {
                this.retargetCooldown--;
                return;
            }
            if (current == null || !current.isAlive() || isInvalidTarget(current)) {
                this.summonedAlly.setTarget(this.findAttackTarget());
                this.retargetCooldown = 10;
            }
        }

        private LivingEntity findAttackTarget() {
            AABB searchArea = this.summonedAlly.getBoundingBox().inflate(16.0D, 4.0D, 16.0D);
            List<Monster> enemies = this.summonedAlly.level().getEntitiesOfClass(
                Monster.class,
                searchArea,
                enemy -> enemy.isAlive()
                    && !(enemy instanceof Creeper)
                    && this.summonedAlly.hasLineOfSight(enemy)
            );

            enemies.sort((first, second) -> Double.compare(
                this.summonedAlly.distanceToSqr(first),
                this.summonedAlly.distanceToSqr(second)
            ));
            return enemies.isEmpty() ? null : enemies.get(0);
        }

        private static boolean isInvalidTarget(LivingEntity entity) {
            return entity != null
                && (!(entity instanceof Monster)
                    || entity instanceof Creeper
                    || entity instanceof VillageDruidEntity
                    || entity instanceof VillageMilitiaEntity);
        }
    }

    public static void removeSummonedAllies(VillageDruidEntity druid) {
        AABB searchArea = druid.getBoundingBox().inflate(SUMMON_RANGE * 2.0D);
        List<LivingEntity> summonedAllies = druid.level().getEntitiesOfClass(
            LivingEntity.class,
            searchArea,
            entity -> entity.entityTags().stream().anyMatch(
                tag -> tag.startsWith(getCombatSummonTag(druid))
            )
        );

        discardWithLeaves(druid, summonedAllies);
    }

    private void removeSummonedAllies() {
        this.removeTaggedAllies(this.getCombatSummonTag());
    }

    private List<LivingEntity> findTaggedAllies(String tag) {
        AABB searchArea = this.druid.getBoundingBox().inflate(SUMMON_RANGE * 2.0D);
        return this.druid.level().getEntitiesOfClass(
            LivingEntity.class,
            searchArea,
            entity -> entity.isAlive() && entity.entityTags().contains(tag)
        );
    }

    private void removeTaggedAllies(String tag) {
        discardWithLeaves(this.druid, this.findTaggedAllies(tag));
    }

    private static void discardWithLeaves(
        VillageDruidEntity druid,
        List<LivingEntity> allies
    ) {
        for (LivingEntity ally : allies) {
            if (druid.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(
                    JUNGLE_LEAVES,
                    ally.getX(),
                    ally.getY(0.5D),
                    ally.getZ(),
                    24,
                    0.3D,
                    0.45D,
                    0.3D,
                    0.02D
                );
            }
            ally.discard();
        }
    }

    private String getCombatSummonTag() {
        return getCombatSummonTag(this.druid);
    }

    private String getIdleCompanionTag() {
        return getIdleCompanionTag(this.druid);
    }

    private static String getCombatSummonTag(VillageDruidEntity druid) {
        return SUMMON_TAG_PREFIX + druid.getUUID();
    }

    private static String getIdleCompanionTag(VillageDruidEntity druid) {
        return getCombatSummonTag(druid) + IDLE_TAG_SUFFIX;
    }

    private void sendParticles(LivingEntity target, net.minecraft.core.particles.ParticleOptions particles, int count) {
        if (this.druid.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                particles,
                target.getX(),
                target.getY(0.5D),
                target.getZ(),
                count,
                0.25D,
                0.25D,
                0.25D,
                0.05D
            );
        }
    }

   
    private void sendCastingCircle() {
        if (!(this.druid.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        ParticleOptions circleParticle = this.getCastingParticles();
        double pulse = Math.sin(this.castTicks * 0.35D) * 0.08D;
        double outerRadius = 0.85D + pulse;
        double innerRadius = 0.48D + pulse * 0.5D;
        double y = this.druid.getY() + 0.04D;

        for (int index = 0; index < 16; index++) {
            double angle = Math.PI * 2.0D * index / 16.0D;
            serverLevel.sendParticles(
                circleParticle,
                this.druid.getX() + Math.cos(angle) * outerRadius,
                y,
                this.druid.getZ() + Math.sin(angle) * outerRadius,
                1,
                0.01D,
                0.01D,
                0.01D,
                0.0D
            );
        }

        if (this.castTicks % 2 == 0) {
            for (int index = 0; index < 8; index++) {
                double angle = Math.PI * 2.0D * index / 8.0D + this.castTicks * 0.12D;
                serverLevel.sendParticles(
                    ParticleTypes.END_ROD,
                    this.druid.getX() + Math.cos(angle) * innerRadius,
                    y + 0.02D,
                    this.druid.getZ() + Math.sin(angle) * innerRadius,
                    1,
                    0.01D,
                    0.01D,
                    0.01D,
                    0.0D
                );
            }
        }
    }

    private void damageNearbyEnemies(ServerLevel serverLevel, LivingEntity primaryTarget) {
        AABB blastArea = primaryTarget.getBoundingBox().inflate(2.5D);
        List<Monster> nearbyEnemies = this.druid.level().getEntitiesOfClass(
            Monster.class,
            blastArea,
            entity -> entity != primaryTarget && entity.isAlive()
        );

        for (Monster nearbyEnemy : nearbyEnemies) {
            nearbyEnemy.hurtServer(
                serverLevel,
                this.druid.damageSources().indirectMagic(this.druid, this.druid),
                2.0F
            );

            Vec3 knockbackDirection = nearbyEnemy.position()
                .subtract(primaryTarget.position())
                .normalize();
            nearbyEnemy.push(
                knockbackDirection.x * 0.75D,
                0.18D,
                knockbackDirection.z * 0.75D
            );
        }
    }

    private ParticleOptions getCastingParticles() {
        return switch (this.spellType) {
            case THORN_BINDING -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case NATURE_BURST -> ParticleTypes.ENCHANT;
            case ARCANE_RAY -> ParticleTypes.END_ROD;
            case POISON_BLOOM -> ParticleTypes.CRIMSON_SPORE;
            case HEALING_LIGHT -> ParticleTypes.CHERRY_LEAVES;
            case NATURE_SUMMON -> JUNGLE_LEAVES;
            case NATURE_BLESSING -> ParticleTypes.HAPPY_VILLAGER;
            case null -> ParticleTypes.WITCH;
        };
    }

    private int getCooldownTicks() {
        return switch (this.spellType) {
            case THORN_BINDING -> ThreadLocalRandom.current().nextInt(20, 36);
            case NATURE_BURST -> ThreadLocalRandom.current().nextInt(25, 41);
            case ARCANE_RAY -> ThreadLocalRandom.current().nextInt(33, 48);
            case POISON_BLOOM -> ThreadLocalRandom.current().nextInt(28, 43);
            case HEALING_LIGHT -> ThreadLocalRandom.current().nextInt(70, 101);
            case NATURE_SUMMON -> ThreadLocalRandom.current().nextInt(800, 1001);
            case NATURE_BLESSING -> ThreadLocalRandom.current().nextInt(40, 60);
            case null -> 100;
        };
    }
}