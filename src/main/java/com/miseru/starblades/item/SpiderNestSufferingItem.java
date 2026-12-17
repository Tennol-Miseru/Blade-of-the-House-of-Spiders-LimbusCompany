package com.miseru.starblades.item;

import com.miseru.starblades.data.SpiderNestDamageConfig;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.util.Formatting;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import java.util.Locale;
import java.util.List;

/** Right click raises the shared Spider Nest damage multiplier; sneak-right-click lowers it. */
public final class SpiderNestSufferingItem extends Item {
    public SpiderNestSufferingItem(Settings settings){super(settings);}
    @Override public void appendTooltip(ItemStack stack,Item.TooltipContext context,List<Text> tooltip,TooltipType type){
        tooltip.add(Text.literal("右键调整BOSS攻击、玩家武器与生命倍率（比例减伤）").formatted(Formatting.GRAY));
        tooltip.add(Text.literal("倍率范围：0.1×～10.0×（0.1步进）").formatted(Formatting.DARK_RED));
    }
    @Override public TypedActionResult<ItemStack> use(World world,PlayerEntity user,Hand hand){
        ItemStack stack=user.getStackInHand(hand);
        if(user instanceof net.minecraft.server.network.ServerPlayerEntity player)
            com.miseru.starblades.BladePackets.spiderPanel(player,true);
        return TypedActionResult.success(stack,world.isClient);
    }
}
