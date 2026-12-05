package com.smartrecipe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.smartrecipe.SmartRecipeBookMod;
import com.smartrecipe.recipe.RecipeCatalogPayload;
import com.smartrecipe.server.RecipeCatalogSender;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.stats.ServerRecipeBook;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A recipe the book lays out is a recipe the player knows from then on.
 *
 * <p>Vanilla places a recipe only if the player's recipe book contains it, and a recipe gets
 * into the book through an unlock advancement that a mod may never have written. The book
 * showed such a recipe - the catalog carries every recipe some advancement teaches - and clicking
 * it did nothing, silently. Learning it on the click is the honest reading of the click: the
 * player is asking for the recipe by name.
 *
 * <p>Wrapped around vanilla's own "does the book contain it" test, so it runs where that test
 * does: on the server thread, after {@code ensureRunningOnSameThread}, and after vanilla has
 * turned away a spectator or a stale or invalid menu. Only a recipe the catalog could have shown
 * is taught ({@link RecipeCatalogSender#isTeachable}), and only to a client that takes the
 * catalog: one without the book's list never saw a recipe it did not know. A client that names
 * some other recipe, one a mod keeps out of the book, is refused as vanilla refuses it.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PlaceUnknownRecipeMixin {
    @Shadow public ServerPlayer player;

    @WrapOperation(method = "handlePlaceRecipe", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/stats/ServerRecipeBook;contains(Lnet/minecraft/resources/ResourceKey;)Z"))
    private boolean smartRecipeBook$learnOnPlace(ServerRecipeBook book, ResourceKey<Recipe<?>> recipe, Operation<Boolean> original) {
        if (original.call(book, recipe)) return true;
        if (!ServerPlayNetworking.canSend(this.player, RecipeCatalogPayload.TYPE)) return false;
        if (!RecipeCatalogSender.isTeachable(this.player.level().getServer(), recipe)) return false;
        this.player.awardRecipesByKey(List.of(recipe));
        boolean learned = original.call(book, recipe);
        if (learned) {
            SmartRecipeBookMod.LOGGER.debug("{} learned {} by asking the book for it",
                this.player.getName().getString(), recipe.identifier());
        }
        return learned;
    }
}
