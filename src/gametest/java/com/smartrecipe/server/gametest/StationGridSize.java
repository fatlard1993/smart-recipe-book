package com.smartrecipe.server.gametest;

import com.smartrecipe.screen.RecipeMode;
import com.smartrecipe.screen.SmartRecipeBookScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * A station's book is a three-by-three one, whatever screen opened it: a Pandorical bench looks
 * like no crafting table to the grid sizing, and was offered only its two-by-two recipes.
 */
public final class StationGridSize implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		int size = context.computeOnClient(c ->
			new SmartRecipeBookScreen(new TitleScreen(), RecipeMode.STATION, "fletch_craft:fletching").getCraftingGridSize());
		if (size != 3) throw new AssertionError("a station's book sized its grid at " + size + ", not 3");
	}
}
