package com.miseru.starblades;
import com.miseru.starblades.client.MetaVisual;
import com.miseru.starblades.client.GhostRenderer;
import com.miseru.starblades.item.ModItems;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
public class StarBladesClient implements ClientModInitializer {
    private int charge=999;
    private static boolean corrosion(net.minecraft.entity.player.PlayerEntity p){
        return p!=null&&(Awakening.critical(p)||p.getActiveItem().isOf(ModItems.EGO)
            ||p.getItemCooldownManager().isCoolingDown(ModItems.EGO)||com.miseru.starblades.client.EgoStage.corroding());
    }
    private static String corrosionLabel(net.minecraft.entity.player.PlayerEntity p){
        float cd=p.getItemCooldownManager().getCooldownProgress(ModItems.EGO,0);
        return "三千大世界·侵蚀"+(cd>0?"  "+(int)Math.ceil(cd*12)+"s":
            p.getActiveItem().isOf(ModItems.EGO)?"  "+Math.min(100,p.getItemUseTime()*100/Awakening.HOLD)+"%":"");
    }
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Awakening.Charge.ID,(s,c)->c.client().execute(()->{charge=s.amount();Awakening.clientDebt=charge<999;}));
        com.miseru.starblades.client.EgoStage.init();
        com.miseru.starblades.mixin.client.ModelPredicateInvoker.starblades$register(ModItems.EGO,net.minecraft.util.Identifier.of("starblades","corrosion"),
            (stack,world,entity,seed)->corrosion(entity instanceof net.minecraft.entity.player.PlayerEntity p?p:MinecraftClient.getInstance().player)?1f:0f);
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.LocalBladeSound.ID,(sound,ctx)->ctx.client().execute(()->{
            if(ctx.client().world==null)return;
            if(sound.key().equals("combat_refresh")){
                com.miseru.starblades.client.CombatMusic.combat();
                return;
            }
            var instance=new net.minecraft.client.sound.PositionedSoundInstance(
                    net.minecraft.util.Identifier.of("starblades",sound.key()),net.minecraft.sound.SoundCategory.PLAYERS,
                    sound.volume(),sound.pitch(),net.minecraft.client.sound.SoundInstance.createRandom(),false,0,
                    net.minecraft.client.sound.SoundInstance.AttenuationType.NONE,0,0,0,true);
            ctx.client().getSoundManager().play(instance);
        }));
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.Pose.ID,(g,c)->c.client().execute(()->com.miseru.starblades.client.BladeAnimations.receive(g)));
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.PoseSequence.ID,(g,c)->c.client().execute(()->com.miseru.starblades.client.BladeAnimations.receive(g)));
        var skill=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.starblades.skill",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_V,"category.starblades"));
        var space=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.starblades.space",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_Y,"category.starblades"));
        var offhandDihui=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.starblades.dihui_offhand",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_C,"category.starblades"));
        com.miseru.starblades.mixin.client.ModelPredicateInvoker.starblades$register(ModItems.RENKETSUEN_SHEATH,net.minecraft.util.Identifier.of("starblades","loaded"),(stack,world,entity,seed)->SheathStorage.stored(stack).isEmpty()?0f:1f);
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.Wear.ID,(g,c)->c.client().execute(()->GhostRenderer.receiveWear(g)));
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.State.ID,(s,c)->c.client().execute(()->{
            boolean change=MetaVisual.erosion!=s.erosion();
            MetaVisual.erosion=s.erosion(); MetaVisual.mode=s.mode(); MetaVisual.stacks=s.stacks(); MetaVisual.unlocks=s.unlocks(); MetaVisual.selectionMask=s.selectionMask(); MetaVisual.sheath=s.sheath(); MetaVisual.ultimate=s.ultimate();
            if(change)c.client().updateWindowTitle();
        }));
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.Replay.ID,(g,c)->c.client().execute(()->GhostRenderer.receiveReplay(g)));
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.DimensionalScene.ID,(g,c)->c.client().execute(()->{
            var player=c.client().player;
            if(!g.cancelled() && player!=null && player.getId()==g.owner())
                com.miseru.starblades.client.CombatMusic.start(g.unlocks(),DimensionalCutTimeline.totalDuration(g.preludeTicks()));
            com.miseru.starblades.client.DimensionalSkylight.receive(g);
            if(g.cancelled())GhostRenderer.cancelDimensionalScene(g.owner(),g.startTick());
            com.miseru.starblades.client.TianshaCinematicCamera.receiveScene(g);
        }));
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.DimensionalEcho.ID,(g,c)->c.client().execute(()->GhostRenderer.receiveDimensionalEcho(g)));
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.Ghost.ID,(g,c)->c.client().execute(()->GhostRenderer.receive(g)));
        ClientPlayConnectionEvents.DISCONNECT.register((h,c)->{
            com.miseru.starblades.client.CombatMusic.clear();
            MetaVisual.reset();
            GhostRenderer.clear();
            com.miseru.starblades.client.DimensionalSkylight.clear();
            com.miseru.starblades.client.BladeAnimations.clear();
            com.miseru.starblades.client.DihuiAutoChain.clear();
            com.miseru.starblades.client.BladePresentation.clear();
            com.miseru.starblades.client.BladeTrailRenderer.clear();
            com.miseru.starblades.client.DimensionalCutRenderer.clear();
            com.miseru.starblades.client.TianshaCinematicCamera.stop();
            c.updateWindowTitle();
        });
        ClientTickEvents.END_CLIENT_TICK.register(c->{
            com.miseru.starblades.client.CombatMusic.checkPlayback(c);
            com.miseru.starblades.client.DihuiAutoChain.tick(c);

            if(c.player==null || c.world==null || !ClientPlayNetworking.canSend(BladePackets.Action.ID)) return;
            while(skill.wasPressed()) ClientPlayNetworking.send(new BladePackets.Action(1));
            while(space.wasPressed()) ClientPlayNetworking.send(new BladePackets.Action(2));
            while(offhandDihui.wasPressed()) {
                if(offhandDihui.isPressed() && c.currentScreen==null && BladeHandLayout.usesBranchWheel(c.player) && !c.player.isSpectator())
                    c.setScreen(new com.miseru.starblades.client.DihuiWheel(offhandDihui));
            }
            com.miseru.starblades.client.DimensionalSkylight.mist(c);
            GhostRenderer.tick(c);
            com.miseru.starblades.client.BladeTrailRenderer.tick(c);
            com.miseru.starblades.client.BladeAnimations.tick(c);
        });
        com.miseru.starblades.client.GoldenChainRenderer.register();
        net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry.INSTANCE.register(ModItems.RENKETSUEN_SHEATH,
                (stack,mode,matrices,vertices,light,overlay)->{
                    boolean loaded=!SheathStorage.stored(stack).isEmpty();
                    var purpose=loaded?com.miseru.starblades.client.BladeRenderContext.Purpose.SPECIAL_LOADED:
                            com.miseru.starblades.client.BladeRenderContext.Purpose.SPECIAL_EMPTY;
                    var client=MinecraftClient.getInstance();
                    matrices.push();
                    try {
                        matrices.translate(.5,loaded?.1:-.15,.5);
                        com.miseru.starblades.client.BladeRenderContext.run(purpose,()->
                                client.getItemRenderer().renderItem(ModItems.TIAN_SHA_STAR_BLADE.getDefaultStack(),
                                        net.minecraft.client.render.model.json.ModelTransformationMode.NONE,
                                        light,overlay,matrices,vertices,client.world,0));
                    }finally{matrices.pop();}
                });
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.SpiderPanel.ID,(packet,ctx)->ctx.client().execute(()->{
            if(packet.open())ctx.client().setScreen(new com.miseru.starblades.client.SpiderPanelScreen(packet));
            else if(ctx.client().currentScreen instanceof com.miseru.starblades.client.SpiderPanelScreen panel)panel.update(packet);
        }));
        GhostRenderer.init();
        com.miseru.starblades.client.BladeEquipmentFeature.init();
        com.miseru.starblades.client.BladeTrailRenderer.init();
        com.miseru.starblades.client.DimensionalCutRenderer.init();
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.Rift.ID,(g,c)->c.client().execute(()->com.miseru.starblades.client.DimensionalCutRenderer.receive(g)));
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.Trail.ID,(g,c)->c.client().execute(()->com.miseru.starblades.client.BladeTrailRenderer.receive(g)));
        ClientPlayNetworking.registerGlobalReceiver(BladePackets.TargetScar.ID,(g,c)->c.client().execute(()->com.miseru.starblades.client.BladeTrailRenderer.receiveTargetScar(g)));
        HudRenderCallback.EVENT.register((ctx,tick)->{
            var c=MinecraftClient.getInstance(); if(c.player==null||c.options.hudHidden) return;
            if(c.player.isHolding(ModItems.EGO)){
                if(!com.miseru.starblades.client.EgoStage.active())
                    ctx.drawCenteredTextWithShadow(c.textRenderer,corrosion(c.player)?corrosionLabel(c.player):charge>=999?"三千大世界·觉醒":"冷却中，需积攒造成伤害 "+charge+"/999",ctx.getScaledWindowWidth()/2,ctx.getScaledWindowHeight()-65,charge>=999?0xffdfac:0xffaaaa);
                return;
            }
            boolean hasTiansha=BladeHandLayout.usesBranchWheel(c.player);
            boolean hasDihui=BladeHandLayout.holds(c.player,ModItems.DI_HUI_STAR_BLADE);
            if(!hasTiansha&&!hasDihui)return;
            boolean dihui=BladeHandLayout.selected(c.player)==BladeStance.Role.DIHUI;
            if(dihui)com.miseru.starblades.client.BladeAnimations.drawHeavyTiming(ctx,tick.getTickDelta(false));
            int x=10,y=c.getWindow().getScaledHeight()-54;
            int m=Math.max(0,Math.min(BladeMode.values().length-1,MetaVisual.mode));
            if(hasTiansha){
                if(!dihui && MetaVisual.ultimate) ctx.drawText(c.textRenderer,Text.literal("【将你抹去，也将我抹去】"),x,y-12,0xffff5555,true);
                String action=m==0?"尚未继承断缘":BladeMode.values()[m].text().getString();
                ctx.drawText(c.textRenderer,Text.literal("右键："+action+"  ·  ["+offhandDihui.getBoundKeyLocalizedText().getString()+"] 技能轮盘"),x,y,0xB5DDFF,true);
                return;
            }
            ctx.drawText(c.textRenderer,Text.literal("Shift＋右键：必然杀　右键：突进"),x,y,0xB5DDFF,true);

        });
    }
}
