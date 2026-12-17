package com.miseru.starblades;

import com.miseru.starblades.data.KillMappingConfig;
import com.miseru.starblades.data.SpiderNestDamageConfig;
import com.miseru.starblades.item.ModItems;
import com.miseru.starblades.item.RenketsuenSheathItem;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.block.Blocks;
import net.minecraft.util.ActionResult;
import net.minecraft.item.ItemGroups;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.DustParticleEffect;
import org.joml.Vector3f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;

public class StarBladesMod implements ModInitializer {
    public static final String MOD_ID = "starblades";

    @Override
    public void onInitialize() {
        ModItems.register();
        Awakening.init();
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{
            BladePackets.clearTargetScars();
            BladeSkills.clearServer();
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->
                BladeSkills.interruptPlayer(handler.player));
        // Entity command tags persist through chunk unloads; rebuild the client visual when a marked target reloads.
        ServerEntityEvents.ENTITY_LOAD.register((entity,world)->{
            if(entity instanceof LivingEntity living){
                int count=DihuiScarState.get(living);
                if(count>0)BladePackets.targetScar(world,living,count);
            }
        });
        SpiderNestDamageConfig.load();
        BladeSounds.init();
        SheathRecipe.register();
        AwakeningRecipe.register();
        BladePackets.init();
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register((victim,source,base,taken,blocked)->{
            if(blocked || taken<=0 || !(source.getAttacker() instanceof LivingEntity))return;
            if(source.getAttacker() instanceof ServerPlayerEntity attacker)BladePackets.refreshCombat(attacker);
            if(victim instanceof ServerPlayerEntity player)BladePackets.refreshCombat(player);
        });
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.COPY_FROM.register((oldPlayer,newPlayer,alive)->{
            BladeSkills.interruptPlayer(oldPlayer);
            for(String tag:oldPlayer.getCommandTags()) if(tag.startsWith("starblades:") && !tag.startsWith("starblades:pending")
                    && !tag.startsWith("starblades:accelerate=") && !tag.startsWith("starblades:dihui_scar=")) newPlayer.addCommandTag(tag);
            BladePlayerState.clearPending(newPlayer);
            BladePlayerState.resetAccelerate(newPlayer);
        });
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
            entries.add(ModItems.TIAN_SHA_STAR_BLADE);
            entries.add(ModItems.DI_HUI_STAR_BLADE);
            entries.add(ModItems.RENKETSUEN_SHEATH);
            entries.add(ModItems.GOLDEN_CHAIN);
            entries.add(ModItems.EGO);
            entries.add(ModItems.SPIDER_NEST_SUFFERING);
        });

        KillMappingConfig.load();
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if(Awakening.casting(player)||player instanceof ServerPlayerEntity sp&&IaidoCombat.click(sp))return ActionResult.FAIL;
            return ActionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, world, hand, target, hitResult) -> {
            if(Awakening.casting(player)||player instanceof ServerPlayerEntity sp&&IaidoCombat.click(sp))return ActionResult.FAIL;
            return ActionResult.PASS;
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            BladePackets.clearTargetScar((ServerWorld)entity.getWorld(),entity);
            DihuiScarState.clear(entity);
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            // Indirect/custom modded damage may have a projectile or custom source entity.
            // getAttacker() is the responsible entity; fall back to LivingEntity's recent
            // attacking player when a donor mod does not populate DamageSource.attacker.
            ServerPlayerEntity player = damageSource.getAttacker() instanceof ServerPlayerEntity direct
                    ? direct
                    : entity.getPrimeAdversary() instanceof ServerPlayerEntity credited ? credited
                    : entity.getLastAttacker() instanceof ServerPlayerEntity recent ? recent : null;
            if (player == null || player.isRemoved() || player.getWorld() != entity.getWorld()) return;
            

            // Inheritance unlocks belong to the mapped parent-Boss kill, not to a
            // particular held weapon. Tian Sha remains required only for erosion gain.
            boolean wieldingTiansha = !BladeSkills.isDihuiDamage() && BladeHandLayout.holds(player,ModItems.TIAN_SHA_STAR_BLADE);
            if (wieldingTiansha) {
                BladePlayerState.addErosion(player, BladePlayerState.isSheathActive(player) ? 1 : 2);
                BladePackets.sync(player);
            }

            inheritBoss(player, entity);

            if (wieldingTiansha && BladePlayerState.isSheathActive(player) && player.getRandom().nextInt(5) == 0) {
                RenketsuenSheathItem.announce(player, RenketsuenSheathItem.voice());
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            BladeSkills.tick(server);
            IaidoCombat.tick(server);
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if(player.age%100==0 && BladePlayerState.getErosion(player)>0 && SheathStorage.carriesRenketsuen(player)){
                    BladePlayerState.setErosion(player,BladePlayerState.getErosion(player)-1);
                    int line=player.getRandom().nextInt(14)+1;
                    RenketsuenSheathItem.announce(player, Text.translatable("starblades.recovery."+line));
                }
                BladeSkills.updateSpeed(player);
                BladeSkills.updateAttackDamage(player);
                if (player.age % 20 == 0) { BladePackets.sync(player); BladePackets.wear(player); }
                boolean holdingTiansha = BladeHandLayout.holds(player,ModItems.TIAN_SHA_STAR_BLADE);
                boolean holdingDihui = BladeHandLayout.holds(player,ModItems.DI_HUI_STAR_BLADE);
                if ((!holdingTiansha && !holdingDihui) || player.age % 4 != 0) continue;

                ServerWorld world = player.getServerWorld();
                Vec3d trail = player.getRotationVec(1.0F).multiply(-0.62);
                double x = player.getX() + trail.x;
                double y = player.getY() + 0.85;
                double z = player.getZ() + trail.z;
                // Small RGB fragments supplement the full-body afterimages rendered client-side for either katana.
                world.spawnParticles(new DustParticleEffect(new Vector3f(1.0F, 0.08F, 0.16F), 0.75F),
                        x, y, z, 1, 0.08, 0.12, 0.08, 0.0);
                world.spawnParticles(new DustParticleEffect(new Vector3f(0.08F, 1.0F, 0.28F), 0.75F),
                        x + 0.12, y + 0.08, z - 0.08, 1, 0.08, 0.12, 0.08, 0.0);
                world.spawnParticles(new DustParticleEffect(new Vector3f(0.12F, 0.35F, 1.0F), 0.75F),
                        x - 0.12, y - 0.06, z + 0.08, 1, 0.08, 0.12, 0.08, 0.0);

                if (holdingTiansha && BladePlayerState.allUnlocked(player)) {
                    world.spawnParticles(ParticleTypes.CRIMSON_SPORE,
                            player.getX(), player.getY() + 1.0, player.getZ(), 2, 0.18, 0.35, 0.18, 0.005);
                }
            }
        });

        System.out.println("[StarBlades] StarBlades V0.2.67-beta loaded.");
    }
    static void inheritBoss(ServerPlayerEntity player, net.minecraft.entity.LivingEntity entity) {
        Identifier entityId = Registries.ENTITY_TYPE.getId(entity.getType());
        BladeMode unlocked = KillMappingConfig.resolve(entityId);
        if (unlocked == null) KillMappingConfig.warnUnmapped(entityId);
        boolean newlyUnlocked = unlocked != null && unlocked != BladeMode.BASE && !BladePlayerState.hasInherited(player, unlocked);
        if (newlyUnlocked) {
            BladePlayerState.unlock(player, unlocked);
            BladePackets.sync(player);
            player.sendMessage(Text.literal("§b天杀星刀继承断缘：" + unlocked.text().getString()), false);
            ServerWorld world = player.getServerWorld();
            world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, entity.getX(), entity.getBodyY(0.6), entity.getZ(),
                    24, 0.7, 0.8, 0.7, 0.02);
            if (SpiderNestDamageConfig.requiresIntegration() && BladePlayerState.allUnlocked(player)) {
                player.sendMessage(Text.literal("§c四种断缘已全部继承。天杀星刀开始显现完整形态。"), false);
            }
        }
    }
}
