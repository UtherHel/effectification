package dev.utherhel.effectification.client.gui;

//? if >=1.20.5 {
import dev.utherhel.effectification.gui.MappingFileNames;
import dev.utherhel.effectification.network.MappingFileEntry;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.client.gui.Font;
import dev.utherhel.effectification.client.gui.compat.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Root screen of the mappings GUI: browses the mapping datapack files that the
 * server reported and opens {@link MappingEditorScreen} for one of them.
 * <p>
 * Layout follows the vanilla three-part convention (header / scrolling body /
 * footer) so nothing is ever drawn on top of a widget, and all networking for
 * the whole GUI is funnelled through the static {@code deliver*} methods.
 */
//? if fabric {
@Environment(EnvType.CLIENT)
//?}
public class MappingsScreen extends CompatScreen {

    // ── Platform bridge ───────────────────────────────────────────────────

    public interface Callbacks {
        void requestFiles();
        void requestFileContent(String fileName);
        void saveFile(String fileName, String jsonContent);
        void deleteFile(String fileName);
        void requestEffectsList();
    }

    /** Replaced by each loader's client setup; no-op until then. */
    private static Callbacks callbacks = new Callbacks() {
        @Override
        public void requestFiles() {}

        @Override
        public void requestFileContent(String fileName) {}

        @Override
        public void saveFile(String fileName, String jsonContent) {}

        @Override
        public void deleteFile(String fileName) {}

        @Override
        public void requestEffectsList() {}
    };

    // ── Shared client state ───────────────────────────────────────────────

    /**
     * Effect IDs from the server. Cached statically so the search popup
     * works no matter which sub-screen is open when the packet arrives.
     */
    private static List<String> effectCache = List.of();

    /** Milliseconds a save, delete or file request waits for the server's answer. */
    private static final long RESPONSE_TIMEOUT_MS = 10_000L;
    /** Longest server-provided detail shown in a message. */
    private static final int MAX_DETAIL = 300;
    private static final String RESULT_PREFIX = "effectification.gui.result.";
    private static final String SAVED_WITH_WARNINGS = RESULT_PREFIX + "saved_with_warnings";

    /** The root screen of the GUI while it (or one of its sub-screens) is open. */
    private static MappingsScreen active;

    public static void setCallbacks(Callbacks value) {
        callbacks = value;
    }

    public static Callbacks callbacks() {
        return callbacks;
    }

    /** Forgets everything learned from the server: called when the client leaves it. */
    public static void clearClientState() {
        effectCache = List.of();
        if (active != null) {
            active.pendingOp = null;
            active.pendingFile = null;
            active.deferredFile = null;
            active.deferredJson = null;
        }
        active = null;
    }


    static List<String> effects() {
        return effectCache;
    }

    static void requestEffectsIfMissing() {
        if (effectCache.isEmpty()) callbacks.requestEffectsList();
    }

    // ── Static delivery (called from the loader payload handlers) ─────────

    public static void deliverOpen() {
        // A repeated open request must not throw away an editor with unsaved changes.
        Screen screen = current();
        if (screen instanceof MappingsScreen root) {
            root.requestFilesList();
            return;
        }
        if (screen instanceof MappingEditorScreen || screen instanceof MappingEntryScreen
            || screen instanceof EffectSearchScreen
            || (active != null && screen instanceof ConfirmScreen)) {
            return;
        }
        ClientScreens.open(new MappingsScreen());
    }

    public static void deliverFilesList(List<MappingFileEntry> files) {
        if (active != null) active.onFilesList(files);
    }

    public static void deliverFileContent(String fileName, String json) {
        if (active != null) active.onFileContent(fileName, json);
    }

    public static void deliverEffects(List<String> effects) {
        effectCache = List.copyOf(effects);
        if (current() instanceof EffectSearchScreen search) search.setEffects(effectCache);
    }

    /**
     * The server's answer to a save or delete; called on the client thread. Ignored when no
     * save/delete of that file is waiting. {@code messageKey} is an
     * {@code effectification.gui.result.*} translation key, {@code detail} an optional addition.
     */
    public static void deliverFileResult(String fileId, boolean delete, boolean ok, String messageKey, String detail) {
        if (active != null) active.onFileResult(fileId, delete, ok, messageKey, detail);
    }

    private static Screen current() {
        return ClientScreens.current();
    }

    private static void show(Screen screen) {
        ClientScreens.open(screen);
    }

    // ── Instance state ────────────────────────────────────────────────────

    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(
        this,
        33,
        60
    );

    private FileListWidget fileList;
    private EditBox newFileField;
    private Button createButton, editButton, deleteButton;

    private List<MappingFileEntry> files = List.of();
    private final StatusText status = new StatusText();
    private int statusTimer;

    /** False until the server's first file list arrives. */
    private boolean loaded;
    /** File whose content was requested and has not arrived yet, or null. */
    private String pendingFile;
    private long pendingFileSince;
    /** A save or delete waiting for the server's answer, or null. */
    private PendingOp pendingOp;
    /** File content that arrived while another screen was shown; opened on return. */
    private String deferredFile, deferredJson;

    private record PendingOp(String fileId, boolean delete, EditorMode mode, long since) {}

    public MappingsScreen() {
        super(Component.translatable("gui.effectification.mappings.title"));
        active = this;
    }

    // ── Init ──────────────────────────────────────────────────────────────

