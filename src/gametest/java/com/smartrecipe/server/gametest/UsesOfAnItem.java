package com.smartrecipe.server.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.smartrecipe.recipe.RecipeCache;
import com.smartrecipe.screen.RecipePreviewScreen;
import com.smartrecipe.screen.UsesScreen;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.display.FurnaceRecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.item.crafting.display.StonecutterRecipeDisplay;
import net.minecraft.world.level.GameType;

/**
 * Uses: what an item goes into, at every station, opened by U over a slot in the inventory.
 *
 * <p>Cobblestone goes into a furnace (crafting), stone (smelting) and its stairs (stonecutter); coal
 * is fuel to every smelt and must not be listed as a use of all of them. From the inventory, oak
 * planks into a crafting table offers Craft, and cobblestone into stairs at the stonecutter and into
 * a furnace, three wide, offer only Close. Full level only: it makes its own world.
 */
public final class UsesOfAnItem implements FabricClientGameTest {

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
				player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 16));
				player.getInventory().setItem(10, new ItemStack(Items.OAK_PLANKS, 8));
			});
			RepeatRecipeKey.waitForCatalog(context);

			context.runOnClient(c -> {
				List<RecipeDisplayEntry> cobble = RecipeCache.findUses(new ItemStack(Items.COBBLESTONE), c.level);
				check(cobble.stream().anyMatch(e -> e.display() instanceof StonecutterRecipeDisplay),
					"cobblestone's uses leave out the stonecutter");
				check(cobble.stream().anyMatch(e -> e.display() instanceof FurnaceRecipeDisplay),
					"cobblestone's uses leave out smelting it into stone");
				check(cobble.stream().anyMatch(e -> makes(c, e, Items.FURNACE)),
					"cobblestone's uses leave out the furnace");
				check(RecipeCache.findUses(new ItemStack(Items.COAL), c.level).stream()
						.noneMatch(e -> e.display() instanceof FurnaceRecipeDisplay),
					"coal's uses list smelting recipes it only fuels");
			});

			InventoryScreen inventory = context.computeOnClient(c -> new InventoryScreen(c.player));
			context.setScreen(() -> inventory);
			context.waitForScreen(InventoryScreen.class);
			context.waitTicks(2);

			// The stacks reach the client on their own schedule, and the screen's slots hold them
			double[] at = null;
			for (int tick = 0; tick < 60 && at == null; tick++) {
				context.waitTick();
				at = context.computeOnClient(c -> {
					SlotWidget slot = slotHolding(c.gui.screen().children(), Items.COBBLESTONE);
					if (slot == null) return null;
					double scale = c.getWindow().getGuiScale();
					return new double[] {(slot.getX() + slot.getWidth() / 2.0) * scale,
						(slot.getY() + slot.getHeight() / 2.0) * scale};
				});
			}
			if (at == null) throw new AssertionError("no inventory slot holds the cobblestone");
			context.getInput().setCursorPos(at[0], at[1]);
			context.waitTick();
			context.getInput().pressKey(InputConstants.KEY_U);
			context.waitForScreen(UsesScreen.class);

			context.runOnClient(c -> {
				Screen uses = c.gui.screen();
				check(buttons(preview(c, uses, Items.OAK_PLANKS, Items.CRAFTING_TABLE, ShapedCraftingRecipeDisplay.class)).contains("Craft"),
					"a crafting table from planks, which fits the inventory's grid, offers no Craft");
				String cut = buttons(preview(c, uses, Items.COBBLESTONE, Items.COBBLESTONE_STAIRS, StonecutterRecipeDisplay.class));
				check(!cut.contains("Craft") && cut.contains("Close"),
					"stairs from the stonecutter offer a Craft the inventory cannot do: " + cut);
				String furnace = buttons(preview(c, uses, Items.COBBLESTONE, Items.FURNACE, ShapedCraftingRecipeDisplay.class));
				check(!furnace.contains("Craft"), "a furnace, three wide, offers Craft from the two by two grid: " + furnace);
			});

			context.setScreen(() -> null);
		}
		context.waitTicks(10);
	}

	/** Slots sit inside their screen's slot groups, so the search goes down through containers. */
	private static SlotWidget slotHolding(List<? extends GuiEventListener> children, Item item) {
		for (GuiEventListener child : children) {
			if (child instanceof SlotWidget slot && slot.slot().getItem().is(item)) return slot;
			if (child instanceof ContainerEventHandler group) {
				SlotWidget found = slotHolding(group.children(), item);
				if (found != null) return found;
			}
		}
		return null;
	}

	private static boolean makes(Minecraft c, RecipeDisplayEntry entry, Item item) {
		List<ItemStack> out = entry.resultItems(SlotDisplayContext.fromLevel(c.level));
		return !out.isEmpty() && out.get(0).is(item);
	}

	/** The preview of the recipe of this type that takes {@code from} and makes {@code to}, laid out. */
	private static RecipePreviewScreen preview(Minecraft c, Screen parent, Item from, Item to, Class<?> type) {
		RecipeDisplayEntry entry = RecipeCache.findUses(new ItemStack(from), c.level).stream()
			.filter(e -> type.isInstance(e.display()) && makes(c, e, to))
			.findFirst()
			.orElseThrow(() -> new AssertionError("no " + type.getSimpleName() + " use of " + from + " making " + to));
		RecipePreviewScreen preview = new RecipePreviewScreen(parent, entry, 2);
		preview.init(c.getWindow().getGuiScaledWidth(), c.getWindow().getGuiScaledHeight());
		return preview;
	}

	private static String buttons(Screen screen) {
		StringBuilder labels = new StringBuilder();
		for (GuiEventListener child : screen.children()) {
			if (child instanceof AbstractWidget widget) labels.append('[').append(widget.getMessage().getString()).append(']');
		}
		return labels.toString();
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}
}
