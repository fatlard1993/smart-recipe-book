package com.smartrecipe.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.smartrecipe.crafting.CraftHere;
import com.smartrecipe.recipe.RecipeCache;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

/**
 * Everything one item goes into, at every station: the other half of a recipe book.
 *
 * <p>The book answers "what can I make"; this answers "what is this for", which is the question a
 * player holding something new actually has. One tile per thing it makes at one station, so the
 * dozen ways a plank turns into a stair read as one stair; the preview steps through the rest.
 */
public class UsesScreen extends Screen {

	private static final int PER_ROW = 8;
	private static final int ROWS = 5;
	private static final int PER_PAGE = PER_ROW * ROWS;
	private static final int SLOT = 25;
	private static final int GAP = 2;
	private static final int PAD = 10;
	private static final int CONTROL_H = 20;
	private static final int GRID_W = PER_ROW * (SLOT + GAP) - GAP;
	private static final int GRID_H = ROWS * (SLOT + GAP) - GAP;

	private final Screen parent;
	private final ItemStack item;
	private final int gridSize;

	/** One per tile: what it makes, where, and every recipe that does it from this item. */
	private record Use(ItemStack result, Component stationName, boolean here,
					   List<RecipeDisplayEntry> recipes) {}

	private final List<Use> uses = new ArrayList<>();
	private final List<UseTile> tiles = new ArrayList<>();
	private int page = 0;
	private Button prev;
	private Button next;
	private int panelX, panelY, panelW, panelH, gridX, gridY, footerY;

	/**
	 * @param gridSize the crafting grid a recipe opened from here is laid out for: what the book
	 *                 that led here was using, or the open menu's
	 */
	public UsesScreen(Screen parent, ItemStack item, int gridSize) {
		super(Component.translatableWithFallback("smart-recipe-book.uses.title", "Uses of %s", item.getHoverName()));
		this.parent = parent;
		this.item = item.copyWithCount(1);
		this.gridSize = gridSize;
	}

	private void collect() {
		uses.clear();
		if (minecraft == null || minecraft.level == null) return;
		ContextMap contextParams = SlotDisplayContext.fromLevel(minecraft.level);

		// Keyed by what comes out and where, in the order the server lists them
		Map<List<Object>, List<RecipeDisplayEntry>> grouped = new LinkedHashMap<>();
		Map<List<Object>, ItemStack> results = new LinkedHashMap<>();
		for (RecipeDisplayEntry entry : RecipeCache.findUses(item, minecraft.level)) {
			List<ItemStack> made = entry.resultItems(contextParams);
			if (made.isEmpty() || made.get(0).isEmpty()) continue;
			ItemStack result = made.get(0);
			List<Object> key = List.of(result.getItem(),
				java.util.Optional.ofNullable(result.get(DataComponents.POTION_CONTENTS)),
				CraftHere.station(entry, contextParams).getItem(),
				String.valueOf(entry.category()));
			grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(entry);
			results.putIfAbsent(key, result);
		}

		List<Use> here = new ArrayList<>();
		List<Use> elsewhere = new ArrayList<>();
		for (Map.Entry<List<Object>, List<RecipeDisplayEntry>> group : grouped.entrySet()) {
			RecipeDisplayEntry first = group.getValue().get(0);
			boolean craftable = CraftHere.canCraft(minecraft, first);
			Use use = new Use(results.get(group.getKey()), CraftHere.stationName(first, contextParams), craftable, List.copyOf(group.getValue()));
			(craftable ? here : elsewhere).add(use);
		}
		// What can be made right where the player stands comes first: it is one click from done
		uses.addAll(here);
		uses.addAll(elsewhere);
	}

	private void layout() {
		panelW = GRID_W + PAD * 2;
		panelH = PAD + this.font.lineHeight + 8 + GRID_H + 8 + CONTROL_H + PAD;
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;
		gridX = panelX + PAD;
		gridY = panelY + PAD + this.font.lineHeight + 8;
		footerY = gridY + GRID_H + 8;
	}

