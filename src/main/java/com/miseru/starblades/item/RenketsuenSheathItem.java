package com.miseru.starblades.item;

import com.miseru.starblades.BladePlayerState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class RenketsuenSheathItem extends Item {
    public RenketsuenSheathItem(Settings settings) { super(settings); }

    public static Text voice(){return Text.literal("就像现在这样，和妈妈一起去各种各样的地方，积累许多回忆吧。\n为了总有一天……她能把我带去其中最棒的那个地方。");}

    public static void announce(net.minecraft.server.network.ServerPlayerEntity player, Text line) {
        if (BladePlayerState.claimSheathVoice(player)) {
            player.sendMessage(Text.literal("[阿赖耶]: ").append(line).withColor(0x87CEEB), false);
        }
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient) {
            if(user instanceof net.minecraft.server.network.ServerPlayerEntity p && com.miseru.starblades.SheathStorage.recover(p,stack))return TypedActionResult.success(stack,false);
            BladePlayerState.toggleSheath(user);
            if(user instanceof net.minecraft.server.network.ServerPlayerEntity p){com.miseru.starblades.BladePackets.sync(p);com.miseru.starblades.BladePackets.wear(p);}
            if (user instanceof net.minecraft.server.network.ServerPlayerEntity player) announce(player, voice());
        }
        return TypedActionResult.success(stack, world.isClient);
    }
}
