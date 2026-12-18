# Smart Recipe Book

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/smart-recipe-book"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

The recipe book, replaced with one that shows what you can make from what you are carrying, and crafts the intermediate items for you.

![The book open at a crafting table, every slot lit green: 45 things that can be made from three iron ingots, four oak logs and two coal, from a barrel and a bucket to iron tools, a lantern, planks and torches](screenshots/book-craftable.jpg)

## Opening it

Open your inventory, a crafting table or any furnace and click the recipe book button. The vanilla recipe-unlocked toasts no longer appear.

## The few things worth knowing

- **A recipe counts as craftable when you have the materials**, even if intermediate items have to be crafted first. Every slot is lit green if you can make it now and dim grey if not.
- **Craft works out the chain.** Want a lantern but only have iron ingots, logs and coal? The book crafts each step in order when you click Craft.
- **R** lays the last recipe you crafted from the book out again.
- **U** over any item, in your inventory, a chest, a furnace or a modded bench, shows everything it goes into.

## Learn more

- [The recipe list](docs/recipe-list.md): what the list shows, the craftable-only toggle, search, the recipe preview, and moving through it by keyboard.
- [One-click crafting](docs/crafting.md): sub-crafting, how many to make, and repeating a recipe.
- [Uses](docs/uses.md): the U key, where a recipe is made, and moving through uses by keyboard or controller.
- [Furnaces, brewing stands and other mods](docs/stations.md): each furnace's recipes, the brewing stand's book, Pandorical stations, Couch Controls and Backpack Inventory.

## For server owners

### Installing

The book belongs on both sides, beside [Fabric API](https://modrinth.com/mod/fabric-api): the same jar goes on your client, which draws the book, and on the server, which sends the client the full recipe list and the brewing recipes and teaches a recipe when you click it. Either half runs without the other, with less:

| Installed on | You get |
|---|---|
| Client only | The book, listing the recipes you have unlocked. Sub-crafting chains only through those. |
| Client and server | Every recipe an advancement can teach, unlocked or not, so sub-crafting chains through all of them. Clicking a recipe you have not unlocked teaches it to you. The brewing stand gets a book. |
| Singleplayer | The same as client and server. |

A player connecting without the mod gets the vanilla book and is sent nothing. [Pandorical](https://github.com/fatlard1993/pandorical) is optional; with it on the client, modded crafting stations get the book and the book works with gamepad navigation (see [Other mods](docs/stations.md#other-mods)).

### Mods that do the same job

Better Recipe Book changes the same recipe book, and EMI and REI replace it, so with any of them installed the two would fight over it. Each is listed as a conflict in this mod's manifest, so the loader says so at startup.

### Development

Installing and building are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
