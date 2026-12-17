package com.miseru.starblades;

import com.miseru.starblades.item.ModItems;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.SpecialCraftingRecipe;
import net.minecraft.recipe.SpecialRecipeSerializer;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.Identifier;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.world.World;

public final class AwakeningRecipe extends SpecialCraftingRecipe {
    private static final SpecialRecipeSerializer<AwakeningRecipe> SERIALIZER = new SpecialRecipeSerializer<>(AwakeningRecipe::new);

    public AwakeningRecipe(CraftingRecipeCategory category) { super(category); }

    static void register() {
        Registry.register(Registries.RECIPE_SERIALIZER, Identifier.of("starblades", "three_thousand_worlds"), SERIALIZER);
    }

    @Override public boolean matches(CraftingRecipeInput input, World world) {
        int chains = 0, blades = 0, red = 0;
        for (int slot = 0; slot < input.getSize(); slot++) {
            ItemStack stack = input.getStackInSlot(slot);
            if (stack.isOf(ModItems.GOLDEN_CHAIN)) chains++;
            else if (stack.isOf(ModItems.DI_HUI_STAR_BLADE)) blades++;
            else if (stack.isOf(ModItems.TIAN_SHA_STAR_BLADE)) red++;
            else if (!stack.isEmpty()) return false;
        }
        return chains == 1 && blades == 1 && red == 1;
    }

    @Override public DefaultedList<ItemStack> getRemainder(CraftingRecipeInput input) {
        var remainder = DefaultedList.ofSize(input.getSize(), ItemStack.EMPTY);
        for (int i = 0; i < input.getSize(); i++) {
            ItemStack stack = input.getStackInSlot(i);
            if (stack.isOf(ModItems.DI_HUI_STAR_BLADE)||stack.isOf(ModItems.TIAN_SHA_STAR_BLADE)) remainder.set(i, stack.copyWithCount(1));
        }
        return remainder;
    }

    @Override public boolean fits(int width, int height) { return width * height >= 3; }
    @Override public ItemStack craft(CraftingRecipeInput input, RegistryWrapper.WrapperLookup registries) {
        return ModItems.EGO.getDefaultStack();
    }
    @Override public SpecialRecipeSerializer<AwakeningRecipe> getSerializer() { return SERIALIZER; }
}
