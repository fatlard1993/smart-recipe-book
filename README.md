# Smart Recipe Book

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/smart-recipe-book"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

The recipe book, replaced with one that shows what you can make from what you are carrying, and crafts the intermediate items for you.

![The book open at a crafting table, every slot lit green: 45 things that can be made from three iron ingots, four oak logs and two coal, from a barrel and a bucket to iron tools, a lantern, planks and torches](screenshots/book-craftable.jpg)

## Opening it

Open your inventory, a crafting table or any furnace and click the recipe book button. The vanilla recipe-unlocked toasts no longer appear.

## The recipe list

- **Grid-aware**: In your inventory (2x2 grid) you only see recipes that fit there. At a crafting table (3x3) you see everything.
- **Real craftability**: A recipe counts as craftable when you have the materials, even if intermediate items have to be crafted first.
- **Coloured by craftability**: Every slot is lit green if you can make it now and dim grey if not. Brightness carries the same message as hue, so it reads for colour-blind players and on a washed-out screen. The filter button matches, and shows a crafting table or a book.
- **Craftable-only toggle**: Craftable-only is the default; the button under the page arrows switches to the full list. The choice holds for the rest of the session.
- **Usage order**: Recipes you craft often come first. The counts reset each session.
- **Search**: Type to filter recipes by name as you type.
- **One entry per item**: When more than one recipe makes an item, the preview says so ("TNT (1 of 2)") and the arrows by the title step through them. It opens on one you can make now, and Craft uses the one on show.

## One-click crafting

![The lantern's preview: eight iron nuggets round a torch, none of them held, their slots shaded amber because each can be crafted on the way, and Quantity 1 of 3 above the Craft button](screenshots/book-lantern.png)

Want a lantern but only have iron ingots, logs and coal? The book works out the chain (ingots to nuggets, logs to planks to sticks, sticks and coal to torches, then the lantern) and crafts each step in order when you click Craft.

- Sub-crafts use crafting-table recipes only, and a sub-craft never spends the item the plan is making.
- It warns when the plan needs more free inventory slots than you have.
- Choose how many with the quantity buttons: `-` / `+` step by one, `--` / `++` by two, and **Max** goes straight to as many as your materials allow.

## Repeat recipe

**R** (vanilla's *Repeat Recipe/Trade* key, rebindable in Key Binds) lays the last recipe you crafted from the book out again, in the same crafting screen: one step goes into the grid, Shift+R a full stack of it, and one that needs sub-crafting runs the chain again. Inside the book it works once the search box no longer has the keys. Vanilla repeats only from its own panel, which this book replaces.

## By keyboard

Tab and the arrow keys move from the search box to the filter, the recipes and the pager. The recipe you are on is lit, with its tooltip beside it, and Enter opens its preview. The narrator reads each recipe's result, whether you can make it, and its column and row.

## Recipe preview

Click any recipe to see:

- Every ingredient with its quantity.
- Its availability: no tint means you have it, yellow means you do not but something makes it, red means you do not and nothing makes it.
- Click an ingredient to jump to its recipe.
- Scroll through recipes with many input options.
- Right-click any item in it, or press **U** over it, to see its uses.

## Uses

Press **U** over any item, in your inventory, a chest, a furnace or a modded bench, to see everything it goes into: crafting, smelting, the stonecutter, the smithing table, the brewing stand and any modded bench on the server. In the book, right-click a recipe for the uses of what it makes.

- One tile per thing it makes at one place, and the preview steps through the recipes when there are several.
- What you can make where you stand comes first, lit green. The rest say where they are made ("Made at Stonecutter").
- A recipe from somewhere else opens to read, with a Close button where Craft would be: the book crafts only at the station that makes it.
- Right-click a tile, or press U over it, for the uses of that in turn.
- **U** can be rebound under Smart Recipe Book in Key Binds.
- With a keyboard, U opens the uses of the slot the arrow keys are on. With a controller (Couch Controls), the right stick click does it over a slot, and X over a recipe in the book or a slot in a preview.
- In a preview, Tab reaches each ingredient and the result: the narrator says what it is and how many you hold, Enter opens its recipe and U its uses. Page Up and Page Down, or the arrows past the edge, scroll a furnace's long list of sources.

## Furnaces

Each furnace shows only its own recipes:

- **Furnace**: all smelting recipes
- **Blast Furnace**: ores and metal items
- **Smoker**: food

Furnace recipes are for looking up: the preview shows every valid input (gold ingot from ore, raw gold or deepslate ore, say), and the furnace is loaded by hand.

## Brewing stand

With the mod on the server, the brewing stand gets a book button listing the brews the server has: what goes in and what comes out. Like furnaces, it is for looking up; the stand is loaded by hand. On a server without the mod there is no button.

## Other mods

- **Pandorical crafting stations**: Any Pandorical station screen that declares a recipe book category (fletch-craft's fletching table, for one) gets the book button, filtered to that category. Craft asks the station to lay the recipe out in its own grid; there is no sub-crafting there.
- **[couch-controls](https://github.com/fatlard1993/couch-controls)**: With Pandorical installed, a gamepad can move between the recipes on the page as well as the search box, filter and pager.
- **Backpack Inventory**: The book detects its crafting grid size.

## For server owners

### Installing

The book belongs on both sides, beside [Fabric API](https://modrinth.com/mod/fabric-api): the same jar goes on your client, which draws the book, and on the server, which sends the client the full recipe list and the brewing recipes and teaches a recipe when you click it. Either half runs without the other, with less:

| Installed on | You get |
|---|---|
| Client only | The book, listing the recipes you have unlocked. Sub-crafting chains only through those. |
| Client and server | Every recipe an advancement can teach, unlocked or not, so sub-crafting chains through all of them. Clicking a recipe you have not unlocked teaches it to you. The brewing stand gets a book. |
| Singleplayer | The same as client and server. |

A player connecting without the mod gets the vanilla book and is sent nothing. [Pandorical](https://github.com/fatlard1993/pandorical) is optional; with it on the client, modded crafting stations get the book and the book works with gamepad navigation (see Other mods).

### Mods that do the same job

Better Recipe Book changes the same recipe book, and EMI and REI replace it, so with any of them installed the two would fight over it. Each is listed as a conflict in this mod's manifest, so the loader says so at startup.

### Development

Installing and building are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