    @Override
    protected void init() {
        layout.addTitleHeader(title, font);

        fileList = layout.addToContents(new FileListWidget());

        // Footer row 1: new-file name field + Create.
        LinearLayout top = LinearLayout.horizontal()
            .spacing(8);
        newFileField = new EditBox(
            font,
            0,
            0,
            168,
            20,
            Component.translatable("gui.effectification.mappings.file_name")
        );
        newFileField.setMaxLength(MappingFileNames.MAX_NAME_LENGTH);
        newFileField.setHint(
            Component.translatable(
                "gui.effectification.mappings.file_name_hint"
            ).withStyle(ChatFormatting.DARK_GRAY)
        );
        // Latin letters, digits, '_' and '-' only: Minecraft rejects anything
        // else in a datapack path, which would break the whole pack.
        //? if >=26.1 {
        /*// EditBox lost setFilter: undo any edit that adds a character the name may not contain
        String[] lastValid = { "" };
        newFileField.setResponder(value -> {
            if (!MappingFileNames.isTypeable(value)) {
                newFileField.setValue(lastValid[0]);
                return;
            }
            lastValid[0] = value;
            refreshButtons();
        });
        *///?} else {
        newFileField.setFilter(MappingFileNames::isTypeable);
        newFileField.setResponder(value -> refreshButtons());
        //?}
        top.addChild(newFileField);

        createButton = top.addChild(
            Button.builder(
                Component.translatable("gui.effectification.mappings.new_file"),
                b -> createFile()
            )
                .width(80)
                .build()
        );

        // Footer row 2: actions on the selected file.
        LinearLayout bottom = LinearLayout.horizontal()
            .spacing(8);

        editButton = bottom.addChild(
            Button.builder(
                Component.translatable("gui.effectification.mappings.edit"),
                b -> openSelected()
            )
                .width(74)
                .build()
        );

        deleteButton = bottom.addChild(
            Button.builder(
                Component.translatable("gui.effectification.mappings.delete"),
                b -> confirmDelete()
            )
                .width(74)
                .build()
        );

        bottom.addChild(
            Button.builder(
                Component.translatable("gui.effectification.mappings.refresh"),
                b -> requestFilesList()
            )
                .width(64)
                .build()
        );

        bottom.addChild(
            Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(58).build()
        );

        LinearLayout footer = layout.addToFooter(
            LinearLayout.vertical().spacing(6)
        );
        footer.addChild(top);
        footer.addChild(bottom);

        layout.visitWidgets(this::addRenderableWidget);
        addRenderableWidget(status.hoverArea(font));
        refreshPositions();
        refreshButtons();

        callbacks.requestFiles();
        requestEffectsIfMissing();
    }

    @Override
    protected void repositionElements() {
        refreshPositions();
    }

    private void refreshPositions() {
        layout.arrangeElements();
        fileList.updateSize(width, layout);
    }

    /** Keeps button enablement in sync with the current selection. */
    private void refreshButtons() {
        MappingFileEntry selected = selectedFile();
        boolean idle = pendingFile == null && pendingOp == null;
        editButton.active = selected != null && idle;
        deleteButton.active = selected != null && selected.editable() && idle;
        createButton.active = loaded && idle && !newFileField.getValue().isBlank();

        // A read-only file cannot be edited in place, but it can be overridden
        // by a copy in the world datapack — so the button offers that instead.
        boolean override = selected != null && !selected.editable();
        editButton.setMessage(
            Component.translatable(
                override
                    ? "gui.effectification.mappings.override"
                    : "gui.effectification.mappings.edit"
            )
        );
        editButton.setTooltip(
            override
                ? Tooltip.create(
                    Component.translatable(
                        "gui.effectification.mappings.override_tooltip"
                    )
                )
                : null
        );

        if (override) {
            deleteButton.setTooltip(
                Tooltip.create(
                    Component.translatable(
                        "gui.effectification.mappings.read_only_tooltip"
                    )
                )
            );
        } else {
            deleteButton.setTooltip(null);
        }
    }

    private MappingFileEntry selectedFile() {
        FileEntry entry = fileList == null ? null : fileList.getSelected();
        return entry == null ? null : entry.file;
    }

    // ── Actions ───────────────────────────────────────────────────────────

    private void requestFilesList() {
        callbacks.requestFiles();
    }

    private void createFile() {
        if (!loaded || pendingFile != null || pendingOp != null) return;
        String fileName = MappingFileNames.normalizeTypedName(
            newFileField.getValue()
        );
        if (fileName == null) {
            setStatus(
                Component.translatable(
                    "gui.effectification.mappings.status.invalid_name"
                ).withStyle(ChatFormatting.RED)
            );
            return;
        }
        String id = MappingFileNames.defaultId(fileName);
        for (MappingFileEntry file : files) {
            if (file.fileName().equalsIgnoreCase(id)) {
                setStatus(
                    Component.translatable(
                        "gui.effectification.mappings.status.exists",
                        fileName
                    ).withStyle(ChatFormatting.RED)
                );
                return;
            }
        }
        newFileField.setValue("");
        List<EditableMapping> entries = new ArrayList<>();
        entries.add(new EditableMapping());
        ClientScreens.open(
            new MappingEditorScreen(this, id, entries, null, EditorMode.EDIT)
        );
    }

    private void openSelected() {
        MappingFileEntry file = selectedFile();
        if (file == null || pendingFile != null || pendingOp != null) return;
        pendingFile = file.fileName();
        pendingFileSince = Util.getMillis();
        refreshButtons();
        setStatus(Component.translatable("gui.effectification.mappings.loading"));
        callbacks.requestFileContent(file.fileName());
        requestEffectsIfMissing();
    }

