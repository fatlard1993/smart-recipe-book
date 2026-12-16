package com.smartrecipe.screen;

import com.smartrecipe.SmartRecipeBookMod;
import com.smartrecipe.crafting.AutoCraftExecutor;
import com.smartrecipe.crafting.CraftHere;
import com.smartrecipe.crafting.CraftPacketSender;
import com.smartrecipe.crafting.RepeatRecipe;
import com.smartrecipe.recipe.CraftingPlan;
import com.smartrecipe.recipe.RecipeCache;
import com.smartrecipe.recipe.RecipeTreeCalculator;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import com.smartrecipe.brewing.BrewingRecipeEntry;
import net.minecraft.world.item.crafting.display.FurnaceRecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import net.minecraft.world.item.crafting.display.StonecutterRecipeDisplay;

/**
 * Preview screen shown when clicking a recipe in the recipe book.
 * Shows recipe grid, craftability status, quantity selector, and craft button.
 */
public class RecipePreviewScreen extends Screen {

	private final Screen parent;
	private final RecipeDisplayEntry recipe;
	private final ItemStack resultStack;
	private final Map<Item, Integer> playerInventory;
	private final int craftingGridSize; // 2 for inventory, 3 for crafting table
	/** The grid size this screen was opened for, before a furnace recipe narrows it: what a sibling recipe is opened with. */
	private final int gridSizeAsked;
	private final boolean isFurnaceRecipe;
	/**
	 * Shown to read, not to make: a furnace or brew, which nothing here can load, or a recipe from
	 * a station other than the one open, which a Craft button would send to a menu that cannot
	 * place it. No quantity row, a Close where Craft would be, and a line saying where it is made.
	 */
	private final boolean lookupOnly;

	private CraftingPlan craftingPlan;

	/**
	 * A recipe the planner cannot describe, handed to the server whole.
	 *
	 * <p>Map cloning, firework assembly, banner duplication and the rest are special recipes: they
	 * have no fixed ingredient list, because what goes in depends on what you already hold. The
	 * planner works from shaped and shapeless grids and returns nothing for them, which left the
	 * craft button dead - copying a map through this book did nothing at all.
	 *
	 * <p>There is nothing to plan and nothing to sub-craft, so the answer is to stop trying and
	 * ask the server to lay it out, which is exactly what vanilla's own book does with them.
	 */
	private boolean serverPlacedRecipe = false;
	private final boolean isBrewingRecipe;
	private boolean canCraft = false;
	private int craftQuantity = 1;
	private int maxCraftable = 1;

	/**
	 * Items, from a number of trips through the grid.
	 *
	 * <p>Everything under this screen counts whole crafts, because a grid has no way to make
	 * five sticks. Everything on it counts items, because that is what the player asked for.
	 * Showing the craft count against an item name meant a recipe that yields four read
	 * "Quantity: 2" and handed over eight.
	 */
	private int itemsFor(int crafts) {
		return crafts * Math.max(1, resultStack.getCount());
	}

	private boolean showingConfirmation = false;
	/** Slots the plan needs beyond what the player has free; zero when there is room. */
	private int slotsShort = 0;
	private int confirmationTicks = 0;
	private static final int CONFIRMATION_DURATION = 15; // ~0.75 seconds

	private Button craftButton;
	private Button maxButton;
	private Button coarseMinusButton;
	private Button coarsePlusButton;

	/** How many crafts the coarse steppers move by. */
	private static final int COARSE_STEP = 2;
	private static final int STEP_W = 20;
	private static final int MAX_W = 44;
	private static final int GAP = 6;
	private Button cancelButton;
	private Button plusButton;
	private Button minusButton;

	private static final int SLOT_SIZE = 18;
	private static final int GRID_SLOT_SIZE = 20;
	private static final int PANEL_WIDTH = 220;
	private static final int PANEL_HEIGHT = 200;

	private static class SlotInfo {
		int x, y;
		ItemStack stack;
		RecipeDisplayEntry recipe; // Recipe for this item, if it fits in current grid

		SlotInfo(int x, int y, ItemStack stack) {
			this.x = x;
			this.y = y;
			this.stack = stack;
			this.recipe = null;
		}
	}
	private List<SlotInfo> ingredientSlots = new ArrayList<>();
	private SlotInfo resultSlot = null;
	private SlotInfo hoveredSlot = null;

	// Scroll state for furnace recipes with many ingredients
	private int ingredientScrollOffset = 0;
	private int maxVisibleIngredientRows = 3;
	private int totalIngredientRows = 0;

	/**
	 * Every recipe that makes this result, and which one is on show. Craft enacts the one on show;
	 * the arrows by the title step through the rest. One entry for nearly everything.
	 */
	private final List<RecipeDisplayEntry> choices;
	private final int choice;

	public RecipePreviewScreen(Screen parent, RecipeDisplayEntry recipe, int craftingGridSize) {
		this(parent, List.of(recipe), 0, craftingGridSize);
	}

	public RecipePreviewScreen(Screen parent, List<RecipeDisplayEntry> choices, int choice, int craftingGridSize) {
		super(Component.literal("Recipe Preview"));
		this.parent = parent;
		this.choices = List.copyOf(choices);
		this.choice = Math.floorMod(choice, this.choices.size());
		this.recipe = this.choices.get(this.choice);
		this.gridSizeAsked = craftingGridSize;

		// True for a brew as well, and meant to be: a brewing entry carries a furnace display, and
		// what this flag actually decides is the layout - no quantity row, and a Close button where
		// Craft would go. That is the right screen for a brew too. Nothing here can load a stand:
		// a brew is three bottles, a reagent, fuel and twenty seconds, with no packet that means
		// "make this". The reagent is the answer; doing it is the player's.
		this.isBrewingRecipe = RecipeCache.getBrewing(recipe.id()) != null;
		this.isFurnaceRecipe = recipe.display() instanceof FurnaceRecipeDisplay;
		this.craftingGridSize = isFurnaceRecipe ? 1 : craftingGridSize;

		Minecraft client = Minecraft.getInstance();
		this.lookupOnly = !CraftHere.canCraft(client, recipe);
		if (client.level != null) {
			ContextMap contextParams = SlotDisplayContext.fromLevel(client.level);
			List<ItemStack> results = recipe.resultItems(contextParams);
			this.resultStack = results.isEmpty() ? ItemStack.EMPTY : results.get(0);
		} else {
			this.resultStack = ItemStack.EMPTY;
		}

		if (client.player != null) {
			this.playerInventory = RecipeTreeCalculator.getInventoryContents(client.player);
		} else {
			this.playerInventory = new HashMap<>();
		}
	}

