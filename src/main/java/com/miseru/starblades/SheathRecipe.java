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

public final class SheathRecipe extends SpecialCraftingRecipe {
    private static final SpecialRecipeSerializer<SheathRecipe> SERIALIZER = new SpecialRecipeSerializer<>(SheathRecipe::new);

    public SheathRecipe(CraftingRecipeCategory category) { super(category); }

    static void register() {
        Registry.register(Registries.RECIPE_SERIALIZER, Identifier.of("starblades", "renketsuen_sheath"), SERIALIZER);
    }

    @Override public boolean matches(CraftingRecipeInput input, World world) {
        int chains = 0, blades = 0;
        for (int slot = 0; slot < input.getSize(); slot++) {
            ItemStack stack = input.getStackInSlot(slot);
            if (stack.isOf(ModItems.GOLDEN_CHAIN)) chains++;
            else if (stack.isOf(ModItems.DI_HUI_STAR_BLADE)) blades++;
            else if (!stack.isEmpty()) return false;
        }
        return chains == 1 && blades == 1;
    }

    @Override public DefaultedList<ItemStack> getRemainder(CraftingRecipeInput input) {
        var remainder = DefaultedList.ofSize(input.getSize(), ItemStack.EMPTY);
        for (int i = 0; i < input.getSize(); i++) {
            ItemStack stack = input.getStackInSlot(i);
            if (stack.isOf(ModItems.DI_HUI_STAR_BLADE)) remainder.set(i, stack.copyWithCount(1));
        }
        return remainder;
    }

    @Override public boolean fits(int width, int height) { return width * height >= 2; }
    @Override public ItemStack craft(CraftingRecipeInput input, RegistryWrapper.WrapperLookup registries) {
        return ModItems.RENKETSUEN_SHEATH.getDefaultStack();
    }
    @Override public SpecialRecipeSerializer<SheathRecipe> getSerializer() { return SERIALIZER; }
}
