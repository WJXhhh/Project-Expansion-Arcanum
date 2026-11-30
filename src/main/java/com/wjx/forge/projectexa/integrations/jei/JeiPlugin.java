package com.wjx.forge.projectexa.integrations.jei;

import com.wjx.forge.projectexa.Main;
import com.wjx.forge.projectexa.gui.GUIEmcPricing;
import com.wjx.forge.projectexa.gui.GUIStoneTable;
import com.wjx.forge.projectexa.gui.GUIArcaneTransmutationTablet;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.common.Internal;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraftforge.fml.ModList;

import java.util.List;

@mezz.jei.api.JeiPlugin
public class JeiPlugin implements IModPlugin {
    private static IJeiRuntime runtime;

    @Override
    public ResourceLocation getPluginUid() {
        return Main.rl("jei_plugin");
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(new ArcaneCraftingTransferHandler(), RecipeTypes.CRAFTING);
        if (ModList.get().isLoaded("enigmaticaddons")) {
            // Enigmatic Addons displays Legacy's 3x3 hidden recipes in its own JEI category.
            RecipeType<CraftingRecipe> hiddenCrafting = RecipeType.create(
                    "enigmaticlegacy", "hidden_crafting", CraftingRecipe.class);
            registration.addRecipeTransferHandler(new ArcaneCraftingTransferHandler(hiddenCrafting), hiddenCrafting);
        }
        registration.addRecipeTransferHandler(new PlayerCraftingTransferHandler(registration.getTransferHelper()), RecipeTypes.CRAFTING);

        registerCraftingHandler(registration, FurnaceMenu.class, MenuType.FURNACE);
        registerCraftingHandler(registration, BlastFurnaceMenu.class, MenuType.BLAST_FURNACE);
        registerCraftingHandler(registration, SmokerMenu.class, MenuType.SMOKER);
        registerCraftingHandler(registration, StonecutterMenu.class, MenuType.STONECUTTER);
        registerCraftingHandler(registration, AnvilMenu.class, MenuType.ANVIL);
        registerCraftingHandler(registration, SmithingMenu.class, MenuType.SMITHING);
        registerCraftingHandler(registration, BrewingStandMenu.class, MenuType.BREWING_STAND);
    }

    private static <C extends AbstractContainerMenu> void registerCraftingHandler(
            IRecipeTransferRegistration registration, Class<? extends C> containerClass, MenuType<C> menuType) {
        registration.addRecipeTransferHandler(
                new ArcaneCraftingRecipeTransferHandler<>(containerClass, menuType),
                RecipeTypes.CRAFTING
        );
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(GUIStoneTable.class, new StoneTableJeiHandler());
        registration.addGuiContainerHandler(GUIEmcPricing.class, new IGuiContainerHandler<GUIEmcPricing>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(GUIEmcPricing screen) {
                return List.of(screen.getChangesArea());
            }
        });
        registration.addGuiContainerHandler(GUIArcaneTransmutationTablet.class, new IGuiContainerHandler<GUIArcaneTransmutationTablet>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(GUIArcaneTransmutationTablet screen) {
                return screen.getStationExtraAreas();
            }
        });
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        JeiPlugin.runtime = runtime;
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    public static boolean selectPricingItem(GUIEmcPricing screen) {
        if (runtime == null || Internal.getClientToggleState().isCheatItemsEnabled()) {
            return false;
        }
        var stack = runtime.getIngredientListOverlay().getIngredientUnderMouse()
                .or(() -> runtime.getBookmarkOverlay().getIngredientUnderMouse())
                .flatMap(ITypedIngredient::getItemStack)
                .filter(item -> !item.isEmpty());
        stack.ifPresent(screen::selectFromJei);
        return stack.isPresent();
    }
}
