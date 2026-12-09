package com.smartrecipe.crafting;

import com.smartrecipe.recipe.CraftingPlan;
import com.smartrecipe.recipe.RecipeTreeCalculator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;

/**
 * The book's answer to Repeat Recipe (R): the last recipe it crafted, laid out again.
 *
 * <p>Vanilla repeats only from its own panel, and this mod keeps that panel shut, so without this
 * the key did nothing at all. The scope is vanilla's too: the same open menu the recipe was made in,
 * so a crafting recipe is never asked of a furnace. One step goes into the grid as vanilla's repeat
 * does, the shift form a full stack of it; one that needs sub-crafting first runs the book's own
 * plan, as a click on it in the vanilla book does with this mod installed.
 */
public final class RepeatRecipe {
	private RepeatRecipe() {}

	private static RecipeDisplayId last;
	private static int lastContainer = -1;

	public static void remember(RecipeDisplayId recipe, int containerId) {
		last = recipe;
		lastContainer = containerId;
	}

	public static void reset() {
		last = null;
		lastContainer = -1;
	}

	/** True when it had a recipe to repeat here, and so the key was spent. */
	public static boolean repeat(Minecraft client, boolean useMaxItems) {
		if (last == null || client.player == null || client.player.isSpectator()) return false;
		if (client.player.containerMenu.containerId != lastContainer) return false;
		// The key was meant for this, and a second plan laid over a running one would fight it
		if (AutoCraftExecutor.isExecuting()) return true;

		AbstractWidget.playButtonClickSound(client.getSoundManager());
		CraftingPlan plan = CraftPacketSender.atStation(client) ? null : RecipeTreeCalculator.calculatePlan(client, last);
		if (plan != null && plan.requiresSubCrafting() && plan.canCraft()) {
			AutoCraftExecutor.execute(client, plan, 1);
		} else {
			CraftPacketSender.sendCraftRequest(last, useMaxItems);
		}
		return true;
	}
}
