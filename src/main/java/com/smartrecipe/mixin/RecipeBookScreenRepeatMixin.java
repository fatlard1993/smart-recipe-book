package com.smartrecipe.mixin;

import com.smartrecipe.crafting.RepeatRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Repeat Recipe (R) in a crafting or furnace screen, while the book is this mod's.
 *
 * <p>Vanilla's repeat answers only while its own panel is open ({@code tryRepeatLastRecipe} is
 * false with it shut), and this mod keeps the panel shut. Both the key and a mouse button bound to
 * it come through here, after vanilla's own check that no text box has the keys.
 */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class RecipeBookScreenRepeatMixin {

	@Shadow
	@Final
	private RecipeBookComponent<?> recipeBookComponent;

	@Inject(method = "tryRepeatLastRecipe", at = @At("HEAD"), cancellable = true)
	private void smartRecipe$repeat(boolean useMaxItems, CallbackInfoReturnable<Boolean> cir) {
		if (recipeBookComponent.isVisible()) return;
		if (RepeatRecipe.repeat(Minecraft.getInstance(), useMaxItems)) cir.setReturnValue(true);
	}
}
