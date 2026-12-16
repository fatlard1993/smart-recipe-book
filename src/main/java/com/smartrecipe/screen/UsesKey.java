package com.smartrecipe.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.smartrecipe.SmartRecipeBookMod;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;

/**
 * U, over any item on any screen with slots: what that item goes into.
 *
 * <p>U because it is the key every recipe viewer players have met uses for the same question, and
 * vanilla leaves it free. Only ever read inside a screen, so it never moves the player.
 */
public final class UsesKey {
	private UsesKey() {}

	private static final KeyMapping KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
		"key." + SmartRecipeBookMod.MOD_ID + ".uses",
		InputConstants.KEY_U,
		KeyMapping.Category.register(Identifier.fromNamespaceAndPath(SmartRecipeBookMod.MOD_ID, "main"))));

	/** Loads the class, which registers the key. */
	public static void register() {}

	public static boolean matches(KeyEvent event) {
		return KEY.matches(event);
	}
}
