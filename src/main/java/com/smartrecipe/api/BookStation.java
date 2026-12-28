package com.smartrecipe.api;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A vanilla station another mod draws its own screen for, a furnace with a pantry beside it, told
 * to the recipe book so that the screen keeps the book the vanilla one had. Declared as a
 * {@value #ENTRYPOINT} entrypoint, so it loads only where this mod is installed.
 *
 * <p>The screen has to be a Pandorical one: that is where the button is drawn. A crafting one keeps
 * its result in slot 0 and its three by three in slots 1 to 9, as vanilla's does, and answers
 * Pandorical's {@code onPlaceRecipe}, which is how a recipe is laid out in it.
 */
public interface BookStation {
	String ENTRYPOINT = "smart-recipe-book-station";

	/** What this player has open, or null when it is none of this mod's. Asked a few times a second. */
	@Nullable Open open(ServerPlayer player);

	enum Kind { CRAFTING, FURNACE, SMOKER }

	/**
	 * @param kind  whose recipes the book shows
	 * @param x     where the book's button goes, from the screen panel's left edge
	 * @param y     and from its top
	 * @param stock everything in reach of the station besides what the player carries, shown on the
	 *              screen or not: the book counts it as theirs
	 */
	record Open(Kind kind, int x, int y, List<ItemStack> stock) {}
}
