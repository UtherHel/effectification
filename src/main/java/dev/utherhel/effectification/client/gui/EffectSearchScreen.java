package dev.utherhel.effectification.client.gui;

//? if >=1.20.5 {
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
//? if fabric {
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
//?}
import net.minecraft.ChatFormatting;
//? if >=1.21.11 {
/*import net.minecraft.util.Util;
*///?} else {
import net.minecraft.Util;
//?}
import net.minecraft.client.Minecraft;
import dev.utherhel.effectification.client.gui.compat.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Searchable picker for a registered effect ID.
 * <p>
 * Always returns to {@code parent} — both on pick and on cancel — instead of
 * clearing the screen stack.
 */
//? if fabric {
@Environment(EnvType.CLIENT)
//?}
class EffectSearchScreen extends CompatScreen {

    private final Screen parent;
    private final Consumer<String> onSelect;
    private final List<String> allEffects = new ArrayList<>();

    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(
        this,
        58,
        40
    );

    private EditBox searchField;
    private ResultList results;
    private Button selectButton;

    EffectSearchScreen(
        Screen parent,
        List<String> effects,
        Consumer<String> onSelect
    ) {
        super(
            Component.translatable("gui.effectification.mappings.effect_search")
        );
        this.parent = parent;
        this.onSelect = onSelect;
        this.allEffects.addAll(effects);
        this.allEffects.sort(Comparator.naturalOrder());
    }

    // ── Init ──────────────────────────────────────────────────────────────

    @Override
    protected void init() {

        searchField = new EditBox(
            font,
            0,
            0,
            220,
            20,
            Component.translatable("gui.effectification.mappings.effect_search")
        );
        searchField.setMaxLength(256);
        searchField.setHint(
            Component.translatable(
                "gui.effectification.mappings.effect_search"
            ).withStyle(ChatFormatting.DARK_GRAY)
        );
        searchField.setResponder(query -> results.filter(query));

        results = layout.addToContents(new ResultList());

        LinearLayout footer = layout.addToFooter(
            LinearLayout.horizontal().spacing(8)
        );
        selectButton = footer.addChild(
            Button.builder(
                Component.translatable("gui.effectification.mappings.select"),
                b -> confirmSelection()
            )
                .width(100)
                .build()
        );
        footer.addChild(
            Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .width(100)
                .build()
        );

        layout.visitWidgets(this::addRenderableWidget);
        // The search field sits in the header area, positioned manually below
        // the title so it never overlaps the heading text.
        addRenderableWidget(searchField);

        refreshPositions();
        results.filter(searchField.getValue());
        setInitialFocus(searchField);

        if (allEffects.isEmpty()) {
            MappingsScreen.requestEffectsIfMissing();
        }
    }

    @Override
    protected void repositionElements() {
        refreshPositions();
    }

    private void refreshPositions() {
        layout.arrangeElements();
        results.updateSize(width, layout);
        searchField.setPosition(width / 2 - 110, 30);
        refreshButtons();
    }

    private void refreshButtons() {
        if (selectButton != null) {
            selectButton.active = results != null &&
            results.getSelected() != null;
        }
    }

    // ── Selection ─────────────────────────────────────────────────────────

    /** A fresh effect list from the server: refilters, keeping what the user typed. */
    void setEffects(List<String> effects) {
        allEffects.clear();
        allEffects.addAll(effects);
        allEffects.sort(Comparator.naturalOrder());
        if (results != null && searchField != null) results.filter(searchField.getValue());
    }

    private void confirmSelection() {
        ResultEntry entry = results.getSelected();
        if (entry == null) return;
        onSelect.accept(entry.id);
        onClose();
    }

