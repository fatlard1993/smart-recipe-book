package com.smartrecipe.server.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.smartrecipe.recipe.RecipeCache;
import com.smartrecipe.screen.RecipeBookScreens;
import com.smartrecipe.screen.RecipeMode;
import com.smartrecipe.screen.RecipePreviewScreen;
import com.smartrecipe.screen.SmartRecipeBookScreen;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.NarrationThunk;
import net.minecraft.client.gui.narration.NarrationTrigger;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * The recipe grid by keyboard alone: Tab leaves the search box, reaches the first recipe, which the
 * narrator reads with its place in the grid, and Enter opens it. Full level only.
 */
public final class KeyboardRecipeGrid implements FabricClientGameTest {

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
			RepeatRecipeKey.waitForCatalog(context);

			InventoryScreen inventory = context.computeOnClient(c -> new InventoryScreen(c.player));
			context.setScreen(() -> inventory);
			context.waitForScreen(InventoryScreen.class);
			context.setScreen(() -> RecipeBookScreens.open(inventory, RecipeMode.CRAFTING));
			context.waitForScreen(SmartRecipeBookScreen.class);
			context.waitTicks(2);

			// The book lists what can be made from what is carried, and the oak logs reach the
			// client's inventory on their own schedule: wait for a recipe to be on show
			int shown = 0;
			for (int tick = 0; tick < 60 && shown == 0; tick++) {
				if (tick % 10 == 9) context.runOnClient(c -> ((SmartRecipeBookScreen) c.gui.screen()).refresh());
				context.waitTick();
				shown = context.computeOnClient(c -> visibleTiles(c.gui.screen().children()));
			}
			if (shown == 0) {
				String why = context.computeOnClient(c -> "client holds " + c.player.getInventory().countItem(Items.OAK_LOG)
					+ " oak logs, the book knows " + RecipeCache.getRecipeCount() + " recipes");
				throw new AssertionError("the book shows no recipe to walk to: " + why);
			}

			// From the search box, where the book opens: past the filter to the first recipe
			String start = context.computeOnClient(c -> String.valueOf(c.gui.screen().getFocused()));
			check(start.contains("EditBox"), "the book did not open with the search box focused: " + start);
			StringBuilder path = new StringBuilder();
			for (int press = 0; press < 2; press++) {
				context.getInput().pressKey(InputConstants.KEY_TAB);
				context.waitTick();
				String now = context.<String, RuntimeException>computeOnClient(c -> {
					GuiEventListener f = c.gui.screen().getFocused();
					return f == null ? "nothing" : f.getClass().getSimpleName() + (f instanceof AbstractWidget w ? " '" + w.getMessage().getString() + "'" : "");
				});
				path.append(" -> ").append(now);
			}
			String tiles = context.computeOnClient(c -> visibleTiles(c.gui.screen().children()) + " tiles shown");

			String narration = context.computeOnClient(c -> {
				GuiEventListener focused = c.gui.screen().getFocused();
				if (focused == null || !focused.getClass().getSimpleName().equals("RecipeTile")) {
					throw new AssertionError("Tab twice from the search box did not reach a recipe:" + path + "; " + tiles);
				}
				List<String> spoken = new ArrayList<>();
				((AbstractWidget) focused).updateNarration(collector(spoken));
				return String.join(" | ", spoken);
			});
			check(narration.contains("Recipe for"), "the focused recipe does not say what it makes: " + narration);
			check(narration.contains("Column 1 of"), "the focused recipe does not say where it is: " + narration);
			check(narration.contains("Press Enter"), "the focused recipe does not say Enter opens it: " + narration);

			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitForScreen(RecipePreviewScreen.class);

			context.setScreen(() -> null);
		}
		context.waitTicks(10);
	}

	private static int visibleTiles(List<? extends GuiEventListener> children) {
		int shown = 0;
		for (GuiEventListener child : children) {
			if (child.getClass().getSimpleName().equals("RecipeTile") && ((AbstractWidget) child).isActive()) shown++;
		}
		return shown;
	}

	private static NarrationElementOutput collector(List<String> out) {
		return new NarrationElementOutput() {
			@Override
			public void add(NarratedElementType type, NarrationThunk<?> contents) {
				contents.getText(out::add);
			}

			@Override
			public NarrationElementOutput nest() {
				return this;
			}

			@Override
			public NarrationTrigger narrationTrigger() {
				return NarrationTrigger.KEYBOARD;
			}
		};
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}
}
