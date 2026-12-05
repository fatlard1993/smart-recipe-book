package com.smartrecipe.server.gametest;

import com.smartrecipe.mixin.ServerRecipeManagerAccessor;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ServerboundPlaceRecipePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;

/**
 * Asking the book to lay out a recipe teaches it only when some advancement could have taught it.
 *
 * <p>Oak planks, which an advancement hands out, is learned by the asking. {@code kept_out}, a
 * recipe this test's data pack adds and no advancement teaches - the shape of one a mod keeps out
 * of the book - is not, however a client names it. Both go through the game's own packet handler
 * on the server thread, the way a click arrives.
 *
 * <p>Full level only: it makes its own world. Written without Pandorical's harness, as the smoke
 * test is, because this mod does not depend on Pandorical.
 */
public final class TeachOnPlace implements FabricClientGameTest {

	private static final ResourceKey<Recipe<?>> TAUGHT =
		ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("oak_planks"));
	private static final ResourceKey<Recipe<?>> KEPT_OUT =
		ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("smart-recipe-book-gametest", "kept_out"));

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equalsIgnoreCase(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			// Long enough for the join, and the channel registrations that tell the server this client takes the catalog.
			context.waitTicks(20);

			String wrong = world.getServer().computeOnServer(server -> {
				ServerPlayer player = world.getConnection().getServerPlayer();
				if (server.getRecipeManager().byKey(KEPT_OUT).isEmpty()) return "the test data pack's kept_out recipe did not load";

				player.resetRecipes(List.of(server.getRecipeManager().byKey(TAUGHT).orElseThrow()));
				if (player.getRecipeBook().contains(TAUGHT)) return "oak planks was still known after it was taken away";
				place(server, player, TAUGHT);
				if (!player.getRecipeBook().contains(TAUGHT)) return "asking the book for oak planks, which an advancement teaches, did not teach it";

				place(server, player, KEPT_OUT);
				if (player.getRecipeBook().contains(KEPT_OUT)) return "asking for a recipe no advancement teaches taught it";
				return null;
			});
			if (wrong != null) throw new AssertionError(wrong);
		}
		// Closing a world still coming out of a pause deadlocks the harness's own tick lock.
		context.waitTicks(10);
	}

	/** What a click on the recipe sends, handed to the game's own handler on the server thread. */
	private static void place(MinecraftServer server, ServerPlayer player, ResourceKey<Recipe<?>> recipe) {
		RecipeManager.ServerDisplayInfo info = ((ServerRecipeManagerAccessor) server.getRecipeManager()).getRecipes().stream()
			.filter(candidate -> candidate.parent().id().equals(recipe))
			.findFirst()
			.orElseThrow(() -> new AssertionError(recipe.identifier() + " has no display to ask for"));
		player.containerMenu = player.inventoryMenu;
		player.connection.handlePlaceRecipe(new ServerboundPlaceRecipePacket(player.inventoryMenu.containerId, info.display().id(), false));
	}
}
