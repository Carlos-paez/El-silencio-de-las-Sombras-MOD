package com.elsilente.entity;

import com.elsilente.config.ElSilenteConfig;
import com.elsilente.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;

import java.util.EnumSet;

/**
 * Sabueso de las Sombras.
 *
 * Bestia del reino que entra de vez en cuando al mundo normal para cazar.
 * Acecha, rastrea y persigue al jugador rompiendo obstaculos; tambien caza
 * Sombras Debiles y Silentes.
 *
 * Mecanica especial: rompe bloques golpeandolos de forma progresiva (como un
 * jugador), sin instaminar. Solo puede romper tierra, madera, adoquin y sus
 * variantes; tambien cava hacia abajo para desenterrar al jugador.
 */
public class SabuesoTerrorEntity extends Monster {

    private int idleTimer = 120 + this.random.nextInt(160);
    /** Ultima posicion conocida del jugador para rastreo. */
    private BlockPos lastKnownPlayerPos;
    private int trackTicks;

    public SabuesoTerrorEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 10;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 45.0D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.33D)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.ARMOR, 4.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.35D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new BreakBlocksToReachTargetGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25D, false));
        this.goalSelector.addGoal(3, new StalkTrackPlayerGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        // Prioriza al jugador: lo rastrea aunque no lo vea (acechador).
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
        // Tambien caza sombras y silentes.
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, SombraDebilEntity.class, true));
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, ElSilenteEntity.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (--this.idleTimer <= 0) {
            this.idleTimer = 180 + this.getRandom().nextInt(200);
            float pitch = this.getTarget() instanceof Player ? 0.55F : 0.45F;
            this.level().playSound(null, this.blockPosition(), ModSounds.SHADOW_IDLE.get(),
                    SoundSource.HOSTILE, 0.6F, pitch + this.getRandom().nextFloat() * 0.12F);
        }
        // Humo leve de sombras: marca su presencia de acechador.
        if (this.tickCount % 20 == 0 && this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.2D, this.getZ(),
                    2, 0.25D, 0.1D, 0.25D, 0.005D);
        }
        // Rastreo: recuerda la ultima posicion conocida del jugador objetivo.
        LivingEntity target = this.getTarget();
        if (target instanceof Player && target.isAlive()) {
            this.lastKnownPlayerPos = target.blockPosition();
            this.trackTicks = 200; // recuerda por 10s
        } else if (this.trackTicks > 0) {
            this.trackTicks--;
            if (this.trackTicks <= 0) {
                this.lastKnownPlayerPos = null;
            }
        }
        // Si no tiene objetivo, detecta jugadores cercanos para empezar a acechar.
        if (this.getTarget() == null) {
            Player nearest = this.level().getNearestPlayer(this, 40.0D);
            if (nearest != null && nearest.isAlive() && !nearest.isCreative() && !nearest.isSpectator()) {
                this.setTarget(nearest);
                this.lastKnownPlayerPos = nearest.blockPosition();
                this.trackTicks = 200;
            }
        }

        // Escalada tipo arana: si choca contra una pared/torre y el objetivo esta arriba, trepa.
        if (this.onClimbable()) {
            LivingEntity t = this.getTarget();
            double targetY = t != null ? t.getY()
                    : (this.lastKnownPlayerPos != null ? (double) this.lastKnownPlayerPos.getY() : this.getY());
            if (targetY > this.getY() + 0.5D) {
                Vec3 motion = this.getDeltaMovement();
                this.setDeltaMovement(motion.x, Math.max(motion.y, 0.16D), motion.z);
            }
        }

        // Si el objetivo esta arriba (torre), empuja hacia su XZ para chocar la pared y trepar,
        // incluso cuando el pathfinding no encuentra ruta vertical.
        if (ElSilenteConfig.COMMON.sabuesoClimbEnabled.get()) {
            LivingEntity t = this.getTarget();
            double tx;
            double tz;
            double ty;
            boolean hasTarget;
            if (t != null && t.isAlive()) {
                tx = t.getX();
                tz = t.getZ();
                ty = t.getY();
                hasTarget = true;
            } else if (this.lastKnownPlayerPos != null && this.trackTicks > 0) {
                tx = this.lastKnownPlayerPos.getX() + 0.5D;
                tz = this.lastKnownPlayerPos.getZ() + 0.5D;
                ty = this.lastKnownPlayerPos.getY();
                hasTarget = true;
            } else {
                tx = tz = ty = 0.0D;
                hasTarget = false;
            }
            if (hasTarget) {
                double dy = ty - this.getY();
                double dx = tx - this.getX();
                double dz = tz - this.getZ();
                double horiz = Math.sqrt(dx * dx + dz * dz);
                if (dy > 1.0D && horiz < 8.0D) {
                    // Objetivo justo encima: empuja hacia una pared cercana para iniciar la escalada.
                    double ax = dx;
                    double az = dz;
                    if (horiz < 0.8D) {
                        Vec3 look = this.getLookAngle();
                        ax = look.x;
                        az = look.z;
                        double al = Math.sqrt(ax * ax + az * az);
                        if (al < 0.001D) {
                            ax = this.getDirection().getStepX();
                            az = this.getDirection().getStepZ();
                            al = Math.sqrt(ax * ax + az * az);
                        }
                        if (al > 0.001D) {
                            ax = ax / al;
                            az = az / al;
                        }
                        tx = this.getX() + ax * 2.0D;
                        tz = this.getZ() + az * 2.0D;
                    }
                    // Mantenerlo empujando contra la base/pared de la torre.
                    this.getMoveControl().setWantedPosition(tx, this.getY(), tz, 1.2D);
                    this.getLookControl().setLookAt(tx, this.getY() + 1.0D, tz, 30.0F, 30.0F);
                    if (this.horizontalCollision) {
                        Vec3 motion = this.getDeltaMovement();
                        this.setDeltaMovement(motion.x, Math.max(motion.y, 0.18D), motion.z);
                    } else {
                        double hl = Math.sqrt(ax * ax + az * az);
                        if (hl > 0.001D) {
                            double nx = ax / hl;
                            double nz = az / hl;
                            Vec3 motion = this.getDeltaMovement();
                            this.setDeltaMovement(motion.x + nx * 0.03D, motion.y, motion.z + nz * 0.03D);
                        }
                    }
                }
            }
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            this.level().playSound(null, this.blockPosition(), ModSounds.CLAWS.get(),
                    SoundSource.HOSTILE, 0.8F, 0.7F + this.getRandom().nextFloat() * 0.2F);
            if (target instanceof LivingEntity living) {
                living.knockback(0.25D, this.getX() - target.getX(), this.getZ() - target.getZ());
            }
        }
        return hit;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean damaged = super.hurt(source, amount);
        if (damaged) {
            if (this.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 0.8D, this.getZ(),
                        6, 0.3D, 0.4D, 0.3D, 0.01D);
            }
            // Si lo golpean, fija al agresor (especialmente jugador) para que responda.
            Entity attacker = source.getEntity();
            if (attacker instanceof LivingEntity living && living.isAlive()) {
                this.setTarget(living);
            }
        }
        return damaged;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean onClimbable() {
        if (!ElSilenteConfig.COMMON.sabuesoClimbEnabled.get() || !this.horizontalCollision) {
            return false;
        }
        // Al excavar hacia abajo no se queda pegado a la pared del pozo como en una escalera.
        return !this.isTargetBelow();
    }

    /** True si el objetivo (o su ultima posicion recordada) esta claramente mas abajo. */
    private boolean isTargetBelow() {
        return this.targetDownDelta() < -1.0D;
    }

    /** Diferencia de altura (objetivo - sabueso), usando el rastreo si no lo ve. */
    private double targetDownDelta() {
        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive()) {
            return target.getY() - this.getY();
        }
        if (this.lastKnownPlayerPos != null && this.trackTicks > 0) {
            return (double) this.lastKnownPlayerPos.getY() - this.getY();
        }
        return 0.0D;
    }

    /** Prioriza trepar cuando el objetivo esta arriba y hay pared/torre delante. */
    private boolean shouldPreferClimb(LivingEntity target) {
        if (!ElSilenteConfig.COMMON.sabuesoClimbEnabled.get()) {
            return false;
        }
        double dy = 0.0D;
        boolean hasTargetInfo = false;
        if (target != null && target.isAlive()) {
            dy = target.getY() - this.getY();
            hasTargetInfo = true;
        } else if (this.lastKnownPlayerPos != null && this.trackTicks > 0) {
            dy = (double) this.lastKnownPlayerPos.getY() - this.getY();
            hasTargetInfo = true;
        }
        // Torre/cima: si el objetivo esta claramente arriba, trepa antes de romper la base.
        if (hasTargetInfo && dy > 1.0D) {
            return this.horizontalCollision || this.hasClimbableWallAhead();
        }
        // Ya trepando y el objetivo sigue arriba.
        if (hasTargetInfo && dy > 0.5D && this.horizontalCollision) {
            return true;
        }
        // Sin info de altura, pero pegado a pared: mejor trepar que romper a ciegas.
        return !hasTargetInfo && this.horizontalCollision;
    }

    private boolean hasClimbableWallAhead() {
        Vec3 look = this.getLookAngle();
        double len = Math.sqrt(look.x * look.x + look.z * look.z);
        double dx = len > 0.001D ? look.x / len : this.getDirection().getStepX();
        double dz = len > 0.001D ? look.z / len : this.getDirection().getStepZ();
        BlockPos base = this.blockPosition();
        BlockPos front = BlockPos.containing(this.getX() + dx * 0.8D, this.getY(), this.getZ() + dz * 0.8D);
        for (int dy = 0; dy <= 1; dy++) {
            BlockState st = this.level().getBlockState(front.above(dy));
            if (!st.isAir() && st.getDestroySpeed(this.level(), front.above(dy)) >= 0.0F) {
                return true;
            }
        }
        // tambien revisa el bloque justo frente segun la direccion cardinal
        BlockPos front2 = base.relative(this.getDirection());
        for (int dy = 0; dy <= 1; dy++) {
            BlockState st = this.level().getBlockState(front2.above(dy));
            if (!st.isAir() && st.getDestroySpeed(this.level(), front2.above(dy)) >= 0.0F) {
                return true;
            }
        }
        return false;
    }

    /** Spawn natural: raro, oscuro, en superficie, lejos del jugador. */
    public static boolean checkSpawnRules(EntityType<SabuesoTerrorEntity> type, ServerLevelAccessor level,
                                          MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (level.getMaxLocalRawBrightness(pos) > 7) {
            return false;
        }
        Level world = level.getLevel();
        if (com.elsilente.util.SaltBarrier.isProtected(world, pos)) {
            return false;
        }
        Player nearest = world.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), 48.0D, false);
        if (nearest == null) {
            return false;
        }
        double distSqr = nearest.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        if (distSqr < 24.0D * 24.0D) {
            return false;
        }
        // Un sabueso a la vez cerca del jugador (muy raro).
        int nearby = world.getEntitiesOfClass(SabuesoTerrorEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(64.0D)).size();
        return nearby < 1;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("IdleTimer", this.idleTimer);
        tag.putInt("TrackTicks", this.trackTicks);
        if (this.lastKnownPlayerPos != null) {
            tag.putLong("LastKnownPlayerPos", this.lastKnownPlayerPos.asLong());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.idleTimer = tag.getInt("IdleTimer");
        this.trackTicks = tag.getInt("TrackTicks");
        if (tag.contains("LastKnownPlayerPos")) {
            this.lastKnownPlayerPos = BlockPos.of(tag.getLong("LastKnownPlayerPos"));
        }
    }

    /**
     * Acecho/rastreo: si conoce la ultima posicion del jugador, se mueve hacia
     * ella (rastreo) y, cuando lo tiene cerca, acelera para alcanzarlo.
     */
    static class StalkTrackPlayerGoal extends Goal {
        private final SabuesoTerrorEntity mob;
        private int repath;

        StalkTrackPlayerGoal(SabuesoTerrorEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = this.mob.getTarget();
            if (target instanceof Player && target.isAlive()) {
                return this.mob.distanceToSqr(target) > 2.0D;
            }
            return this.mob.lastKnownPlayerPos != null && this.mob.trackTicks > 0;
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = this.mob.getTarget();
            if (target instanceof Player && target.isAlive()) {
                return this.mob.distanceToSqr(target) > 1.5D;
            }
            return this.mob.lastKnownPlayerPos != null && this.mob.trackTicks > 0
                    && this.mob.distanceToSqr(Vec3.atCenterOf(this.mob.lastKnownPlayerPos)) > 4.0D;
        }

        @Override
        public void stop() {
            this.mob.getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity target = this.mob.getTarget();
            if (target instanceof Player && target.isAlive()) {
                this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
                double dist = this.mob.distanceToSqr(target);
                // Acecha de lejos, embiste de cerca.
                double speed = dist > 256.0D ? 1.05D : (dist > 64.0D ? 1.2D : 1.35D);
                if (--this.repath <= 0) {
                    this.repath = dist > 256.0D ? 20 : 10;
                    this.mob.getNavigation().moveTo(target, speed);
                }
                // Si el objetivo esta arriba (torre), forzar avance hacia su XZ para chocar y trepar.
                double dy = target.getY() - this.mob.getY();
                double dx = target.getX() - this.mob.getX();
                double dz = target.getZ() - this.mob.getZ();
                double horiz = Math.sqrt(dx * dx + dz * dz);
                if (ElSilenteConfig.COMMON.sabuesoClimbEnabled.get() && dy > 1.0D && horiz < 8.0D) {
                    this.mob.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), speed);
                }
                // Aullido/grunido corto al acercarse.
                if (dist < 100.0D && this.mob.tickCount % 60 == 0) {
                    this.mob.level().playSound(null, this.mob.blockPosition(), ModSounds.SHADOW_IDLE.get(),
                            SoundSource.HOSTILE, 0.8F, 0.35F);
                }
                return;
            }
            // Rastrea la ultima posicion conocida.
            BlockPos pos = this.mob.lastKnownPlayerPos;
            if (pos == null) {
                return;
            }
            this.mob.getLookControl().setLookAt(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 30.0F, 30.0F);
            if (--this.repath <= 0) {
                this.repath = 15;
                this.mob.getNavigation().moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 1.1D);
            }
            double dy = pos.getY() - this.mob.getY();
            double dx = (pos.getX() + 0.5D) - this.mob.getX();
            double dz = (pos.getZ() + 0.5D) - this.mob.getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            if (ElSilenteConfig.COMMON.sabuesoClimbEnabled.get() && dy > 1.0D && horiz < 8.0D) {
                this.mob.getMoveControl().setWantedPosition(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 1.1D);
            }
            if (this.mob.distanceToSqr(Vec3.atCenterOf(pos)) <= 6.25D) {
                this.mob.trackTicks = Math.min(this.mob.trackTicks, 40);
            }
        }
    }

    // ---------------------------------------------------------------------------
    // Rotura progresiva de bloques (mecanica especial)
    // ---------------------------------------------------------------------------

    private static boolean canBreakBlock(net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockState state) {
        if (state.isAir()) {
            return false;
        }
        float destroySpeed = state.getDestroySpeed(level, pos);
        if (destroySpeed < 0.0F) {
            return false; // irrompible (bedrock, etc.)
        }
        if (state.is(BlockTags.DIRT)) {
            return true;
        }
        if (state.is(Tags.Blocks.COBBLESTONE)) {
            return true;
        }
        // Madera y variantes.
        return state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS)
                || state.is(BlockTags.WOODEN_SLABS) || state.is(BlockTags.WOODEN_STAIRS)
                || state.is(BlockTags.WOODEN_FENCES) || state.is(BlockTags.FENCE_GATES)
                || state.is(BlockTags.WOODEN_DOORS) || state.is(BlockTags.WOODEN_TRAPDOORS)
                || state.is(BlockTags.WOODEN_BUTTONS) || state.is(BlockTags.WOODEN_PRESSURE_PLATES)
                || state.is(BlockTags.LOGS_THAT_BURN);
    }

    /**
     * Goal: cuando hay un objetivo y el camino esta bloqueado, golpea bloques
     * permitidos frente al sabueso hasta romperlos (progreso visible, sin instamine).
     */
    static class BreakBlocksToReachTargetGoal extends Goal {
        private final SabuesoTerrorEntity mob;
        private BlockPos targetPos;
        private int breakProgress; // 0..240 (interno), se mapea a 0..9 para el crack
        private int lastCrackStage = -1;
        private int stuckTicks;
        private int stuckClimbTicks;

        BreakBlocksToReachTargetGoal(SabuesoTerrorEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!ElSilenteConfig.COMMON.sabuesoBlockBreakEnabled.get()) {
                return false;
            }
            LivingEntity target = this.mob.getTarget();
            BlockPos trackPos = this.mob.lastKnownPlayerPos;
            if ((target == null || !target.isAlive()) && (trackPos == null || this.mob.trackTicks <= 0)) {
                return false;
            }
            if (this.mob.getNavigation().isDone()) {
                this.stuckTicks++;
            } else {
                this.stuckTicks = Math.max(0, this.stuckTicks - 1);
            }

            // Si esta trepando hacia un objetivo arriba, solo rompe si un techo/voladizo
            // bloquea la subida (no rompe la base de la torre).
            if (this.mob.shouldPreferClimb(target)) {
                if (this.isClimbBlockedByCeiling(target)) {
                    this.stuckClimbTicks++;
                } else {
                    this.stuckClimbTicks = Math.max(0, this.stuckClimbTicks - 1);
                }
                if (this.stuckClimbTicks < 6) {
                    return false;
                }
                BlockPos ceiling = findCeilingBlock(target);
                if (ceiling == null) {
                    return false;
                }
                this.targetPos = ceiling;
                return true;
            }
            this.stuckClimbTicks = 0;

            if (target != null && this.mob.distanceToSqr(target) > 1600.0D) {
                return false;
            }
            // Excavacion hacia abajo: si el objetivo esta bajo el sabueso, cava el techo
            // que pisa antes de intentar romper bloques laterales.
            if (this.mob.isTargetBelow()) {
                BlockPos below = findBlockBelow(target);
                if (below != null) {
                    this.targetPos = below;
                    return true;
                }
            }
            BlockPos found = findBlockAhead(target);
            if (found == null && this.stuckTicks >= 6) {
                found = findBlockAround(target);
            }
            if (found == null) {
                return false;
            }
            this.targetPos = found;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            if (!ElSilenteConfig.COMMON.sabuesoBlockBreakEnabled.get()) {
                return false;
            }
            LivingEntity target = this.mob.getTarget();
            if (target == null && (this.mob.lastKnownPlayerPos == null || this.mob.trackTicks <= 0)) {
                return false;
            }
            if (this.mob.shouldPreferClimb(target)) {
                if (!this.isClimbBlockedByCeiling(target)) {
                    return false;
                }
            }
            if (this.targetPos == null) {
                return false;
            }
            if (this.mob.distanceToSqr(Vec3.atCenterOf(this.targetPos)) > 9.0D) {
                return false;
            }
            BlockState state = this.mob.level().getBlockState(this.targetPos);
            return canBreakBlock(this.mob.level(), this.targetPos, state);
        }

        @Override
        public void start() {
            this.breakProgress = 0;
            this.lastCrackStage = -1;
        }

        @Override
        public void stop() {
            if (this.targetPos != null && this.lastCrackStage >= 0) {
                this.mob.level().destroyBlockProgress(this.mob.getId(), this.targetPos, -1);
            }
            this.targetPos = null;
            this.breakProgress = 0;
            this.lastCrackStage = -1;
            this.stuckTicks = 0;
            this.stuckClimbTicks = 0;
        }

        @Override
        public void tick() {
            LivingEntity target = this.mob.getTarget();
            if (target != null) {
                this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            } else if (this.mob.lastKnownPlayerPos != null) {
                this.mob.getLookControl().setLookAt(this.mob.lastKnownPlayerPos.getX() + 0.5D,
                        this.mob.lastKnownPlayerPos.getY() + 0.5D, this.mob.lastKnownPlayerPos.getZ() + 0.5D, 30.0F, 30.0F);
            }
            if (this.targetPos == null) {
                return;
            }
            this.mob.getLookControl().setLookAt(
                    this.targetPos.getX() + 0.5D, this.targetPos.getY() + 0.5D, this.targetPos.getZ() + 0.5D,
                    30.0F, 30.0F);

            // Al cavar hacia abajo, ajusta suavemente el XZ hacia el objetivo para
            // no excavar un pozo paralelo al jugador.
            if (this.targetPos.getY() < this.mob.getY() - 0.5D) {
                Vec3 toward = Vec3.ZERO;
                LivingEntity downTarget = this.mob.getTarget();
                if (downTarget != null && downTarget.isAlive()) {
                    toward = new Vec3(downTarget.getX() - this.mob.getX(), 0.0D, downTarget.getZ() - this.mob.getZ());
                } else if (this.mob.lastKnownPlayerPos != null && this.mob.trackTicks > 0) {
                    toward = new Vec3(this.mob.lastKnownPlayerPos.getX() + 0.5D - this.mob.getX(), 0.0D,
                            this.mob.lastKnownPlayerPos.getZ() + 0.5D - this.mob.getZ());
                }
                double len = toward.length();
                if (len > 0.6D) {
                    Vec3 motion = this.mob.getDeltaMovement();
                    this.mob.setDeltaMovement(motion.x + toward.x / len * 0.04D, motion.y,
                            motion.z + toward.z / len * 0.04D);
                }
            }

            BlockState state = this.mob.level().getBlockState(this.targetPos);
            if (!canBreakBlock(this.mob.level(), this.targetPos, state)) {
                this.mob.level().destroyBlockProgress(this.mob.getId(), this.targetPos, -1);
                this.targetPos = null;
                return;
            }

            // Velocidad de minado proporcional a la dureza del bloque (mas rapido, sin instaminar).
            float hardness = state.getDestroySpeed(this.mob.level(), this.targetPos);
            if (hardness < 0.0F) {
                return;
            }
            int hit = Math.max(2, (int) (14.0F / Math.max(0.5F, hardness)));
            this.breakProgress += hit;

            int stage = Math.min(9, (this.breakProgress * 10) / 240);
            if (stage != this.lastCrackStage) {
                this.lastCrackStage = stage;
                this.mob.level().destroyBlockProgress(this.mob.getId(), this.targetPos, stage);
            }

            // Sonido/particulas de golpeo periodico.
            if (this.mob.tickCount % 5 == 0) {
                this.mob.level().playSound(null, this.targetPos,
                        state.getSoundType(this.mob.level(), this.targetPos, this.mob).getHitSound(),
                        SoundSource.HOSTILE, 0.8F, 0.75F + this.mob.getRandom().nextFloat() * 0.2F);
                if (this.mob.level() instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.SMOKE,
                            this.targetPos.getX() + 0.5D, this.targetPos.getY() + 0.7D, this.targetPos.getZ() + 0.5D,
                            2, 0.2D, 0.2D, 0.2D, 0.01D);
                }
                this.mob.swing(InteractionHand.MAIN_HAND, true);
            }

            if (this.breakProgress >= 240) {
                this.mob.level().destroyBlockProgress(this.mob.getId(), this.targetPos, -1);
                this.mob.level().destroyBlock(this.targetPos, true, this.mob);
                this.mob.level().playSound(null, this.targetPos,
                        state.getSoundType(this.mob.level(), this.targetPos, this.mob).getBreakSound(),
                        SoundSource.HOSTILE, 0.9F, 0.9F);
                this.targetPos = null;
                this.breakProgress = 0;
                this.lastCrackStage = -1;
                this.stuckTicks = 0;
                // Tras romper, reemprende la persecucion de inmediato.
                if (this.mob.getTarget() != null) {
                    this.mob.getNavigation().moveTo(this.mob.getTarget(), 1.25D);
                }
            }
        }

        private boolean isClimbBlockedByCeiling(LivingEntity target) {
            if (!this.mob.horizontalCollision) {
                return false;
            }
            double dy = 0.0D;
            boolean hasTarget = false;
            if (target != null && target.isAlive()) {
                dy = target.getY() - this.mob.getY();
                hasTarget = true;
            } else if (this.mob.lastKnownPlayerPos != null && this.mob.trackTicks > 0) {
                dy = (double) this.mob.lastKnownPlayerPos.getY() - this.mob.getY();
                hasTarget = true;
            }
            if (!hasTarget || dy <= 1.0D) {
                return false;
            }
            return findCeilingBlock(target) != null;
        }

        private BlockPos findCeilingBlock(LivingEntity target) {
            BlockPos base = this.mob.blockPosition();
            net.minecraft.core.Direction facing = this.mob.getDirection();
            Vec3 dir;
            if (target != null) {
                dir = target.position().subtract(this.mob.position());
            } else if (this.mob.lastKnownPlayerPos != null) {
                dir = Vec3.atCenterOf(this.mob.lastKnownPlayerPos).subtract(this.mob.position());
            } else {
                dir = this.mob.getLookAngle();
            }
            if (dir.lengthSqr() < 0.0001D) {
                dir = this.mob.getLookAngle();
            }
            Vec3 norm = dir.normalize();
            int dx = (int) Math.round(norm.x);
            int dz = (int) Math.round(norm.z);
            if (dx == 0 && Math.abs(norm.x) > 0.25D) dx = norm.x > 0 ? 1 : -1;
            if (dz == 0 && Math.abs(norm.z) > 0.25D) dz = norm.z > 0 ? 1 : -1;

            BlockPos[] candidates = new BlockPos[] {
                    base.above(2),
                    base.offset(dx, 2, dz),
                    base.relative(facing).above(2),
                    base.offset(dx, 1, dz),
                    base.relative(facing).above(),
                    base.above()
            };
            for (BlockPos pos : candidates) {
                if (this.mob.distanceToSqr(Vec3.atCenterOf(pos)) > 9.0D) {
                    continue;
                }
                BlockState st = this.mob.level().getBlockState(pos);
                if (canBreakBlock(this.mob.level(), pos, st)) {
                    return pos;
                }
            }
            return null;
        }

        /** Bloques cavables bajo los pies o en diagonal hacia un objetivo mas abajo. */
        private BlockPos findBlockBelow(LivingEntity target) {
            double dyTarget;
            Vec3 dir;
            if (target != null && target.isAlive()) {
                dyTarget = target.getY() - this.mob.getY();
                dir = target.position().subtract(this.mob.position());
            } else if (this.mob.lastKnownPlayerPos != null && this.mob.trackTicks > 0) {
                dyTarget = (double) this.mob.lastKnownPlayerPos.getY() - this.mob.getY();
                dir = Vec3.atCenterOf(this.mob.lastKnownPlayerPos).subtract(this.mob.position());
            } else {
                return null;
            }
            if (dyTarget > -1.0D || dir.lengthSqr() < 0.0001D) {
                return null;
            }
            Vec3 norm = dir.normalize();
            int dx = (int) Math.round(norm.x);
            int dz = (int) Math.round(norm.z);
            if (dx == 0 && Math.abs(norm.x) > 0.25D) dx = norm.x > 0 ? 1 : -1;
            if (dz == 0 && Math.abs(norm.z) > 0.25D) dz = norm.z > 0 ? 1 : -1;

            BlockPos base = this.mob.blockPosition();
            BlockPos[] candidates = new BlockPos[] {
                    base.below(),
                    base.offset(dx, -1, dz),
                    base.below(2),
                    base.offset(dx, -2, dz)
            };
            for (BlockPos pos : candidates) {
                if (this.mob.distanceToSqr(Vec3.atCenterOf(pos)) > 9.0D) {
                    continue;
                }
                BlockState st = this.mob.level().getBlockState(pos);
                if (canBreakBlock(this.mob.level(), pos, st)) {
                    return pos;
                }
            }
            return null;
        }

        private BlockPos findBlockAhead(LivingEntity target) {
            Vec3 dir;
            if (target != null) {
                dir = target.position().subtract(this.mob.position());
            } else if (this.mob.lastKnownPlayerPos != null) {
                dir = Vec3.atCenterOf(this.mob.lastKnownPlayerPos).subtract(this.mob.position());
            } else {
                dir = this.mob.getLookAngle();
            }
            if (dir.lengthSqr() < 0.0001D) {
                dir = this.mob.getLookAngle();
            }
            Vec3 norm = dir.normalize();
            BlockPos base = this.mob.blockPosition();
            double dyTarget = 0.0D;
            if (target != null) {
                dyTarget = target.getY() - this.mob.getY();
            } else if (this.mob.lastKnownPlayerPos != null) {
                dyTarget = (double) this.mob.lastKnownPlayerPos.getY() - this.mob.getY();
            }
            int maxDy = dyTarget > 1.0D ? 2 : 1;
            for (int dist = 1; dist <= 2; dist++) {
                int dx = (int) Math.round(norm.x * dist);
                int dz = (int) Math.round(norm.z * dist);
                if (dx == 0 && Math.abs(norm.x) > 0.3D) dx = norm.x > 0 ? 1 : -1;
                if (dz == 0 && Math.abs(norm.z) > 0.3D) dz = norm.z > 0 ? 1 : -1;
                for (int dy = 0; dy <= maxDy; dy++) {
                    BlockPos pos = base.offset(dx, dy, dz);
                    BlockState st = this.mob.level().getBlockState(pos);
                    if (canBreakBlock(this.mob.level(), pos, st)) {
                        return pos;
                    }
                }
            }
            net.minecraft.core.Direction facing = this.mob.getDirection();
            for (int dy = 0; dy <= maxDy; dy++) {
                BlockPos pos = base.relative(facing).above(dy);
                BlockState st = this.mob.level().getBlockState(pos);
                if (canBreakBlock(this.mob.level(), pos, st)) {
                    return pos;
                }
            }
            return null;
        }

        private BlockPos findBlockAround(LivingEntity target) {
            BlockPos base = this.mob.blockPosition();
            net.minecraft.core.Direction facing = this.mob.getDirection();
            BlockPos[] candidates = new BlockPos[] {
                    base.relative(facing), base.relative(facing).above(),
                    base.relative(facing.getClockWise()), base.relative(facing.getClockWise()).above(),
                    base.relative(facing.getCounterClockWise()), base.relative(facing.getCounterClockWise()).above(),
                    base.above(2)
            };
            for (BlockPos pos : candidates) {
                BlockState st2 = this.mob.level().getBlockState(pos);
                if (canBreakBlock(this.mob.level(), pos, st2)
                        && this.mob.distanceToSqr(Vec3.atCenterOf(pos)) <= 6.25D) {
                    return pos;
                }
            }
            return null;
        }
    }
}
