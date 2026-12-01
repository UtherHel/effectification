package dev.utherhel.effectification.client.gui;

//? if >=1.20.5 {
import java.util.List;
import java.util.function.Consumer;
//? if fabric {
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
//?}
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import dev.utherhel.effectification.client.gui.compat.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Detailed editor for a single {@link EditableMapping}.
 * <p>
 * Every control lives inside an {@link ContainerObjectSelectionList} row, which gives us
 * vanilla scrolling, clipping and — crucially — correct focus routing, so text
 * fields stay focused while typing.  Text fields write straight into the model
 * on change; the row list is only rebuilt on explicit add/remove presses.
 */
//? if fabric {
@Environment(EnvType.CLIENT)
//?}
class MappingEntryScreen extends CompatScreen {

    private static final int ROW_H = 24;
    private static final int WIDGET_H = 20;
    /** Gap between the label column and the widget column. */
    private static final int LABEL_GAP = 8;
    private static final int SEARCH_W = 22;
    private static final int REMOVE_W = 22;

    private final Screen parent;
    private final EditableMapping mapping;
    /** The file's mapping: only written on Done. */
    private final EditableMapping original;
    private final String initialSnapshot;
    /** Width of the widest label, measured once per init. */
    private int labelWidth;
    /** Whether the level multiplier field holds something other than a number from 0 to 255. */
    private boolean multiplierInvalid;

    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(
        this,
        33,
        40
    );

    private OptionListWidget list;
    private Button doneButton;

    MappingEntryScreen(
        Screen parent,
        EditableMapping original
    ) {
        super(Component.translatable("gui.effectification.mappings.entry_edit"));
        this.parent = parent;
        this.original = original;
        // edits go to a copy, so Cancel/Esc leave the file's mapping untouched
        this.mapping = original.copy();
        this.initialSnapshot = mapping.snapshot();
    }

    // ── Init ──────────────────────────────────────────────────────────────

    @Override
    protected void init() {
        labelWidth = labelColumnWidth();
        multiplierInvalid = false;
        layout.addTitleHeader(title, font);

        list = layout.addToContents(new OptionListWidget());

        LinearLayout footer = layout.addToFooter(
            LinearLayout.horizontal().spacing(8)
        );
        doneButton = footer.addChild(
            Button.builder(CommonComponents.GUI_DONE, b -> apply()).width(80).build()
        );
        footer.addChild(
            Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).width(80).build()
        );