	@Override
	protected void init() {
		super.init();

		calculateCraftability();

		calculateMaxCraftable();

		int panelX = (this.width - PANEL_WIDTH) / 2;
		int panelY = (this.height - PANEL_HEIGHT) / 2;

		int quantityY = panelY + PANEL_HEIGHT - 60;

		if (choices.size() > 1) {
			this.addRenderableWidget(Button.builder(Component.literal("◀"), b -> showChoice(choice - 1))
				.createNarration(spoken("Previous recipe"))
				.bounds(panelX + 6, panelY + 5, 16, 14).build());
			this.addRenderableWidget(Button.builder(Component.literal("▶"), b -> showChoice(choice + 1))
				.createNarration(spoken("Next recipe"))
				.bounds(panelX + PANEL_WIDTH - 22, panelY + 5, 16, 14).build());
		}

		slotButtons.clear();
		for (int i = 0; i < SLOT_BUTTONS; i++) {
			slotButtons.add(this.addRenderableWidget(new SlotButton()));
		}

		if (!lookupOnly) {
			// One row, symmetric about the panel's middle: the coarse steppers outside the fine
			// ones, and Max in the centre where the eye already is because the count sits above
			// it. Every offset below is measured from that middle rather than written down, so
			// the row stays balanced if a width changes.
			int middle = panelX + PANEL_WIDTH / 2;

			coarseMinusButton = Button.builder(
				Component.literal("--"),
				button -> adjustQuantity(-COARSE_STEP)
			).createNarration(spoken("Two fewer")).bounds(middle - MAX_W / 2 - GAP - STEP_W - GAP - STEP_W, quantityY, STEP_W, 20).build();
			this.addRenderableWidget(coarseMinusButton);

			minusButton = Button.builder(
				Component.literal("-"),
				button -> adjustQuantity(-1)
			).createNarration(spoken("One fewer")).bounds(middle - MAX_W / 2 - GAP - STEP_W, quantityY, STEP_W, 20).build();
			this.addRenderableWidget(minusButton);

			// Tapping + up to a full stack is the same instruction thirty times over, and the
			// number it is walking toward is already on the screen.
			maxButton = Button.builder(
				Component.literal("Max"),
				button -> setQuantity(maxCraftable)
			).bounds(middle - MAX_W / 2, quantityY, MAX_W, 20).build();
			this.addRenderableWidget(maxButton);

			plusButton = Button.builder(
				Component.literal("+"),
				button -> adjustQuantity(1)
			).createNarration(spoken("One more")).bounds(middle + MAX_W / 2 + GAP, quantityY, STEP_W, 20).build();
			this.addRenderableWidget(plusButton);

			coarsePlusButton = Button.builder(
				Component.literal("++"),
				button -> adjustQuantity(COARSE_STEP)
			).createNarration(spoken("Two more")).bounds(middle + MAX_W / 2 + GAP + STEP_W + GAP, quantityY, STEP_W, 20).build();
			this.addRenderableWidget(coarsePlusButton);
		}

		if (lookupOnly) {
			craftButton = Button.builder(
				Component.literal("Close"),
				button -> onClose()
			).bounds(panelX + 10, panelY + PANEL_HEIGHT - 30, 95, 20).build();
		} else {
			craftButton = Button.builder(
				Component.literal("Craft"),
				button -> craftRecipe()
			).createNarration(name -> Component.translatable("gui.narrate.button",
				Component.literal("Craft " + itemsFor(craftQuantity) + " " + resultStack.getHoverName().getString())))
			.bounds(panelX + 10, panelY + PANEL_HEIGHT - 30, 95, 20).build();
			craftButton.active = canCraft;
		}
		this.addRenderableWidget(craftButton);

		cancelButton = Button.builder(
			Component.literal("Cancel"),
			button -> onClose()
		).bounds(panelX + PANEL_WIDTH - 105, panelY + PANEL_HEIGHT - 30, 95, 20).build();
		this.addRenderableWidget(cancelButton);

		updateQuantityButtons();
	}

	private void adjustQuantity(int delta) {
		setQuantity(craftQuantity + delta);
	}

	/** Clamped in one place, so Max and the steppers cannot disagree about the bounds. */
	private void setQuantity(int wanted) {
		craftQuantity = Math.max(1, Math.min(maxCraftable, wanted));
		updateQuantityButtons();
	}

	private void updateQuantityButtons() {
		if (minusButton != null) {
			minusButton.active = craftQuantity > 1;
		}
		if (plusButton != null) {
			plusButton.active = craftQuantity < maxCraftable && canCraft;
		}
		// Greyed at the top rather than hidden: a control that vanishes when it has nothing left
		// to do reads as a bug, and its absence is what you would check for first
		if (maxButton != null) {
			maxButton.active = craftQuantity < maxCraftable && canCraft;
		}
		// The coarse pair follows its own direction, not its step size: at one short of the
		// maximum ++ still gets you there, because setQuantity clamps rather than refuses.
		if (coarseMinusButton != null) {
			coarseMinusButton.active = craftQuantity > 1;
		}
		if (coarsePlusButton != null) {
			coarsePlusButton.active = craftQuantity < maxCraftable && canCraft;
		}
	}

	private void calculateCraftability() {
		if (minecraft == null) return;

		ContextMap contextParams = SlotDisplayContext.fromLevel(minecraft.level);

		if (isBrewingRecipe) {
			// Asked of the real stacks. The smelting check below would answer this one wrong in
			// the flattering direction: it counts by item, and every potion is the same item, so
			// holding any potion at all would read as holding the one this brew starts from.
			BrewingRecipeEntry brew = RecipeCache.getBrewing(recipe.id());
			canCraft = brew.inputs().stream().anyMatch(this::holdsBrewingStack)
				&& brew.reagents().stream().anyMatch(this::holdsBrewingStack);
			craftingPlan = null;
		} else if (isFurnaceRecipe) {
			canCraft = hasSmeltingIngredient(contextParams);
			craftingPlan = null;
		} else if (lookupOnly) {
			canCraft = false;
			craftingPlan = null;
		} else {
			// A station has no grid of the player's own to plan through, so it takes the same
			// route a special recipe does: ask the server to lay it out and let the player take
			// the result off the bench, which is what a book does at a crafting table.
			craftingPlan = com.smartrecipe.crafting.CraftPacketSender.atStation(minecraft)
				? null
				: RecipeTreeCalculator.calculatePlan(minecraft, recipe.id());
			serverPlacedRecipe = craftingPlan == null;
			// Offered rather than promised: whether the special recipe can actually be filled is
			// the server's to judge, the same as it is from the vanilla book.
			canCraft = serverPlacedRecipe || craftingPlan.canCraft();
			slotsShort = craftingPlan == null ? 0 : shortfall(craftingPlan);
		}
	}

