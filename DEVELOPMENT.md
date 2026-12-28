# Smart Recipe Book - Development Guide

For what the mod is and how it plays, see [README.md](README.md).

## Installation

The mod is not client-only: the same jar belongs in the client's `mods` folder and the server's, alongside its declared dependencies (see `fabric.mod.json`). The client draws the book; the server sends clients the full recipe list and the brewing recipes and teaches a recipe on a click (`RecipeCatalogSender`, `BrewingRecipeSender` and `PlaceUnknownRecipeMixin`, all loaded on either side, which is why the manifest says `"environment": "*"`). Version targets live in `gradle.properties` (Minecraft, loader, Fabric API) and `fabric.mod.json` (Java).

A mod that draws its own Pandorical screen for a crafting table, furnace or smoker declares a `com.smartrecipe.api.BookStation` as its `smart-recipe-book-station` entrypoint. `StationSender` asks it what each player has open a few times a second and tells their client, which places the book button and counts the station's stock (`OpenStation`).

## Learning a recipe on click

The game lays a recipe out only for a player whose recipe book already contains it, and a recipe
gets into the book through an unlock advancement that a mod may never have written. The catalog
(`RecipeCatalogSender`) carries every recipe some advancement rewards, plus whatever the player's
own book already knows, so the book can show a recipe the player cannot place. `PlaceUnknownRecipeMixin`
(server side) wraps the "does the book contain it" test inside `handlePlaceRecipe` and awards the
recipe there, so the click teaches it and lays it out in the same motion. Wrapping that call rather
than injecting at the head keeps it on the server thread, after `ensureRunningOnSameThread`, and
after vanilla has refused a spectator or a stale menu. Recipes nothing teaches stay out of the
catalog on purpose: a mod that keeps one out of the book (hemp-craft has a few) is respected. The
mixin holds to the same line, through `RecipeCatalogSender.isTeachable`, so a client that names a
recipe the catalog never carried is refused as vanilla refuses it, and nothing is taught to a
client that does not take the catalog.

## Gamepad navigation

The recipe grid is painted rather than built out of widgets, which leaves it invisible to anything
reading `Screen.children()`: a gamepad navigator would reach the search box, the filter and the
pager, and not one recipe. So the screen advertises its slots through Pandorical's `NavigableScreen`
(`NavigableRecipeBookScreen`), the channel Pandorical's own screens use, and couch-controls picks
them up knowing nothing about this mod. Only the slots filled on the page are offered. Pandorical
stays a suggestion: `RecipeBookScreens` picks the navigable variant only when Pandorical is loaded,
so a client without it never constructs the class that names it.

## Tests

```bash
xvfb-run -a -s "-screen 0 2048x1152x24" ./gradlew runClientGameTest -Ptest.level=full
```

`SmokeTest` loads the mod and joins a world. At the full level, `TeachOnPlace` sends the game's own
place-recipe handler a teachable recipe the player does not know (oak planks), which it must learn,
and `kept_out`, a recipe the test's data pack adds and no advancement teaches, which it must not.
`UsesOfAnItem` presses U over cobblestone in the inventory: its uses must take in the stonecutter,
smelting and the furnace, coal must not be listed under every smelt it only fuels, and from the
inventory's grid a crafting table offers Craft while stairs from the stonecutter and a three-wide
furnace offer only Close.

## Building

```bash
./gradlew build
```

Output JAR is in `build/libs/`.

To run a development client:

```bash
./gradlew runClient
```
