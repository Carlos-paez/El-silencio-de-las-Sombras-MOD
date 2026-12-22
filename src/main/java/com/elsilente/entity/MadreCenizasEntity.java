package com.elsilente.entity;

import com.elsilente.config.ElSilenteConfig;
import com.elsilente.registry.ModEntities;
import com.elsilente.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;

/**
 * LA MADRE DE CENIZAS - jefa del reino de las sombras.
 *
 * Invocadora y controladora de campo: no lucha cuerpo a cuerpo al principio.
 * Su mecanica central es que SE CURA CON SUS SOMBRAS VIVAS: cada Sombra Debil
 * cerca le devuelve vida, asi que matar los adds es obligatorio para vencerla.
 *
 * Fases:
 *  - FASE 1 (>50%): mantiene distancia, invoca Sombras Debiles y se cura con
 *    ellas. No puedes ignorar los adds. Las Sombras invocadas son mortales con
 *    cualquier arma (las salvajes siguen exigiendo el Simbolo del Alba).
 *  - FASE 2 (<=50%): ABSORBE los adds vivos (los consume en una ráfaga de
 *    curacion) y desciende a lucha cuerpo a cuerpo con golpe de area de ceniza.
 *  - ENRAGE (<30%): invoca dos El Silentes y llama una tormenta local de ceniza.
 *
 * Invocable en el reino (BossInvocationHandler); no aparece nunca natural.
 */
