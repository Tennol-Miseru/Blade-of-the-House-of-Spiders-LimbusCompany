package com.miseru.starblades;

import com.miseru.starblades.item.ModItems;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/** Legacy saves only. No new weapon storage; all normal saya are visual proxies. */
public final class SheathStorage {
    private SheathStorage() {}
    public static ItemStack stored(ItemStack sheath){
        if(!sheath.isOf(ModItems.RENKETSUEN_SHEATH))return ItemStack.EMPTY;
        var contents=sheath.get(DataComponentTypes.CONTAINER);
        if(contents==null)return ItemStack.EMPTY;
        var it=contents.iterateNonEmptyCopy().iterator();
        if(!it.hasNext())return ItemStack.EMPTY;
        ItemStack sword=it.next();
        return sword.isOf(ModItems.TIAN_SHA_STAR_BLADE)&&sword.getCount()==1&&!it.hasNext()?sword:ItemStack.EMPTY;
    }
    public static boolean empty(ItemStack sheath){
        if(!sheath.isOf(ModItems.RENKETSUEN_SHEATH))return false;
        var contents=sheath.get(DataComponentTypes.CONTAINER);
        return contents==null||!contents.iterateNonEmptyCopy().iterator().hasNext();
    }
    public static boolean hasEmpty(PlayerEntity p){
        var inv=p.getInventory();for(int i=0;i<inv.size();i++)if(empty(inv.getStack(i)))return true;
        return false;
    }
    public static boolean carriesRenketsuen(PlayerEntity p){
        var inventory=p.getInventory();
        for(int i=0;i<inventory.size();i++)if(inventory.getStack(i).isOf(ModItems.RENKETSUEN_SHEATH))return true;
        return false;
    }
    public static int wear(PlayerEntity p){
        if(!BladePlayerState.isSheathEquipped(p))return 0;
        var inv=p.getInventory();boolean empty=false;
        for(int i=0;i<inv.size();i++){
            var stack=inv.getStack(i);
            if(!stored(stack).isEmpty())return 2;
            if(empty(stack))empty=true;
        }
        return empty?1:0;
    }
    /** Explicit one-way migration. Full inventory leaves the stored sword untouched. */
    public static boolean recover(ServerPlayerEntity p,ItemStack sheath){
        ItemStack sword=stored(sheath);
        if(sword.isEmpty())return false;
        int slot=p.getInventory().getEmptySlot();
        if(slot<0){p.sendMessage(Text.literal("请腾出一个背包格，再右键连血缘取回旧版天杀星刀。"),true);return true;}
        sheath.remove(DataComponentTypes.CONTAINER);
        p.getInventory().setStack(slot,sword);
        p.getInventory().markDirty();p.currentScreenHandler.sendContentUpdates();
        BladePackets.sync(p);BladePackets.wear(p);
        p.sendMessage(Text.literal("已取回旧版收纳的天杀星刀。新版自动收刀不再移动物品。"),true);
        return true;
    }
}
