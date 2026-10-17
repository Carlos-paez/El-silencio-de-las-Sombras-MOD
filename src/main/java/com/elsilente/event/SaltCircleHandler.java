package com.elsilente.event;

import com.elsilente.ElSilenteMod;
import com.elsilente.registry.ModItems;
import com.elsilente.util.SaltBarrier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * CIRCULO DE SAL (defensa nueva): con un Corazon Silente o un punado de Ceniza
 * Silente en la mano, clic derecho sobre una Linea de sal la CONSAGRA. Una sal
 * consagrada protege un radio mayor frente al spawn natural de Sombras
 * (config defenses.saltCircleRadius) y queda guardada en {@code SaltBarrierData}.
 * Consume el Corazon o la Ceniza (la Ceniza es el recurso barato y repetible del
 * reino de las sombras).
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public final class SaltCircleHandler {

    private SaltCircleHandler() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack held = event.getItemStack();
        boolean withHeart = held.is(ModItems.CORAZON_SILENTE.get());
        boolean withAsh = held.is(ModItems.CENIZA_SILENTE.get());
        if (!withHeart && !withAsh) {
            return;
        }
        BlockPos pos = event.getPos();
        ServerLevel level = player.serverLevel();
        if (!(level.getBlockState(pos).getBlock() instanceof com.elsilente.block.LineaSalBlock)) {
            return;
        }
        if (SaltBarrier.isConsecrated(level, pos)) {
            player.displayClientMessage(Component.translatable("elsilente.message.saltcircle.already")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        if (!SaltBarrier.consecrate(level, pos)) {
            return;
        }

        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5D, pos.getY() + 0.4D,
                pos.getZ() + 0.5D, 40, 1.2D, 0.3D, 1.2D, 0.01D);
        level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.8F, 1.2F);
        player.displayClientMessage(Component.translatable("elsilente.message.saltcircle")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC), false);

        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
