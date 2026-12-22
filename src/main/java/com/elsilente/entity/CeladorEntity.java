package com.elsilente.entity;

import com.elsilente.config.ElSilenteConfig;
import com.elsilente.registry.ModItems;
import com.elsilente.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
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

/**
 * EL CELADOR - jefe del reino de las sombras.
 *
 * Guardián de las criptas de ceniza: una silueta encorazada que NUNCA muere a
 * golpe ciego. Su mecanica central es la GUARDIA:
 *  - Mientras su guardia esta intacta recibe un 70% menos de dano.
 *  - Cada golpe que recibe gasta su guardia; al agotarse entra en ESTUPOR
 *    (~4 s) en el que es lento y recibe dano pleno (x1.5 en Fase 2).
 *  - Tras el estupor recarga la guardia, pero hay una ventana para castigar.
 *
 * Fases:
 *  - FASE 1 (>60%): golpes pesados telegrafiados y embestida en linea recta.
 *  - FASE 2 (<=60%): arranca el armazon: corre mas, pero al estupefacto recibe
 *    x1.5 de dano (de cristal).
 *  - ENRAGE (<25%): rugido, +30% velocidad y onda de ceniza a corto alcance.
 *
 * Invocable en el reino (BossInvocationHandler); no aparece nunca natural.
 */
