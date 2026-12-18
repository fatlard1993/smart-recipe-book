package com.smartrecipe.server.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.smartrecipe.screen.RecipeBookScreens;
import com.smartrecipe.screen.RecipeMode;
import com.smartrecipe.screen.RecipePreviewScreen;
import com.smartrecipe.screen.SmartRecipeBookScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * The book by mouse: right-click a recipe for its uses, left-click to open it, and Craft makes it.
 * Full level only.
 */
public final class MouseRecipeGrid implements FabricClientGameTest {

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

			double[] at = null;
			for (int tick = 0; tick < 60 && at == null; tick++) {
				if (tick % 10 == 9) context.runOnClient(c -> ((SmartRecipeBookScreen) c.gui.screen()).refresh());
				context.waitTick();
				at = firstTile(context);
			}
			if (at == null) throw new AssertionError("the book shows no recipe to click");

			context.getInput().setCursorPos(at[0], at[1]);
			context.waitTick();
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(3);
			String rightClicked = context.computeOnClient(c -> String.valueOf(c.gui.screen()));
			if (!rightClicked.contains("UsesScreen")) {
				throw new AssertionError("right-click on a recipe opened " + rightClicked + ", not its uses");
			}
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(SmartRecipeBookScreen.class);
			context.waitTicks(3);

			// Back from Uses the book lays its tiles out again: aim at the first one afresh
			at = firstTile(context);
			if (at == null) throw new AssertionError("back from Uses, the book shows no recipe to click");
			context.getInput().setCursorPos(at[0], at[1]);
			context.waitTick();
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(3);
			String opened = context.computeOnClient(c -> String.valueOf(c.gui.screen()));
			if (!opened.contains("RecipePreviewScreen")) {
				throw new AssertionError("left-click on a recipe opened " + opened + ", not its recipe");
			}

			double[] craft = context.computeOnClient(c -> {
				double scale = c.getWindow().getGuiScale();
				for (GuiEventListener child : c.gui.screen().children()) {
					if (child instanceof Button b && b.getMessage().getString().equals("Craft")) {
						if (!b.active) throw new AssertionError("Craft is greyed out on " + ((RecipePreviewScreen) c.gui.screen()).getTitle().getString());
						return new double[] {(b.getX() + b.getWidth() / 2.0) * scale, (b.getY() + b.getHeight() / 2.0) * scale};
					}
				}
				throw new AssertionError("the recipe has no Craft button");
			});
			context.getInput().setCursorPos(craft[0], craft[1]);
			context.waitTick();
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(20);
			String after = context.computeOnClient(c -> String.valueOf(c.gui.screen()) + " holding "
				+ c.player.getInventory().countItem(Items.OAK_LOG) + " logs");
			if (!after.contains("RecipePreviewScreen") && !after.contains("SmartRecipeBookScreen") && !after.contains("InventoryScreen")) {
				throw new AssertionError("Craft led to " + after);
			}
			System.out.println("MouseRecipeGrid: after Craft, " + after);

			context.setScreen(() -> null);
		}
		context.waitTicks(10);
	}

	/** The middle of the first recipe on show, in window pixels, or null when there is none. */
	private static double[] firstTile(ClientGameTestContext context) {
		return context.computeOnClient(c -> {
			double scale = c.getWindow().getGuiScale();
			for (GuiEventListener child : c.gui.screen().children()) {
				if (child.getClass().getSimpleName().equals("RecipeTile") && ((AbstractWidget) child).isActive()) {
					AbstractWidget w = (AbstractWidget) child;
					return new double[] {(w.getX() + w.getWidth() / 2.0) * scale, (w.getY() + w.getHeight() / 2.0) * scale};
				}
			}
			return null;
		});
	}
}
