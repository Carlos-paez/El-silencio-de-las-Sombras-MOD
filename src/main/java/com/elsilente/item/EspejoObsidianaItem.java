package com.elsilente.item;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.ElSilenteEntity;
import com.elsilente.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;

/**
 * ESPEJO DE OBSIDIANA (defensa nueva): refleja la mirada de El Silente.
 *
 * Al usarlo, si El Silente esta a menos de 16 bloques, le devuelve su propia
 * mirada y lo destierra (desaparece sin dejar rastro de reaparicion, a
 * diferencia de su retirada normal). Consume una carga y entra en enfriamiento.
 * Es el "boton de panico" para cuando te ha emboscado de noche.
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public class EspejoObsidianaItem extends Item {

    /** Alcance del reflejo (bloques). */
    private static final double RANGE = 16.0D;
    /** Enfriamiento entre usos (ticks). */
    private static final int COOLDOWN = 200;

    public EspejoObsidianaItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel server)) {
            return InteractionResultHolder.success(stack);
        }

        ElSilenteEntity target = server
                .getEntitiesOfClass(ElSilenteEntity.class, player.getBoundingBox().inflate(RANGE))
                .stream()
                .min(Comparator.comparingDouble(entity -> entity.distanceToSqr(player)))
                .orElse(null);
        if (target == null) {
            player.displayClientMessage(Component.translatable("elsilente.message.mirror.empty")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
            return InteractionResultHolder.fail(stack);
        }

        target.repelByMirror();
        server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 1.4D,
                player.getZ(), 24, 0.4D, 0.4D, 0.4D, 0.01D);
        server.playSound(null, player.blockPosition(), ModSounds.VANISH.get(),
                SoundSource.PLAYERS, 0.9F, 1.6F);
        player.displayClientMessage(Component.translatable("elsilente.message.mirror.reflect")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), false);

        player.getCooldowns().addCooldown(this, COOLDOWN);
        stack.hurtAndBreak(1, player, broken -> broken.broadcastBreakEvent(hand));
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("elsilente.tooltip.espejo")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("elsilente.tooltip.espejo.hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    /** La Ceniza Silente repara el espejo en el yunque (recurso del reino). */
    @Override
    public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
        return repair.is(com.elsilente.registry.ModItems.CENIZA_SILENTE.get())
                || super.isValidRepairItem(toRepair, repair);
    }
}