public class CeladorEntity extends Monster implements GeoEntity {

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            Component.translatable("entity.elsilente.celador"),
            BossEvent.BossBarColor.RED,
            BossEvent.BossBarOverlay.NOTCHED_10);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    /** Guardia maxima: cada punto de dano recibido la gasta. */
    private static final float MAX_GUARD = 120.0F;
    /** Reduccion de dano con guardia intacta (70% menos). */
    private static final float GUARD_DAMAGE_FACTOR = 0.3F;
    /** Duracion del estupor al romperse la guardia (ticks). */
    private static final int STUN_DURATION = 80;
    /** Ticks sin recibir dano antes de que la guardia empiece a recargar. */
    private static final int GUARD_REGEN_DELAY = 40;
    /** Vida en la que entra en rage (< 25%). */
    private static final float ENRAGE_THRESHOLD = 0.25F;
    /** Vida en la que pasa a Fase 2 (<= 60%). */
    private static final float PHASE_TWO_THRESHOLD = 0.60F;

    private float guard = MAX_GUARD;
    private int stunTicks = 0;
    private int sinceLastHurt = 0;
    private int chargeCooldown = 200;
    private int chargeTicks = 0;
    private int chargeRecoveryTicks = 0;
    private int anchorCooldown = 0;
    private boolean phaseTwoRoared = false;
    private boolean enraged = false;
    private boolean sealRecognized = false;

    public CeladorEntity(EntityType<? extends CeladorEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 450.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.26D)
                .add(Attributes.ATTACK_DAMAGE, 14.0D)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ARMOR, 8.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0D, false));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ---------------------------------------------------------------------------
    // Persistencia (no re-enrage ni re-ruge al recargar el mundo)
    // ---------------------------------------------------------------------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Guard", this.guard);
        tag.putBoolean("PhaseTwoRoared", this.phaseTwoRoared);
        tag.putBoolean("Enraged", this.enraged);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.guard = tag.contains("Guard") ? tag.getFloat("Guard") : MAX_GUARD;
        this.phaseTwoRoared = tag.getBoolean("PhaseTwoRoared");
        this.enraged = tag.getBoolean("Enraged");
        if (this.enraged) {
            this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.34D);
        }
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
    // Nucleo: guardia, estupor y fases
    // ---------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());

        if (this.chargeRecoveryTicks > 0) {
            this.chargeRecoveryTicks--;
        }
        if (this.stunTicks > 0) {
            this.stunTicks--;
            if (this.stunTicks == 0) {
                // Fin del estupor: recarga parcial de la guardia.
                this.guard = MAX_GUARD * 0.6F;
                this.sinceLastHurt = 0;
            }
        } else {
            // Recarga de guardia tras un tiempo sin recibir dano.
            if (++this.sinceLastHurt > GUARD_REGEN_DELAY && this.guard < MAX_GUARD) {
                this.guard = Math.min(MAX_GUARD, this.guard + 2.0F);
            }
            tickAnchorPulse();
            tickCharge();
        }

        if (isPhaseTwo() && !this.phaseTwoRoared) {
            this.phaseTwoRoared = true;
            roar();
        }
        if (!enraged && this.getHealth() <= this.getMaxHealth() * ENRAGE_THRESHOLD) {
            enterEnrage();
        }
        if (!this.sealRecognized && this.getTarget() instanceof Player targetPlayer) {
            if (targetPlayer.getMainHandItem().is(ModItems.SELLO_UMBRAL.get())
                    || targetPlayer.getOffhandItem().is(ModItems.SELLO_UMBRAL.get())
                    || targetPlayer.getInventory().contains(new net.minecraft.world.item.ItemStack(ModItems.SELLO_UMBRAL.get()))) {
                this.sealRecognized = true;
                // Reconoce al portador del Sello: ruge y se vuelve mas agresivo.
                this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(enraged ? 0.36D : 0.31D);
                this.level().playSound(null, this.blockPosition(), ModSounds.CELADOR_ROAR.get(),
                        SoundSource.HOSTILE, 1.4F, 0.6F);
                if (this.level() instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 1.2D, this.getZ(),
                            20, 0.5D, 0.8D, 0.5D, 0.02D);
                }
            }
        }
    }

    /** Aplica la logica de guardia/estupor al recibir dano. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide) {
            return super.hurt(source, amount);
        }
        float applied = amount;
        boolean backstab = isBackstab(source);
        boolean punishWindow = this.chargeRecoveryTicks > 0 || this.stunTicks > 0;

        if (this.stunTicks > 0) {
            // Estupefacto: dano pleno; en Fase 2 es de cristal.
            applied *= isPhaseTwo() ? 1.5F : 1.0F;
            if (backstab) {
                applied *= 1.2F;
            }
        } else if (this.guard > 0.0F) {
            // Guardia intacta: gasta la barra y reduce el dano.
            float guardDamage = amount;
            if (ElSilenteConfig.COMMON.celadorCounterWindowEnabled.get() && backstab) {
                // Golpe por detras: castiga mas la guardia y atraviesa algo mas.
                guardDamage = amount * 1.5F;
                applied *= 0.55F;
            } else if (ElSilenteConfig.COMMON.celadorCounterWindowEnabled.get() && this.chargeRecoveryTicks > 0) {
                // Ventana tras embestida fallida.
                guardDamage = amount * 1.35F;
                applied *= 0.5F;
            } else {
                applied *= GUARD_DAMAGE_FACTOR;
            }
            this.guard = Math.max(0.0F, this.guard - guardDamage);
            this.sinceLastHurt = 0;
            if (ElSilenteConfig.COMMON.celadorCounterWindowEnabled.get() && (backstab || this.chargeRecoveryTicks > 0)) {
                this.level().playSound(null, this.blockPosition(), net.minecraft.sounds.SoundEvents.ANVIL_LAND,
                        SoundSource.HOSTILE, 0.35F, 1.8F);
            }
            if (this.guard <= 0.0F) {
                breakGuard();
            }
        } else if (ElSilenteConfig.COMMON.celadorCounterWindowEnabled.get() && backstab) {
            applied *= 1.15F;
        }
        return super.hurt(source, applied);
    }

    private boolean isBackstab(DamageSource source) {
        if (!(source.getEntity() instanceof LivingEntity attacker)) {
            return false;
        }
        Vec3 toAttacker = attacker.position().subtract(this.position());
        double len = Math.sqrt(toAttacker.x * toAttacker.x + toAttacker.z * toAttacker.z);
        if (len < 1.0E-4D) {
            return false;
        }
        Vec3 look = this.getLookAngle();
        double dot = (look.x * toAttacker.x + look.z * toAttacker.z) / (Math.max(1.0E-4D, Math.sqrt(look.x * look.x + look.z * look.z)) * len);
        // dot < -0.25 significa que el atacante esta mayormente detras.
        return dot < -0.25D;
    }

    /** La guardia se agota: estupor, es lento y recibe dano pleno. */
    private void breakGuard() {
        this.stunTicks = STUN_DURATION;
        this.setDeltaMovement(this.getDeltaMovement().scale(0.2D));
        this.level().playSound(null, this.blockPosition(), ModSounds.CELADOR_BREAK.get(),
                SoundSource.HOSTILE, 1.2F, 0.8F);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.4D,
                    this.getZ(), 40, 0.5D, 0.9D, 0.5D, 0.15D);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0D,
                    this.getZ(), 20, 0.4D, 0.6D, 0.4D, 0.02D);
        }
    }

    private boolean isPhaseTwo() {
        return this.getHealth() <= this.getMaxHealth() * PHASE_TWO_THRESHOLD;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // En Fase 2 arranca el armazon: mas velocidad pero sin tanta guardia.
        if (!this.level().isClientSide && isPhaseTwo()) {
            this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(enraged ? 0.34D : 0.30D);
        }
    }

    private void roar() {
        this.level().playSound(null, this.blockPosition(), ModSounds.CELADOR_ROAR.get(),
                SoundSource.HOSTILE, 1.5F, 0.9F);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.2D,
                    this.getZ(), 60, 0.7D, 1.0D, 0.7D, 0.04D);
        }
    }

    private void enterEnrage() {
        this.enraged = true;
        this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.34D);
        this.level().playSound(null, this.blockPosition(), ModSounds.CELADOR_ROAR.get(),
                SoundSource.HOSTILE, 1.6F, 0.7F);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 1.0D,
                    this.getZ(), 90, 0.9D, 1.2D, 0.9D, 0.05D);
        }
        // Onda de ceniza inicial al enfurecer.
        ashShockwave();
    }

    /** Onda de ceniza a corto alcance (enrage): daño + empuje + oscuridad. */
    private void ashShockwave() {
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.FLASH, this.getX(), this.getY() + 0.6D,
                    this.getZ(), 2, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        for (Player player : this.level().getEntitiesOfClass(Player.class,
                this.getBoundingBox().inflate(5.0D))) {
            if (!player.isAlive() || player.isCreative() || player.isSpectator()) {
                continue;
            }
            if (this.distanceTo(player) > 6.0F) {
                continue;
            }
            player.hurt(this.level().damageSources().mobAttack(this), 7.0F);
            Vec3 away = player.position().subtract(this.position());
            double horizontal = Math.max(1.0E-4D, Math.sqrt(away.x * away.x + away.z * away.z));
            player.knockback(1.2D, away.x / horizontal, away.z / horizontal);
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
        }
    }

    // ---------------------------------------------------------------------------
    // Embestida (Fase 1): carrera en linea recta que golpea a quien cruza.
    // ---------------------------------------------------------------------------

    private void tickCharge() {
        if (chargeTicks > 0) {
            chargeTicks--;
            // Mientras embiste, empuja a los jugadores que toca.
            boolean hitSomeone = false;
            for (Player player : this.level().getEntitiesOfClass(Player.class,
                    this.getBoundingBox().inflate(0.6D))) {
                if (!player.isAlive() || player.isCreative() || player.isSpectator()) {
                    continue;
                }
                player.hurt(this.level().damageSources().mobAttack(this), 10.0F);
                Vec3 push = player.position().subtract(this.position());
                double horizontal = Math.max(1.0E-4D, Math.sqrt(push.x * push.x + push.z * push.z));
                player.knockback(1.6D, push.x / horizontal, push.z / horizontal);
                hitSomeone = true;
            }
            if (this.level() instanceof ServerLevel server && chargeTicks % 2 == 0) {
                server.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 0.4D,
                        this.getZ(), 6, 0.3D, 0.3D, 0.3D, 0.02D);
            }
            if (chargeTicks == 0 && !hitSomeone && ElSilenteConfig.COMMON.celadorCounterWindowEnabled.get()) {
                // Embestida fallida: ventana de castigo.
                this.chargeRecoveryTicks = 45;
                this.level().playSound(null, this.blockPosition(), net.minecraft.sounds.SoundEvents.ANVIL_LAND,
                        SoundSource.HOSTILE, 0.5F, 0.7F);
            }
            return;
        }
        if (--chargeCooldown > 0) {
            return;
        }
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || this.distanceTo(target) > 16.0F) {
            chargeCooldown = 40;
            return;
        }
        // Embestida: mira al objetivo y avanza rapido en esa direccion.
        chargeCooldown = enraged ? 120 : 200;
        chargeTicks = 14;
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        Vec3 dir = target.position().subtract(this.position()).normalize();
        this.setDeltaMovement(dir.x * 1.6D, 0.0D, dir.z * 1.6D);
        this.level().playSound(null, this.blockPosition(), ModSounds.CELADOR_ROAR.get(),
                SoundSource.HOSTILE, 0.9F, 1.2F);
    }

    /** Pulso de ancla: castiga moverse durante el pulso, premia la quietud. */
    private void tickAnchorPulse() {
        if (!ElSilenteConfig.COMMON.celadorAnchorPulseEnabled.get()) {
            return;
        }
        if (this.anchorCooldown > 0) {
            this.anchorCooldown--;
            return;
        }
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || this.distanceTo(target) > 12.0F) {
            return;
        }
        this.anchorCooldown = 160; // 8s
        this.level().playSound(null, this.blockPosition(), ModSounds.CELADOR_ROAR.get(),
                SoundSource.HOSTILE, 0.7F, 1.8F);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SONIC_BOOM, this.getX(), this.getY() + 1.2D, this.getZ(),
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        double speed = target.getDeltaMovement().horizontalDistanceSqr();
        if (speed > 0.003D) {
            // Se movio durante el pulso: el Celador lo castiga con un empujon leve.
            this.getNavigation().moveTo(target, 1.25D);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
        }
    }

    /** El Celador jamas se desvanece: es un jefe. */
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