        layout.visitWidgets(this::addRenderableWidget);
        refreshPositions();
    }

    @Override
    protected void repositionElements() {
        refreshPositions();
    }

    private void refreshPositions() {
        layout.arrangeElements();
        list.updateSize(width, layout);
    }

    @Override
    public void onClose() {
        // Cancel / Esc: drop the copy; ask first when something was changed
        if (mapping.snapshot().equals(initialSnapshot)) {
            show(parent);
            return;
        }
        show(new ConfirmScreen(
            yes -> show(yes ? parent : this),
            Component.translatable("gui.effectification.mappings.confirm_discard"),
            Component.translatable("gui.effectification.mappings.confirm_discard.detail")
        ));
    }

    /** Done: writes the edited copy back into the file's mapping. */
    private void apply() {
        if (multiplierInvalid) return;
        original.copyFrom(mapping);
        show(parent);
    }

    private void show(Screen screen) {
        ClientScreens.open(screen);
    }

    @Override
    public void tick() {
        super.tick();
        MappingsScreen.checkTimeouts();
        if (doneButton != null) doneButton.active = !multiplierInvalid;
    }

    /** The text cut to maxWidth pixels with "...", keeping its style. */
    private Component fitWidth(Component text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        String cut = font.plainSubstrByWidth(text.getString(), Math.max(0, maxWidth - font.width("...")));
        return Component.literal(cut + "...").withStyle(text.getStyle());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Widest label text, so the widget column never overlaps a label. */
    private int labelColumnWidth() {
        int max = 0;
        for (String key : new String[] {
            "gui.effectification.mappings.amplifier_multiplier",
            "gui.effectification.mappings.mode",
        }) {
            max = Math.max(max, font.width(Component.translatable(key)));
        }
        return max;
    }

    // ── The list ──────────────────────────────────────────────────────────

    private class OptionListWidget extends ContainerObjectSelectionList<Row> {

        OptionListWidget() {
            super(
                Minecraft.getInstance(),
                MappingEntryScreen.this.width,
                MappingEntryScreen.this.layout.getContentHeight(),
                MappingEntryScreen.this.layout.getHeaderHeight(),
                ROW_H
            );
            rebuild();
        }

        @Override
        public int getRowWidth() {
            return Math.max(100, Math.min(400, MappingEntryScreen.this.width - 40));
        }

        /**
         * Recreates all rows from the model.  Called on add/remove only —
         * never while typing — so focus is never yanked out of a field.
         */
        void rebuild() {
            //? if >=1.21.4 {
            /*double scroll = scrollAmount();
            *///?} else {
            double scroll = getScrollAmount();
            //?}
            clearEntries();

            // ── Sources ───────────────────────────────────────────────────
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.source")
                )
            );
            for (int i = 0; i < mapping.sources.size(); i++) {
                addEntry(new IdRow(mapping.sources, i));
            }
            addEntry(
                new AddRow("gui.effectification.mappings.add_source", () -> {
                    mapping.sources.add("");
                    rebuild();
                })
            );

            // ── Targets ───────────────────────────────────────────────────
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.target")
                )
            );
            for (int i = 0; i < mapping.targets.size(); i++) {
                addEntry(new IdRow(mapping.targets, i));
            }
            addEntry(
                new AddRow("gui.effectification.mappings.add_target", () -> {
                    mapping.targets.add("");
                    rebuild();
                })
            );

            // ── Exclude ───────────────────────────────────────────────────
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.exclude")
                )
            );
            for (int i = 0; i < mapping.exclude.size(); i++) {
                addEntry(new IdRow(mapping.exclude, i));
            }
            addEntry(
                new AddRow("gui.effectification.mappings.add_exclude", () -> {
                    mapping.exclude.add("");
                    rebuild();
                })
            );

            // ── Extra and discarded ticks ─────────────────────────────────
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.extra_tick")
                )
            );
            for (int i = 0; i < mapping.extraApplyEffectTick.size(); i++) {
                addEntry(new IdRow(mapping.extraApplyEffectTick, i));
            }
            addEntry(
                new AddRow("gui.effectification.mappings.add_extra_tick", () -> {
                    mapping.extraApplyEffectTick.add("");
                    rebuild();
                })
            );
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.discard_tick")
                )
            );
            for (int i = 0; i < mapping.discardEffectTick.size(); i++) {
                addEntry(new IdRow(mapping.discardEffectTick, i));
            }
            addEntry(
                new AddRow("gui.effectification.mappings.add_discard_tick", () -> {
                    mapping.discardEffectTick.add("");
                    rebuild();
                })
            );

            // ── Numbers & modes ───────────────────────────────────────────
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.tuning")
                )
            );
            addEntry(
                new NumberRow(
                    "gui.effectification.mappings.amplifier_multiplier",
                    mapping.amplifierMultiplier,
                    v -> mapping.amplifierMultiplier = v
                )
            );
            addEntry(
                new WidgetRow(
                    "gui.effectification.mappings.mode",
                    width ->
                        //? if >=1.21.11 {
                        /*CycleButton.<EditableMapping.Mode>builder(EditableMapping.Mode::label, mapping.mode)
                        *///?} else {
                        CycleButton.<EditableMapping.Mode>builder(EditableMapping.Mode::label)
                            .withInitialValue(mapping.mode)
                        //?}
                            .withValues(EditableMapping.Mode.values())
                            .displayOnlyValue()
                            .withTooltip(mode -> Tooltip.create(mode.description()))
                            .create(
                                0,
                                0,
                                width,
                                WIDGET_H,
                                Component.translatable(
                                    "gui.effectification.mappings.mode"
                                ),
                                (btn, value) -> {
                                    mapping.mode = value;
                                    mapping.unknownMode = null;
                                }
                            )
                )
            );

            setScrollAmount(scroll);
        }
    }

    // ── Rows ──────────────────────────────────────────────────────────────

    private abstract static class Row extends CompatContainerEntry<Row> {}

    /** A non-interactive section heading. */
    private class SectionRow extends Row {

        private final Component label;

        SectionRow(Component label) {
            this.label = label.copy().withStyle(ChatFormatting.YELLOW);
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
            // Sits at the bottom of its row so it reads as a header for what follows.
            ctx.text(
                font,
                label,
                x,
                y + entryHeight - 11,
                0xFFFFFFFF
            );
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(
                new NarratableEntry() {
                    @Override
                    public NarratableEntry.NarrationPriority narrationPriority() {
                        return NarratableEntry.NarrationPriority.HOVERED;
                    }

                    @Override
                    public void updateNarration(
                        NarrationElementOutput builder
                    ) {
                        builder.add(NarratedElementType.TITLE, label);
                    }
                }
            );
        }
    }

    /**
     * One effect ID: a text field, a search button, and a remove button.
     * The field writes into {@code list[index]} directly — no rebuild — so
     * typing never loses focus.
     */
    private class IdRow extends Row {

        private final List<String> backing;
        private final int index;
        private final EditBox field;
        private final Button searchBtn;
        private final Button removeBtn;

        IdRow(List<String> backing, int index) {
            this.backing = backing;
            this.index = index;

            field = new EditBox(
                font,
                0,
                0,
                100,
                WIDGET_H,
                Component.translatable("gui.effectification.mappings.effect_id")
            );
            field.setMaxLength(256);
            field.setValue(backing.get(index));
            field.setHint(
                Component.translatable(
                    "gui.effectification.mappings.effect_id"
                ).withStyle(ChatFormatting.DARK_GRAY)
            );
            field.setResponder(value -> {
                if (index < backing.size()) backing.set(index, value.trim());
                field.setTextColor(EditableMapping.isValidIdPattern(value) ? 0xFFFFFFFF : 0xFFFF5555);
            });
            field.setTextColor(EditableMapping.isValidIdPattern(field.getValue()) ? 0xFFFFFFFF : 0xFFFF5555);

            searchBtn = Button.builder(
                Component.literal("…"),
                b ->
                    ClientScreens.open(
                        new EffectSearchScreen(
                            MappingEntryScreen.this,
                            MappingsScreen.effects(),
                            selected -> {
                                if (index < backing.size()) {
                                    backing.set(index, selected);
                                }
                                field.setValue(selected);
                            }
                        )
                    )
            )
                .width(SEARCH_W)
                .tooltip(
                    Tooltip.create(
                        Component.translatable(
                            "gui.effectification.mappings.search_tooltip"
                        )
                    )
                )
                .build();

            removeBtn = Button.builder(
                Component.literal("✕").withStyle(ChatFormatting.RED),
                b -> {
                    if (index < backing.size()) {
                        backing.remove(index);
                        MappingEntryScreen.this.list.rebuild();
                    }
                }
            )
                .width(REMOVE_W)
                .tooltip(
                    Tooltip.create(
                        Component.translatable(
                            "gui.effectification.mappings.remove_mapping"
                        )
                    )
                )
                .build();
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
            int top = y + (entryHeight - WIDGET_H) / 2;
            int right = x + entryWidth;

            removeBtn.setPosition(right - REMOVE_W, top);
            searchBtn.setPosition(right - REMOVE_W - 4 - SEARCH_W, top);

            int fieldW = Math.max(
                40,
                entryWidth - REMOVE_W - SEARCH_W - 8
            );
            field.setPosition(x, top);
            field.setWidth(fieldW);

            ctx.render(field, mouseX, mouseY, delta);
            ctx.render(searchBtn, mouseX, mouseY, delta);
            ctx.render(removeBtn, mouseX, mouseY, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(field, searchBtn, removeBtn);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(field, searchBtn, removeBtn);
        }
    }

    /** A single full-width "add another" button. */
    private class AddRow extends Row {

        private final Button button;

        AddRow(String labelKey, Runnable action) {
            button = Button.builder(
                Component.translatable(labelKey),
                b -> action.run()
            ).build();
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
            button.setPosition(x, y + (entryHeight - WIDGET_H) / 2);
            button.setWidth(entryWidth);
            ctx.render(button, mouseX, mouseY, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(button);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(button);
        }
    }

    /**
     * Label on the left, widget on the right.  The widget starts after the
     * widest label in the screen, so text and controls never overlap.
     */
    private class WidgetRow extends Row {

        private final Component label;
        private final net.minecraft.client.gui.components.AbstractWidget widget;

        WidgetRow(
            String labelKey,
            java.util.function.IntFunction<
                net.minecraft.client.gui.components.AbstractWidget
            > factory
        ) {
            this.label = Component.translatable(labelKey);
            this.widget = factory.apply(120);
        }

        /** Width available to the control once the label column is reserved. */
        private int widgetWidth(int entryWidth) {
            return Math.max(60, entryWidth - labelWidth - LABEL_GAP);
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
            int w = widgetWidth(entryWidth);
            int top = y + (entryHeight - WIDGET_H) / 2;

            ctx.text(
                font,
                fitWidth(label, entryWidth - w - LABEL_GAP),
                x,
                y + (entryHeight - 9) / 2,
                0xFFCCCCCC
            );

            widget.setPosition(x + entryWidth - w, top);
            widget.setWidth(w);
            ctx.render(widget, mouseX, mouseY, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(widget);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(widget);
        }
    }

    /** A {@link WidgetRow} holding a validating numeric text field. */
    private class NumberRow extends Row {

        private final Component label;
        private final EditBox field;

        NumberRow(String labelKey, double initial, Consumer<Double> setter) {
            this.label = Component.translatable(labelKey);
            field = new EditBox(
                font,
                0,
                0,
                80,
                WIDGET_H,
                Component.translatable(labelKey)
            );
            field.setMaxLength(32);
            field.setValue(EditableMapping.format(initial));
            field.setResponder(value -> {
                // a number from 0 to 255 only; anything else (empty included) turns red and is not stored
                Double parsed = EditableMapping.parseMultiplier(value);
                multiplierInvalid = parsed == null;
                field.setTextColor(parsed == null ? 0xFFFF5555 : 0xFFFFFFFF);
                if (parsed != null) setter.accept(parsed);
            });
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
            int w = Math.max(60, entryWidth - labelWidth - LABEL_GAP);
            int top = y + (entryHeight - WIDGET_H) / 2;

            ctx.text(
                font,
                fitWidth(label, entryWidth - w - LABEL_GAP),
                x,
                y + (entryHeight - 9) / 2,
                0xFFCCCCCC
            );

            field.setPosition(x + entryWidth - w, top);
            field.setWidth(w);
            ctx.render(field, mouseX, mouseY, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(field);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(field);
        }
    }
}
//?} else {
/*import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/^*
 * Detailed editor for a single {@link EditableMapping}.
 * <p>
 * Every control lives inside an {@link ContainerObjectSelectionList} row, which gives us
 * vanilla scrolling, clipping and — crucially — correct focus routing, so text
 * fields stay focused while typing.  Text fields write straight into the model
 * on change; the row list is only rebuilt on explicit add/remove presses.
 ^/
class MappingEntryScreen extends Screen {

    private static final int ROW_H = 24;
    private static final int WIDGET_H = 20;
    /^* Gap between the label column and the widget column. ^/
    private static final int LABEL_GAP = 8;
    private static final int SEARCH_W = 22;
    private static final int REMOVE_W = 22;
    private static final int HEADER_HEIGHT = 33;
    private static final int FOOTER_HEIGHT = 40;

    private final Screen parent;
    private final EditableMapping mapping;
    /^* The file's mapping: only written on Done. ^/
    private final EditableMapping original;
    private final String initialSnapshot;
    /^* Width of the widest label, measured once per init. ^/
    private int labelWidth;
    /^* Whether the level multiplier field holds something other than a number from 0 to 255. ^/
    private boolean multiplierInvalid;

    private OptionListWidget list;
    private Button doneButton, cancelButton;

    MappingEntryScreen(
        Screen parent,
        EditableMapping original
    ) {
        super(Component.translatable("gui.effectification.mappings.entry_edit"));
        this.parent = parent;
        this.original = original;
        // edits go to a copy, so Cancel/Esc leave the file's mapping untouched
        this.mapping = original.copy();
        this.initialSnapshot = mapping.snapshot();
    }

    // ── Init ──────────────────────────────────────────────────────────────

    @Override
    protected void init() {
        labelWidth = labelColumnWidth();
        multiplierInvalid = false;
        list = new OptionListWidget();

        doneButton = Button.builder(
            CommonComponents.GUI_DONE, b -> apply()
        ).bounds(0, 0, 80, 20).build();
        cancelButton = Button.builder(
            CommonComponents.GUI_CANCEL, b -> onClose()
        ).bounds(0, 0, 80, 20).build();

        addRenderableWidget(list);
        addRenderableWidget(doneButton);
        addRenderableWidget(cancelButton);

        refreshPositions();
    }

    @Override
    protected void repositionElements() {
        // 1.20.1 calls this on every return to an already-initialized screen
        // and on resize, without clearing children first — so re-init would
        // duplicate every widget. Only repositioning is needed.
        refreshPositions();
    }

    /^* Applies the footer/list layout for the current screen size. ^/
    private void refreshPositions() {
        //? if >=1.20.3 {
        list.setRectangle(width, height - HEADER_HEIGHT - FOOTER_HEIGHT, 0, HEADER_HEIGHT);
        //?} else {
        /^list.updateSize(width, height, HEADER_HEIGHT, height - FOOTER_HEIGHT);
        ^///?}
        doneButton.setPosition(width / 2 - 84, height - FOOTER_HEIGHT + 10);
        cancelButton.setPosition(width / 2 + 4, height - FOOTER_HEIGHT + 10);
    }

    @Override
    public void onClose() {
        // Cancel / Esc: drop the copy; ask first when something was changed
        if (mapping.snapshot().equals(initialSnapshot)) {
            show(parent);
            return;
        }
        show(new ConfirmScreen(
            yes -> show(yes ? parent : this),
            Component.translatable("gui.effectification.mappings.confirm_discard"),
            Component.translatable("gui.effectification.mappings.confirm_discard.detail")
        ));
    }

    /^* Done: writes the edited copy back into the file's mapping. ^/
    private void apply() {
        if (multiplierInvalid) return;
        original.copyFrom(mapping);
        show(parent);
    }

    private void show(Screen screen) {
        Minecraft.getInstance().setScreen(screen);
    }

    @Override
    public void tick() {
        super.tick();
        MappingsScreen.checkTimeouts();
        if (doneButton != null) doneButton.active = !multiplierInvalid;
    }

    /^* The text cut to maxWidth pixels with "...", keeping its style. ^/
    private Component fitWidth(Component text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        String cut = font.plainSubstrByWidth(text.getString(), Math.max(0, maxWidth - font.width("...")));
        return Component.literal(cut + "...").withStyle(text.getStyle());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredString(
            font,
            title,
            width / 2,
            12,
            0xFFFFFF
        );
    }

    /^* Widest label text, so the widget column never overlaps a label. ^/
    private int labelColumnWidth() {
        int max = 0;
        for (String key : new String[] {
            "gui.effectification.mappings.amplifier_multiplier",
            "gui.effectification.mappings.mode",
        }) {
            max = Math.max(max, font.width(Component.translatable(key)));
        }
        return max;
    }

    // ── The list ──────────────────────────────────────────────────────────

    private class OptionListWidget extends ContainerObjectSelectionList<Row> {

        OptionListWidget() {
            super(
                Minecraft.getInstance(),
                MappingEntryScreen.this.width,
                //? if >=1.20.3 {
                MappingEntryScreen.this.height - HEADER_HEIGHT - FOOTER_HEIGHT,
                HEADER_HEIGHT,
                //?} else {
                /^MappingEntryScreen.this.height,
                HEADER_HEIGHT,
                MappingEntryScreen.this.height - FOOTER_HEIGHT,
                ^///?}
                ROW_H
            );
            rebuild();
        }

        @Override
        public int getRowWidth() {
            return Math.max(100, Math.min(400, MappingEntryScreen.this.width - 40));
        }

        protected int getScrollbarPosition() {
            return width / 2 + getRowWidth() / 2 + 10;
        }

        /^*
         * Recreates all rows from the model.  Called on add/remove only —
         * never while typing — so focus is never yanked out of a field.
         ^/
        void rebuild() {
            double scroll = getScrollAmount();
            clearEntries();

            // ── Sources ───────────────────────────────────────────────────
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.source")
                )
            );
            for (int i = 0; i < mapping.sources.size(); i++) {
                addEntry(new IdRow(mapping.sources, i));
            }
            addEntry(
                new AddRow("gui.effectification.mappings.add_source", () -> {
                    mapping.sources.add("");
                    rebuild();
                })
            );

            // ── Targets ───────────────────────────────────────────────────
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.target")
                )
            );
            for (int i = 0; i < mapping.targets.size(); i++) {
                addEntry(new IdRow(mapping.targets, i));
            }
            addEntry(
                new AddRow("gui.effectification.mappings.add_target", () -> {
                    mapping.targets.add("");
                    rebuild();
                })
            );

            // ── Exclude ───────────────────────────────────────────────────
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.exclude")
                )
            );
            for (int i = 0; i < mapping.exclude.size(); i++) {
                addEntry(new IdRow(mapping.exclude, i));
            }
            addEntry(
                new AddRow("gui.effectification.mappings.add_exclude", () -> {
                    mapping.exclude.add("");
                    rebuild();
                })
            );

            // ── Extra and discarded ticks ─────────────────────────────────
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.extra_tick")
                )
            );
            for (int i = 0; i < mapping.extraApplyEffectTick.size(); i++) {
                addEntry(new IdRow(mapping.extraApplyEffectTick, i));
            }
            addEntry(
                new AddRow("gui.effectification.mappings.add_extra_tick", () -> {
                    mapping.extraApplyEffectTick.add("");
                    rebuild();
                })
            );
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.discard_tick")
                )
            );
            for (int i = 0; i < mapping.discardEffectTick.size(); i++) {
                addEntry(new IdRow(mapping.discardEffectTick, i));
            }
            addEntry(
                new AddRow("gui.effectification.mappings.add_discard_tick", () -> {
                    mapping.discardEffectTick.add("");
                    rebuild();
                })
            );

            // ── Numbers & modes ───────────────────────────────────────────
            addEntry(
                new SectionRow(
                    Component.translatable("gui.effectification.mappings.tuning")
                )
            );
            addEntry(
                new NumberRow(
                    "gui.effectification.mappings.amplifier_multiplier",
                    mapping.amplifierMultiplier,
                    v -> mapping.amplifierMultiplier = v
                )
            );
            addEntry(
                new WidgetRow(
                    "gui.effectification.mappings.mode",
                    width ->
                        CycleButton.<EditableMapping.Mode>builder(
                            EditableMapping.Mode::label
                        )
                            .withValues(EditableMapping.Mode.values())
                            .withInitialValue(mapping.mode)
                            .displayOnlyValue()
                            .withTooltip(mode -> Tooltip.create(mode.description()))
                            .create(
                                0,
                                0,
                                width,
                                WIDGET_H,
                                Component.translatable(
                                    "gui.effectification.mappings.mode"
                                ),
                                (btn, value) -> {
                                    mapping.mode = value;
                                    mapping.unknownMode = null;
                                }
                            )
                )
            );

            setScrollAmount(scroll);
        }
    }

    // ── Rows ──────────────────────────────────────────────────────────────

    private abstract static class Row extends ContainerObjectSelectionList.Entry<Row> {}

    /^* A non-interactive section heading. ^/
    private class SectionRow extends Row {

        private final Component label;

        SectionRow(Component label) {
            this.label = label.copy().withStyle(ChatFormatting.YELLOW);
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
            // Sits at the bottom of its row so it reads as a header for what follows.
            ctx.drawString(
                font,
                label,
                x,
                y + entryHeight - 11,
                0xFFFFFFFF
            );
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(
                new NarratableEntry() {
                    @Override
                    public NarrationPriority narrationPriority() {
                        return NarrationPriority.HOVERED;
                    }

                    @Override
                    public void updateNarration(
                        NarrationElementOutput builder
                    ) {
                        builder.add(NarratedElementType.TITLE, label);
                    }
                }
            );
        }
    }

    /^*
     * One effect ID: a text field, a search button, and a remove button.
     * The field writes into {@code list[index]} directly — no rebuild — so
     * typing never loses focus.
     ^/
    private class IdRow extends Row {

        private final List<String> backing;
        private final int index;
        private final EditBox field;
        private final Button searchBtn;
        private final Button removeBtn;

        IdRow(List<String> backing, int index) {
            this.backing = backing;
            this.index = index;

            field = new EditBox(
                font,
                0,
                0,
                100,
                WIDGET_H,
                Component.translatable("gui.effectification.mappings.effect_id")
            );
            field.setMaxLength(256);
            field.setValue(backing.get(index));
            //? if >=1.20.2 {
            field.moveCursorToStart(false);
            //?} else {
            /^field.moveCursorToStart();
            ^///?}
            field.setHint(
                Component.translatable(
                    "gui.effectification.mappings.effect_id"
                ).withStyle(ChatFormatting.DARK_GRAY)
            );
            field.setResponder(value -> {
                if (index < backing.size()) backing.set(index, value.trim());
                field.setTextColor(EditableMapping.isValidIdPattern(value) ? 0xFFFFFFFF : 0xFFFF5555);
            });
            field.setTextColor(EditableMapping.isValidIdPattern(field.getValue()) ? 0xFFFFFFFF : 0xFFFF5555);

            searchBtn = Button.builder(
                Component.literal("…"),
                b ->
                    minecraft.setScreen(
                        new EffectSearchScreen(
                            MappingEntryScreen.this,
                            MappingsScreen.effects(),
                            selected -> {
                                if (index < backing.size()) {
                                    backing.set(index, selected);
                                }
                                field.setValue(selected);
                                //? if >=1.20.2 {
                                field.moveCursorToStart(false);
                                //?} else {
                                /^field.moveCursorToStart();
                                ^///?}
                            }
                        )
                    )
            )
                .width(SEARCH_W)
                .tooltip(
                    Tooltip.create(
                        Component.translatable(
                            "gui.effectification.mappings.search_tooltip"
                        )
                    )
                )
                .build();

            removeBtn = Button.builder(
                Component.literal("✕").withStyle(ChatFormatting.RED),
                b -> {
                    if (index < backing.size()) {
                        backing.remove(index);
                        MappingEntryScreen.this.list.rebuild();
                    }
                }
            )
                .width(REMOVE_W)
                .tooltip(
                    Tooltip.create(
                        Component.translatable(
                            "gui.effectification.mappings.remove_mapping"
                        )
                    )
                )
                .build();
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
            int top = y + (entryHeight - WIDGET_H) / 2;
            int right = x + entryWidth;

            removeBtn.setPosition(right - REMOVE_W, top);
            searchBtn.setPosition(right - REMOVE_W - 4 - SEARCH_W, top);

            int fieldW = Math.max(
                40,
                entryWidth - REMOVE_W - SEARCH_W - 8
            );
            field.setPosition(x, top);
            field.setWidth(fieldW);

            field.render(ctx, mouseX, mouseY, delta);
            searchBtn.render(ctx, mouseX, mouseY, delta);
            removeBtn.render(ctx, mouseX, mouseY, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(field, searchBtn, removeBtn);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(field, searchBtn, removeBtn);
        }
    }

    /^* A single full-width "add another" button. ^/
    private class AddRow extends Row {

        private final Button button;

        AddRow(String labelKey, Runnable action) {
            button = Button.builder(
                Component.translatable(labelKey),
                b -> action.run()
            ).build();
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
            button.setPosition(x, y + (entryHeight - WIDGET_H) / 2);
            button.setWidth(entryWidth);
            button.render(ctx, mouseX, mouseY, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(button);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(button);
        }
    }

    /^*
     * Label on the left, widget on the right.  The widget starts after the
     * widest label in the screen, so text and controls never overlap.
     ^/
    private class WidgetRow extends Row {

        private final Component label;
        private final net.minecraft.client.gui.components.AbstractWidget widget;

        WidgetRow(
            String labelKey,
            java.util.function.IntFunction<
                net.minecraft.client.gui.components.AbstractWidget
            > factory
        ) {
            this.label = Component.translatable(labelKey);
            this.widget = factory.apply(120);
        }

        /^* Width available to the control once the label column is reserved. ^/
        private int widgetWidth(int entryWidth) {
            return Math.max(60, entryWidth - labelWidth - LABEL_GAP);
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
            int w = widgetWidth(entryWidth);
            int top = y + (entryHeight - WIDGET_H) / 2;

            ctx.drawString(
                font,
                fitWidth(label, entryWidth - w - LABEL_GAP),
                x,
                y + (entryHeight - 9) / 2,
                0xFFCCCCCC
            );

            widget.setPosition(x + entryWidth - w, top);
            widget.setWidth(w);
            widget.render(ctx, mouseX, mouseY, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(widget);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(widget);
        }
    }

    /^* A {@link WidgetRow} holding a validating numeric text field. ^/
    private class NumberRow extends Row {

        private final Component label;
        private final EditBox field;

        NumberRow(String labelKey, double initial, Consumer<Double> setter) {
            this.label = Component.translatable(labelKey);
            field = new EditBox(
                font,
                0,
                0,
                80,
                WIDGET_H,
                Component.translatable(labelKey)
            );
            field.setMaxLength(32);
            field.setValue(EditableMapping.format(initial));
            //? if >=1.20.2 {
            field.moveCursorToStart(false);
            //?} else {
            /^field.moveCursorToStart();
            ^///?}
            field.setResponder(value -> {
                // a number from 0 to 255 only; anything else (empty included) turns red and is not stored
                Double parsed = EditableMapping.parseMultiplier(value);
                multiplierInvalid = parsed == null;
                field.setTextColor(parsed == null ? 0xFFFF5555 : 0xFFFFFFFF);
                if (parsed != null) setter.accept(parsed);
            });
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
            int w = Math.max(60, entryWidth - labelWidth - LABEL_GAP);
            int top = y + (entryHeight - WIDGET_H) / 2;

            ctx.drawString(
                font,
                fitWidth(label, entryWidth - w - LABEL_GAP),
                x,
                y + (entryHeight - 9) / 2,
                0xFFCCCCCC
            );

            field.setPosition(x + entryWidth - w, top);
            field.setWidth(w);
            field.render(ctx, mouseX, mouseY, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(field);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(field);
        }
    }
}
*///?}
