package com.elsilente.item;

import com.elsilente.block.LinternaSombrasBlockEntity;
import com.elsilente.config.ElSilenteConfig;
import com.elsilente.entity.SombraDebilEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Linterna de sombras: emite un haz de luz tenue para ahuyentar Sombras Debiles.
 *
 * - Mantener clic derecho: proyecta un haz (gasta carga).
 * - Si hay 2 o menos Sombras Debiles cerca del jugador, el haz las disipa.
 * - Si hay mas de 2, no las disipa (solo las revela/asusta levemente).
 * - Clic derecho sobre el suelo: la coloca como luz debil (nivel 5),
 *   guardando sus cargas; al romperla se recoge con esas mismas cargas.
 * - Agachado + clic derecho: consume 1 carbon/carbon vegetal y recarga la linterna.
 */
public class LinternaSombrasItem extends BlockItem {

    private static final String TAG_CHARGES = "LinternaCargas";
    private static final double BEAM_RANGE = 12.0D;
    private static final double SHADOW_COUNT_RADIUS = 16.0D;

    public LinternaSombrasItem(Block block, Properties properties) {
        super(block, properties);
    }

    public static int maxCharges() {
        return ElSilenteConfig.COMMON.lanternCharges.get();
    }

    public static int getCharges(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_CHARGES)) {
            return maxCharges();
        }
        return Math.max(0, Math.min(maxCharges(), tag.getInt(TAG_CHARGES)));
    }

    public static void setCharges(ItemStack stack, int value) {
        stack.getOrCreateTag().putInt(TAG_CHARGES, Math.max(0, Math.min(maxCharges(), value)));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return super.useOn(context);
        }
        Level level = context.getLevel();
        ItemStack stack = context.getItemInHand();

        // Agachado siempre recarga, incluso apuntando al suelo.
        if (player.isCrouching()) {
            return recharge(player, level, stack) ? InteractionResult.sidedSuccess(level.isClientSide)
                    : InteractionResult.PASS;
        }
        // Solo se coloca sobre la cara superior (en el suelo); en paredes/techos
        // o sin carga, se usa el haz en su lugar.
        if (context.getClickedFace() != Direction.UP || getCharges(stack) <= 0) {
            return startBeam(player, level, stack, context.getHand())
                    ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }
        int charges = getCharges(stack);
        InteractionResult result = super.useOn(context);
        if (result.consumesAction() && !level.isClientSide) {
            BlockPos placed = context.getClickedPos().relative(context.getClickedFace());
            if (level.getBlockEntity(placed) instanceof LinternaSombrasBlockEntity be) {
                be.setCharges(charges);
            }
        }
        return result;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isCrouching()) {
            return recharge(player, level, stack)
                    ? InteractionResultHolder.sidedSuccess(stack, level.isClientSide)
                    : InteractionResultHolder.fail(stack);
        }
        return startBeam(player, level, stack, hand)
                ? InteractionResultHolder.consume(stack)
                : InteractionResultHolder.fail(stack);
    }

    /** Recarga completa consumiendo 1 carbon o carbon vegetal del inventario. */
    private static boolean recharge(Player player, Level level, ItemStack stack) {
        if (getCharges(stack) >= maxCharges()) {
            if (!level.isClientSide) {
                player.displayClientMessage(
                        Component.translatable("elsilente.message.lanterna.full")
                                .withStyle(ChatFormatting.YELLOW), true);
            }
            return true;
        }
        int fuelSlot = findFuelSlot(player);
        if (fuelSlot < 0) {
            if (!level.isClientSide) {
                player.displayClientMessage(
                        Component.translatable("elsilente.message.lanterna.need_fuel")
                                .withStyle(ChatFormatting.GRAY), true);
            }
            return false;
        }
        if (!level.isClientSide) {
            player.getInventory().getItem(fuelSlot).shrink(1);
            setCharges(stack, maxCharges());
            level.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE,
                    SoundSource.PLAYERS, 0.6F, 1.4F);
            player.displayClientMessage(
                    Component.translatable("elsilente.message.lanterna.recharged",
                            getCharges(stack), maxCharges())
                            .withStyle(ChatFormatting.GOLD), true);
        }
        return true;
    }

    /** Enciende el haz mientras se mantiene pulsado el uso. */
    private static boolean startBeam(Player player, Level level, ItemStack stack, InteractionHand hand) {
        if (getCharges(stack) <= 0) {
            if (!level.isClientSide) {
                player.displayClientMessage(
                        Component.translatable("elsilente.message.lanterna.empty")
                                .withStyle(ChatFormatting.DARK_GRAY), true);
            }
            return false;
        }
        player.startUsingItem(hand);
        if (!level.isClientSide) {
            level.playSound(null, player.blockPosition(), SoundEvents.FLINTANDSTEEL_USE,
                    SoundSource.PLAYERS, 0.5F, 1.6F);
        }
        return true;
    }

    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remainingUseDuration) {
        if (!(living instanceof Player player)) {
            return;
        }
        if (level.isClientSide) {
            return;
        }
        if (!(level instanceof ServerLevel server)) {
            return;
        }

        int usedTicks = this.getUseDuration(stack) - remainingUseDuration;

        // Drena carga cada 10 ticks (0.5s).
        if (usedTicks % 10 == 0) {
            int charges = getCharges(stack);
            if (charges <= 0) {
                player.stopUsingItem();
                return;
            }
            setCharges(stack, charges - 1);
        }

        // Haz visible cada tick (particulas), detenido por paredes solidas.
        Vec3 from = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 to = clipBeam(server, player, from, from.add(look.scale(BEAM_RANGE)));
        spawnBeamParticles(server, from, to);

        // Logica de impacto cada 5 ticks.
        if (usedTicks % 5 != 0) {
            return;
        }

        SombraDebilEntity target = findShadowInBeam(server, player, from, to);
        if (target == null) {
            return;
        }

        List<SombraDebilEntity> nearby = server.getEntitiesOfClass(SombraDebilEntity.class,
                player.getBoundingBox().inflate(SHADOW_COUNT_RADIUS), SombraDebilEntity::isAlive);
        int count = nearby.size();

        if (count <= 2) {
            // Se disipa: hay pocas sombras (1 o 2).
            dispelShadow(server, target);
            server.playSound(null, target.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.PLAYERS, 0.7F, 1.8F);
            server.playSound(null, target.blockPosition(), SoundEvents.SOUL_ESCAPE,
                    SoundSource.HOSTILE, 0.6F, 1.2F);
        } else {
            // Demasiadas sombras: no se disipan.
            server.sendParticles(ParticleTypes.SMOKE, target.getX(), target.getY() + 0.8D, target.getZ(),
                    8, 0.2D, 0.3D, 0.2D, 0.01D);
            server.playSound(null, target.blockPosition(), SoundEvents.CANDLE_EXTINGUISH,
                    SoundSource.PLAYERS, 0.5F, 0.6F);
            if (usedTicks % 20 == 0) {
                player.displayClientMessage(
                        Component.translatable("elsilente.message.lanterna.too_many")
                                .withStyle(ChatFormatting.DARK_RED), true);
            }
        }

        if (getCharges(stack) <= 0) {
            player.stopUsingItem();
            server.playSound(null, player.blockPosition(), SoundEvents.LANTERN_BREAK,
                    SoundSource.PLAYERS, 0.4F, 1.8F);
            player.displayClientMessage(
                    Component.translatable("elsilente.message.lanterna.empty")
                            .withStyle(ChatFormatting.DARK_GRAY), true);
        }
    }

    /** Recorta el haz en el primer bloque solido para que no cruce muros. */
    private static Vec3 clipBeam(ServerLevel server, Player player, Vec3 from, Vec3 to) {
        HitResult hit = server.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : to;
    }

    private static void spawnBeamParticles(ServerLevel server, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        int steps = 24;
        for (int i = 1; i <= steps; i++) {
            double t = i / (double) steps;
            Vec3 p = from.add(delta.scale(t));
            server.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.01D, 0.01D, 0.01D, 0.0D);
            if (i % 4 == 0) {
                server.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 1, 0.02D, 0.02D, 0.02D, 0.0D);
            }
        }
    }

    @Nullable
    private static SombraDebilEntity findShadowInBeam(ServerLevel server, Player player, Vec3 from, Vec3 to) {
        AABB search = player.getBoundingBox().expandTowards(player.getLookAngle().scale(BEAM_RANGE)).inflate(1.0D);
        List<SombraDebilEntity> shadows = server.getEntitiesOfClass(SombraDebilEntity.class, search, SombraDebilEntity::isAlive);
        SombraDebilEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (SombraDebilEntity shadow : shadows) {
            AABB box = shadow.getBoundingBox().inflate(0.4D);
            Optional<Vec3> hit = box.clip(from, to);
            if (hit.isPresent()) {
                double dist = from.distanceToSqr(hit.get());
                if (dist < bestDist) {
                    bestDist = dist;
                    best = shadow;
                }
                continue;
            }
            // Tambien acepta si el rayo pasa muy cerca del centro.
            Vec3 center = shadow.position().add(0, shadow.getBbHeight() * 0.5D, 0);
            double distToLine = distanceToSegment(center, from, to);
            if (distToLine < 0.8D) {
                double dist = from.distanceToSqr(center);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = shadow;
                }
            }
        }
        return best;
    }

    private static double distanceToSegment(Vec3 point, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double denom = ab.lengthSqr();
        if (denom < 0.0001D) {
            return point.distanceTo(a);
        }
        double t = Math.max(0.0D, Math.min(1.0D, point.subtract(a).dot(ab) / denom));
        Vec3 proj = a.add(ab.scale(t));
        return point.distanceTo(proj);
    }

    private static void dispelShadow(ServerLevel server, SombraDebilEntity shadow) {
        server.sendParticles(ParticleTypes.SOUL, shadow.getX(), shadow.getY() + 0.8D, shadow.getZ(),
                10, 0.2D, 0.3D, 0.2D, 0.02D);
        server.sendParticles(ParticleTypes.SMOKE, shadow.getX(), shadow.getY() + 0.5D, shadow.getZ(),
                8, 0.2D, 0.2D, 0.2D, 0.01D);
        shadow.discard();
    }

    private static int findFuelSlot(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.is(Items.COAL) || s.is(Items.CHARCOAL)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        // Asegura que el NBT de cargas exista para mostrar la barra.
        if (!level.isClientSide && (!stack.hasTag() || !stack.getTag().contains(TAG_CHARGES))) {
            setCharges(stack, maxCharges());
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getCharges(stack) > 0;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        int max = maxCharges();
        return max <= 0 ? 0 : Math.round(13.0F * getCharges(stack) / (float) max);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xFFCC66;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("elsilente.tooltip.linterna.charges", getCharges(stack), maxCharges())
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("elsilente.tooltip.linterna.use")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("elsilente.tooltip.linterna.recharge")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("elsilente.tooltip.linterna.place")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
