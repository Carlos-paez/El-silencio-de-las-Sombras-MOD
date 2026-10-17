package com.elsilente.item;

import com.elsilente.ElSilenteMod;
import com.elsilente.event.ReinoHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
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
import java.util.List;

/**
 * PERGAMINO DE RETORNO (exploracion del reino): un pergamino de ceniza que, al
 * leerse dentro del Reino de las Sombras, devuelve al jugador a la posicion
 * desde la que entro. Es la red de seguridad para adentrarse lejos sin miedo a
 * no volver. Se consume con el uso y solo funciona dentro del reino.
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public class PergaminoRetornoItem extends Item {

    public PergaminoRetornoItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.success(stack);
        }

        if (!server.dimension().equals(ReinoHandler.REINO)) {
            serverPlayer.displayClientMessage(Component.translatable("elsilente.message.scroll.elsewhere")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
            return InteractionResultHolder.fail(stack);
        }

        if (!ReinoHandler.sendBack(serverPlayer)) {
            serverPlayer.displayClientMessage(Component.translatable("elsilente.message.scroll.failed")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
            return InteractionResultHolder.fail(stack);
        }

        server.sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1.0D, player.getZ(),
                36, 0.5D, 0.8D, 0.5D, 0.02D);
        server.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT,
                SoundSource.PLAYERS, 0.9F, 0.8F);
        serverPlayer.displayClientMessage(Component.translatable("elsilente.message.scroll.used")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC), false);

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("elsilente.tooltip.pergamino")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("elsilente.tooltip.pergamino.hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
