package com.miseru.starblades.item;

import com.miseru.starblades.StarBladesMod;
import com.miseru.starblades.BladeStance;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModItems {
    public static final BladeGeoItem TIAN_SHA_STAR_BLADE = new BladeGeoItem(new Item.Settings().maxCount(1), "tian_sha_star_blade", 5, BladeStance.Role.TIANSHA);
    public static final BladeGeoItem DI_HUI_STAR_BLADE = new BladeGeoItem(new Item.Settings().maxCount(1), "di_hui_star_blade", 2, BladeStance.Role.DIHUI);
    public static final Item RENKETSUEN_SHEATH = new RenketsuenSheathItem(new Item.Settings().maxCount(1));
    /** Legacy registry IDs retained for old saves/commands. Current rendering uses the integrated Geo saya bones. */
    public static final Item TIAN_SHA_SCABBARD = new Item(new Item.Settings().maxCount(1));
    public static final Item TIAN_SHA_SCABBARD_EMPTY = new Item(new Item.Settings().maxCount(1));
    public static final Item DI_HUI_SCABBARD = new Item(new Item.Settings().maxCount(1));
    public static final Item DI_HUI_SCABBARD_EMPTY = new Item(new Item.Settings().maxCount(1));
    public static final Item GOLDEN_CHAIN = new GoldenChainItem(new Item.Settings().maxCount(16));
    public static final Item SPIDER_NEST_SUFFERING = new SpiderNestSufferingItem(new Item.Settings().maxCount(1));
    /** Legacy icon registry IDs retained for save/command compatibility; live icons use Geo models. */
    public static final Item TIAN_SHA_ICON = new Item(new Item.Settings().maxCount(1));
    public static final Item DI_HUI_ICON = new Item(new Item.Settings().maxCount(1));

    public static final Item EGO=new com.miseru.starblades.Awakening();
    private ModItems() {}

    public static void register() {
        Registry.register(Registries.ITEM,Identifier.of("starblades","three_thousand_worlds"),EGO);
        Registry.register(Registries.ITEM, Identifier.of(StarBladesMod.MOD_ID, "tian_sha_star_blade"), TIAN_SHA_STAR_BLADE);
        Registry.register(Registries.ITEM, Identifier.of(StarBladesMod.MOD_ID, "di_hui_star_blade"), DI_HUI_STAR_BLADE);
        Registry.register(Registries.ITEM, Identifier.of(StarBladesMod.MOD_ID, "renketsuen_sheath"), RENKETSUEN_SHEATH);
        Registry.register(Registries.ITEM, Identifier.of(StarBladesMod.MOD_ID, "tian_sha_scabbard"), TIAN_SHA_SCABBARD);
        Registry.register(Registries.ITEM, Identifier.of(StarBladesMod.MOD_ID, "tian_sha_scabbard_empty"), TIAN_SHA_SCABBARD_EMPTY);
        Registry.register(Registries.ITEM, Identifier.of(StarBladesMod.MOD_ID, "di_hui_scabbard"), DI_HUI_SCABBARD);
        Registry.register(Registries.ITEM, Identifier.of(StarBladesMod.MOD_ID, "di_hui_scabbard_empty"), DI_HUI_SCABBARD_EMPTY);
        Registry.register(Registries.ITEM, Identifier.of(StarBladesMod.MOD_ID, "golden_chain"), GOLDEN_CHAIN);
        Registry.register(Registries.ITEM, Identifier.of(StarBladesMod.MOD_ID, "spider_nest_suffering"), SPIDER_NEST_SUFFERING);
        Registry.register(Registries.ITEM, Identifier.of(StarBladesMod.MOD_ID, "tian_sha_star_blade_icon"), TIAN_SHA_ICON);
        Registry.register(Registries.ITEM, Identifier.of(StarBladesMod.MOD_ID, "di_hui_star_blade_icon"), DI_HUI_ICON);
    }
}