	@Override
	protected void init() {
		super.init();
		collect();
		layout();

		tiles.clear();
		for (int i = 0; i < PER_PAGE; i++) {
			UseTile tile = new UseTile(i, gridX + (i % PER_ROW) * (SLOT + GAP), gridY + (i / PER_ROW) * (SLOT + GAP));
			tiles.add(tile);
			addRenderableWidget(tile);
		}

		int pagerW = CONTROL_H * 2 + 16 + this.font.width("Page 00 / 00");
		int pagerX = panelX + (panelW - pagerW) / 2;
		prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(-1))
			.createNarration(name -> Component.translatable("gui.narrate.button", Component.literal("Previous page")))
			.bounds(pagerX, footerY, CONTROL_H, CONTROL_H).build());
		next = addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1))
			.createNarration(name -> Component.translatable("gui.narrate.button", Component.literal("Next page")))
			.bounds(pagerX + pagerW - CONTROL_H, footerY, CONTROL_H, CONTROL_H).build());
		addRenderableWidget(Button.builder(Component.literal("X"), b -> onClose())
			.createNarration(name -> Component.translatable("gui.narrate.button", Component.translatable("gui.done")))
			.bounds(panelX + panelW - PAD - CONTROL_H, panelY + PAD - 5, CONTROL_H, CONTROL_H).build());
		page = Math.min(page, pages() - 1);
		updatePager();
	}

	private int pages() {
		return Math.max(1, (uses.size() + PER_PAGE - 1) / PER_PAGE);
	}

	private void turn(int by) {
		page = Math.max(0, Math.min(pages() - 1, page + by));
		updatePager();
	}

	private void updatePager() {
		prev.active = page > 0;
		next.active = page < pages() - 1;
		for (UseTile tile : tiles) tile.setVisible(tile.use() != null);
	}

	private Use useAt(int cell) {
		int index = page * PER_PAGE + cell;
		return index < uses.size() ? uses.get(index) : null;
	}

	private void open(Use use) {
		if (minecraft == null) return;
		minecraft.gui.setScreen(new RecipePreviewScreen(this, use.recipes(), 0, gridSize));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context) {
		context.fill(0, 0, this.width, this.height, 0xC0101010);
		layout();
		context.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xF018181A);
		context.fill(panelX, panelY, panelX + panelW, panelY + 1, 0xFF5A5A60);
		context.fill(panelX, panelY + panelH - 1, panelX + panelW, panelY + panelH, 0xFF3A3A3E);

		super.extractRenderState(context);

		int titleY = panelY + PAD;
		context.item(item, gridX, titleY - 4);
		context.text(this.font, this.title, gridX + 20, titleY, 0xFFFFFFFF, false);

		if (uses.isEmpty()) {
			context.centeredText(this.font,
				Component.translatableWithFallback("smart-recipe-book.uses.none", "Nothing here is made from this"),
				panelX + panelW / 2, gridY + GRID_H / 2 - 4, 0xFF8C8C92);
		} else {
			context.centeredText(this.font, Component.literal("Page " + (page + 1) + " / " + pages()),
				panelX + panelW / 2, footerY + (CONTROL_H - this.font.lineHeight) / 2 + 1, 0xFFBEBEC4);
		}

		UseTile hovered = null;
		for (UseTile tile : tiles) {
			Use use = tile.use();
			if (use == null) continue;
			boolean lit = tile.isHighlighted();
			if (lit) hovered = tile;
			int x = tile.getX(), y = tile.getY();
			int bg = use.here() ? (lit ? 0xFF2F5A34 : 0xFF264A2A) : (lit ? 0xFF3A3A3A : 0xFF262626);
			int edge = use.here() ? (lit ? 0xFF7FD98A : 0xFF5CA867) : (lit ? 0xFFE0E0E0 : 0xFF4A4A4A);
			context.fill(x, y, x + SLOT, y + SLOT, edge);
			context.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, bg);
			context.item(use.result(), x + (SLOT - 16) / 2, y + (SLOT - 16) / 2);
			if (use.result().getCount() > 1) {
				context.itemDecorations(this.font, use.result(), x + (SLOT - 16) / 2, y + (SLOT - 16) / 2);
			}
		}

		if (hovered != null && minecraft != null) {
			Use use = hovered.use();
			List<Component> tooltip = new ArrayList<>();
			tooltip.add(use.result().getHoverName());
			if (!use.stationName().getString().isEmpty()) {
				tooltip.add(Component.translatableWithFallback("smart-recipe-book.made_at", "Made at %s", use.stationName())
					.withStyle(use.here() ? ChatFormatting.GREEN : ChatFormatting.GRAY));
			}
			if (use.recipes().size() > 1) {
				tooltip.add(Component.literal(use.recipes().size() + " recipes").withStyle(ChatFormatting.GRAY));
			}
			boolean keys = minecraft.getLastInputType().isKeyboard();
			context.setComponentTooltipForNextFrame(this.font, tooltip,
				keys ? hovered.getX() + SLOT : context.mouseX(), keys ? hovered.getY() : context.mouseY());
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean consumed) {
		// Right-click a tile for what its result goes into in turn, the way the preview does
		if (click.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			for (UseTile tile : tiles) {
				if (tile.use() != null && tile.isMouseOver(click.x(), click.y())) {
					minecraft.gui.setScreen(new UsesScreen(this, tile.use().result(), gridSize));
					return true;
				}
			}
		}
		return super.mouseClicked(click, consumed);
	}

	@Override
	public boolean keyPressed(KeyEvent keyInput) {
		if (keyInput.isEscape()) {
			onClose();
			return true;
		}
		if (UsesKey.matches(keyInput) && minecraft != null) {
			for (UseTile tile : tiles) {
				if (tile.use() != null && tile.isHighlighted()) {
					minecraft.gui.setScreen(new UsesScreen(this, tile.use().result(), gridSize));
					return true;
				}
			}
		}
		return super.keyPressed(keyInput);
	}

	@Override
	public void onClose() {
		if (minecraft != null) minecraft.gui.setScreen(parent);
	}

	/** An empty list is said as well as shown: a narrator user would otherwise hear only the title. */
	@Override
	public Component getNarrationMessage() {
		if (!uses.isEmpty()) return super.getNarrationMessage();
		return Component.empty().append(super.getNarrationMessage()).append(". ")
			.append(Component.translatableWithFallback("smart-recipe-book.uses.none", "Nothing here is made from this"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** A focusable cell, so Tab, the arrows, Enter and the narrator reach every use. */
	private final class UseTile extends AbstractButton {
		private final int cell;

		UseTile(int cell, int x, int y) {
			super(x, y, SLOT, SLOT, Component.empty());
			this.cell = cell;
			this.visible = false;
		}

		Use use() {
			return useAt(cell);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			Use use = use();
			if (use != null) open(use);
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor context) {}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			Use use = use();
			if (use == null) return;
			output.add(NarratedElementType.TITLE, use.result().getHoverName());
			String where = use.stationName().getString().isEmpty() ? ""
				: Component.translatableWithFallback("smart-recipe-book.made_at", "Made at %s", use.stationName()).getString();
			String hint = (use.here() ? "You can make it here" : where)
				+ (use.recipes().size() > 1 ? ", " + use.recipes().size() + " recipes" : "");
			if (!hint.isEmpty()) output.add(NarratedElementType.HINT, Component.literal(hint));
			output.add(NarratedElementType.USAGE, Component.literal(isFocused()
				? "Press Enter to open the recipe, or U for what it goes into"
				: "Left-click to open the recipe, or right-click for what it goes into"));
		}
	}
}
