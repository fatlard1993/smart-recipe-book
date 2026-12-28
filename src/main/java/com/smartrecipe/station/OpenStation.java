package com.smartrecipe.station;

import com.smartrecipe.api.BookStation;
import com.smartrecipe.screen.SmartRecipeBookScreen;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/** The {@link BookStation} this client has open, as the server last told it. */
public final class OpenStation {
	private OpenStation() {}

	private static @Nullable StationPayload told;

	public static void receive(Minecraft client, StationPayload payload) {
		told = payload;
		if (client.gui.screen() instanceof SmartRecipeBookScreen book) book.refresh();
	}

	public static void reset() {
		told = null;
	}

	/** Null unless what was told is about the menu open now. */
	public static @Nullable StationPayload now(Minecraft client) {
		if (told == null || client.player == null) return null;
		return client.player.containerMenu.containerId == told.containerId() ? told : null;
	}

	/** Whether the menu open is another mod's crafting table. */
	public static boolean crafting(Minecraft client) {
		StationPayload station = now(client);
		return station != null && station.kind() == BookStation.Kind.CRAFTING;
	}

	/** What is in reach of it besides what the player carries. */
	public static Map<Item, Integer> stock(Minecraft client) {
		StationPayload station = now(client);
		return station == null ? Map.of() : station.stock();
	}
}
