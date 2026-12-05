package com.smartrecipe.server;

import com.smartrecipe.SmartRecipeBookMod;
import com.smartrecipe.mixin.ServerRecipeManagerAccessor;
import com.smartrecipe.recipe.RecipeCatalogPayload;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;

/**
 * The server half: hands the whole recipe list to clients running this mod, so their book can
 * plan through recipes they have not unlocked yet.
 *
 * <p>Runs on a client too - Fabric fires {@code main} on both sides - which is what makes the
 * payload type registered on either end of any connection this mod is on, singleplayer included.
 * The integrated server sends it to its own player the same way a dedicated one does, so there is
 * one path for the full list rather than a network one and a reach-into-the-server one.
 *
 * <p>Sent only to a client that registered a receiver for it. A vanilla client, or one without
 * this mod, is never sent anything.
 */
public class RecipeCatalogSender implements ModInitializer {

	/** The protocol's own ceiling for a custom payload. */
	private static final int MAX_PAYLOAD_BYTES = 1048576;

	/**
	 * Recipes per payload. Vanilla alone has well over a thousand displays and a modpack multiplies
	 * that; slicing keeps every payload far under the ceiling whatever is installed.
	 */
	private static final int SLICE = 256;

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.clientboundPlay().registerLarge(
			RecipeCatalogPayload.TYPE, RecipeCatalogPayload.STREAM_CODEC, MAX_PAYLOAD_BYTES);

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> send(server, handler.getPlayer()));

		// A display id is a position in the manager's list, and a reload rebuilds the list. Every
		// id a client holds is stale the moment that happens, so the list goes out again. The
		// advancements are reloaded with it, so what they teach is worked out again too.
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
			teachableKeys = null;
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				send(server, player);
			}
		});

		// Singleplayer runs each world on a fresh server in this JVM: the next world's data packs
		// teach their own recipes.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> teachableKeys = null);
	}

	/** What the loaded advancements teach, worked out on first use after a start or a reload. */
	private static volatile Set<ResourceKey<Recipe<?>>> teachableKeys;

	/**
	 * Whether a player could be taught this recipe: some advancement hands it out. The same test
	 * that decides what the catalog carries, so the book can teach on a click exactly what it
	 * could have shown, and a client that asks for anything else is refused.
	 */
	public static boolean isTeachable(MinecraftServer server, ResourceKey<Recipe<?>> recipe) {
		return teachable(server).contains(recipe);
	}

	/**
	 * Every recipe some advancement hands out, which is the game's own definition of one a player
	 * can be taught.
	 *
	 * <p>The catalog is "everything you could learn", not "everything that exists". A recipe that
	 * nothing teaches is one a mod has deliberately kept out of the book - hemp-craft has a few -
	 * and putting it in front of every player with this mod installed would undo that from the
	 * outside. A recipe granted by code rather than by advancement still appears once the player
	 * has it, because the send also keeps whatever their own book already knows.
	 */
	private static Set<ResourceKey<Recipe<?>>> teachable(MinecraftServer server) {
		Set<ResourceKey<Recipe<?>>> known = teachableKeys;
		if (known != null) return known;
		Set<ResourceKey<Recipe<?>>> keys = new HashSet<>();
		for (AdvancementHolder holder : server.getAdvancements().getAllAdvancements()) {
			keys.addAll(holder.value().rewards().recipes());
		}
		known = Set.copyOf(keys);
		teachableKeys = known;
		return known;
	}

	private static void send(MinecraftServer server, ServerPlayer player) {
		String who = player.getName().getString();

		// Said out loud, both ways: a capability-gated packet that is quietly not sent looks exactly
		// like a feature that was never built.
		if (!ServerPlayNetworking.canSend(player, RecipeCatalogPayload.TYPE)) {
			SmartRecipeBookMod.LOGGER.debug(
				"{} has no recipe catalog receiver; their client is missing this mod or is older", who);
			return;
		}

		Set<ResourceKey<Recipe<?>>> teachable = teachable(server);
		List<RecipeDisplayEntry> entries = ((ServerRecipeManagerAccessor) server.getRecipeManager())
			.getRecipes().stream()
			.filter(info -> teachable.contains(info.parent().id())
				|| player.getRecipeBook().contains(info.parent().id()))
			.map(RecipeManager.ServerDisplayInfo::display)
			.toList();
		if (entries.isEmpty()) {
			SmartRecipeBookMod.LOGGER.warn("No recipes to send to {}", who);
			return;
		}

		for (int from = 0; from < entries.size(); from += SLICE) {
			int to = Math.min(from + SLICE, entries.size());
			ServerPlayNetworking.send(player,
				new RecipeCatalogPayload(from == 0, to == entries.size(), entries.subList(from, to)));
		}
		SmartRecipeBookMod.LOGGER.debug("Sent {} recipes to {}", entries.size(), who);
	}
}
