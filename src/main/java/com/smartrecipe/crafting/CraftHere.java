package com.smartrecipe.crafting;

import com.smartrecipe.recipe.RecipeCache;
import com.smartrecipe.station.OpenStation;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;

/**
 * Whether a recipe can be made where the player stands, and where it is made when it cannot.
 *
 * <p>The book used to be opened only at the station whose recipes it showed, so the question never
 * came up. Uses cross stations: looking up what a stick goes into from a crafting table turns up
 * arrows from the fletching table and torches from the workbench side by side, and a Craft button
 * on the arrow would send a workbench a recipe it cannot place.
 */
public final class CraftHere {
	private CraftHere() {}

	/** True when Craft on this recipe would make it in the menu the player has open. */
	public static boolean canCraft(Minecraft client, RecipeDisplayEntry entry) {
		if (client.player == null) return false;
		RecipeDisplay display = entry.display();
		if (!(display instanceof ShapedCraftingRecipeDisplay) && !(display instanceof ShapelessCraftingRecipeDisplay)) {
			return false;
		}

		String station = CraftPacketSender.openStationCategory(client);
		if (station != null) return station.equals(categoryId(entry));

		if (!RecipeCache.isVanillaStation(entry)) return false;
		if (OpenStation.crafting(client)) return fits(display, 3, 3);
		if (!(client.player.containerMenu instanceof AbstractCraftingMenu grid)) return false;
		return fits(display, grid.getGridWidth(), grid.getGridHeight());
	}

	/** The block a recipe is made at, as an item to draw, or empty when the recipe does not say. */
	public static ItemStack station(RecipeDisplayEntry entry, ContextMap contextParams) {
		List<ItemStack> stacks = RecipeCache.resolve(entry.display().craftingStation(), contextParams);
		for (ItemStack stack : stacks) {
			if (!stack.isEmpty()) return stack;
		}
		return ItemStack.EMPTY;
	}

	/** The station's name: its block's, else the category's own words, else nothing. */
	public static Component stationName(RecipeDisplayEntry entry, ContextMap contextParams) {
		ItemStack station = station(entry, contextParams);
		if (!station.isEmpty()) return station.getHoverName();
		String category = categoryId(entry);
		if (category == null) return Component.empty();
		Identifier id = Identifier.parse(category);
		return Component.translatableWithFallback("container." + id.getNamespace() + "." + id.getPath(),
			id.getPath().replace('_', ' '));
	}

	private static String categoryId(RecipeDisplayEntry entry) {
		Identifier key = BuiltInRegistries.RECIPE_BOOK_CATEGORY.getKey(entry.category());
		return key == null ? null : key.toString();
	}

	private static boolean fits(RecipeDisplay display, int width, int height) {
		if (display instanceof ShapedCraftingRecipeDisplay shaped) {
			return shaped.width() <= width && shaped.height() <= height;
		}
		return ((ShapelessCraftingRecipeDisplay) display).ingredients().size() <= width * height;
	}
}
