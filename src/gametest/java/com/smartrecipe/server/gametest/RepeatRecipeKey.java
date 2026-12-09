package com.smartrecipe.server.gametest;

import com.smartrecipe.recipe.RecipeCache;
import com.smartrecipe.screen.RecipeBookScreens;
import com.smartrecipe.screen.RecipeMode;
import com.smartrecipe.screen.RecipePreviewScreen;
import com.smartrecipe.screen.SmartRecipeBookScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.level.GameType;

/**
 * Repeat Recipe (R) in the inventory lays the book's last recipe out again. Vanilla repeats only
 * from its own panel, which this mod keeps shut, so the key did nothing.
 *
 * <p>Oak planks is crafted once from the book's preview, back in the inventory R is pressed, and an
 * oak log must be in the crafting grid. Full level only: it makes its own world.
 */
public final class RepeatRecipeKey implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equalsIgnoreCase(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			world.getServer().runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.setGameMode(GameType.SURVIVAL);
				player.getInventory().clearContent();
				player.getInventory().setItem(0, new ItemStack(Items.OAK_LOG, 4));
			});
			waitForCatalog(context);

			InventoryScreen inventory = context.computeOnClient(c -> new InventoryScreen(c.player));
			context.setScreen(() -> inventory);
			context.waitForScreen(InventoryScreen.class);
			SmartRecipeBookScreen book = context.computeOnClient(c -> RecipeBookScreens.open(inventory, RecipeMode.CRAFTING));
			context.setScreen(() -> book);
			context.waitTicks(2);
			RecipeDisplayEntry planks = context.computeOnClient(c -> RecipeCache.findCraftingRecipeForItem(Items.OAK_PLANKS, c.level));
			if (planks == null) throw new AssertionError("the book has no oak planks recipe");
			context.setScreen(() -> new RecipePreviewScreen(book, planks, 2));
			context.waitForScreen(RecipePreviewScreen.class);
			context.clickScreenButton("Craft");

			world.getServer().waitFor(s -> connection.getServerPlayer().getInventory().countItem(Items.OAK_PLANKS) == 4, 100);
			context.waitTicks(10);

			context.setScreen(() -> inventory);
			context.waitForScreen(InventoryScreen.class);
			context.waitTicks(2);
			context.getInput().pressKey(options -> options.keyRepeatRecipeOrTrade);

			boolean laidOut = false;
			for (int tick = 0; tick < 40 && !laidOut; tick++) {
				laidOut = world.getServer().computeOnServer(s -> {
					ServerPlayer player = connection.getServerPlayer();
					for (int slot = 1; slot <= 4; slot++) {
						if (player.inventoryMenu.getSlot(slot).getItem().is(Items.OAK_LOG)) return true;
					}
					return false;
				});
				if (!laidOut) context.waitTick();
			}
			if (!laidOut) throw new AssertionError("Repeat Recipe did not lay oak planks out again in the crafting grid");

			context.setScreen(() -> null);
		}
		context.waitTicks(10);
	}

	static void waitForCatalog(ClientGameTestContext context) {
		for (int tick = 0; tick < 200; tick++) {
			if (context.computeOnClient(c -> RecipeCache.hasRecipes())) return;
			context.waitTick();
		}
		throw new AssertionError("the server never sent the recipe catalog");
	}
}