	private boolean hasSmeltingIngredient(ContextMap contextParams) {
		RecipeDisplay display = recipe.display();
		if (!(display instanceof FurnaceRecipeDisplay furnaceDisplay)) {
			return false;
		}

		List<ItemStack> possibleIngredients = furnaceDisplay.ingredient().resolveForStacks(contextParams);
		for (ItemStack stack : possibleIngredients) {
			if (!stack.isEmpty() && playerInventory.getOrDefault(stack.getItem(), 0) > 0) {
				return true;
			}
		}
		return false;
	}

	/**
	 * How many slots short of running this plan the player is.
	 *
	 * <p>Worth saying out loud because running out of room does not fail politely. A sub-craft's
	 * output is taken out of the grid by a shift-click, and a shift-click into a full inventory
	 * moves nothing - so the intermediate sits in the grid until the next step lays its own recipe
	 * over the top of it, and what was crafted is gone. Being told beforehand costs nothing; the
	 * alternative is materials disappearing with no message at all.
	 */
	private int shortfall(CraftingPlan plan) {
		if (minecraft == null || minecraft.player == null) return 0;

		int needed = RecipeTreeCalculator.slotsNeededFor(plan);
		int free = RecipeTreeCalculator.freeInventorySlots(minecraft.player);
		return Math.max(0, needed - free);
	}

	private void calculateMaxCraftable() {
		// A special recipe has no ingredient list to count, so there is no honest number here
		// beyond one; the server places what it can.
		if (!canCraft || serverPlacedRecipe || minecraft == null) {
			maxCraftable = 1;
			return;
		}

		// Use RecipeTreeCalculator to calculate max craftable with sub-crafting support
		maxCraftable = RecipeTreeCalculator.calculateMaxCraftable(minecraft, recipe.id());
		if (SmartRecipeBookMod.LOGGER.isDebugEnabled()) {
			SmartRecipeBookMod.LOGGER.debug("Max craftable for {}: {}", resultStack.getHoverName().getString(), maxCraftable);
		}

		// A number chosen against the old maximum has to be brought back inside the new one.
		// Only adjustQuantity clamped, so a quantity that was legal when it was picked survived
		// a recount that made it illegal - the label went on promising it and the crafting went
		// on trying for it.
		craftQuantity = Math.max(1, Math.min(maxCraftable, craftQuantity));
	}

	private void showChoice(int index) {
		if (minecraft == null) return;
		minecraft.gui.setScreen(new RecipePreviewScreen(parent, choices, index, gridSizeAsked));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context) {
		int mouseX = context.mouseX();
		int mouseY = context.mouseY();
		float delta = context.partialTicks();
		context.fill(0, 0, this.width, this.height, 0xC0101010);

		int panelX = (this.width - PANEL_WIDTH) / 2;
		int panelY = (this.height - PANEL_HEIGHT) / 2;

		context.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, 0xFF2A2A2A);

