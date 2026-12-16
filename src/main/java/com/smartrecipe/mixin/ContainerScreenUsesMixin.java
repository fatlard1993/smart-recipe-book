package com.smartrecipe.mixin;

import com.smartrecipe.screen.UsesKey;
import com.smartrecipe.screen.UsesScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The uses key over any slot of any container screen: the inventory, a chest, a furnace, a modded
 * station. A text box with the keys (creative search, an anvil's name) keeps them: the check is
 * vanilla's own, the one that stops the inventory key closing a screen mid-word.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenUsesMixin extends Screen {

	private ContainerScreenUsesMixin(Component title) {
		super(title);
	}

	@Shadow
	protected abstract SlotWidget getHoveredSlot();

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void smartRecipe$showUses(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (!UsesKey.matches(event) || isInputCaptured()) return;
		Minecraft client = Minecraft.getInstance();
		SlotWidget slot = smartRecipe$aimedSlot(client);
		if (slot == null || !slot.slot().hasItem()) return;

		ItemStack stack = slot.slot().getItem();
		int grid = client.player != null && client.player.containerMenu instanceof AbstractCraftingMenu menu
			? Math.max(menu.getGridWidth(), menu.getGridHeight()) : 2;
		client.gui.setScreen(new UsesScreen((Screen) (Object) this, stack, grid));
		cir.setReturnValue(true);
	}

	/**
	 * The slot the player means. Under the keyboard that is the focused one, reached by the arrow
	 * keys: the game's own hovered slot is asked of the mouse position alone, and the mouse sits
	 * hidden wherever it was left, so it would answer for a slot the player is not looking at.
	 */
	@org.spongepowered.asm.mixin.Unique
	private SlotWidget smartRecipe$aimedSlot(Minecraft client) {
		if (client.getLastInputType().isKeyboard()) {
			net.minecraft.client.gui.components.events.GuiEventListener focused = getFocused();
			while (focused instanceof net.minecraft.client.gui.components.events.ContainerEventHandler group
				&& !(focused instanceof SlotWidget)) {
				focused = group.getFocused();
			}
			if (focused instanceof SlotWidget slot) return slot;
		}
		return getHoveredSlot();
	}
}
