package com.smartrecipe.station;

import com.smartrecipe.api.BookStation;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Tells each player's book which {@link BookStation} they have open and what is in reach of it,
 * again whenever that changes: a craft spends from it while the book is open over the screen, when
 * the screen itself is told nothing.
 */
public final class StationSender implements ModInitializer {
	/** Ticks between looks. A craft of several steps waits on the slots, not on this. */
	private static final int EVERY = 4;

	private static List<BookStation> stations = List.of();
	private static final Map<UUID, StationPayload> sent = new HashMap<>();

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.clientboundPlay().register(StationPayload.TYPE, StationPayload.STREAM_CODEC);
		ServerLifecycleEvents.SERVER_STARTING.register(server ->
			stations = FabricLoader.getInstance().getEntrypoints(BookStation.ENTRYPOINT, BookStation.class));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> sent.clear());
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> sent.remove(handler.getPlayer().getUUID()));
		ServerTickEvents.END_SERVER_TICK.register(StationSender::tick);
	}

	private static void tick(MinecraftServer server) {
		if (stations.isEmpty() || server.getTickCount() % EVERY != 0) return;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.containerMenu == player.inventoryMenu) {
				sent.remove(player.getUUID());
				continue;
			}
			for (BookStation station : stations) {
				BookStation.Open open = station.open(player);
				if (open == null) continue;
				StationPayload now = new StationPayload(player.containerMenu.containerId, open.kind(), open.x(), open.y(), count(open.stock()));
				if (now.equals(sent.get(player.getUUID())) || !ServerPlayNetworking.canSend(player, StationPayload.TYPE)) break;
				sent.put(player.getUUID(), now);
				ServerPlayNetworking.send(player, now);
				break;
			}
		}
	}

	private static Map<Item, Integer> count(List<ItemStack> stock) {
		Map<Item, Integer> counts = new HashMap<>();
		for (ItemStack stack : stock) {
			if (!stack.isEmpty()) counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
		}
		return counts;
	}
}
