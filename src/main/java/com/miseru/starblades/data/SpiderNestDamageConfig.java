package com.miseru.starblades.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.miseru.starblades.item.ModItems;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** Persistent multiplier for Spider Nest mod bosses and weapons. */
public final class SpiderNestDamageConfig {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE=FabricLoader.getInstance().getConfigDir().resolve("starblades-spider-nest-damage.json");
    private static final Set<String> TARGET_NAMESPACES=new LinkedHashSet<>();
    private static float attackMultiplier=1.0f, healthMultiplier=1.0f, weaponMultiplier=1.0f;
    private static boolean requireIntegration=true;
    public static boolean requiresIntegration(){return requireIntegration;}
    public static synchronized void setRequireIntegration(boolean required){
        requireIntegration=required;
        save();
    }
    private SpiderNestDamageConfig(){}
    public static void load(){
        requireIntegration=true;
        TARGET_NAMESPACES.clear();TARGET_NAMESPACES.addAll(defaultNamespaces());
        try{
            if(Files.notExists(FILE)){save();return;}
            JsonObject root=JsonParser.parseString(Files.readString(FILE,StandardCharsets.UTF_8)).getAsJsonObject();
            requireIntegration=!root.has("require_integration")||root.get("require_integration").getAsBoolean();
            if(root.has("attack_multiplier"))attackMultiplier=clamp(root.get("attack_multiplier").getAsFloat());
            else if(root.has("multiplier"))attackMultiplier=clamp(root.get("multiplier").getAsFloat());
            weaponMultiplier=root.has("weapon_multiplier")?clamp(root.get("weapon_multiplier").getAsFloat()):attackMultiplier;
            if(root.has("health_multiplier"))healthMultiplier=clamp(root.get("health_multiplier").getAsFloat());
            if(root.has("target_namespaces")&&root.get("target_namespaces").isJsonArray()){
                JsonArray values=root.getAsJsonArray("target_namespaces");TARGET_NAMESPACES.clear();
                for(var value:values){if(!value.isJsonPrimitive())continue;String ns=value.getAsString().trim().toLowerCase(Locale.ROOT);
                    if(ns.matches("[a-z0-9_.-]{1,64}")&&!ns.equals("minecraft")&&!ns.equals("starblades"))TARGET_NAMESPACES.add(ns);}
                if(TARGET_NAMESPACES.isEmpty())TARGET_NAMESPACES.addAll(defaultNamespaces());
            }
        }catch(Exception ex){requireIntegration=true;attackMultiplier=1.0f;healthMultiplier=1.0f;weaponMultiplier=1.0f;TARGET_NAMESPACES.clear();TARGET_NAMESPACES.addAll(defaultNamespaces());System.err.println("[StarBlades] Spider Nest config load failed: "+ex.getMessage());save();}
    }
    private static Set<String> defaultNamespaces(){return new LinkedHashSet<>(Set.of("oraclearsenal","valencina","callisto","miseru","laevatein","sisyphus","avemujica","zangiefcraft"));}
    private static float clamp(float value){return !Float.isFinite(value)?1.0f:Math.max(.1f,Math.min(10.0f,Math.round(value*10.0f)/10.0f));}
    public static synchronized float adjustAttack(float step){attackMultiplier=clamp(attackMultiplier+step);save();return attackMultiplier;}
    public static synchronized float adjustHealth(float step){healthMultiplier=clamp(healthMultiplier+step);save();return healthMultiplier;}
    public static synchronized void adjustWeapon(float step){weaponMultiplier=clamp(weaponMultiplier+step);save();}
    public static float getWeaponMultiplier(){return weaponMultiplier;}
    public static float getAttackMultiplier(){return attackMultiplier;}
    public static float getHealthMultiplier(){return healthMultiplier;}
    /** Retain vanilla player-attack semantics while preserving the weapon origin of delayed hits. */
    public static final class StarBladeHit extends DamageSource {
        public StarBladeHit(PlayerEntity player){
            super(player.getDamageSources().playerAttack(player).getTypeRegistryEntry(),player);
        }
    }
    public static float scale(LivingEntity victim,DamageSource source,float amount){
        if(amount<=0)return amount;
        boolean attackerMatches=matchesEntity(source.getSource())||matchesEntity(source.getAttacker());
        if(source.getAttacker() instanceof PlayerEntity player){
            ItemStack main=player.getMainHandStack();
            boolean bladeMelee=source.isOf(net.minecraft.entity.damage.DamageTypes.PLAYER_ATTACK)
                    && (main.isOf(ModItems.DI_HUI_STAR_BLADE)||main.isOf(ModItems.TIAN_SHA_STAR_BLADE));
            attackerMatches|=source instanceof StarBladeHit || bladeMelee || matchesItem(main)||matchesItem(player.getOffHandStack());
        }
        boolean victimMatches=matchesEntity(victim);
        float scaled=amount;
        if(attackerMatches)scaled*=source.getAttacker() instanceof PlayerEntity ? weaponMultiplier : attackMultiplier;
        if(victimMatches)scaled/=healthMultiplier;
        return scaled;
    }
    private static boolean matchesEntity(Entity entity){if(entity==null)return false;Identifier id=Registries.ENTITY_TYPE.getId(entity.getType());return id!=null&&TARGET_NAMESPACES.contains(id.getNamespace());}
    private static boolean matchesItem(ItemStack stack){if(stack==null||stack.isEmpty())return false;Identifier id=Registries.ITEM.getId(stack.getItem());return id!=null&&TARGET_NAMESPACES.contains(id.getNamespace());}
    private static synchronized void save(){try{Files.createDirectories(FILE.getParent());JsonObject root=new JsonObject();root.addProperty("require_integration",requireIntegration);root.addProperty("attack_multiplier",attackMultiplier);root.addProperty("weapon_multiplier",weaponMultiplier);root.addProperty("health_multiplier",healthMultiplier);JsonArray a=new JsonArray();for(String ns:TARGET_NAMESPACES)a.add(ns);root.add("target_namespaces",a);Files.writeString(FILE,GSON.toJson(root)+System.lineSeparator(),StandardCharsets.UTF_8);}catch(Exception ex){System.err.println("[StarBlades] Spider Nest config save failed: "+ex.getMessage());}}
}