		int borderColor = canCraft ? 0xFF44AA44 : 0xFF666666;
		context.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + 2, borderColor);
		context.fill(panelX, panelY + PANEL_HEIGHT - 2, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, borderColor);
		context.fill(panelX, panelY, panelX + 2, panelY + PANEL_HEIGHT, borderColor);
		context.fill(panelX + PANEL_WIDTH - 2, panelY, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, borderColor);

		Component title = choices.size() > 1
			? Component.empty().append(resultStack.getHoverName())
				.append(Component.literal("  (" + (choice + 1) + " of " + choices.size() + ")")
					.withStyle(ChatFormatting.GRAY))
			: resultStack.getHoverName();
		context.centeredText(
			this.font,
			title,
			panelX + PANEL_WIDTH / 2,
			panelY + 8,
			0xFFFFFFFF
		);

		drawCraftingGrid(context, panelX, panelY + 25, mouseX, mouseY);
		syncSlotButtons();
		boolean keys = minecraft != null && minecraft.getLastInputType().isKeyboard();
		if (keys && getFocused() instanceof SlotButton focused && focused.info != null) {
			hoveredSlot = focused.info;
		}

		if (lookupOnly && !isBrewingRecipe) {
			drawStationLine(context, panelX, panelY + PANEL_HEIGHT - 48);
		}

		if (!lookupOnly) {
			String quantityText = "Quantity: " + itemsFor(craftQuantity);
			if (maxCraftable > 1) {
				quantityText += " / " + itemsFor(maxCraftable);
			}
			int quantityColor = canCraft ? 0xFF44FF44 : 0xFFFF4444;

			context.centeredText(
				this.font,
				Component.literal(quantityText),
				panelX + PANEL_WIDTH / 2,
				panelY + 105,
				quantityColor
			);

			if (slotsShort > 0) {
				context.centeredText(
					this.font,
					Component.literal(slotsShort == 1
						? "⚠ Need 1 more inventory slot"
						: "⚠ Need " + slotsShort + " more inventory slots"),
					panelX + PANEL_WIDTH / 2,
					panelY + 117,
					0xFFFFAA00
				);
			}
		}

		super.extractRenderState(context);

		if (showingConfirmation) {
			drawConfirmation(context);
		}

		// Draw tooltip for hovered item (must be last to render on top)
		if (hoveredSlot != null && !hoveredSlot.stack.isEmpty()) {
			List<Component> tooltip = new ArrayList<>();
			tooltip.add(hoveredSlot.stack.getHoverName());

			// Show count in inventory
			int have = playerInventory.getOrDefault(hoveredSlot.stack.getItem(), 0);
			if (have > 0) {
				tooltip.add(Component.literal("In inventory: " + have).withStyle(ChatFormatting.GRAY));
			} else {
				tooltip.add(Component.literal("Not in inventory").withStyle(ChatFormatting.RED));
			}

			if (hoveredSlot.recipe != null) {
				if (isFurnaceRecipe) {
					tooltip.add(Component.translatableWithFallback("smart-recipe-book.hint.smelt", "[Click to see how to smelt this]").withStyle(ChatFormatting.AQUA));
				} else {
					tooltip.add(Component.translatableWithFallback("smart-recipe-book.hint.recipe", "[Click to view recipe]").withStyle(ChatFormatting.AQUA));
				}
			}
			tooltip.add(Component.translatableWithFallback("smart-recipe-book.hint.uses", "[Right-click or U for its uses]").withStyle(ChatFormatting.AQUA));

			boolean keyboardTip = minecraft != null && minecraft.getLastInputType().isKeyboard()
				&& getFocused() instanceof SlotButton;
			context.setComponentTooltipForNextFrame(this.font, tooltip,
				keyboardTip ? hoveredSlot.x + SLOT_SIZE : mouseX, keyboardTip ? hoveredSlot.y : mouseY);
		}
	}

	/** Enough for the widest layout: a furnace's twelve visible sources and its result. */
	private static final int SLOT_BUTTONS = 13;
	private final List<SlotButton> slotButtons = new ArrayList<>();

	private static net.minecraft.client.gui.components.Button.CreateNarration spoken(String words) {
		return name -> Component.translatable("gui.narrate.button", Component.literal(words));
	}

	/**
	 * Lays a focusable button over each slot drawn this frame, ingredients first, then the result.
	 *
	 * <p>The slots are painted, and their places are only known once the grid is drawn, so the
	 * buttons follow the drawing rather than lead it. A button with nothing under it is hidden,
	 * which takes it out of Tab and the arrows as well as out of sight.
	 */
	private void syncSlotButtons() {
		List<SlotInfo> drawn = new ArrayList<>(ingredientSlots);
		if (resultSlot != null) drawn.add(resultSlot);
		for (int i = 0; i < slotButtons.size(); i++) {
			SlotButton button = slotButtons.get(i);
			SlotInfo info = i < drawn.size() ? drawn.get(i) : null;
			button.info = info;
			button.setVisible(info != null);
			if (info != null) {
				button.setX(info.x);
				button.setY(info.y);
			}
		}
	}

	/** Which visible furnace row a focused source sits in, or -1 when the focus is not on one. */
	private int focusedFurnaceRow() {
		if (!isFurnaceRecipe || isBrewingRecipe || !(getFocused() instanceof SlotButton focused)) return -1;
		int index = slotButtons.indexOf(focused);
		return index >= 0 && index < ingredientSlots.size() ? index / 4 : -1;
	}

	/**
	 * A slot, as something the keyboard can land on and the narrator can read. Enter opens the
	 * recipe that makes it, as a click does; U opens its uses, as a right-click does.
	 */
	private final class SlotButton extends net.minecraft.client.gui.components.AbstractButton {
		SlotInfo info;

		SlotButton() {
			super(0, 0, SLOT_SIZE, SLOT_SIZE, Component.empty());
			this.visible = false;
		}

		@Override
		public void onPress(net.minecraft.client.input.InputWithModifiers input) {
			if (info != null && info.recipe != null && minecraft != null) {
				minecraft.gui.setScreen(new RecipePreviewScreen(RecipePreviewScreen.this, info.recipe, craftingGridSize));
			}
		}

		/** Silent on a slot with nowhere to go: a click that sounds like it did something, and did not, is a lie. */
		@Override
		public void playDownSound(net.minecraft.client.sounds.SoundManager sounds) {
			if (info != null && info.recipe != null) super.playDownSound(sounds);
		}

		/** The slot is drawn by the screen; this only marks keyboard focus, which the screen cannot see. */
		@Override
		protected void extractContents(GuiGraphicsExtractor context) {
			if (!isFocused() || minecraft == null || !minecraft.getLastInputType().isKeyboard()) return;
			int x = getX() - 1, y = getY() - 1, w = SLOT_SIZE + 2;
			context.fill(x, y, x + w, y + 1, 0xFFFFFFFF);
			context.fill(x, y + w - 1, x + w, y + w, 0xFFFFFFFF);
			context.fill(x, y, x + 1, y + w, 0xFFFFFFFF);
			context.fill(x + w - 1, y, x + w, y + w, 0xFFFFFFFF);
		}

		@Override
		protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {
			if (info == null || info.stack.isEmpty()) return;
			String name = info.stack.getHoverName().getString();
			output.add(net.minecraft.client.gui.narration.NarratedElementType.TITLE, Component.literal(
				info == resultSlot ? "Makes " + info.stack.getCount() + " " + name : name));
			int have = playerInventory.getOrDefault(info.stack.getItem(), 0);
			String status = have > 0 ? "You have " + have : "Not in inventory";
			if (have == 0 && info != resultSlot) status += info.recipe != null ? ", but you can make it" : ", and nothing makes it";
			output.add(net.minecraft.client.gui.narration.NarratedElementType.HINT, Component.literal(status));
			output.add(net.minecraft.client.gui.narration.NarratedElementType.USAGE, Component.literal(info.recipe != null
				? "Press Enter for its recipe, or U for its uses" : "Press U for its uses"));
		}
	}

	private void drawCraftingGrid(GuiGraphicsExtractor context, int panelX, int startY, int mouseX, int mouseY) {
		if (minecraft == null || minecraft.level == null) return;

		ingredientSlots.clear();
		resultSlot = null;
		hoveredSlot = null;

		ContextMap contextParams = SlotDisplayContext.fromLevel(minecraft.level);
		RecipeDisplay display = recipe.display();

		// Brewing before furnace, because a brewing entry carries a furnace display: the two are
		// the same shape and the book's list rides that. Only here does the difference matter -
		// the furnace draw shows the ingredient and drops the second slot as fuel, and in a brew
		// that second slot is the reagent, which is the entire question being asked.
		BrewingRecipeEntry brewing = RecipeCache.getBrewing(recipe.id());
		if (brewing != null) {
			drawBrewingRecipe(context, panelX, startY, mouseX, mouseY, brewing);
			return;
		}

		// Handle furnace recipes separately
		if (display instanceof FurnaceRecipeDisplay furnaceDisplay) {
			drawFurnaceRecipe(context, panelX, startY, mouseX, mouseY, furnaceDisplay, contextParams);
			return;
		}

		if (display instanceof StonecutterRecipeDisplay || display instanceof SmithingRecipeDisplay) {
			drawInputRow(context, panelX, startY + 10, mouseX, mouseY, RecipeCache.inputsOf(display), contextParams);
			return;
		}

		int gridWidth, gridHeight;
		List<SlotDisplay> displaySlots;

		if (display instanceof ShapedCraftingRecipeDisplay shaped) {
			gridWidth = shaped.width();
			gridHeight = shaped.height();
			displaySlots = shaped.ingredients();
		} else if (display instanceof ShapelessCraftingRecipeDisplay shapeless) {
			displaySlots = shapeless.ingredients();
			// Arrange shapeless in a compact grid
			int count = displaySlots.size();
			gridWidth = Math.min(count, 3);
			gridHeight = (count + 2) / 3;
		} else {
			return;
		}

		int gridPixelWidth = gridWidth * GRID_SLOT_SIZE;
		int totalWidth = gridPixelWidth + 30 + GRID_SLOT_SIZE; // grid + arrow + result
		int gridX = panelX + (PANEL_WIDTH - totalWidth) / 2;
		int gridY = startY;

		for (int i = 0; i < displaySlots.size(); i++) {
			int col, row;
			if (display instanceof ShapedCraftingRecipeDisplay) {
				col = i % gridWidth;
				row = i / gridWidth;
			} else {
				col = i % 3;
				row = i / 3;
			}

			int slotX = gridX + col * GRID_SLOT_SIZE;
			int slotY = gridY + row * GRID_SLOT_SIZE;

			context.fill(slotX, slotY, slotX + SLOT_SIZE, slotY + SLOT_SIZE, 0xFF3A3A3A);

			// Draw ingredient
			SlotDisplay slot = displaySlots.get(i);
			List<ItemStack> possible = RecipeCache.resolve(slot, contextParams);
			if (!possible.isEmpty()) {
				ItemStack ingredientStack = null;
				for (ItemStack stack : possible) {
					if (!stack.isEmpty()) {
						ingredientStack = stack;
						break;
					}
				}

				if (ingredientStack != null) {
					// Track this slot
					SlotInfo slotInfo = new SlotInfo(slotX, slotY, ingredientStack);

					// Find recipe for this item that fits current grid
					RecipeDisplayEntry itemRecipe = findRecipeForItem(ingredientStack.getItem(), contextParams);
					if (itemRecipe != null && fitsInGrid(itemRecipe)) {
						slotInfo.recipe = itemRecipe;
					}
					ingredientSlots.add(slotInfo);

					boolean hovered = mouseX >= slotX && mouseX < slotX + SLOT_SIZE &&
									  mouseY >= slotY && mouseY < slotY + SLOT_SIZE;
					if (hovered) {
						hoveredSlot = slotInfo;
					}

					// Check if player has this ingredient
					int have = playerInventory.getOrDefault(ingredientStack.getItem(), 0);
					boolean hasIngredient = have > 0;

					context.item(ingredientStack, slotX + 1, slotY + 1);

					// Draw overlay based on status
					if (!hasIngredient) {
						if (slotInfo.recipe != null) {
							// Can be crafted - yellow overlay (25% opacity)
							context.fill(slotX, slotY, slotX + SLOT_SIZE, slotY + SLOT_SIZE, 0x40FFAA00);
						} else {
							// Missing and no recipe - red overlay (25% opacity)
							context.fill(slotX, slotY, slotX + SLOT_SIZE, slotY + SLOT_SIZE, 0x40FF4444);
						}
					}
				}
			}
		}

		int arrowX = gridX + gridPixelWidth + 5;
		int arrowY = gridY + (gridHeight * GRID_SLOT_SIZE) / 2 - 4;
		context.text(this.font, Component.literal("→"), arrowX, arrowY, 0xFFFFFFFF);

		int resultX = arrowX + 20;
		int resultY = gridY + (gridHeight * GRID_SLOT_SIZE) / 2 - SLOT_SIZE / 2;

		resultSlot = new SlotInfo(resultX, resultY, resultStack);

		boolean resultHovered = mouseX >= resultX && mouseX < resultX + SLOT_SIZE &&
								mouseY >= resultY && mouseY < resultY + SLOT_SIZE;
		if (resultHovered) {
			hoveredSlot = resultSlot;
		}

		context.fill(resultX - 2, resultY - 2, resultX + SLOT_SIZE + 2, resultY + SLOT_SIZE + 2, 0xFF4A4A4A);
		context.fill(resultX, resultY, resultX + SLOT_SIZE, resultY + SLOT_SIZE, 0xFF3A3A3A);

		context.item(resultStack, resultX + 1, resultY + 1);
		if (resultStack.getCount() > 1) {
			context.itemDecorations(this.font, resultStack, resultX + 1, resultY + 1);
		}
	}

	/**
	 * A stonecutter's or smithing table's recipe: its inputs side by side, then what comes out.
	 * Each input shows its first option; the stonecutter and the smithing table take one item per
	 * slot, so a row reads the way the station's own screen does.
	 */
	private void drawInputRow(GuiGraphicsExtractor context, int panelX, int y, int mouseX, int mouseY,
							  List<SlotDisplay> inputs, ContextMap contextParams) {
		List<ItemStack> shown = new ArrayList<>();
		for (SlotDisplay slot : inputs) {
			ItemStack first = ItemStack.EMPTY;
			for (ItemStack option : RecipeCache.resolve(slot, contextParams)) {
				if (!option.isEmpty()) { first = option; break; }
			}
			if (!first.isEmpty()) shown.add(first);
		}

		int totalWidth = shown.size() * (SLOT_SIZE + 2) + 20 + SLOT_SIZE;
		int x = panelX + (PANEL_WIDTH - totalWidth) / 2;
		for (ItemStack stack : shown) {
			context.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF3A3A3A);
			context.item(stack, x + 1, y + 1);
			SlotInfo slotInfo = new SlotInfo(x, y, stack);
			ingredientSlots.add(slotInfo);
			if (mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE) {
				hoveredSlot = slotInfo;
			}
			if (playerInventory.getOrDefault(stack.getItem(), 0) == 0) {
				context.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0x40FF4444);
			}
			x += SLOT_SIZE + 2;
		}

		context.text(this.font, Component.literal("→"), x + 4, y + 5, 0xFFFFFFFF);
		x += 20;
		context.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF3A3A3A);
		context.item(resultStack, x + 1, y + 1);
		if (resultStack.getCount() > 1) context.itemDecorations(this.font, resultStack, x + 1, y + 1);
		resultSlot = new SlotInfo(x, y, resultStack);
		if (mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE) {
			hoveredSlot = resultSlot;
		}
	}

	/** "Made at" and the station's own block, so a recipe from somewhere else says where to go. */
	private void drawStationLine(GuiGraphicsExtractor context, int panelX, int y) {
		if (minecraft == null || minecraft.level == null) return;
		ContextMap contextParams = SlotDisplayContext.fromLevel(minecraft.level);
		Component name = CraftHere.stationName(recipe, contextParams);
		if (name.getString().isEmpty()) return;
		ItemStack icon = CraftHere.station(recipe, contextParams);

		Component label = Component.translatableWithFallback("smart-recipe-book.made_at", "Made at %s", name);
		int textW = this.font.width(label);
		int iconW = icon.isEmpty() ? 0 : 18;
		int x = panelX + (PANEL_WIDTH - textW - iconW) / 2;
		if (!icon.isEmpty()) context.item(icon, x, y - 4);
		context.text(this.font, label, x + iconW, y, 0xFFBEBEC4);
	}

	/** Slots drawn per ingredient row; vanilla brewing never needs more than the first. */
	private static final int BREWING_OPTIONS_SHOWN = 4;

	/**
	 * Draw a brew: the bottle it starts from, the reagent that changes it, and what comes out.
	 *
	 * <p>Both inputs are drawn as rows because an ingredient is a set - no vanilla brewing recipe
	 * has more than one option in either slot, but a data pack's may - and a row of one is just a
	 * slot, so the simple case costs nothing to keep the general one honest.
	 */
	private void drawBrewingRecipe(GuiGraphicsExtractor context, int panelX, int startY,
								   int mouseX, int mouseY, BrewingRecipeEntry brewing) {
		List<ItemStack> inputs = brewing.inputs();
		List<ItemStack> reagents = brewing.reagents();
		if (inputs.isEmpty() || reagents.isEmpty()) return;

		int inputCols = Math.min(inputs.size(), BREWING_OPTIONS_SHOWN);
		int reagentCols = Math.min(reagents.size(), BREWING_OPTIONS_SHOWN);
		int inputWidth = inputCols * (SLOT_SIZE + 2);
		int reagentWidth = reagentCols * (SLOT_SIZE + 2);

		int totalWidth = inputWidth + 14 + reagentWidth + 20 + SLOT_SIZE;
		int x = panelX + (PANEL_WIDTH - totalWidth) / 2;
		int y = startY + 10;
		int centerY = y + SLOT_SIZE / 2;

		x = drawBrewingRow(context, inputs, inputCols, x, y, mouseX, mouseY);

		context.text(this.font, Component.literal("+"), x + 4, centerY - 4, 0xFFFFFFFF);
		x += 14;

		x = drawBrewingRow(context, reagents, reagentCols, x, y, mouseX, mouseY);

		context.text(this.font, Component.literal("→"), x + 6, centerY - 4, 0xFFFFFFFF);
		x += 20;

		context.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF3A3A3A);
		context.item(brewing.output(), x + 1, y + 1);
		resultSlot = new SlotInfo(x, y, brewing.output());
		if (mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE) {
			hoveredSlot = resultSlot;
		}

		context.centeredText(this.font, Component.literal("Brewing stand"),
			panelX + PANEL_WIDTH / 2, y + SLOT_SIZE + 8, 0xFF999999);
	}

	/** One row of interchangeable stacks; returns the x just past it. */
	private int drawBrewingRow(GuiGraphicsExtractor context, List<ItemStack> options, int columns,
							   int x, int y, int mouseX, int mouseY) {
		for (int i = 0; i < columns; i++) {
			ItemStack stack = options.get(i);
			int slotX = x + i * (SLOT_SIZE + 2);

			context.fill(slotX, y, slotX + SLOT_SIZE, y + SLOT_SIZE, 0xFF3A3A3A);
			context.item(stack, slotX + 1, y + 1);

			SlotInfo slotInfo = new SlotInfo(slotX, y, stack);
			// Click-through to whatever brews this one, so a chain reads backwards a step at a
			// time: strength to awkward to water bottle.
			slotInfo.recipe = RecipeCache.findBrewingRecipeFor(stack);
			ingredientSlots.add(slotInfo);

			if (mouseX >= slotX && mouseX < slotX + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE) {
				hoveredSlot = slotInfo;
			}

			// Held is asked of the real stacks: the item-keyed inventory map counts every potion
			// as the same potion, and which one you are holding is the whole of the question.
			if (!holdsBrewingStack(stack)) {
				context.fill(slotX, y, slotX + SLOT_SIZE, y + SLOT_SIZE,
					slotInfo.recipe != null ? 0x40FFAA00 : 0x40FF4444);
			}
		}
		return x + columns * (SLOT_SIZE + 2);
	}

	private boolean holdsBrewingStack(ItemStack wanted) {
		if (minecraft == null || minecraft.player == null) return false;
		for (int slot = 0; slot < 36; slot++) {
			if (ItemStack.isSameItemSameComponents(minecraft.player.getInventory().getItem(slot), wanted)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Draw furnace recipe showing all possible ingredients → result
	 * Collects ingredients from ALL furnace recipes that produce this result
	 */
	private void drawFurnaceRecipe(GuiGraphicsExtractor context, int panelX, int startY, int mouseX, int mouseY,
								   FurnaceRecipeDisplay furnaceDisplay, ContextMap contextParams) {
		// Find ALL furnace recipes that produce this result and collect their ingredients
		List<ItemStack> allIngredients = new ArrayList<>();
		Set<Item> seenItems = new HashSet<>();

		List<RecipeDisplayEntry> allFurnaceRecipes = RecipeCache.findAllFurnaceRecipesForItem(
			resultStack.getItem(), minecraft.level);

		for (RecipeDisplayEntry entry : allFurnaceRecipes) {
			if (entry.display() instanceof FurnaceRecipeDisplay fd) {
				for (ItemStack stack : RecipeCache.resolve(fd.ingredient(), contextParams)) {
					if (!stack.isEmpty() && !seenItems.contains(stack.getItem())) {
						seenItems.add(stack.getItem());
						allIngredients.add(stack);
					}
				}
			}
		}

		// Fallback to current recipe's ingredients if no recipes found
		if (allIngredients.isEmpty()) {
			for (ItemStack stack : RecipeCache.resolve(furnaceDisplay.ingredient(), contextParams)) {
				if (!stack.isEmpty() && !seenItems.contains(stack.getItem())) {
					seenItems.add(stack.getItem());
					allIngredients.add(stack);
				}
			}
		}

		if (allIngredients.isEmpty()) return;

		int ingredientCount = allIngredients.size();
		int ingredientsPerRow = 4; // Always 4 per row for consistency
		totalIngredientRows = (ingredientCount + ingredientsPerRow - 1) / ingredientsPerRow;

		int maxScrollOffset = Math.max(0, totalIngredientRows - maxVisibleIngredientRows);
		ingredientScrollOffset = Math.max(0, Math.min(ingredientScrollOffset, maxScrollOffset));

		// Layout dimensions (only show visible rows)
		int visibleRows = Math.min(totalIngredientRows, maxVisibleIngredientRows);
		int ingredientGridWidth = ingredientsPerRow * (SLOT_SIZE + 2);
		int ingredientGridHeight = visibleRows * (SLOT_SIZE + 2);

		int totalWidth = ingredientGridWidth + 25 + 20 + 25 + SLOT_SIZE; // ingredients + arrow + fire + arrow + result
		int startX = panelX + (PANEL_WIDTH - totalWidth) / 2;
		int baseY = startY + 10;

		// Draw scroll indicators if needed
		boolean canScrollUp = ingredientScrollOffset > 0;
		boolean canScrollDown = ingredientScrollOffset < maxScrollOffset;

		if (canScrollUp) {
			context.centeredText(this.font, Component.translatableWithFallback("smart-recipe-book.hint.scroll_up", "▲ scroll"),
				startX + ingredientGridWidth / 2, baseY - 12, 0xFFAAAA00);
		}
		if (canScrollDown) {
			context.centeredText(this.font, Component.translatableWithFallback("smart-recipe-book.hint.scroll_down", "▼ scroll"),
				startX + ingredientGridWidth / 2, baseY + ingredientGridHeight + 2, 0xFFAAAA00);
		}

		boolean hasAnyIngredient = false;
		int startIndex = ingredientScrollOffset * ingredientsPerRow;
		int endIndex = Math.min(allIngredients.size(), startIndex + (maxVisibleIngredientRows * ingredientsPerRow));

		for (int i = startIndex; i < endIndex; i++) {
			int visibleIndex = i - startIndex;
			int row = visibleIndex / ingredientsPerRow;
			int col = visibleIndex % ingredientsPerRow;

			int slotX = startX + col * (SLOT_SIZE + 2);
			int slotY = baseY + row * (SLOT_SIZE + 2);

			ItemStack ingredientStack = allIngredients.get(i);

			context.fill(slotX, slotY, slotX + SLOT_SIZE, slotY + SLOT_SIZE, 0xFF3A3A3A);

			// Track this slot
			SlotInfo slotInfo = new SlotInfo(slotX, slotY, ingredientStack);

			// Find FURNACE recipe for ingredient (to enable click navigation to other smelting recipes)
			RecipeDisplayEntry itemRecipe = findFurnaceRecipeForItem(ingredientStack.getItem(), contextParams);
			if (itemRecipe != null) {
				slotInfo.recipe = itemRecipe;
			}
			ingredientSlots.add(slotInfo);

			// Check if hovering
			boolean hovered = mouseX >= slotX && mouseX < slotX + SLOT_SIZE &&
							  mouseY >= slotY && mouseY < slotY + SLOT_SIZE;
			if (hovered) {
				hoveredSlot = slotInfo;
			}

			// Check if player has ingredient
			int have = playerInventory.getOrDefault(ingredientStack.getItem(), 0);
			boolean hasIngredient = have > 0;
			if (hasIngredient) hasAnyIngredient = true;

			context.item(ingredientStack, slotX + 1, slotY + 1);

			// Draw overlay based on status
			if (!hasIngredient) {
				if (slotInfo.recipe != null) {
					// Can be smelted from something - yellow overlay
					context.fill(slotX, slotY, slotX + SLOT_SIZE, slotY + SLOT_SIZE, 0x40FFAA00);
				} else {
					// Missing and no furnace recipe - red overlay
					context.fill(slotX, slotY, slotX + SLOT_SIZE, slotY + SLOT_SIZE, 0x40FF4444);
				}
			}
		}

		// Also check items not currently visible for "hasAnyIngredient" status
		for (ItemStack stack : allIngredients) {
			if (playerInventory.getOrDefault(stack.getItem(), 0) > 0) {
				hasAnyIngredient = true;
				break;
			}
		}

		int ingredientCenterY = baseY + ingredientGridHeight / 2;

		int arrow1X = startX + ingredientGridWidth + 5;
		context.text(this.font, Component.literal("→"), arrow1X, ingredientCenterY - 4, 0xFFFFFFFF);

		int fireX = arrow1X + 18;
		context.text(this.font, Component.literal("*"), fireX, ingredientCenterY - 4, 0xFFFFAA00);

		int arrow2X = fireX + 18;
		context.text(this.font, Component.literal("→"), arrow2X, ingredientCenterY - 4, 0xFFFFFFFF);

		int resultX = arrow2X + 18;
		int resultY = ingredientCenterY - SLOT_SIZE / 2;

		resultSlot = new SlotInfo(resultX, resultY, resultStack);

		boolean resultHovered = mouseX >= resultX && mouseX < resultX + SLOT_SIZE &&
								mouseY >= resultY && mouseY < resultY + SLOT_SIZE;
		if (resultHovered) {
			hoveredSlot = resultSlot;
		}

		context.fill(resultX - 2, resultY - 2, resultX + SLOT_SIZE + 2, resultY + SLOT_SIZE + 2, 0xFF4A4A4A);
		context.fill(resultX, resultY, resultX + SLOT_SIZE, resultY + SLOT_SIZE, 0xFF3A3A3A);

		context.item(resultStack, resultX + 1, resultY + 1);
		if (resultStack.getCount() > 1) {
			context.itemDecorations(this.font, resultStack, resultX + 1, resultY + 1);
		}

		int statusY = baseY + ingredientGridHeight + (canScrollDown ? 14 : 2);
		String countText = "(" + allIngredients.size() + " sources)";
		context.centeredText(this.font, Component.literal(countText),
			panelX + PANEL_WIDTH / 2, statusY, 0xFF888888);

		String statusText;
		int statusColor;
		if (hasAnyIngredient) {
			statusText = "✓ Have ingredient";
			statusColor = 0xFF44FF44;
		} else {
			statusText = "✗ Missing ingredients";
			statusColor = 0xFFFF4444;
		}
		context.centeredText(this.font, Component.literal(statusText),
			panelX + PANEL_WIDTH / 2, statusY + 12, statusColor);
	}

	/**
	 * Find a furnace recipe that produces the given item
	 */
	private RecipeDisplayEntry findFurnaceRecipeForItem(Item item, ContextMap contextParams) {
		if (minecraft == null || minecraft.level == null) return null;

		return RecipeCache.findFurnaceRecipeForItem(item, minecraft.level);
	}

	/**
	 * Find a crafting recipe that produces the given item
	 */
	private RecipeDisplayEntry findRecipeForItem(Item item, ContextMap contextParams) {
		if (minecraft == null || minecraft.level == null) return null;

		return RecipeCache.findCraftingRecipeForItem(item, minecraft.level);
	}

	/**
	 * Check if a recipe fits in the current crafting grid
	 */
	private boolean fitsInGrid(RecipeDisplayEntry entry) {
		RecipeDisplay display = entry.display();

		if (display instanceof ShapedCraftingRecipeDisplay shaped) {
			return shaped.width() <= craftingGridSize && shaped.height() <= craftingGridSize;
		} else if (display instanceof ShapelessCraftingRecipeDisplay shapeless) {
			return shapeless.ingredients().size() <= craftingGridSize * craftingGridSize;
		}
		return false;
	}

	private void drawConfirmation(GuiGraphicsExtractor context) {
		float alpha = Math.min(1.0f, confirmationTicks / 10.0f);
		if (confirmationTicks > CONFIRMATION_DURATION - 10) {
			alpha = (CONFIRMATION_DURATION - confirmationTicks) / 10.0f;
		}

		int alphaInt = (int)(alpha * 200);

		int color = (alphaInt << 24) | 0x44AA44;
		context.fill(0, 0, this.width, this.height, color);

		if (alpha > 0.3f) {
			int textAlpha = (int)(alpha * 255);
			context.centeredText(
				this.font,
				Component.literal("✓ Crafted " + itemsFor(craftQuantity) + "x " + resultStack.getHoverName().getString()),
				this.width / 2,
				this.height / 2,
				(textAlpha << 24) | 0xFFFFFF
			);
		}
	}

	@Override
	public void tick() {
		super.tick();

		if (showingConfirmation) {
			confirmationTicks++;
			if (confirmationTicks >= CONFIRMATION_DURATION) {
				showingConfirmation = false;
				onClose();
			}
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (isFurnaceRecipe && totalIngredientRows > maxVisibleIngredientRows) {
			// Scroll ingredients list
			int maxScrollOffset = totalIngredientRows - maxVisibleIngredientRows;
			if (verticalAmount > 0) {
				// Scroll up
				ingredientScrollOffset = Math.max(0, ingredientScrollOffset - 1);
			} else if (verticalAmount < 0) {
				// Scroll down
				ingredientScrollOffset = Math.min(maxScrollOffset, ingredientScrollOffset + 1);
			}
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	private void craftRecipe() {
		if (lookupOnly || !canCraft || minecraft == null) return;

		if (serverPlacedRecipe) {
			// Never craftAll. There is no ingredient list to count here, so the screen offers a
			// maximum of one and this is the one craft it offered - handing the server a boolean
			// derived from the quantity turned "give me two" into "give me as many as you can",
			// which is how asking for a small number produced a stack.
			CraftPacketSender.sendCraftRequest(recipe.id(), false);
			RepeatRecipe.remember(recipe.id(), minecraft.player.containerMenu.containerId);
			showingConfirmation = true;
			confirmationTicks = CONFIRMATION_DURATION;
			return;
		}

		if (craftingPlan == null) return;

		SmartRecipeBookMod.LOGGER.debug("Crafting {}x {} from preview", craftQuantity, resultStack.getHoverName().getString());

		AutoCraftExecutor.execute(minecraft, craftingPlan, craftQuantity);
		RepeatRecipe.remember(craftingPlan.getTargetRecipe(), minecraft.player.containerMenu.containerId);

		showingConfirmation = true;
		confirmationTicks = 0;

		craftButton.active = false;
		cancelButton.active = false;
		if (plusButton != null) plusButton.active = false;
		if (minusButton != null) minusButton.active = false;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent click, boolean consumed) {
		if (showingConfirmation) return true; // Block input during confirmation

		if (super.mouseClicked(click, consumed)) {
			return true;
		}

		// MouseButtonEvent carries GUI-space coordinates already
		double mouseX = click.x();
		double mouseY = click.y();

		if (click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			if (minusButton != null && isMouseOverButton(minusButton, mouseX, mouseY) && minusButton.active) {
				adjustQuantity(-1);
				return true;
			}
			if (plusButton != null && isMouseOverButton(plusButton, mouseX, mouseY) && plusButton.active) {
				adjustQuantity(1);
				return true;
			}

		}

		if (click.button() == InputConstants.MOUSE_BUTTON_RIGHT && showUses()) {
			return true;
		}

		return false;
	}

	/**
	 * The furnace's sources by keyboard. Page Up and Page Down move a row anywhere; an arrow off the
	 * top or bottom visible row scrolls instead of leaving the grid, so walking down the sources
	 * walks down the whole list and the focus stays on the slot that now holds the next one.
	 */
	private boolean scrollByKey(net.minecraft.client.input.KeyEvent keyInput) {
		if (!isFurnaceRecipe || totalIngredientRows <= maxVisibleIngredientRows) return false;
		int maxOffset = totalIngredientRows - maxVisibleIngredientRows;
		int key = keyInput.key();
		int by = 0;
		if (key == InputConstants.KEY_PAGEDOWN) by = 1;
		else if (key == InputConstants.KEY_PAGEUP) by = -1;
		else {
			int row = focusedFurnaceRow();
			int lastRow = Math.min(maxVisibleIngredientRows, totalIngredientRows) - 1;
			if (key == InputConstants.KEY_DOWN && row == lastRow) by = 1;
			else if (key == InputConstants.KEY_UP && row == 0) by = -1;
		}
		int next = Math.max(0, Math.min(maxOffset, ingredientScrollOffset + by));
		if (by == 0 || next == ingredientScrollOffset) return false;
		ingredientScrollOffset = next;
		return true;
	}

	/** Opens the uses of whatever slot is under the pointer; false when there is none. */
	private boolean showUses() {
		if (hoveredSlot == null || hoveredSlot.stack.isEmpty() || minecraft == null) return false;
		minecraft.gui.setScreen(new UsesScreen(this, hoveredSlot.stack, gridSizeAsked));
		return true;
	}

	private boolean isMouseOverButton(Button button, double mouseX, double mouseY) {
		return mouseX >= button.getX() && mouseX < button.getX() + button.getWidth() &&
			   mouseY >= button.getY() && mouseY < button.getY() + button.getHeight();
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent keyInput) {
		if (showingConfirmation) return true; // Block input during confirmation

		if (keyInput.isEscape()) {
			onClose();
			return true;
		}
		if (UsesKey.matches(keyInput) && showUses()) {
			return true;
		}
		if (scrollByKey(keyInput)) {
			return true;
		}
		return super.keyPressed(keyInput);
	}

	@Override
	public void onClose() {
		// Refresh parent recipe book to re-sort by craft count
		if (parent instanceof SmartRecipeBookScreen recipeBook) {
			recipeBook.refresh();
		}
		this.minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
