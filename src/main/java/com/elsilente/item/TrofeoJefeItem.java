package com.elsilente.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Trofeo de un jefe del reino (§17 de MEJORAS.md).
 *
 * Los restos de El Celador y de La Madre de Cenizas son reliquias: no se
 * craftean, se exhiben. Cada trofeo lleva su propia linea de flavor para que
 * el jugador recuerde de donde salio.
 */
public class TrofeoJefeItem extends Item {

    private final String tooltipKey;

    public TrofeoJefeItem(Properties properties, String tooltipKey) {
        super(properties);
        this.tooltipKey = tooltipKey;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(this.tooltipKey)
                .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
    }
}
