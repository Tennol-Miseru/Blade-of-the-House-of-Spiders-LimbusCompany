package com.miseru.starblades.item;

import com.miseru.starblades.BladePlayerState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class GoldenChainItem extends Item {
    public GoldenChainItem(Settings settings) { super(settings); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient) {
            int before = BladePlayerState.getErosion(user);
            int after = 0;
            if (before > after) {
                BladePlayerState.setErosion(user, after);
                if (user instanceof net.minecraft.server.network.ServerPlayerEntity p) com.miseru.starblades.BladePackets.sync(p);
                stack.decrement(1);
                ((ServerWorld) world).spawnParticles(ParticleTypes.END_ROD,
                        user.getX(), user.getBodyY(0.65), user.getZ(), 28, 0.5, 0.7, 0.5, 0.04);
                user.sendMessage(Text.literal("§6某人的金色锁链重新连接了所有被删去的事物。"), false);
            } else {
                user.sendMessage(Text.literal("§7尚无需要重新连接的事物。"), true);
            }
        }
        return TypedActionResult.success(stack, world.isClient);
    }
}
