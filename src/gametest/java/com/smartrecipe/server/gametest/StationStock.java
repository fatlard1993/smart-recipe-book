package com.smartrecipe.server.gametest;

import com.smartrecipe.api.BookStation;
import com.smartrecipe.recipe.RecipeTreeCalculator;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * A {@link BookStation}'s stock is counted with what the player carries, follows it as it changes,
 * and is forgotten when the station closes.
 */
public final class StationStock implements FabricClientGameTest, BookStation {
	private static volatile int pantry;

	/** This mod's own station for the test: any crafting table, with sticks beside it. */
	@Override
	public Open open(ServerPlayer player) {
		return pantry > 0 && player.containerMenu instanceof CraftingMenu
			? new Open(Kind.CRAFTING, 0, 0, List.of(new ItemStack(Items.STICK, pantry), new ItemStack(Items.STICK, 1))) : null;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equalsIgnoreCase(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var connection = world.getConnection();
			connection.waitForChunksRender();
			pantry = 4;
			world.getServer().runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.getInventory().clearContent();
				player.getInventory().setItem(0, new ItemStack(Items.STICK, 2));
				// A real table in reach: the server closes the menu of one that is not there.
				BlockPos table = player.blockPosition().east();
				player.level().setBlockAndUpdate(table, Blocks.CRAFTING_TABLE.defaultBlockState());
				player.openMenu(new SimpleMenuProvider((id, inventory, p) ->
					new CraftingMenu(id, inventory, ContainerLevelAccess.create(player.level(), table)), Component.literal("Crafting")));
			});
			sticks(context, 7, "with five beside the table and two carried");
			pantry = 9;
			sticks(context, 12, "after the pantry was filled to ten");
			world.getServer().runOnServer(s -> connection.getServerPlayer().closeContainer());
			sticks(context, 2, "with the table closed");
		} finally {
			pantry = 0;
		}
		context.waitTicks(10);
	}

	private static void sticks(ClientGameTestContext context, int wanted, String when) {
		int have = -1;
		for (int tick = 0; tick < 60; tick++) {
			have = context.computeOnClient(c -> RecipeTreeCalculator.getInventoryContents(c.player).getOrDefault(Items.STICK, 0));
			if (have == wanted) return;
			context.waitTick();
		}
		throw new AssertionError("the book counts " + have + " sticks " + when + ", not " + wanted);
	}
}
