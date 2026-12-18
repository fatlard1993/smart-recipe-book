package com.smartrecipe.server.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.smartrecipe.screen.RecipeBookScreens;
import com.smartrecipe.screen.RecipeMode;
import com.smartrecipe.screen.SmartRecipeBookScreen;
import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The pictures for the readme and the mod page: the book at a crafting table, showing what can be
 * made from a few iron ingots, logs and coal; and a lantern's preview, which none of those make
 * directly, ready to be crafted through the nuggets, sticks and torch it needs on the way.
 */
public final class Showcase implements FabricClientGameTest {
	private static final long SEED = 20261218L;

	@Override
	public void runTest(ClientGameTestContext context) {
		// Only a picture comes of this, so without -Ppictures its world is not built at all.
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			Pictures.stage(context, server, Pictures.MORNING);
			RepeatRecipeKey.waitForCatalog(context);

			BlockPos table = server.computeOnServer(s -> {
				BlockPos spawn = connection.getServerPlayer().blockPosition();
				BlockPos ground = Pictures.dryGround(s.overworld(), spawn.getX(), spawn.getZ(), 24);
				if (ground != null) s.overworld().setBlockAndUpdate(ground, net.minecraft.world.level.block.Blocks.CRAFTING_TABLE.defaultBlockState());
				return ground;
			});
			if (table == null) throw new AssertionError("no dry ground near spawn");
			server.runOnServer(s -> connection.getServerPlayer().getInventory().clearContent());
			Pictures.carry(server, connection,
				new ItemStack(Items.IRON_INGOT, 3), new ItemStack(Items.OAK_LOG, 4), new ItemStack(Items.COAL, 2));
			Pictures.open(context, server, connection, table);
			context.waitForScreen(CraftingScreen.class);
			context.setScreen(() -> RecipeBookScreens.open(context.computeOnClient(c -> c.gui.screen()), RecipeMode.CRAFTING));
			context.waitForScreen(SmartRecipeBookScreen.class);
			// The book fills as the catalog is read; asked again until it shows something.
			for (int tick = 0; tick < 60 && firstTile(context) == null; tick++) {
				if (tick % 10 == 9) context.runOnClient(c -> ((SmartRecipeBookScreen) c.gui.screen()).refresh());
				context.waitTick();
			}
			if (firstTile(context) == null) throw new AssertionError("the book shows nothing to make from the kit");
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(5);
			Pictures.shoot(context, connection, "book-craftable");

			context.getInput().typeChars("lantern");
			context.waitTicks(5);
			double[] lantern = firstTile(context);
			if (lantern == null) throw new AssertionError("searching for lantern shows nothing");
			context.getInput().setCursorPos(lantern[0], lantern[1]);
			context.waitTick();
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(5);
			String opened = context.computeOnClient(c -> String.valueOf(c.gui.screen()));
			if (!opened.contains("RecipePreviewScreen")) throw new AssertionError("clicking the lantern opened " + opened);
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(5);
			Pictures.shoot(context, connection, "book-lantern");
			context.setScreen(() -> null);
		}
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