    private void confirmDelete() {
        MappingFileEntry file = selectedFile();
        if (file == null || !file.editable() || pendingOp != null) return;
        ClientScreens.open(
            new ConfirmScreen(
                confirmed -> {
                    if (confirmed) {
                        beginDelete(file.fileName());
                    }
                    ClientScreens.open(this);
                },
                Component.translatable(
                    "gui.effectification.mappings.confirm_delete"
                ),
                Component.literal(file.fileName())
            )
        );
    }

    // ── Data in ───────────────────────────────────────────────────────────

    private void onFilesList(List<MappingFileEntry> newFiles) {
        this.files = List.copyOf(newFiles);
        this.loaded = true;
        String previous = selectedFile() == null
            ? null
            : selectedFile().fileName();
        fileList.reload(files, previous);
        refreshButtons();
    }

    private void onFileContent(String fileName, String json) {
        // Answers for a file nobody waits for any more (another file, a timeout) are dropped.
        if (pendingFile == null || !pendingFile.equals(fileName)) return;
        pendingFile = null;
        refreshButtons();
        if (current() != this) {
            // A confirmation or another screen is shown: open the file once the user is back.
            deferredFile = fileName;
            deferredJson = json;
            return;
        }
        MappingFileEntry file = null;
        for (MappingFileEntry candidate : files) {
            if (candidate.fileName().equals(fileName)) {
                file = candidate;
                break;
            }
        }
        // Unknown files are treated as read-only: saving one still works, it
        // just lands in the world datapack as an override.
        EditorMode mode = file != null && file.editable()
            ? EditorMode.EDIT
            : EditorMode.OVERRIDE;

        EditableMapping.FileData data;
        try {
            data = EditableMapping.parseFile(json);
        } catch (Exception e) {
            setStatus(
                Component.translatable(
                    "gui.effectification.mappings.status.parse_error",
                    MappingFileNames.fileNameOf(fileName)
                ).withStyle(ChatFormatting.RED),
                null,
                shorten(dev.utherhel.effectification.config.EffectificationConfig.reason(e))
            );
            return;
        }
        status.clear();
        ClientScreens.open(
            new MappingEditorScreen(this, fileName, data.entries(), data.root(), mode)
        );
    }

    /** Sends a save; the editor stays open until the server answers (or the wait times out). */
    void beginSave(String fileId, String json, EditorMode mode) {
        pendingOp = new PendingOp(fileId, false, mode, Util.getMillis());
        callbacks.saveFile(fileId, json);
    }

    private void beginDelete(String fileId) {
        pendingOp = new PendingOp(fileId, true, EditorMode.EDIT, Util.getMillis());
        setStatus(Component.translatable("gui.effectification.mappings.status.deleting"));
        refreshButtons();
        callbacks.deleteFile(fileId);
    }

    boolean isSaving(String fileId) {
        return pendingOp != null && !pendingOp.delete() && pendingOp.fileId().equals(fileId);
    }

    private void onFileResult(String fileId, boolean delete, boolean ok, String messageKey, String detail) {
        PendingOp op = pendingOp;
        if (op == null || op.delete() != delete || !op.fileId().equals(fileId)) return;
        pendingOp = null;
        if (!ok) {
            finishOp(op, false, resultMessage(messageKey).withStyle(ChatFormatting.RED), null, shorten(detail));
            return;
        }
        Component done = (delete
            ? Component.translatable("gui.effectification.mappings.status.deleted")
            : Component.translatable(
                op.mode().isOverride()
                    ? "gui.effectification.mappings.status.overridden"
                    : "gui.effectification.mappings.status.saved",
                MappingFileNames.fileNameOf(fileId)
            )
        ).withStyle(ChatFormatting.GREEN);
        if (!delete && SAVED_WITH_WARNINGS.equals(messageKey)) {
            // saved, but the server warns about something: the warning is the line, the success heads its tooltip
            finishOp(op, true, Component.translatable(SAVED_WITH_WARNINGS).withStyle(ChatFormatting.YELLOW),
                done, shorten(detail));
        } else {
            finishOp(op, true, done, null, "");
        }
    }

    /** Ends a save or delete: a saved editor closes, a failed one stays open with the message. */
    private void finishOp(PendingOp op, boolean ok, Component message, Component tooltipHead, String detail) {
        Screen screen = current();
        if (!op.delete() && screen instanceof MappingEditorScreen editor && editor.isFor(op.fileId())) {
            if (ok) {
                setStatus(message, tooltipHead, detail);
                show(this);
            } else {
                editor.showError(message, detail);
            }
        } else {
            setStatus(message, tooltipHead, detail);
        }
        if (fileList != null) refreshButtons();
        callbacks.requestFiles();
    }

    /** Gives up on a request the server never answered (an older server sends no answer). */
    static void checkTimeouts() {
        MappingsScreen root = active;
        if (root == null) return;
        long now = Util.getMillis();
        Component noResponse = Component.translatable(
            "gui.effectification.mappings.status.no_response"
        ).withStyle(ChatFormatting.RED);
        if (root.pendingOp != null && now - root.pendingOp.since() > RESPONSE_TIMEOUT_MS) {
            PendingOp op = root.pendingOp;
            root.pendingOp = null;
            root.finishOp(op, false, noResponse, null, "");
        }
        if (root.pendingFile != null && now - root.pendingFileSince > RESPONSE_TIMEOUT_MS) {
            root.pendingFile = null;
            root.setStatus(noResponse);
            if (root.fileList != null) root.refreshButtons();
        }
    }

