package com.smartrecipe.station;

import com.smartrecipe.api.BookStation;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

/** The {@link BookStation} a player has open, by its menu, and what is in reach of it. */
public record StationPayload(int containerId, BookStation.Kind kind, int x, int y, Map<Item, Integer> stock)
		implements CustomPacketPayload {

	public static final CustomPacketPayload.Type<StationPayload> TYPE =
		new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("smart-recipe-book", "station"));

	public static final StreamCodec<RegistryFriendlyByteBuf, StationPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, StationPayload::containerId,
		ByteBufCodecs.idMapper(id -> BookStation.Kind.values()[id], BookStation.Kind::ordinal), StationPayload::kind,
		ByteBufCodecs.VAR_INT, StationPayload::x,
		ByteBufCodecs.VAR_INT, StationPayload::y,
		ByteBufCodecs.map(HashMap::new, ByteBufCodecs.registry(Registries.ITEM), ByteBufCodecs.VAR_INT), StationPayload::stock,
		StationPayload::new);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