    @Override
    public void onClose() {
        ClientScreens.open(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected boolean onKeyPressed(int keyCode, int scanCode, int modifiers) {
        // Enter confirms the highlighted result.
        if ((keyCode == 257 || keyCode == 335) && results.getSelected() != null) {
            confirmSelection();
            return true;
        }
        return false;
    }

    @Override
    protected void renderOverlay(GuiGfx ctx, int mouseX, int mouseY, float delta) {
        // title above the search field (y 30..50), never under it
        ctx.centeredText(font, title, width / 2, 12, 0xFFFFFFFF);

        if (allEffects.isEmpty()) {
            ctx.centeredText(
                font,
                Component.translatable(
                    "gui.effectification.mappings.status.no_effects"
                ),
                width / 2,
                layout.getHeaderHeight() + 20,
                0xFFFF5555
            );
        } else if (results.getItemCount() == 0) {
            ctx.centeredText(
                font,
                Component.translatable(
                    "gui.effectification.mappings.no_matches"
                ),
                width / 2,
                layout.getHeaderHeight() + 20,
                0xFFA0A0A0
            );
        }
    }

    // ── Result list ───────────────────────────────────────────────────────

    private class ResultList
        extends ObjectSelectionList<ResultEntry> {

        ResultList() {
            super(
                Minecraft.getInstance(),
                EffectSearchScreen.this.width,
                EffectSearchScreen.this.layout.getContentHeight(),
                EffectSearchScreen.this.layout.getHeaderHeight(),
                16
            );
        }

        @Override
        public int getRowWidth() {
            return Math.min(360, EffectSearchScreen.this.width - 60);
        }

        /** Case-insensitive substring match; exact prefixes rank first. */
        void filter(String query) {
            clearEntries();
            setSelected(null);

            String needle = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
            List<String> prefix = new ArrayList<>();
            List<String> contains = new ArrayList<>();

            for (String id : allEffects) {
                String lower = id.toLowerCase(java.util.Locale.ROOT);
                if (needle.isEmpty() || lower.startsWith(needle)) {
                    prefix.add(id);
                } else if (lower.contains(needle)) {
                    contains.add(id);
                }
            }

            for (String id : prefix) addEntry(new ResultEntry(id));
            for (String id : contains) addEntry(new ResultEntry(id));

            setScrollAmount(0.0);
            refreshButtons();
        }

        @Override
        public int getItemCount() {
            return super.getItemCount();
        }

        @Override
        public void setSelected(ResultEntry entry) {
            super.setSelected(entry);
            EffectSearchScreen.this.refreshButtons();
        }
    }

    private class ResultEntry
        extends CompatObjectEntry<ResultEntry> {

        private final String id;
        private long lastClickTime;

        ResultEntry(String id) {
            this.id = id;
        }

        @Override
        public Component getNarration() {
            return Component.literal(id);
        }

        @Override
        protected void renderEntry(
            GuiGfx ctx,
            int x,
            int y,
            int entryWidth,
            int entryHeight,
            int mouseX,
            int mouseY,
            boolean hovered,
            float delta
        ) {
            ctx.text(
                font,
                Component.literal(font.plainSubstrByWidth(id, Math.max(0, entryWidth - 6))),
                x + 3,
                y + (entryHeight - 9) / 2,
                hovered ? 0xFFFFFFA0 : 0xFFFFFFFF
            );
        }

        @Override
        protected boolean onClick(double mouseX, double mouseY, int button) {
            results.setSelected(this);
            long now = Util.getMillis();
            if (now - lastClickTime < 250L) {
                confirmSelection();
            }
            lastClickTime = now;
            return true;
        }
    }
}
//?} else {
/*import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/^*
 * Searchable picker for a registered effect ID.
 * <p>
 * Always returns to {@code parent} — both on pick and on cancel — instead of
 * clearing the screen stack.
 ^/
class EffectSearchScreen extends Screen {

    private static final int HEADER_HEIGHT = 58;
    private static final int FOOTER_HEIGHT = 40;

    private final Screen parent;
    private final Consumer<String> onSelect;
    private final List<String> allEffects = new ArrayList<>();

    private EditBox searchField;
    private ResultList results;
    private Button selectButton;
    private Button cancelButton;

    EffectSearchScreen(
        Screen parent,
        List<String> effects,
        Consumer<String> onSelect
    ) {
        super(
            Component.translatable("gui.effectification.mappings.effect_search")
        );
        this.parent = parent;
        this.onSelect = onSelect;
        this.allEffects.addAll(effects);
        this.allEffects.sort(Comparator.naturalOrder());
    }

    // ── Init ──────────────────────────────────────────────────────────────

    @Override
    protected void init() {
        results = new ResultList();

        searchField = new EditBox(
            font,
            0,
            0,
            220,
            20,
            Component.translatable("gui.effectification.mappings.effect_search")
        );
        searchField.setMaxLength(256);
        searchField.setHint(
            Component.translatable(
                "gui.effectification.mappings.effect_search"
            ).withStyle(ChatFormatting.DARK_GRAY)
        );
        searchField.setResponder(query -> results.filter(query));

        selectButton = Button.builder(
            Component.translatable("gui.effectification.mappings.select"),
            b -> confirmSelection()
        ).bounds(0, 0, 100, 20).build();

        cancelButton = Button.builder(
            CommonComponents.GUI_CANCEL, b -> onClose()
        ).bounds(0, 0, 100, 20).build();

        addRenderableWidget(results);
        addRenderableWidget(searchField);
        addRenderableWidget(selectButton);
        addRenderableWidget(cancelButton);

        refreshPositions();
        results.filter(searchField.getValue());
        setInitialFocus(searchField);

        if (allEffects.isEmpty()) {
            MappingsScreen.requestEffectsIfMissing();
        }
    }

    @Override
    protected void repositionElements() {
        // 1.20.1 calls this on every return to an already-initialized screen
        // and on resize, without clearing children first — so re-init would
        // duplicate every widget. Only repositioning is needed.
        refreshPositions();
    }

    /^* Applies the header/footer/list layout for the current screen size. ^/
    private void refreshPositions() {
        //? if >=1.20.3 {
        results.setRectangle(width, height - HEADER_HEIGHT - FOOTER_HEIGHT, 0, HEADER_HEIGHT);
        //?} else {
        /^results.updateSize(width, height, HEADER_HEIGHT, height - FOOTER_HEIGHT);
        ^///?}
        searchField.setPosition(width / 2 - 110, 30);
        selectButton.setPosition((width - 208) / 2, height - FOOTER_HEIGHT + 10);
        cancelButton.setPosition(
            (width - 208) / 2 + 108,
            height - FOOTER_HEIGHT + 10
        );
    }

    private void refreshButtons() {
        if (selectButton != null) {
            selectButton.active = results != null &&
                results.getSelected() != null;
        }
    }

    // ── Selection ─────────────────────────────────────────────────────────

    /^* A fresh effect list from the server: refilters, keeping what the user typed. ^/
    void setEffects(List<String> effects) {
        allEffects.clear();
        allEffects.addAll(effects);
        allEffects.sort(Comparator.naturalOrder());
        if (results != null && searchField != null) results.filter(searchField.getValue());
    }

    private void confirmSelection() {
        ResultEntry entry = results.getSelected();
        if (entry == null) return;
        onSelect.accept(entry.id);
        onClose();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Enter confirms the highlighted result.
        if ((keyCode == 257 || keyCode == 335) && results.getSelected() != null) {
            confirmSelection();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);

        // title above the search field (y 30..50), never under it
        ctx.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);

        if (allEffects.isEmpty()) {
            ctx.drawCenteredString(
                font,
                Component.translatable(
                    "gui.effectification.mappings.status.no_effects"
                ),
                width / 2,
                HEADER_HEIGHT + 20,
                0xFFFF5555
            );
        } else if (results.getItemCount() == 0) {
            ctx.drawCenteredString(
                font,
                Component.translatable(
                    "gui.effectification.mappings.no_matches"
                ),
                width / 2,
                HEADER_HEIGHT + 20,
                0xFFA0A0A0
            );
        }
    }

    // ── Result list ───────────────────────────────────────────────────────

    private class ResultList
        extends ObjectSelectionList<ResultEntry> {

        ResultList() {
            super(
                Minecraft.getInstance(),
                EffectSearchScreen.this.width,
                //? if >=1.20.3 {
                EffectSearchScreen.this.height - HEADER_HEIGHT - FOOTER_HEIGHT,
                HEADER_HEIGHT,
                //?} else {
                /^EffectSearchScreen.this.height,
                HEADER_HEIGHT,
                EffectSearchScreen.this.height - FOOTER_HEIGHT,
                ^///?}
                16
            );
        }

        @Override
        public int getRowWidth() {
            return Math.min(360, EffectSearchScreen.this.width - 60);
        }

        protected int getScrollbarPosition() {
            return width / 2 + getRowWidth() / 2 + 10;
        }

        /^* Case-insensitive substring match; exact prefixes rank first. ^/
        void filter(String query) {
            clearEntries();
            setSelected(null);

            String needle = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
            List<String> prefix = new ArrayList<>();
            List<String> contains = new ArrayList<>();

            for (String id : allEffects) {
                String lower = id.toLowerCase(java.util.Locale.ROOT);
                if (needle.isEmpty() || lower.startsWith(needle)) {
                    prefix.add(id);
                } else if (lower.contains(needle)) {
                    contains.add(id);
                }
            }

            for (String id : prefix) addEntry(new ResultEntry(id));
            for (String id : contains) addEntry(new ResultEntry(id));

            setScrollAmount(0.0);
            refreshButtons();
        }

        @Override
        public int getItemCount() {
            return super.getItemCount();
        }

        @Override
        public void setSelected(ResultEntry entry) {
            super.setSelected(entry);
            EffectSearchScreen.this.refreshButtons();
        }
    }

    private class ResultEntry
        extends ObjectSelectionList.Entry<ResultEntry> {

        private final String id;
        private long lastClickTime;

        ResultEntry(String id) {
            this.id = id;
        }

        @Override
        public Component getNarration() {
            return Component.literal(id);
        }

        @Override
        public void render(
            GuiGraphics ctx,
            int index,
            int y,
            int x,
            int entryWidth,
            int entryHeight,
            int mouseX,
            int mouseY,
            boolean hovered,
            float delta
        ) {
            ctx.drawString(
                font,
                Component.literal(font.plainSubstrByWidth(id, Math.max(0, entryWidth - 6))),
                x + 3,
                y + (entryHeight - 9) / 2,
                hovered ? 0xFFFFFFA0 : 0xFFFFFFFF
            );
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            results.setSelected(this);
            long now = Util.getMillis();
            if (now - lastClickTime < 250L) {
                confirmSelection();
            }
            lastClickTime = now;
            return true;
        }
    }
}
*///?}