    /** A server message: only our own result keys that have a translation; anything else reads as a write error. */
    private static net.minecraft.network.chat.MutableComponent resultMessage(String key) {
        boolean known = key != null && key.startsWith(RESULT_PREFIX)
            && net.minecraft.locale.Language.getInstance().has(key);
        return Component.translatable(known ? key : RESULT_PREFIX + "io_error");
    }

    /** One line of at most MAX_DETAIL characters. */
    static String shorten(String text) {
        if (text == null) return "";
        String t = text.replaceAll("\\s+", " ").trim();
        return t.length() <= MAX_DETAIL ? t : t.substring(0, MAX_DETAIL - 1) + "…";
    }

    void setStatus(Component text) {
        setStatus(text, null, "");
    }

    // a detail (or another first line) goes into the tooltip of the status line; such a line stays longer
    private void setStatus(Component text, Component tooltipHead, String detail) {
        status.set(text, tooltipHead, detail);
        this.statusTimer = detail.isEmpty() ? 160 : 400;
    }

    // ── Render ────────────────────────────────────────────────────────────

    @Override
    protected void renderOverlay(GuiGfx context, int mouseX, int mouseY, float delta) {

        if (!loaded || files.isEmpty()) {
            context.centeredText(
                font,
                Component.translatable(
                    loaded ? "gui.effectification.mappings.no_files" : "gui.effectification.mappings.loading"
                ),
                width / 2,
                layout.getHeaderHeight() + 24,
                0xFFA0A0A0
            );
        }

        if (statusTimer > 0 && !status.isEmpty()) {
            // Between the title and the list, so it never covers the title.
            int y = layout.getHeaderHeight() - 10;
            context.centeredText(font, status.line(font, width / 2, y, width - 20), width / 2, y, 0xFFFFFFFF);
        } else {
            status.hide();
        }
    }

