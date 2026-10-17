package com.elsilente.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * CORAZON VERDADERO (§16 de MEJORAS.md): trofeo del Rey Silente.
 *
 * Es el unico resto del corazon «verdadero» del Silente; al consumirlo el
 * portador queda marcado por su fuerza: curacion plena y efectos duraderos
 * que le permiten sobrevivir en la ceniza (vision en la oscuridad, resistencia
 * y regeneracion). Un solo uso, sin enfriamiento: el objeto ES el recurso.
 */
public class CorazonVerdaderoItem extends Item {

    public CorazonVerdaderoItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }

        if (!player.getAbilities().invulnerable) {
            stack.shrink(1);
        }

        // Curacion plena: se cierra la herida del todo.
        player.setHealth(player.getMaxHealth());

        // Vigor duradero: el reino deja de ser ciego para quien lo ha vencido.
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 12000, 0, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 3600, 0, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1, false, true, true));

        level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.9F, 0.7F);
        player.displayClientMessage(Component.translatable("elsilente.message.corazon_verdadero.used")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC), false);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("elsilente.tooltip.corazon_verdadero")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("elsilente.tooltip.corazon_verdadero.hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