public class MadreCenizasEntity extends Monster implements GeoEntity {

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            Component.translatable("entity.elsilente.madre_cenizas"),
            BossEvent.BossBarColor.PURPLE,
            BossEvent.BossBarOverlay.NOTCHED_10);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    /** Radio en el que sus sombras la curan (bloques). */
    private static final double HEAL_RADIUS = 16.0D;
    /** Vida que recupera por cada sombra viva cercana. */
    private static final float HEAL_PER_SHADOW = 4.0F;
    /** Vida en la que pasa a Fase 2 (<= 50%). */
    private static final float PHASE_TWO_THRESHOLD = 0.50F;
    /** Vida en la que entra en rage (< 30%). */
    private static final float ENRAGE_THRESHOLD = 0.30F;
    /** Limite de Sombras vivas que mantiene a la vez. */
    private static final int MAX_SHADOWS = 5;

    private int summonTimer = 100;
    private int healPulseTimer = 60;
    private int slamCooldown = 120;
    private int slamWindup = 0;
    private boolean phaseTwoRoared = false;
    private boolean enraged = false;
    private boolean absorbed = false;
    private int absorbWindup = 0;
    private float absorbDamageTaken = 0.0F;
    private int tetherStaggerTicks = 0;
    private int lastLinkedCount = 0;

    public MadreCenizasEntity(EntityType<? extends MadreCenizasEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 420.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.ATTACK_DAMAGE, 11.0D)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0D, false));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ---------------------------------------------------------------------------
    // Persistencia
    // ---------------------------------------------------------------------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("PhaseTwoRoared", this.phaseTwoRoared);
        tag.putBoolean("Enraged", this.enraged);
        tag.putBoolean("Absorbed", this.absorbed);
        tag.putInt("AbsorbWindup", this.absorbWindup);
        tag.putFloat("AbsorbDamageTaken", this.absorbDamageTaken);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.phaseTwoRoared = tag.getBoolean("PhaseTwoRoared");
        this.enraged = tag.getBoolean("Enraged");
        this.absorbed = tag.getBoolean("Absorbed");
        this.absorbWindup = tag.getInt("AbsorbWindup");
        this.absorbDamageTaken = tag.getFloat("AbsorbDamageTaken");
    }

    // ---------------------------------------------------------------------------
    // Barra de jefe
    // ---------------------------------------------------------------------------

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    // ---------------------------------------------------------------------------
    // Nucleo: invocar, curarse de los adds, absorber y enrage
    // ---------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());

        if (this.tetherStaggerTicks > 0) {
            this.tetherStaggerTicks--;
            // Aturdida por romper sus lazos: se mueve menos.
            this.getNavigation().stop();
        }

        if (isPhaseTwo()) {
            if (!this.phaseTwoRoared) {
                this.phaseTwoRoared = true;
                roar();
                startAbsorb();
            }
            tickAbsorbChannel();
            if (!enraged && this.getHealth() <= this.getMaxHealth() * ENRAGE_THRESHOLD) {
                enterEnrage();
            }
            tickSlam();
            tickAshZone();
        } else {
            // Fase 1: invoca sombras y se cura con ellas.
            if (--this.summonTimer <= 0) {
                this.summonTimer = 160;
                summonShadows();
            }
        }

        // La curacion por sombras vivas opera en ambas fases (mas floja en Fase 2).
        if (--this.healPulseTimer <= 0) {
            this.healPulseTimer = 40;
            healFromShadows();
        }
    }

    private boolean isPhaseTwo() {
        return this.getHealth() <= this.getMaxHealth() * PHASE_TWO_THRESHOLD;
    }

    /** Cura proporcional a las Sombras Debiles vivas cercanas. */
    private void healFromShadows() {
        List<SombraDebilEntity> nearby = this.level().getEntitiesOfClass(SombraDebilEntity.class,
                this.getBoundingBox().inflate(HEAL_RADIUS));
        // Tether/stagger: si el jugador rompio sus lazos (menos sombras que antes), se tambalea.
        if (ElSilenteConfig.COMMON.madreTetherEnabled.get() && this.lastLinkedCount > 0
                && nearby.size() < this.lastLinkedCount && this.tetherStaggerTicks <= 0) {
            this.tetherStaggerTicks = 30;
            this.level().playSound(null, this.blockPosition(), ModSounds.MADRE_ROAR.get(),
                    SoundSource.HOSTILE, 0.7F, 1.6F);
            if (this.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.2D, this.getZ(),
                        18, 0.5D, 0.8D, 0.5D, 0.1D);
            }
        }
        this.lastLinkedCount = nearby.size();

        if (nearby.isEmpty() || this.getHealth() >= this.getMaxHealth()) {
            return;
        }
        float factor = isPhaseTwo() ? 0.5F : 1.0F;
        float heal = nearby.size() * HEAL_PER_SHADOW * factor;
        this.heal(heal);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 1.6D,
                    this.getZ(), nearby.size() * 2, 0.6D, 0.8D, 0.6D, 0.02D);
            if (ElSilenteConfig.COMMON.madreTetherEnabled.get()) {
                for (SombraDebilEntity shadow : nearby) {
                    drawTether(server, shadow);
                }
            }
        }
    }

    private void drawTether(ServerLevel server, SombraDebilEntity shadow) {
        double steps = 8.0D;
        for (int i = 1; i <= steps; i++) {
            double t = i / steps;
            double x = shadow.getX() + (this.getX() - shadow.getX()) * t;
            double y = (shadow.getY() + 0.6D) + ((this.getY() + 1.2D) - (shadow.getY() + 0.6D)) * t;
            double z = shadow.getZ() + (this.getZ() - shadow.getZ()) * t;
            server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 1, 0.02D, 0.02D, 0.02D, 0.0D);
        }
    }

    private void startAbsorb() {
        if (this.absorbed || this.absorbWindup > 0) {
            return;
        }
        if (ElSilenteConfig.COMMON.madreInterruptibleAbsorbEnabled.get()) {
            this.absorbWindup = 50; // canalizacion de 2.5s, interrumpible
            this.absorbDamageTaken = 0.0F;
            this.level().playSound(null, this.blockPosition(), ModSounds.MADRE_ABSORB.get(),
                    SoundSource.HOSTILE, 0.8F, 0.6F);
        } else {
            absorbShadows();
        }
    }

    private void tickAbsorbChannel() {
        if (this.absorbWindup <= 0 || this.absorbed) {
            return;
        }
        this.absorbWindup--;
        if (this.level() instanceof ServerLevel server && this.absorbWindup % 5 == 0) {
            server.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.0D, this.getZ(),
                    10, 0.8D, 0.8D, 0.8D, 0.01D);
        }
        if (this.absorbWindup <= 0) {
            absorbShadows();
        }
    }

    /** Fase 2: consume sus propias sombras en una ráfaga de curacion. */
    private void absorbShadows() {
        if (this.absorbed) {
            return;
        }
        this.absorbed = true;
        this.absorbWindup = 0;
        List<SombraDebilEntity> nearby = this.level().getEntitiesOfClass(SombraDebilEntity.class,
                this.getBoundingBox().inflate(HEAL_RADIUS));
        int consumed = 0;
        for (SombraDebilEntity shadow : nearby) {
            if (this.level() instanceof ServerLevel server) {
                drawTether(server, shadow);
            }
            shadow.discard();
            consumed++;
        }
        if (consumed > 0) {
            this.heal(consumed * 10.0F);
        }
        this.level().playSound(null, this.blockPosition(), ModSounds.MADRE_ABSORB.get(),
                SoundSource.HOSTILE, 1.3F, 0.8F);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 1.0D,
                    this.getZ(), 40 + consumed * 10, 0.8D, 1.0D, 0.8D, 0.03D);
        }
        this.lastLinkedCount = 0;
    }

    private void roar() {
        this.level().playSound(null, this.blockPosition(), ModSounds.MADRE_ROAR.get(),
                SoundSource.HOSTILE, 1.5F, 0.9F);
    }

    private void enterEnrage() {
        this.enraged = true;
        this.level().playSound(null, this.blockPosition(), ModSounds.MADRE_ROAR.get(),
                SoundSource.HOSTILE, 1.6F, 0.7F);
        // Invoca dos El Silentes y levanta una tormenta local de ceniza.
        summonSilentes();
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 1.2D,
                    this.getZ(), 120, 2.0D, 1.4D, 2.0D, 0.05D);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0D,
                    this.getZ(), 60, 1.4D, 1.2D, 1.4D, 0.04D);
        }
    }

    /** Zona de ceniza temporal (bajo coste): ceniza al suelo que ralentiza en la arena. */
    private void tickAshZone() {
        if (this.tickCount % 20 != 0) {
            return;
        }
        double radius = this.enraged ? 5.0D : 3.5D;
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 0.1D, this.getZ(),
                    this.enraged ? 18 : 8, radius * 0.6D, 0.1D, radius * 0.6D, 0.0D);
        }
        if (!this.enraged) {
            return; // solo ralentiza en enrage (efecto de arena, bajo coste)
        }
        for (Player player : this.level().getEntitiesOfClass(Player.class,
                this.getBoundingBox().inflate(radius))) {
            if (!player.isAlive() || player.isCreative() || player.isSpectator()) {
                continue;
            }
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, true));
        }
    }

    // ---------------------------------------------------------------------------
    // Invocaciones
    // ---------------------------------------------------------------------------

    private void summonShadows() {
        if (this.getTarget() == null) {
            return;
        }
        List<SombraDebilEntity> alive = this.level().getEntitiesOfClass(SombraDebilEntity.class,
                this.getBoundingBox().inflate(HEAL_RADIUS));
        if (alive.size() >= MAX_SHADOWS) {
            return;
        }
        int want = Math.min(2, MAX_SHADOWS - alive.size());
        for (int i = 0; i < want; i++) {
            SombraDebilEntity shadow = ModEntities.SOMBRA_DEBIL.get().create(this.level());
            if (shadow == null) {
                break;
            }
            BlockPos spot = summonSpot();
            shadow.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D,
                    this.getRandom().nextFloat() * 360.0F, 0.0F);
            // Marcadas como adds de jefa: mortales con cualquier arma y sin
            // disiparse por luz (ver SombraDebilEntity.isInvulnerableTo).
            shadow.getPersistentData().putBoolean(SombraDebilEntity.TAG_MADRE_ADD, true);
            this.level().addFreshEntity(shadow);
            summonFx(spot);
        }
    }

    private void summonSilentes() {
        Player target = this.level().getNearestPlayer(this, 64.0D);
        if (target == null || !target.isAlive()) {
            return;
        }
        for (int i = 0; i < 2; i++) {
            ElSilenteEntity silente = ModEntities.EL_SILENTE.get().create(this.level());
            if (silente == null) {
                break;
            }
            BlockPos spot = summonSpot();
            silente.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D,
                    this.getRandom().nextFloat() * 360.0F, 0.0F);
            this.level().addFreshEntity(silente);
            silente.startChase(target);
            summonFx(spot);
        }
    }

    private void summonFx(BlockPos spot) {
        this.level().playSound(null, spot, ModSounds.MADRE_SUMMON.get(),
                SoundSource.HOSTILE, 0.9F, 1.0F);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, spot.getX() + 0.5D, spot.getY() + 0.6D,
                    spot.getZ() + 0.5D, 20, 0.4D, 0.5D, 0.4D, 0.02D);
        }
    }

    /** Punto libre con suelo a 2-4 bloques de la jefa para materializar adds. */
    private BlockPos summonSpot() {
        RandomSource random = this.getRandom();
        BlockPos origin = this.blockPosition();
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            int dist = 2 + random.nextInt(3);
            BlockPos candidate = origin.offset(
                    (int) Math.round(Math.cos(angle) * dist), 0, (int) Math.round(Math.sin(angle) * dist));
            BlockPos feet = candidate;
            int guard = 0;
            while (!this.level().getBlockState(feet).getCollisionShape(this.level(), feet).isEmpty()
                    && guard++ < 4) {
                feet = feet.above();
            }
            for (int down = 0; down < 5; down++) {
                BlockPos floor = feet.below(down);
                if (!this.level().getBlockState(floor).getCollisionShape(this.level(), floor).isEmpty()) {
                    BlockPos stand = floor.above();
                    if (this.level().getBlockState(stand).getCollisionShape(this.level(), stand).isEmpty()) {
                        return stand;
                    }
                    break;
                }
            }
        }
        return origin;
    }

    // ---------------------------------------------------------------------------
    // Golpe de area de ceniza (Fase 2)
    // ---------------------------------------------------------------------------

    private void tickSlam() {
        if (this.slamWindup > 0) {
            if (--this.slamWindup == 0) {
                slamStrike();
            } else if (this.level() instanceof ServerLevel server && this.slamWindup % 3 == 0) {
                server.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 0.2D,
                        this.getZ(), 8, 1.4D, 0.7D, 1.4D, 0.02D);
            }
            return;
        }
        if (--this.slamCooldown > 0) {
            return;
        }
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || this.distanceTo(target) > 8.0F) {
            this.slamCooldown = 20;
            return;
        }
        this.slamWindup = 14;
        this.level().playSound(null, this.blockPosition(), ModSounds.MADRE_ROAR.get(),
                SoundSource.HOSTILE, 1.0F, 0.6F);
    }

    /** Onda de ceniza: daño + oscuridad + empuje a 6 bloques. */
    private void slamStrike() {
        this.slamCooldown = enraged ? 100 : 160;
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.FLASH, this.getX(), this.getY() + 0.6D,
                    this.getZ(), 2, 0.0D, 0.0D, 0.0D, 0.0D);
            server.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 0.4D,
                    this.getZ(), 80, 5.0D, 0.6D, 5.0D, 0.05D);
        }
        this.level().playSound(null, this.blockPosition(), net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 0.5F, 1.4F);
        for (Player player : this.level().getEntitiesOfClass(Player.class,
                this.getBoundingBox().inflate(6.0D))) {
            if (!player.isAlive() || player.isCreative() || player.isSpectator()) {
                continue;
            }
            if (this.distanceTo(player) > 7.0F) {
                continue;
            }
            player.hurt(this.level().damageSources().mobAttack(this), 6.0F);
            Vec3 away = player.position().subtract(this.position());
            double horizontal = Math.max(1.0E-4D, Math.sqrt(away.x * away.x + away.z * away.z));
            player.knockback(1.0D, away.x / horizontal, away.z / horizontal);
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0));
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean result = super.hurt(source, amount);
        if (result && !this.level().isClientSide && this.absorbWindup > 0
                && ElSilenteConfig.COMMON.madreInterruptibleAbsorbEnabled.get()) {
            this.absorbDamageTaken += amount;
            if (this.absorbDamageTaken >= 18.0F) {
                // Interrumpida: pierde la canalización (castigo ganado por el jugador).
                this.absorbWindup = 0;
                this.absorbed = true; // intento de absorción gastado
                this.tetherStaggerTicks = 40;
                this.level().playSound(null, this.blockPosition(), ModSounds.MADRE_ROAR.get(),
                        SoundSource.HOSTILE, 0.8F, 1.5F);
                if (this.level() instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.0D, this.getZ(),
                            30, 0.7D, 0.8D, 0.7D, 0.03D);
                }
            }
        }
        return result;
    }

    /** La Madre jamas se desvanece: es una jefa. */
    @Override
    public void checkDespawn() {
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public int getExperienceReward() {
        return 150;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Sin animaciones por ahora; el modelo se renderiza en pose base.
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }
}