    @Override
    protected boolean onKeyPressed(int keyCode, int scanCode, int modifiers) {
        // Enter in the name field creates the file.
        if ((keyCode == 257 || keyCode == 335) && newFileField.isFocused()) {
            if (createButton.active) createFile();
            return true;
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        // the line does not fade while the mouse is reading its tooltip
        if (statusTimer > 0 && !status.isHovered()) statusTimer--;
        checkTimeouts();
        if (deferredFile != null) {
            String file = deferredFile;
            String json = deferredJson;
            deferredFile = null;
            deferredJson = null;
            pendingFile = file;
            onFileContent(file, json);
        }
    }

    @Override
    public void onClose() {
        if (active == this) active = null;
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ── File list ─────────────────────────────────────────────────────────

    private class FileListWidget
        extends ObjectSelectionList<FileEntry> {

        FileListWidget() {
            super(
                Minecraft.getInstance(),
                MappingsScreen.this.width,
                MappingsScreen.this.layout.getContentHeight(),
                MappingsScreen.this.layout.getHeaderHeight(),
                24
            );
        }

        @Override
        public int getRowWidth() {
            return Math.min(320, MappingsScreen.this.width - 80);
        }

        void reload(List<MappingFileEntry> files, String reselect) {
            clearEntries();
            for (MappingFileEntry file : files) {
                FileEntry entry = new FileEntry(file);
                addEntry(entry);
                if (file.fileName().equals(reselect)) setSelected(entry);
            }
        }

        @Override
        public void setSelected(FileEntry entry) {
            super.setSelected(entry);
            MappingsScreen.this.refreshButtons();
        }
    }

    private class FileEntry extends CompatObjectEntry<FileEntry> {

        private final MappingFileEntry file;
        private long lastClickTime;

        FileEntry(MappingFileEntry file) {
            this.file = file;
        }

        @Override
        public Component getNarration() {
            return Component.literal(file.fileName());
        }

        @Override
        protected void renderEntry(
            GuiGfx context,
            int x,
            int y,
            int entryWidth,
            int entryHeight,
            int mouseX,
            int mouseY,
            boolean hovered,
            float tickDelta
        ) {
            var textRenderer = MappingsScreen.this.font;
            int textY = y + (entryHeight - 9) / 2;

            // Right-hand badge first, so the name can be clipped against it.
            Component badge = file.editable()
                ? Component.translatable("gui.effectification.mappings.world")
                : Component.translatable("gui.effectification.mappings.read_only");
            int badgeWidth = textRenderer.width(badge);
            context.text(
                textRenderer,
                badge,
                x + entryWidth - badgeWidth - 4,
                textY,
                file.editable() ? 0xFF70B070 : 0xFF808080
            );

            // "namespace/name.json" — the namespace is dimmed, since it only
            // matters when two datapacks ship a file of the same name.
            String id = file.fileName();
            String namespace = MappingFileNames.namespaceOf(id) + "/";
            String name = MappingFileNames.fileNameOf(id);

            int nameLimit = x + entryWidth - badgeWidth - 10;
            context.enableScissor(x + 4, y, Math.max(x + 4, nameLimit), y + entryHeight);
            int nsX = context.text(
                textRenderer,
                Component.literal(namespace).withStyle(ChatFormatting.DARK_GRAY),
                x + 4,
                textY,
                0xFF555555
            );
            context.text(
                textRenderer,
                Component.literal(name),
                nsX,
                textY,
                file.editable() ? 0xFFFFFFFF : 0xFFA0A0A0
            );
            context.disableScissor();
        }

        @Override
        protected boolean onClick(double mouseX, double mouseY, int button) {
            MappingsScreen.this.fileList.setSelected(this);
            long now = Util.getMillis();
            if (now - lastClickTime < 250L) {
                MappingsScreen.this.openSelected();
            }
            lastClickTime = now;
            return true;
        }
    }
}
//?} else {
/*import dev.utherhel.effectification.gui.MappingFileNames;
import dev.utherhel.effectification.network.MappingFileEntry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/^*
 * Root screen of the mappings GUI: browses the mapping datapack files that the
 * server reported and opens {@link MappingEditorScreen} for one of them.
 * <p>
 * Layout follows the vanilla three-part convention (header / scrolling body /
 * footer) so nothing is ever drawn on top of a widget, and all networking for
 * the whole GUI is funnelled through the static {@code deliver*} methods.
 ^/
public class MappingsScreen extends Screen {

    // ── Platform bridge ───────────────────────────────────────────────────

    public interface Callbacks {
        void requestFiles();
        void requestFileContent(String fileName);
        void saveFile(String fileName, String jsonContent);
        void deleteFile(String fileName);
        void requestEffectsList();
    }

    /^* Replaced by each loader's client setup; no-op until then. ^/
    private static Callbacks callbacks = new Callbacks() {
        @Override
        public void requestFiles() {}

        @Override
        public void requestFileContent(String fileName) {}

        @Override
        public void saveFile(String fileName, String jsonContent) {}

        @Override
        public void deleteFile(String fileName) {}

        @Override
        public void requestEffectsList() {}
    };

    // ── Shared client state ───────────────────────────────────────────────

    /^*
     * Effect IDs from the server. Cached statically so the search popup
     * works no matter which sub-screen is open when the packet arrives.
     ^/
    private static List<String> effectCache = List.of();

    /^* Milliseconds a save, delete or file request waits for the server's answer. ^/
    private static final long RESPONSE_TIMEOUT_MS = 10_000L;
    /^* Longest server-provided detail shown in a message. ^/
    private static final int MAX_DETAIL = 300;
    private static final String RESULT_PREFIX = "effectification.gui.result.";
    private static final String SAVED_WITH_WARNINGS = RESULT_PREFIX + "saved_with_warnings";

    /^* The root screen of the GUI while it (or one of its sub-screens) is open. ^/
    private static MappingsScreen active;

    public static void setCallbacks(Callbacks value) {
        callbacks = value;
    }

    public static Callbacks callbacks() {
        return callbacks;
    }

    /^* Forgets everything learned from the server: called when the client leaves it. ^/
    public static void clearClientState() {
        effectCache = List.of();
        if (active != null) {
            active.pendingOp = null;
            active.pendingFile = null;
            active.deferredFile = null;
            active.deferredJson = null;
        }
        active = null;
    }


    static List<String> effects() {
        return effectCache;
    }

    static void requestEffectsIfMissing() {
        if (effectCache.isEmpty()) callbacks.requestEffectsList();
    }

    // ── Static delivery (called from the loader payload handlers) ─────────

    public static void deliverOpen() {
        // A repeated open request must not throw away an editor with unsaved changes.
        Screen screen = current();
        if (screen instanceof MappingsScreen root) {
            root.requestFilesList();
            return;
        }
        if (screen instanceof MappingEditorScreen || screen instanceof MappingEntryScreen
            || screen instanceof EffectSearchScreen
            || (active != null && screen instanceof ConfirmScreen)) {
            return;
        }
        Minecraft.getInstance().setScreen(new MappingsScreen());
    }

    public static void deliverFilesList(List<MappingFileEntry> files) {
        if (active != null) active.onFilesList(files);
    }

    public static void deliverFileContent(String fileName, String json) {
        if (active != null) active.onFileContent(fileName, json);
    }

    public static void deliverEffects(List<String> effects) {
        effectCache = List.copyOf(effects);
        if (current() instanceof EffectSearchScreen search) search.setEffects(effectCache);
    }

    /^*
     * The server's answer to a save or delete; called on the client thread. Ignored when no
     * save/delete of that file is waiting. {@code messageKey} is an
     * {@code effectification.gui.result.*} translation key, {@code detail} an optional addition.
     ^/
    public static void deliverFileResult(String fileId, boolean delete, boolean ok, String messageKey, String detail) {
        if (active != null) active.onFileResult(fileId, delete, ok, messageKey, detail);
    }

    private static Screen current() {
        return Minecraft.getInstance().screen;
    }

    private static void show(Screen screen) {
        Minecraft.getInstance().setScreen(screen);
    }

    // ── Instance state ────────────────────────────────────────────────────

    private static final int HEADER_HEIGHT = 33;
    private static final int FOOTER_HEIGHT = 60;
    /^* Total width of the footer's row 2 — the grid column both rows share. ^/
    private static final int ROW_WIDTH = 398;

    private FileListWidget fileList;
    private EditBox newFileField;
    private Button createButton, editButton, deleteButton;
    private Button refreshButton, doneButton;

    private List<MappingFileEntry> files = List.of();
    private final StatusText status = new StatusText();
    private int statusTimer;

    /^* False until the server's first file list arrives. ^/
    private boolean loaded;
    /^* File whose content was requested and has not arrived yet, or null. ^/
    private String pendingFile;
    private long pendingFileSince;
    /^* A save or delete waiting for the server's answer, or null. ^/
    private PendingOp pendingOp;
    /^* File content that arrived while another screen was shown; opened on return. ^/
    private String deferredFile, deferredJson;

    private record PendingOp(String fileId, boolean delete, EditorMode mode, long since) {}

    public MappingsScreen() {
        super(Component.translatable("gui.effectification.mappings.title"));
        active = this;
    }

    // ── Init ──────────────────────────────────────────────────────────────

    @Override
    protected void init() {
        fileList = new FileListWidget();

        newFileField = new EditBox(
            font,
            0,
            0,
            168,
            20,
            Component.translatable("gui.effectification.mappings.file_name")
        );
        newFileField.setMaxLength(MappingFileNames.MAX_NAME_LENGTH);
        newFileField.setHint(
            Component.translatable(
                "gui.effectification.mappings.file_name_hint"
            ).withStyle(ChatFormatting.DARK_GRAY)
        );
        newFileField.setFilter(MappingFileNames::isTypeable);
        newFileField.setResponder(value -> refreshButtons());

        createButton = Button.builder(
            Component.translatable("gui.effectification.mappings.new_file"),
            b -> createFile()
        ).bounds(0, 0, 80, 20).build();

        editButton = Button.builder(
            Component.translatable("gui.effectification.mappings.edit"),
            b -> openSelected()
        ).bounds(0, 0, 74, 20).build();

        deleteButton = Button.builder(
            Component.translatable("gui.effectification.mappings.delete"),
            b -> confirmDelete()
        ).bounds(0, 0, 74, 20).build();

        refreshButton = Button.builder(
            Component.translatable("gui.effectification.mappings.refresh"),
            b -> requestFilesList()
        ).bounds(0, 0, 64, 20).build();

        doneButton = Button.builder(
            CommonComponents.GUI_DONE, b -> onClose()
        ).bounds(0, 0, 58, 20).build();

        addRenderableWidget(fileList);
        addRenderableWidget(newFileField);
        addRenderableWidget(createButton);
        addRenderableWidget(editButton);
        addRenderableWidget(deleteButton);
        addRenderableWidget(refreshButton);
        addRenderableWidget(doneButton);
        addRenderableWidget(status.hoverArea(font));

        refreshPositions();
        refreshButtons();

        callbacks.requestFiles();
        requestEffectsIfMissing();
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
        int footerX = (width - ROW_WIDTH) / 2;
        int row1Y = height - FOOTER_HEIGHT + 7;
        int row2Y = height - FOOTER_HEIGHT + 33;
        //? if >=1.20.3 {
        fileList.setRectangle(width, height - HEADER_HEIGHT - FOOTER_HEIGHT, 0, HEADER_HEIGHT);
        //?} else {
        /^fileList.updateSize(width, height, HEADER_HEIGHT, height - FOOTER_HEIGHT);
        ^///?}
        newFileField.setPosition(footerX, row1Y);
        createButton.setPosition(footerX + 176, row1Y);
        editButton.setPosition(footerX, row2Y);
        deleteButton.setPosition(footerX + 82, row2Y);
        refreshButton.setPosition(footerX + 268, row2Y);
        doneButton.setPosition(footerX + 340, row2Y);
    }

    /^* Keeps button enablement in sync with the current selection. ^/
    private void refreshButtons() {
        MappingFileEntry selected = selectedFile();
        boolean idle = pendingFile == null && pendingOp == null;
        editButton.active = selected != null && idle;
        deleteButton.active = selected != null && selected.editable() && idle;
        createButton.active = loaded && idle && !newFileField.getValue().isBlank();

        boolean override = selected != null && !selected.editable();
        editButton.setMessage(
            Component.translatable(
                override
                    ? "gui.effectification.mappings.override"
                    : "gui.effectification.mappings.edit"
            )
        );
        editButton.setTooltip(
            override
                ? Tooltip.create(
                    Component.translatable(
                        "gui.effectification.mappings.override_tooltip"
                    )
                )
                : null
        );

        if (override) {
            deleteButton.setTooltip(
                Tooltip.create(
                    Component.translatable(
                        "gui.effectification.mappings.read_only_tooltip"
                    )
                )
            );
        } else {
            deleteButton.setTooltip(null);
        }
    }

    private MappingFileEntry selectedFile() {
        FileEntry entry = fileList == null ? null : fileList.getSelected();
        return entry == null ? null : entry.file;
    }

    // ── Actions ───────────────────────────────────────────────────────────

    private void requestFilesList() {
        callbacks.requestFiles();
    }

    private void createFile() {
        if (!loaded || pendingFile != null || pendingOp != null) return;
        String fileName = MappingFileNames.normalizeTypedName(
            newFileField.getValue()
        );
        if (fileName == null) {
            setStatus(
                Component.translatable(
                    "gui.effectification.mappings.status.invalid_name"
                ).withStyle(ChatFormatting.RED)
            );
            return;
        }
        String id = MappingFileNames.defaultId(fileName);
        for (MappingFileEntry file : files) {
            if (file.fileName().equalsIgnoreCase(id)) {
                setStatus(
                    Component.translatable(
                        "gui.effectification.mappings.status.exists",
                        fileName
                    ).withStyle(ChatFormatting.RED)
                );
                return;
            }
        }
        newFileField.setValue("");
        List<EditableMapping> entries = new ArrayList<>();
        entries.add(new EditableMapping());
        minecraft.setScreen(
            new MappingEditorScreen(this, id, entries, null, EditorMode.EDIT)
        );
    }

    private void openSelected() {
        MappingFileEntry file = selectedFile();
        if (file == null || pendingFile != null || pendingOp != null) return;
        pendingFile = file.fileName();
        pendingFileSince = Util.getMillis();
        refreshButtons();
        setStatus(Component.translatable("gui.effectification.mappings.loading"));
        callbacks.requestFileContent(file.fileName());
        requestEffectsIfMissing();
    }

    private void confirmDelete() {
        MappingFileEntry file = selectedFile();
        if (file == null || !file.editable() || pendingOp != null) return;
        minecraft.setScreen(
            new ConfirmScreen(
                confirmed -> {
                    if (confirmed) {
                        beginDelete(file.fileName());
                    }
                    minecraft.setScreen(this);
                },
                Component.translatable(
                    "gui.effectification.mappings.confirm_delete"
                ),
                Component.literal(file.fileName())
            )
        );
    }

    // ── Data in ───────────────────────────────────────────────────────────

    private void onFilesList(List<MappingFileEntry> newFiles) {
        this.files = List.copyOf(newFiles);
        this.loaded = true;
        String previous = selectedFile() == null
            ? null
            : selectedFile().fileName();
        fileList.reload(files, previous);
        refreshButtons();
    }

    private void onFileContent(String fileName, String json) {
        // Answers for a file nobody waits for any more (another file, a timeout) are dropped.
        if (pendingFile == null || !pendingFile.equals(fileName)) return;
        pendingFile = null;
        refreshButtons();
        if (current() != this) {
            // A confirmation or another screen is shown: open the file once the user is back.
            deferredFile = fileName;
            deferredJson = json;
            return;
        }
        MappingFileEntry file = null;
        for (MappingFileEntry candidate : files) {
            if (candidate.fileName().equals(fileName)) {
                file = candidate;
                break;
            }
        }
        EditorMode mode = file != null && file.editable()
            ? EditorMode.EDIT
            : EditorMode.OVERRIDE;

        EditableMapping.FileData data;
        try {
            data = EditableMapping.parseFile(json);
        } catch (Exception e) {
            setStatus(
                Component.translatable(
                    "gui.effectification.mappings.status.parse_error",
                    MappingFileNames.fileNameOf(fileName)
                ).withStyle(ChatFormatting.RED),
                null,
                shorten(dev.utherhel.effectification.config.EffectificationConfig.reason(e))
            );
            return;
        }
        status.clear();
        minecraft.setScreen(
            new MappingEditorScreen(this, fileName, data.entries(), data.root(), mode)
        );
    }

    /^* Sends a save; the editor stays open until the server answers (or the wait times out). ^/
    void beginSave(String fileId, String json, EditorMode mode) {
        pendingOp = new PendingOp(fileId, false, mode, Util.getMillis());
        callbacks.saveFile(fileId, json);
    }

    private void beginDelete(String fileId) {
        pendingOp = new PendingOp(fileId, true, EditorMode.EDIT, Util.getMillis());
        setStatus(Component.translatable("gui.effectification.mappings.status.deleting"));
        refreshButtons();
        callbacks.deleteFile(fileId);
    }

    boolean isSaving(String fileId) {
        return pendingOp != null && !pendingOp.delete() && pendingOp.fileId().equals(fileId);
    }

    private void onFileResult(String fileId, boolean delete, boolean ok, String messageKey, String detail) {
        PendingOp op = pendingOp;
        if (op == null || op.delete() != delete || !op.fileId().equals(fileId)) return;
        pendingOp = null;
        if (!ok) {
            finishOp(op, false, resultMessage(messageKey).withStyle(ChatFormatting.RED), null, shorten(detail));
            return;
        }
        Component done = (delete
            ? Component.translatable("gui.effectification.mappings.status.deleted")
            : Component.translatable(
                op.mode().isOverride()
                    ? "gui.effectification.mappings.status.overridden"
                    : "gui.effectification.mappings.status.saved",
                MappingFileNames.fileNameOf(fileId)
            )
        ).withStyle(ChatFormatting.GREEN);
        if (!delete && SAVED_WITH_WARNINGS.equals(messageKey)) {
            // saved, but the server warns about something: the warning is the line, the success heads its tooltip
            finishOp(op, true, Component.translatable(SAVED_WITH_WARNINGS).withStyle(ChatFormatting.YELLOW),
                done, shorten(detail));
        } else {
            finishOp(op, true, done, null, "");
        }
    }

    /^* Ends a save or delete: a saved editor closes, a failed one stays open with the message. ^/
    private void finishOp(PendingOp op, boolean ok, Component message, Component tooltipHead, String detail) {
        Screen screen = current();
        if (!op.delete() && screen instanceof MappingEditorScreen editor && editor.isFor(op.fileId())) {
            if (ok) {
                setStatus(message, tooltipHead, detail);
                show(this);
            } else {
                editor.showError(message, detail);
            }
        } else {
            setStatus(message, tooltipHead, detail);
        }
        if (fileList != null) refreshButtons();
        callbacks.requestFiles();
    }

    /^* Gives up on a request the server never answered (an older server sends no answer). ^/
    static void checkTimeouts() {
        MappingsScreen root = active;
        if (root == null) return;
        long now = Util.getMillis();
        Component noResponse = Component.translatable(
            "gui.effectification.mappings.status.no_response"
        ).withStyle(ChatFormatting.RED);
        if (root.pendingOp != null && now - root.pendingOp.since() > RESPONSE_TIMEOUT_MS) {
            PendingOp op = root.pendingOp;
            root.pendingOp = null;
            root.finishOp(op, false, noResponse, null, "");
        }
        if (root.pendingFile != null && now - root.pendingFileSince > RESPONSE_TIMEOUT_MS) {
            root.pendingFile = null;
            root.setStatus(noResponse);
            if (root.fileList != null) root.refreshButtons();
        }
    }

    /^* A server message: only our own result keys that have a translation; anything else reads as a write error. ^/
    private static net.minecraft.network.chat.MutableComponent resultMessage(String key) {
        boolean known = key != null && key.startsWith(RESULT_PREFIX)
            && net.minecraft.locale.Language.getInstance().has(key);
        return Component.translatable(known ? key : RESULT_PREFIX + "io_error");
    }

    /^* One line of at most MAX_DETAIL characters. ^/
    static String shorten(String text) {
        if (text == null) return "";
        String t = text.replaceAll("\\s+", " ").trim();
        return t.length() <= MAX_DETAIL ? t : t.substring(0, MAX_DETAIL - 1) + "…";
    }

    void setStatus(Component text) {
        setStatus(text, null, "");
    }

    // a detail (or another first line) goes into the tooltip of the status line; such a line stays longer
    private void setStatus(Component text, Component tooltipHead, String detail) {
        status.set(text, tooltipHead, detail);
        this.statusTimer = detail.isEmpty() ? 160 : 400;
    }

    // ── Render ────────────────────────────────────────────────────────────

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

        if (!loaded || files.isEmpty()) {
            context.drawCenteredString(
                font,
                Component.translatable(
                    loaded ? "gui.effectification.mappings.no_files" : "gui.effectification.mappings.loading"
                ),
                width / 2,
                HEADER_HEIGHT + 24,
                0xFFA0A0A0
            );
        }

        if (statusTimer > 0 && !status.isEmpty()) {
            // Between the title and the list, so it never covers the title.
            int y = HEADER_HEIGHT - 10;
            context.drawCenteredString(font, status.line(font, width / 2, y, width - 20), width / 2, y, 0xFFFFFFFF);
        } else {
            status.hide();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Enter in the name field creates the file.
        if ((keyCode == 257 || keyCode == 335) && newFileField.isFocused()) {
            if (createButton.active) createFile();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void tick() {
        super.tick();
        // the line does not fade while the mouse is reading its tooltip
        if (statusTimer > 0 && !status.isHovered()) statusTimer--;
        checkTimeouts();
        if (deferredFile != null) {
            String file = deferredFile;
            String json = deferredJson;
            deferredFile = null;
            deferredJson = null;
            pendingFile = file;
            onFileContent(file, json);
        }
    }

    @Override
    public void onClose() {
        if (active == this) active = null;
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ── File list ─────────────────────────────────────────────────────────

    private class FileListWidget
        extends ObjectSelectionList<FileEntry> {

        FileListWidget() {
            super(
                Minecraft.getInstance(),
                MappingsScreen.this.width,
                //? if >=1.20.3 {
                MappingsScreen.this.height - HEADER_HEIGHT - FOOTER_HEIGHT,
                HEADER_HEIGHT,
                //?} else {
                /^MappingsScreen.this.height,
                HEADER_HEIGHT,
                MappingsScreen.this.height - FOOTER_HEIGHT,
                ^///?}
                24
            );
        }

        @Override
        public int getRowWidth() {
            return Math.min(320, MappingsScreen.this.width - 80);
        }

        protected int getScrollbarPosition() {
            return width / 2 + getRowWidth() / 2 + 10;
        }

        void reload(List<MappingFileEntry> files, String reselect) {
            clearEntries();
            for (MappingFileEntry file : files) {
                FileEntry entry = new FileEntry(file);
                addEntry(entry);
                if (file.fileName().equals(reselect)) setSelected(entry);
            }
        }

        @Override
        public void setSelected(FileEntry entry) {
            super.setSelected(entry);
            MappingsScreen.this.refreshButtons();
        }
    }

    private class FileEntry extends ObjectSelectionList.Entry<FileEntry> {

        private final MappingFileEntry file;
        private long lastClickTime;

        FileEntry(MappingFileEntry file) {
            this.file = file;
        }

        @Override
        public Component getNarration() {
            return Component.literal(file.fileName());
        }

        @Override
        public void render(
            GuiGraphics context,
            int index,
            int y,
            int x,
            int entryWidth,
            int entryHeight,
            int mouseX,
            int mouseY,
            boolean hovered,
            float tickDelta
        ) {
            var textRenderer = MappingsScreen.this.font;
            int textY = y + (entryHeight - 9) / 2;

            // Right-hand badge first, so the name can be clipped against it.
            Component badge = file.editable()
                ? Component.translatable("gui.effectification.mappings.world")
                : Component.translatable("gui.effectification.mappings.read_only");
            int badgeWidth = textRenderer.width(badge);
            context.drawString(
                textRenderer,
                badge,
                x + entryWidth - badgeWidth - 4,
                textY,
                file.editable() ? 0xFF70B070 : 0xFF808080
            );

            // "namespace/name.json" — the namespace is dimmed, since it only
            // matters when two datapacks ship a file of the same name.
            String id = file.fileName();
            String namespace = MappingFileNames.namespaceOf(id) + "/";
            String name = MappingFileNames.fileNameOf(id);

            int nameLimit = x + entryWidth - badgeWidth - 10;
            context.enableScissor(x + 4, y, Math.max(x + 4, nameLimit), y + entryHeight);
            int nsX = context.drawString(
                textRenderer,
                Component.literal(namespace).withStyle(ChatFormatting.DARK_GRAY),
                x + 4,
                textY,
                0xFF555555
            );
            context.drawString(
                textRenderer,
                Component.literal(name),
                nsX,
                textY,
                file.editable() ? 0xFFFFFFFF : 0xFFA0A0A0
            );
            context.disableScissor();
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            MappingsScreen.this.fileList.setSelected(this);
            long now = Util.getMillis();
            if (now - lastClickTime < 250L) {
                MappingsScreen.this.openSelected();
            }
            lastClickTime = now;
            return true;
        }
    }
}
*///?}
