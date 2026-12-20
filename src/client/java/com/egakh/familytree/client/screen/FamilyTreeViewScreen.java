package com.egakh.familytree.client.screen;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;
import com.egakh.familytree.network.payloads.RenamePetRequest;
import com.egakh.familytree.network.payloads.LocatePetRequest;
import com.egakh.familytree.network.payloads.WaypointRequest;
import com.egakh.familytree.client.integration.MapWaypoints;
import com.egakh.familytree.client.export.FramedTreeImage;
import com.egakh.familytree.client.export.TreeImageExporter;
import com.egakh.familytree.frame.FrameGrid;
import com.egakh.familytree.frame.FrameUploads;
import com.egakh.familytree.network.payloads.FrameResult;
import com.egakh.familytree.network.payloads.FrameTileRequest;
import com.egakh.familytree.permissions.FamilyTreePermission;
import com.egakh.familytree.client.export.PetPortraits;
import com.egakh.familytree.client.export.PortraitCapture;
import com.egakh.familytree.permissions.PetAccess;
import java.util.concurrent.CompletableFuture;
import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.client.platform.ClientTransport;
import com.egakh.familytree.client.settings.FamilyTreeClientSettings;
import com.egakh.familytree.breeding.BreedingPair;
import com.egakh.familytree.breeding.PlanText;
import com.egakh.familytree.util.Genealogy;
import com.egakh.familytree.util.Kinship;
import com.egakh.familytree.util.KinshipText;
import com.egakh.familytree.util.PetNames;
import com.egakh.familytree.util.HorseStatUnits.Trend;
import com.egakh.familytree.util.MissingParents;
import com.egakh.familytree.util.VariantText;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class FamilyTreeViewScreen extends FamilyTreeScreen {

    private final Screen parent;
    private FamilyTreeSnapshotPayload snapshot;
    private final boolean example;
    private final UUID focusId;
    private final String aggregateSpeciesId;
    private final List<UUID> forestIds;
    private final UUID relationFirst, relationSecond;
    private Kinship kinship;
    private UUID compareId;
    private Set<UUID> relationPath = Set.of();
    /** The comparison's sentences, worked out when the comparison changes rather than every frame. */
    private List<Component> relationText = List.of();
    /** Guidance under the relationship; it gives way on short canvases so the panel stays off the cards. */
    private List<Component> relationHints = List.of();
    private Button planButton;

    private final Map<UUID, AnimalRecord> records = new HashMap<>();
    private final Map<UUID, List<UUID>> childIndex = new HashMap<>();
    private final Map<UUID, Integer> generations = new HashMap<>();
    private final Map<UUID, TreeCard> cards = new HashMap<>();
    /** The height the last layout gave its cards, tried first so most layouts run once. */
    private int cardHeight = TreeLayout.NODE_HEIGHT;
    /** A species view shows its families a page at a time, so a farm of thousands opens at a readable zoom. */
    private static final int FOREST_PAGE_CARDS = 40;
    private int canvasTop = 106;
    private TreeToolbar.Layout toolbar;
    private final TreeViewport viewport = new TreeViewport();
    private List<List<UUID>> forestPages = List.of();
    /** The index of each page's first family, then the number of families. */
    private int[] pageFamilies = {0};
    private int page;
    private Button previousPage, nextPage;
    private TreeToolbar.Slot pageSlot;
    private EditBox find;
    private int findIndex;
    private final Set<UUID> olderShown = new HashSet<>();
    private final Set<UUID> youngerShown = new HashSet<>();
    private final Set<UUID> collapsed = new HashSet<>();
    private TreeLayout.Result fullTree;
    private TreeLayout.Result tree;
    private UUID selectedId;
    private Button centerButton;
    private Button branchButton;
    private Button expandAllButton;
    private Button renameButton;
    private Button locateButton;
    private Button waypointButton;
    private Button exportButton;
    private Button frameButton;
    private TreeLayout.Result frameTooltipTree;
    private boolean frameTooltipCreative;
    private UUID frameRequest;
    private int frameTicks, frameColumns, frameRows;
    private Button parentsButton, folderButton;
    private Button moreButton;
    private final List<net.minecraft.client.gui.components.AbstractWidget> drawerWidgets = new ArrayList<>();
    private boolean drawerOpen;
    private int canvasWidth;
    private int footerFloor = Integer.MAX_VALUE;
    private java.nio.file.Path exportedFile;
    private Component status = Component.empty();
    private boolean exporting;
    private PortraitCapture portraitCapture;
    private static final int FRAME_REPLY_TICKS = 200;
    private boolean dragging = false;
    private double lastMouseX;
    private double lastMouseY;
    private int statsLeft, statsTop, statsRight, statsBottom;

    public FamilyTreeViewScreen(Screen parent, FamilyTreeSnapshotPayload snapshot, UUID focusId) {
        super(Component.translatable("familytree.screen.view.title", nameIn(snapshot, focusId)));
        this.parent = parent;
        this.snapshot = snapshot;
        this.example = ExampleFamily.readOnly(snapshot);
        this.focusId = focusId;
        this.selectedId = focusId;
        this.aggregateSpeciesId = null;
        this.forestIds = null;
        this.relationFirst = this.relationSecond = null;
        loadRecords();
    }

    private FamilyTreeViewScreen(Screen parent, FamilyTreeSnapshotPayload snapshot, String aggregateSpeciesId, Component title) {
        super(title);
        this.parent = parent;
        this.snapshot = snapshot;
        this.example = ExampleFamily.readOnly(snapshot);
        this.focusId = null;
        this.aggregateSpeciesId = aggregateSpeciesId;
        this.forestIds = null;
        this.relationFirst = this.relationSecond = null;
        loadRecords();
    }

    private FamilyTreeViewScreen(Screen parent, FamilyTreeSnapshotPayload snapshot, UUID first, UUID second) {
        super(Component.translatable("familytree.kin.title", nameIn(snapshot, first), nameIn(snapshot, second)));
        this.parent = parent;
        this.snapshot = snapshot;
        this.example = ExampleFamily.readOnly(snapshot);
        this.focusId = null;
        this.aggregateSpeciesId = null;
        this.relationFirst = first;
        this.relationSecond = second;
        loadRecords();
        Set<UUID> shown = new java.util.LinkedHashSet<>(kinship.path(first, second));
        shown.add(first);
        shown.add(second);
        shown.removeIf(id -> !records.containsKey(id));
        this.forestIds = List.copyOf(shown);
        this.selectedId = first;
        this.compareId = second;
        updateRelation();
    }

    /** The two animals and everyone on the shortest routes to their nearest shared ancestors. */
    public static FamilyTreeViewScreen forRelationship(Screen parent, FamilyTreeSnapshotPayload snapshot, UUID first, UUID second) {
        return new FamilyTreeViewScreen(parent, snapshot, first, second);
    }

    private static String nameIn(FamilyTreeSnapshotPayload snapshot, UUID id) {
        return snapshot.records().stream().filter(r -> r.id().equals(id)).findFirst()
                .map(r -> PetNames.isolate(r.name())).orElse("?");
    }

    /** Built from the current records, so a rename shows at once. Exports leave out the isolate marks. */
    private Component currentTitle(boolean isolated) {
        if (example) return Component.translatable("familytree.example.title");
        AnimalRecord focus = records.get(focusId);
        if (focus != null) return Component.translatable("familytree.screen.view.title", shown(focus.name(), isolated));
        AnimalRecord first = records.get(relationFirst), second = records.get(relationSecond);
        if (first != null && second != null)
            return Component.translatable("familytree.kin.title", shown(first.name(), isolated), shown(second.name(), isolated));
        return this.title;
    }

    private static String shown(String name, boolean isolated) {
        return isolated ? PetNames.isolate(name) : name;
    }

    /** The made-up family the browser offers while a history is near-empty. Its tree is read-only. */
    public static FamilyTreeViewScreen example(Screen parent) {
        return new FamilyTreeViewScreen(parent, ExampleFamily.snapshot(), ExampleFamily.focus());
    }

    public static FamilyTreeViewScreen forSpecies(Screen parent, FamilyTreeSnapshotPayload snapshot,
                                                  String speciesId, Component title) {
        return new FamilyTreeViewScreen(parent, snapshot, speciesId, title);
    }

    public void applySnapshot(FamilyTreeSnapshotPayload updated) {
        if (example) return;
        snapshot = updated;
        records.clear(); childIndex.clear(); generations.clear();
        loadRecords();
        updateRelation();
        fullTree = null;
        collapsed.clear();
        clearWidgets();
        init();
    }

    private void loadRecords() {
        for (AnimalRecord r : snapshot.records()) {
            records.put(r.id(), r);
        }
        for (AnimalRecord r : snapshot.records()) {
            if (r.parentA() != null) {
                childIndex.computeIfAbsent(r.parentA(), k -> new ArrayList<>()).add(r.id());
            }
            if (r.parentB() != null) {
                childIndex.computeIfAbsent(r.parentB(), k -> new ArrayList<>()).add(r.id());
            }
        }
        generations.putAll(Genealogy.computeGenerations(records));
        kinship = new Kinship(records);
    }

    private void updateRelation() {
        boolean comparing = compareId != null && selectedId != null && !compareId.equals(selectedId)
                && records.containsKey(compareId) && records.containsKey(selectedId);
        if (!comparing) compareId = null;
        relationPath = comparing ? kinship.path(selectedId, compareId) : Set.of();
        relationText = List.of();
        relationHints = List.of();
        if (!comparing) return;
        AnimalRecord a = records.get(selectedId), b = records.get(compareId);
        List<Component> text = new ArrayList<>();
        List<Component> hints = new ArrayList<>();
        text.add(KinshipText.describe(kinship.relation(a.id(), b.id()), PetNames.isolate(a.name()), PetNames.isolate(b.name())));
        if (BreedingPair.canBreed(a.speciesId(), b.speciesId())) {
            text.add(KinshipText.inbreeding(PlanText.baby(BreedingPair.foalSpecies(a.speciesId(), b.speciesId())),
                    kinship.foalInbreeding(a.id(), b.id())));
            if (!example && !a.deceased() && !b.deceased()) hints.add(Component.translatable("familytree.kin.plan_hint"));
        }
        hints.add(Component.translatable("familytree.kin.compare_hint"));
        relationText = text;
        relationHints = hints;
    }

    @Override
    protected void init() {
        dragging = false;
        // Another screen may have renamed an animal or changed what cards show.
        updateRelation();
        double centreX = Double.NaN, centreY = 0;
        if (fullTree != null && toolbar != null) {
            centreX = (canvasRight() / 2.0 - viewport.panX) / viewport.zoom;
            centreY = ((canvasTop + canvasBottom()) / 2.0 - viewport.panY) / viewport.zoom;
        }
        this.addRenderableWidget(Button.builder(Component.translatable("familytree.screen.back"),
                        b -> onClose())
                .bounds(8, 8, 60, 18).build());
        if (fullTree == null) buildTree();
        else refreshCards();
        addTools();
        if (Double.isNaN(centreX)) fitTree();
        else viewport.center(centreX, centreY, 0, canvasRight(), canvasTop, canvasBottom());
        updateControls();
    }

    /** One tool: its width, its rank for the compact row, and what it adds at the slot it gets. */
    private record Tool(int width, int rank, boolean titleRow, java.util.function.Consumer<TreeToolbar.Slot> place) {
        Tool(int width, int rank, java.util.function.Consumer<TreeToolbar.Slot> place) {
            this(width, rank, false, place);
        }
    }

    /**
     * Lays the tool buttons out to fit the window: rows above the tree, or one row and a drawer in a short window. The
     * example family is read-only, so it shows only the tools that move around the tree.
     */
    private void addTools() {
        if (portraitCapture != null) portraitCapture.relayout();
        boolean maps = !example && MapWaypoints.available();
        boolean frames = !example && ClientTransport.canSend(FrameTileRequest.TYPE);
        boolean paged = forestPages.size() > 1;
        renameButton = planButton = locateButton = waypointButton = exportButton = frameButton = parentsButton = folderButton = null;
        previousPage = nextPage = null;
        pageSlot = null;
        drawerWidgets.clear();
        List<Tool> tools = new ArrayList<>();
        if (!example) {
            tools.add(new Tool(planButtonWidth(), 4, true, slot -> {
                planButton = tool(slot, "familytree.planner.button", button -> {
                    if (selectedId != null && this.minecraft != null)
                        this.minecraft.setScreen(new BreedingPlannerScreen(this, snapshot, selectedId, compareId));
                });
                planButton.setTooltip(Tooltip.create(Component.translatable("familytree.planner.button.hint")));
            }));
            tools.add(new Tool(64, 9, true, slot -> renameButton = tool(slot, "familytree.rename.button", button -> {
                AnimalRecord selected = records.get(selectedId);
                if (selected != null && this.minecraft != null) this.minecraft.setScreen(new RenamePetScreen(this, selected));
            })));
        }
        tools.add(new Tool(toolWidth("familytree.screen.tree.fit"), 2,
                slot -> tool(slot, "familytree.screen.tree.fit", b -> fitTree())));
        tools.add(new Tool(toolWidth("familytree.screen.tree.center"), 3,
                slot -> centerButton = tool(slot, "familytree.screen.tree.center", b -> centerSelected())));
        tools.add(new Tool(toolWidth("familytree.screen.tree.collapse", "familytree.screen.tree.expand"), 6, slot -> {
            branchButton = tool(slot, "familytree.screen.tree.collapse", b -> toggleBranch());
            branchButton.setTooltip(Tooltip.create(Component.translatable("familytree.screen.tree.branch_hint")));
        }));
        tools.add(new Tool(toolWidth("familytree.screen.tree.expand_all"), 7,
                slot -> expandAllButton = tool(slot, "familytree.screen.tree.expand_all", b -> {
                    collapsed.clear();
                    rebuildTree(null);
                })));
        if (!example) {
            tools.add(new Tool(toolWidth("familytree.locate.button"), 5,
                    slot -> locateButton = tool(slot, "familytree.locate.button", button -> {
                        if (selectedId == null) return;
                        ClientTransport.send(new LocatePetRequest(selectedId));
                        leaveForWorld();
                    })));
        }
        if (maps) {
            tools.add(new Tool(toolWidth("familytree.waypoint.button"), 12, slot -> {
                waypointButton = tool(slot, "familytree.waypoint.button", button -> {
                    AnimalRecord selected = records.get(selectedId);
                    if (selected == null) return;
                    MapWaypoints.request(selected);
                    leaveForWorld();
                });
                waypointButton.setTooltip(Tooltip.create(Component.translatable("familytree.waypoint.tooltip", MapWaypoints.targetNames())));
            }));
        }
        if (!example) {
            tools.add(new Tool(toolWidth("familytree.export.button"), 10,
                    slot -> exportButton = tool(slot, "familytree.export.button", button -> exportTree())));
        }
        if (frames) {
            tools.add(new Tool(toolWidth("familytree.frame.button"), 11, slot -> {
                frameButton = tool(slot, "familytree.frame.button", button -> frameTree());
                frameButton.setTooltip(Tooltip.create(Component.translatable("familytree.frame.tooltip")));
                frameTooltipTree = null;
            }));
        }
        if (!example) {
            tools.add(new Tool(toolWidth("familytree.parents.button", "familytree.parents.edit_button"), 8,
                    slot -> parentsButton = tool(slot, "familytree.parents.button", button -> {
                        AnimalRecord selected = records.get(selectedId);
                        if (selected != null) minecraft.setScreen(new ParentLinksScreen(this, snapshot, selected));
                    })));
            tools.add(new Tool(toolWidth("familytree.refresh"), 13,
                    slot -> tool(slot, "familytree.refresh",
                            button -> FamilyTreeClient.requestSnapshot(snapshot.viewingAll()))));
            tools.add(new Tool(toolWidth("familytree.export.open_folder"), 14,
                    slot -> folderButton = tool(slot, "familytree.export.open_folder", button -> {
                        if (exportedFile == null) return;
                        //? if >=26.3 {
                        /*com.mojang.blaze3d.Blaze3D.openPath(exportedFile.getParent());
                        *///?} else {
                        net.minecraft.util.Util.getPlatform().openFile(exportedFile.getParent().toFile());
                        //?}
                    })));
        }
        if (paged) {
            int pageText = 0;
            for (int i = 0; i < forestPages.size(); i++) pageText = Math.max(pageText, this.font.width(pageLabel(i)));
            tools.add(new Tool(48 + pageText + 8, 0, slot -> {
                previousPage = drawerAware(slot, addRenderableWidget(Button.builder(Component.literal("<"), button -> turnPage(-1))
                        .bounds(slot.x(), slot.y(), 20, 18).build()));
                nextPage = drawerAware(slot, addRenderableWidget(Button.builder(Component.literal(">"), button -> turnPage(1))
                        .bounds(slot.x() + slot.width() - 20, slot.y(), 20, 18).build()));
                pageSlot = slot;
            }));
        }
        if (aggregateSpeciesId != null) {
            tools.add(new Tool(110, 1, slot -> {
                String previous = find == null ? "" : find.getValue();
                find = new EditBox(this.font, slot.x() + 1, slot.y() + 1, slot.width() - 2, 16,
                        Component.translatable("familytree.screen.tree.find"));
                find.setMaxLength(64);
                find.setValue(previous);
                find.setHint(Component.translatable("familytree.screen.tree.find"));
                find.setResponder(text -> findNext(false));
                drawerAware(slot, addRenderableWidget(find));
            }));
        }
        int[] widths = tools.stream().mapToInt(Tool::width).toArray();
        int[] ranks = tools.stream().mapToInt(Tool::rank).toArray();
        boolean[] titleRow = new boolean[tools.size()];
        for (int i = 0; i < titleRow.length; i++) titleRow[i] = tools.get(i).titleRow();
        int titleRoom = Math.min(this.font.width(currentTitle(true)), Math.max(60, this.width / 4));
        toolbar = TreeToolbar.arrange(widths, ranks, titleRow, toolWidth("familytree.screen.more"),
                TITLE_LEFT + titleRoom + TreeToolbar.MARGIN, this.width, this.height);
        canvasTop = toolbar.canvasTop();
        canvasWidth = this.width;
        refreshFooterFloor();
        for (int i = 0; i < tools.size(); i++) tools.get(i).place().accept(toolbar.slots().get(i));
        if (toolbar.compact()) {
            TreeToolbar.Slot slot = toolbar.more();
            moreButton = addRenderableWidget(Button.builder(Component.translatable("familytree.screen.more"),
                    button -> showDrawer(!drawerOpen)).bounds(slot.x(), slot.y(), slot.width(), 18).build());
        } else {
            moreButton = null;
        }
        showDrawer(drawerOpen && toolbar.compact());
    }

    private int toolWidth(String... keys) {
        int width = 0;
        for (String key : keys) width = Math.max(width, this.font.width(Component.translatable(key)));
        return Math.max(40, width + 16);
    }

    /** Every tool closes the drawer, so the tree it changed is in view. */
    private Button tool(TreeToolbar.Slot slot, String key, Button.OnPress action) {
        Button button = addRenderableWidget(Button.builder(Component.translatable(key), pressed -> {
                    showDrawer(false);
                    action.onPress(pressed);
                }).bounds(slot.x(), slot.y(), slot.width(), 18).build());
        return drawerAware(slot, button);
    }

    private <T extends net.minecraft.client.gui.components.AbstractWidget> T drawerAware(TreeToolbar.Slot slot, T widget) {
        if (slot.inDrawer()) drawerWidgets.add(widget);
        return widget;
    }

    private void showDrawer(boolean open) {
        drawerOpen = open && portraitCapture == null;
        for (var widget : drawerWidgets) setVisible(widget, drawerOpen);
        if (!drawerOpen && find != null && drawerWidgets.contains(find) && getFocused() == find) setFocused(null);
    }

    private boolean overDrawer(double x, double y) {
        return drawerOpen && toolbar != null && toolbar.drawer() != null && toolbar.drawer().contains(x, y);
    }

    private boolean singlePetTree() {
        return focusId != null && aggregateSpeciesId == null && forestIds == null;
    }

    /** Lays out the whole tree for the current page and depth, then hides collapsed branches. */
    private void buildTree() {
        if (aggregateSpeciesId != null) paginate();
        fullTree = layoutAll(cardHeight);
        int height = buildCards(fullTree);
        if (height != fullTree.cardHeight) fullTree = layoutAll(height);
        cardHeight = height;
        tree = layoutShown(fullTree);
    }

    private void paginate() {
        List<UUID> includedIds = snapshot.records().stream()
                .filter(r -> aggregateSpeciesId.equals(r.speciesId()))
                .map(AnimalRecord::id)
                .toList();
        List<List<UUID>> families = TreeLayout.families(includedIds, records, childIndex);
        forestPages = TreeLayout.pages(families, FOREST_PAGE_CARDS);
        pageFamilies = new int[forestPages.size() + 1];
        for (int i = 0, family = 0; i < forestPages.size(); i++) {
            pageFamilies[i] = family;
            for (int cards = 0; cards < forestPages.get(i).size(); ) cards += families.get(family++).size();
            pageFamilies[i + 1] = family;
        }
        page = Math.max(0, Math.min(page, forestPages.size() - 1));
    }

    private TreeLayout.Result layoutAll(int height) {
        if (forestIds != null) return TreeLayout.layoutForest(forestIds, records, childIndex, height);
        if (aggregateSpeciesId == null)
            return TreeLayout.layout(focusId, records, childIndex, Set.of(), olderShown, youngerShown, height);
        return TreeLayout.layoutForest(forestPages.isEmpty() ? List.of() : forestPages.get(page), records, childIndex, height);
    }

    private TreeLayout.Result layoutShown(TreeLayout.Result full) {
        if (collapsed.isEmpty()) return full;
        List<UUID> visible = TreeLayout.visibleIds(full, collapsed);
        if (singlePetTree()) {
            Set<UUID> hidden = new HashSet<>(full.byId.keySet());
            visible.forEach(hidden::remove);
            return TreeLayout.layout(focusId, records, childIndex, hidden, olderShown, youngerShown, full.cardHeight);
        }
        return TreeLayout.layoutForest(visible, records, childIndex, full.cardHeight);
    }

    /** Lays out every card's text and returns the height that fits the fullest one. */
    private int buildCards(TreeLayout.Result layout) {
        cards.clear();
        TreeCard.Measure measure = TreeCard.measure(this.font);
        for (TreeLayout.Node node : layout.nodes) cards.put(node.id, card(node.record, measure));
        return TreeCard.treeHeight(cards.values(), measure);
    }

    /** A rename or a settings change can change what cards show, and with it their height. */
    private void refreshCards() {
        if (buildCards(fullTree) != fullTree.cardHeight) rebuildTree(selectedId);
    }

    private TreeCard card(AnimalRecord record, TreeCard.Measure measure) {
        return new TreeCard(TreeCard.sources(record, generations.getOrDefault(record.id(), 0), snapshot.currentWorldDay(),
                records::get), PetFaceRenderer.hasFace(record), measure);
    }

    /** Text never draws a font pixel smaller than a screen pixel. */
    private double minTextScale() {
        if (this.minecraft == null || this.width <= 0) return 0.5;
        double guiScale = (double) this.minecraft.getWindow().getWidth() / this.width;
        return Math.min(1.0, 1.0 / Math.max(1.0, guiScale));
    }

    /** Closes the screen so the player sees the answer in chat; the open-tree key brings this tree back. */
    private void leaveForWorld() {
        if (this.minecraft == null) return;
        FamilyTreeClient.returnLater(this);
        this.minecraft.setScreen(null);
        FamilyTreeClient.showReturnHint(this.minecraft);
    }

    /** The width the tools were laid out for, so a resize can find the old center before the new layout. */
    private int canvasRight() {
        return canvasWidth > 0 ? canvasWidth : this.width;
    }

    private int canvasBottom() {
        return toolbar == null ? this.height - TreeToolbar.FOOTER : toolbar.canvasBottom();
    }

    /** The canvas edge the footer leaves showing; a long status covers the bottom of the canvas. */
    private int canvasFloor() {
        return Math.min(canvasBottom(), footerFloor);
    }

    private boolean inCanvas(double x, double y) {
        return x >= 0 && x < canvasRight() && y >= canvasTop && y < canvasFloor();
    }

    /** Fitting and centering keep cards below the example banner. */
    private int treeTop() {
        return example ? canvasTop + 8 + exampleNotice().size() * BANNER_LINE : canvasTop;
    }

    /** Fitting and centering keep cards above the stats panel, unless the panel would leave too little room. */
    private int treeBottom() {
        int panel = statsPanelHeight();
        int reserved = canvasFloor() - panel - 6;
        return panel == 0 || reserved - canvasTop < (canvasFloor() - canvasTop) * 3 / 5 ? canvasFloor() : reserved;
    }

    private void fitTree() {
        if (tree == null) return;
        refreshFooterFloor();
        TreeLayout.Node anchor = tree.byId.get(selectedId);
        if (anchor == null && focusId != null) anchor = tree.byId.get(focusId);
        int bottom = treeBottom();
        if (!viewport.fit(tree, anchor, 0, canvasRight(), treeTop(), bottom) && bottom < canvasFloor())
            viewport.fit(tree, anchor, 0, canvasRight(), treeTop(), canvasFloor());
    }

    private void centerSelected() {
        TreeLayout.Node selected = tree.byId.get(selectedId);
        if (selected == null) return;
        refreshFooterFloor();
        viewport.zoom = Math.max(1.0, viewport.zoom);
        viewport.center(selected.x + TreeLayout.NODE_WIDTH / 2.0,
                selected.y + tree.cardHeight / 2.0, 0, canvasRight(), treeTop(), treeBottom());
    }

    private void toggleBranch() {
        if (selectedId == null) return;
        if (!collapsed.remove(selectedId)) collapsed.add(selectedId);
        rebuildTree(selectedId);
    }

    /** Lays the tree out again while the card {@code anchorId}, the selection, or any shown card stays still on screen. */
    private void rebuildTree(UUID anchorId) {
        TreeLayout.Node before = anchorId == null ? null : tree.byId.get(anchorId);
        if (before == null) before = tree.byId.get(selectedId);
        if (before == null && !tree.nodes.isEmpty()) before = tree.nodes.get(0);
        buildTree();
        TreeLayout.Node after = before == null ? null : tree.byId.get(before.id);
        if (after != null) viewport.follow(before, after);
        if (!tree.byId.containsKey(selectedId)) selectedId = null;
        if (!tree.byId.containsKey(compareId)) compareId = null;
        updateRelation();
        updateControls();
    }

    private void turnPage(int step) {
        int target = Math.max(0, Math.min(forestPages.size() - 1, page + step));
        if (target == page) return;
        showPage(target);
        fitTree();
    }

    private void showPage(int target) {
        page = target;
        collapsed.clear();
        selectedId = null;
        compareId = null;
        buildTree();
        updateRelation();
        updateControls();
    }

    /** Finds animals of this species by name across every page; Enter moves to the next match. */
    private void findNext(boolean advance) {
        String query = find == null ? "" : find.getValue().trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            status = Component.empty();
            return;
        }
        List<UUID> matches = new ArrayList<>();
        for (List<UUID> ids : forestPages)
            for (UUID id : ids)
                if (records.get(id).name().toLowerCase(Locale.ROOT).contains(query)) matches.add(id);
        if (matches.isEmpty()) {
            status = Component.translatable("familytree.screen.tree.find_none", find.getValue().trim());
            return;
        }
        findIndex = advance ? (findIndex + 1) % matches.size() : 0;
        UUID match = matches.get(findIndex);
        for (int i = 0; i < forestPages.size(); i++) {
            if (i != page && forestPages.get(i).contains(match)) showPage(i);
        }
        if (!tree.byId.containsKey(match)) {
            collapsed.clear();
            buildTree();
        }
        selectedId = match;
        updateRelation();
        updateControls();
        centerSelected();
        status = Component.translatable("familytree.screen.tree.find_result", findIndex + 1, matches.size());
    }

    @Override
    protected boolean onKeyPress(int key) {
        boolean enter = key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN
                || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER;
        if (enter && find != null && find.isFocused()) {
            findNext(true);
            return true;
        }
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE && drawerOpen) {
            showDrawer(false);
            return true;
        }
        return false;
    }

    private int planButtonWidth() {
        return Math.max(64, Math.min(110, this.font.width(Component.translatable("familytree.planner.button")) + 12));
    }

    private void updateControls() {
        centerButton.active = selectedId != null && tree.byId.containsKey(selectedId);
        AnimalRecord selected = records.get(selectedId);
        if (planButton != null)
            planButton.active = selected != null && !selected.deceased() && BreedingPair.breeds(selected.speciesId());
        centerButton.setTooltip(selected == null ? null : Tooltip.create(
                Component.translatable("familytree.screen.tree.selected", PetNames.isolate(selected.name()))));
        branchButton.active = centerButton.active
                && fullTree.edges.stream().anyMatch(edge -> edge.from.id.equals(selectedId));
        branchButton.setMessage(Component.translatable(collapsed.contains(selectedId)
                ? "familytree.screen.tree.expand" : "familytree.screen.tree.collapse"));
        expandAllButton.active = !collapsed.isEmpty();
        boolean canManage = !example && this.minecraft != null && this.minecraft.player != null
                && PetAccess.canManage(selected, this.minecraft.player.getUUID(), snapshot.mayManageAll());
        if (parentsButton != null) {
            parentsButton.active = centerButton.active && canManage
                    && ClientTransport.canSend(com.egakh.familytree.network.payloads.LinkParentsRequest.TYPE);
            boolean hasParents = selected != null && (selected.parentA() != null || selected.parentB() != null);
            parentsButton.setMessage(Component.translatable(hasParents ? "familytree.parents.edit_button" : "familytree.parents.button"));
        }
        if (renameButton != null)
            renameButton.active = centerButton.active && canManage && ClientTransport.canSend(RenamePetRequest.TYPE);
        if (locateButton != null)
            locateButton.active = centerButton.active && canManage && ClientTransport.canSend(LocatePetRequest.TYPE);
        if (waypointButton != null) waypointButton.active = centerButton.active && canManage
                && (ClientTransport.canSend(WaypointRequest.TYPE) || selected.lastSeen() != null);
        if (exportButton != null) exportButton.active = !exporting;
        if (frameButton != null) frameButton.active = !exporting;
        updateFrameTooltip();
        if (moreButton != null) moreButton.active = portraitCapture == null;
        if (folderButton != null) folderButton.active = exportedFile != null;
        if (previousPage != null) previousPage.active = page > 0;
        if (nextPage != null) nextPage.active = page < forestPages.size() - 1;
    }

    public void applyRename(AnimalRecord updated) {
        if (example) return;
        AnimalRecord record = records.get(updated.id());
        if (record != null) {
            record.rename(updated.originalName(), updated.nameAutogenerated());
            record.setTreeName(updated.treeName());
        }
        if (parent instanceof FamilyTreeViewScreen previous) previous.applyRename(updated);
        updateRelation();
        if (centerButton != null) updateControls();
        if (fullTree != null && this.font != null && fullTree.byId.containsKey(updated.id())) refreshCards();
    }

    private void exportTree() {
        TreeLayout.Result shown = exportLayout();
        if (shown == null) return;
        status = Component.translatable("familytree.export.saving");
        withPortraits(shown, portraits -> writeExport(shown, portraits));
    }

    /** Says how big a wall the shown tree takes and what it costs, worked out again when the tree or game mode changes. */
    private void updateFrameTooltip() {
        if (frameButton == null || tree == null || this.minecraft == null) return;
        boolean creative = this.minecraft.player != null && this.minecraft.player.getAbilities().instabuild;
        if (tree == frameTooltipTree && creative == frameTooltipCreative) return;
        frameTooltipTree = tree;
        frameTooltipCreative = creative;
        TreeLayout.Result shown = tree.cardHeight == TreeLayout.NODE_HEIGHT ? tree : layoutShown(layoutAll(TreeLayout.NODE_HEIGHT));
        MutableComponent text;
        try {
            TreeImageExporter.requireExportable(shown);
            int[] size = FramedTreeImage.size(picture(shown, Map.of()));
            if (!FrameGrid.valid(size[0], size[1])) {
                text = Component.translatable("familytree.frame.too_large", size[0], size[1], FrameGrid.MAX_COLUMNS, FrameGrid.MAX_ROWS);
            } else {
                text = Component.translatable("familytree.frame.tooltip.size", size[0], size[1]).append("\n")
                        .append(creative ? Component.translatable("familytree.frame.tooltip.creative")
                                : Component.translatable("familytree.frame.tooltip.cost", size[0] * size[1]));
            }
        } catch (IllegalArgumentException tooLarge) {
            text = singlePetTree() ? Component.translatable("familytree.export.too_large")
                    : Component.translatable("familytree.export.family_too_large", shown.nodes.size());
        }
        frameButton.setTooltip(Tooltip.create(text));
    }

    /** Draws the tree for a wall of maps and sends it to the server, which answers with the item that hangs it. */
    private void frameTree() {
        TreeLayout.Result shown = exportLayout();
        if (shown == null) return;
        int[] size = FramedTreeImage.size(picture(shown, Map.of()));
        if (!FrameGrid.valid(size[0], size[1])) {
            status = Component.translatable("familytree.frame.too_large", size[0], size[1], FrameGrid.MAX_COLUMNS, FrameGrid.MAX_ROWS);
            return;
        }
        status = Component.translatable("familytree.frame.preparing");
        withPortraits(shown, portraits -> sendFrame(picture(shown, portraits)));
    }

    /** The shown tree with cards at their fixed export size, or null with the reason in the status line. */
    private TreeLayout.Result exportLayout() {
        if (example || exporting || this.minecraft == null || tree == null) return null;
        TreeLayout.Result shown = tree.cardHeight == TreeLayout.NODE_HEIGHT ? tree : layoutShown(layoutAll(TreeLayout.NODE_HEIGHT));
        try {
            TreeImageExporter.requireExportable(shown);
        } catch (IllegalArgumentException tooLarge) {
            status = singlePetTree() ? Component.translatable("familytree.export.too_large")
                    : Component.translatable("familytree.export.family_too_large", shown.nodes.size());
            return null;
        }
        return shown;
    }

    /** Cats, wolves, and horses keep their texture portraits. Every other species uses its in-game model. */
    private void withPortraits(TreeLayout.Result shown, java.util.function.Consumer<Map<String, java.awt.image.BufferedImage>> next) {
        Map<String, java.awt.image.BufferedImage> portraits = new HashMap<>();
        List<AnimalRecord> models = new ArrayList<>();
        for (TreeLayout.Node node : shown.nodes) {
            String key = PortraitCapture.key(node.record);
            if (portraits.containsKey(key) || models.stream().anyMatch(pet -> PortraitCapture.key(pet).equals(key))) continue;
            var texture = PetPortraits.read(node.record);
            if (texture != null) portraits.put(key, texture);
            else if (PetFaceRenderer.hasFace(node.record)) models.add(node.record);
        }
        exporting = true;
        updateControls();
        if (models.isEmpty()) {
            next.accept(portraits);
            return;
        }
        portraitCapture = new PortraitCapture(models, captured -> {
            portraitCapture = null;
            updateControls();
            portraits.putAll(captured);
            next.accept(portraits);
        });
        showDrawer(false);
        setFocused(null);
        updateControls();
    }

    private TreeImageExporter.Picture picture(TreeLayout.Result shown, Map<String, java.awt.image.BufferedImage> portraits) {
        boolean gaps = shown.nodes.stream().anyMatch(node -> MissingParents.hasMissingParent(node.record, records::get));
        return TreeImageExporter.prepare(shown, currentTitle(false).getString(),
                (gaps ? Component.translatable("familytree.export.parent_missing").getString() + "\n" : "")
                        + "Family Tree | modrinth.com/mod/familytree",
                pet -> exportDetail(pet),
                pet -> pet.deceased()
                        ? Component.translatable("familytree.export.remembered", pet.deathWorldDay() == null ? "?" : pet.deathWorldDay()).getString()
                        : Component.translatable("familytree.screen.status.alive").getString(),
                pet -> portraits.get(PortraitCapture.key(pet)),
                pet -> FamilyTreeClientSettings.showHorseStats() ? HorseStatsText.card(pet, records::get) : List.of(),
                VariantText::rare,
                new TreeImageExporter.Legend(Component.translatable("familytree.export.legend.higher").getString(),
                        Component.translatable("familytree.export.legend.lower").getString(),
                        Component.translatable("familytree.export.hearts").getString(),
                        Component.translatable("familytree.export.legend.rare").getString()),
                pet -> MissingParents.hasMissingParent(pet, records::get));
    }

    private void writeExport(TreeLayout.Result shown, Map<String, java.awt.image.BufferedImage> portraits) {
        var client = this.minecraft;
        if (client == null) return;
        AnimalRecord focus = records.get(focusId);
        String fileSubject = focus == null ? currentTitle(false).getString() : focus.name();
        TreeImageExporter.Picture picture = picture(shown, portraits);
        CompletableFuture.supplyAsync(() -> {
            try {
                return TreeImageExporter.save(picture, client.gameDirectory.toPath().resolve("screenshots/familytree"), fileSubject);
            } catch (java.io.IOException failure) {
                throw new java.util.concurrent.CompletionException(failure);
            }
        }).whenComplete((path, failure) -> client.execute(() -> {
            exporting = false;
            if (failure == null) exportedFile = path;
            if (centerButton != null) updateControls();
            if (failure == null) {
                status = Component.translatable("familytree.export.saved_file", path.getFileName().toString());
            } else status = Component.translatable("familytree.export.failed");
            if (failure != null) com.egakh.familytree.FamilyTreeMod.LOGGER.warn("Could not export family tree", failure);
        }));
    }

    private void sendFrame(TreeImageExporter.Picture picture) {
        var client = this.minecraft;
        if (client == null) return;
        String title = picture.title().length() <= FrameUploads.MAX_TITLE ? picture.title()
                : picture.title().substring(0, picture.title().offsetByCodePoints(FrameUploads.MAX_TITLE, -1));
        CompletableFuture.supplyAsync(() -> FramedTreeImage.tiles(picture)).whenComplete((framed, failure) -> client.execute(() -> {
            if (failure != null || !ClientTransport.canSend(FrameTileRequest.TYPE)) {
                if (failure != null) com.egakh.familytree.FamilyTreeMod.LOGGER.warn("Could not draw the framed tree", failure);
                frameFinished(Component.translatable("familytree.frame.failed"));
                return;
            }
            frameRequest = UUID.randomUUID();
            frameTicks = 0;
            frameColumns = framed.columns();
            frameRows = framed.rows();
            for (int index = 0; index < framed.tiles().length; index++)
                ClientTransport.send(new FrameTileRequest(frameRequest, framed.columns(), framed.rows(), index, title, framed.tiles()[index]));
            status = Component.translatable("familytree.frame.sending");
        }));
    }

    public void receive(FrameResult result) {
        if (!result.requestId().equals(frameRequest)) return;
        frameFinished(switch (result.statusValue()) {
            case FRAMED -> Component.translatable("familytree.frame.done", frameColumns, frameRows);
            case NOT_ALLOWED -> Component.translatable("familytree.permission.denied", FamilyTreePermission.FRAME.node());
            case NEED_MAPS -> Component.translatable("familytree.frame.need_maps", result.maps());
            case BUSY -> Component.translatable("familytree.frame.busy");
            case INVALID -> Component.translatable("familytree.frame.failed");
        });
    }

    private void frameFinished(Component message) {
        frameRequest = null;
        exporting = false;
        status = message;
        if (centerButton != null) updateControls();
    }

    private String exportDetail(AnimalRecord pet) {
        String generation = Component.translatable("familytree.node.generation", generations.getOrDefault(pet.id(), 1)).getString();
        Component variant = VariantText.label(pet);
        return variant == null ? generation : generation + " \u00B7 " + variant.getString();
    }

    @Override
    public void tick() {
        super.tick();
        if (portraitCapture != null && this.minecraft != null) portraitCapture.tick(this.minecraft, canvasRight());
        if (frameRequest != null && ++frameTicks > FRAME_REPLY_TICKS) frameFinished(Component.translatable("familytree.frame.failed"));
        updateFrameTooltip();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        gfx.fill(0, 0, this.width, this.height, 0xCC0F1115);
        refreshFooterFloor();
        Component zoomLabel = zoomLabel();
        int hintWidth = footerWidth();
        gfx.enableScissor(0, canvasTop, canvasRight(), canvasFloor());
        Marker hovered = null;
        TreeLayout.Node hoveredCard = hoveredNode(mouseX, mouseY);
        boolean hoveredCut = false;
        if (tree == null || tree.nodes.isEmpty()) {
            gfx.centeredText(this.font, Component.translatable("familytree.screen.empty"),
                    canvasRight() / 2, this.height / 2, 0xFFCCCCCC);
        } else {
            for (TreeLayout.Edge e : tree.edges) {
                if (!routeOnCanvas(e)) continue;
                if (relationPath.contains(e.from.id) && relationPath.contains(e.to.id)) continue;
                TreeRenderer.drawEdge(gfx, e, viewport.panX, viewport.panY, viewport.zoom);
            }
            // Highlighted links go on top, so crossing lines never hide the path.
            for (TreeLayout.Edge e : tree.edges) {
                if (!relationPath.contains(e.from.id) || !relationPath.contains(e.to.id)) continue;
                TreeRenderer.drawEdge(gfx, e, viewport.panX, viewport.panY, viewport.zoom,
                        TreeRenderer.RELATION_COLOR, viewport.zoom >= 0.65 ? 2 : 1);
            }
            double minTextScale = minTextScale();
            TreeCard.Measure measure = TreeCard.measure(this.font);
            for (TreeLayout.Node n : tree.nodes) {
                if (!onCanvas(n.x, n.y, TreeLayout.NODE_WIDTH, tree.cardHeight)) continue;
                TreeCard card = cards.computeIfAbsent(n.id, id -> card(n.record, measure));
                boolean cut = TreeRenderer.drawNode(gfx, this.font, n, card, tree.cardHeight,
                        n.id.equals(selectedId), n.id.equals(compareId) || relationPath.contains(n.id),
                        collapsed.contains(n.id), viewport.panX, viewport.panY, viewport.zoom, minTextScale);
                if (n == hoveredCard) hoveredCut = cut;
                if (MissingParents.hasMissingParent(n.record, records::get))
                    TreeRenderer.drawMissingParent(gfx, this.font, n, viewport.panX, viewport.panY, viewport.zoom);
            }
            for (Marker marker : markers()) {
                boolean over = inCanvas(mouseX, mouseY) && !overDrawer(mouseX, mouseY) && marker.contains(mouseX, mouseY);
                if (over) hovered = marker;
                drawMarker(gfx, marker, over);
            }
        }
        //? if <1.21.6 {
        /*// Before 1.21.6 the GUI keeps a depth buffer, and card portraits sit above z=0.
        gfx.pose().pushPose();
        gfx.pose().translate(0, 0, 400);
        *///?}
        if (example) drawExampleBanner(gfx);
        drawStatsPanel(gfx);
        //? if <1.21.6 {
        /*gfx.pose().popPose();
        *///?}
        gfx.disableScissor();
        gfx.fill(0, 0, this.width, canvasTop, 0xFF151A21);
        gfx.fill(0, canvasBottom(), this.width, this.height, 0xFF151A21);
        int titleRight = toolbar == null ? this.width - TreeToolbar.MARGIN : toolbar.titleRight(this.width);
        gfx.text(this.font, TreeRenderer.ordered(this.font.plainSubstrByWidth(currentTitle(true).getString(),
                Math.max(1, titleRight - TITLE_LEFT))), TITLE_LEFT, 13, 0xFFFFFFFF);
        Component hint = hovered != null
                ? Component.translatable(hovered.older() ? "familytree.screen.tree.show_older" : "familytree.screen.tree.show_younger")
                : status.getString().isEmpty() ? selectionHint() : status;
        List<String> footer = footerLines(hint, hintWidth);
        int footerTop = footerTop(footer);
        int cover = Math.min(footerTop - 4, footerFloor);
        if (cover < canvasBottom()) gfx.fill(0, cover, this.width, canvasBottom(), 0xFF151A21);
        for (int i = 0; i < footer.size(); i++)
            gfx.text(this.font, footer.get(i), 8, footerTop + i * 12, 0xFFB0B7C0);
        gfx.text(this.font, zoomLabel, this.width - this.font.width(zoomLabel) - 8, this.height - 14, 0xFFB0B7C0);
        boolean drawer = drawerOpen && toolbar != null && toolbar.drawer() != null;
        //? if <1.21.6 {
        /*// The drawer covers card portraits, which sit above z=0 before 1.21.6.
        if (drawer) {
            gfx.pose().pushPose();
            gfx.pose().translate(0, 0, 400);
        }
        *///?}
        if (drawer) {
            TreeToolbar.Box box = toolbar.drawer();
            gfx.fill(box.left(), box.top(), box.right(), box.bottom(), 0xF0151A21);
            FamilyTreeBrowserScreen.drawBorder(gfx, box.left(), box.top(), box.right(), box.bottom(), 0xFF3A4654);
        }
        if (pageSlot != null && (!pageSlot.inDrawer() || drawerOpen)) {
            String label = pageLabelWithin(page, pageSlot.width() - 44);
            gfx.centeredText(this.font, label, pageSlot.x() + pageSlot.width() / 2, pageSlot.y() + 5, 0xFFE0E6EE);
        }
        if (portraitCapture != null) {
            // Tab can focus a button mid-capture, and a focused button shows its tooltip over the portraits.
            if (getFocused() != null) setFocused(null);
            renderWidgetsWithoutMouse(gfx, delta);
        } else {
            renderWidgets(gfx, mouseX, mouseY, delta);
        }
        //? if <1.21.6 {
        /*if (drawer) gfx.pose().popPose();
        *///?}
        if (portraitCapture != null) portraitCapture.draw(gfx, this.font, canvasRight(), canvasTop, canvasBottom());
        if (hoveredCard != null && hoveredCut && hovered == null && portraitCapture == null)
            drawCardTooltip(gfx, cards.get(hoveredCard.id), mouseX, mouseY);
    }

    private static final int BANNER_LINE = 10;
    private static final int TITLE_LEFT = 76;

    /** The notice wraps to the canvas, so no language cuts it off. */
    private List<net.minecraft.util.FormattedCharSequence> exampleNotice() {
        return BidiLines.split(this.font, Component.translatable("familytree.example.notice"), Math.max(40, canvasRight() - 32));
    }

    private void drawExampleBanner(GuiGraphicsExtractor gfx) {
        List<net.minecraft.util.FormattedCharSequence> lines = exampleNotice();
        int textWidth = 0;
        for (var line : lines) textWidth = Math.max(textWidth, this.font.width(line));
        int width = textWidth + 12;
        int left = (canvasRight() - width) / 2, top = canvasTop + 3, bottom = top + lines.size() * BANNER_LINE + 4;
        gfx.fill(left, top, left + width, bottom, 0xF0302814);
        FamilyTreeBrowserScreen.drawBorder(gfx, left, top, left + width, bottom, 0xFFE0A040);
        for (int i = 0; i < lines.size(); i++)
            gfx.text(this.font, lines.get(i), left + 6, top + 3 + i * BANNER_LINE, 0xFFFFD27A);
    }

    /**
     * Two lines under the canvas: the hint or status, wrapped, then the pan controls where they fit. A status that needs
     * more than two lines rises over the bottom of the canvas until it changes, so no instruction is cut short.
     */
    private List<String> footerLines(Component hint, int width) {
        List<String> lines = new ArrayList<>(wrap(hint, width));
        if (lines.isEmpty()) lines.add("");
        String pan = Component.translatable("familytree.screen.tree.pan_controls").getString();
        if (lines.size() == 1) {
            lines.add(this.font.plainSubstrByWidth(pan, width));
        } else if (lines.size() == 2) {
            String joined = lines.get(1) + "  \u00B7  " + pan;
            if (this.font.width(joined) <= width) lines.set(1, joined);
        }
        int most = Math.max(2, (canvasBottom() - canvasTop) / 2 / 12);
        if (lines.size() <= most) return lines;
        List<String> kept = new ArrayList<>(lines.subList(0, most - 1));
        kept.add(trimToWidth(String.join(" ", lines.subList(most - 1, lines.size())), width));
        return kept;
    }

    private TreeLayout.Node hoveredNode(double mouseX, double mouseY) {
        if (dragging || !inCanvas(mouseX, mouseY) || inStatsPanel(mouseX, mouseY) || overDrawer(mouseX, mouseY)) return null;
        return findNodeAt(mouseX, mouseY);
    }

    /** Text a card had to shorten, such as a long death message, reads in full on hover. */
    private void drawCardTooltip(GuiGraphicsExtractor gfx, TreeCard card, int mouseX, int mouseY) {
        if (card == null) return;
        int width = Math.max(120, Math.min(260, this.width / 2));
        List<net.minecraft.util.FormattedCharSequence> lines = new ArrayList<>();
        for (String line : card.fullLines()) lines.addAll(BidiLines.split(this.font, Component.literal(line), width));
        //? if >=1.21.6 {
        gfx.setTooltipForNextFrame(lines, mouseX, mouseY);
        //?} else {
        /*gfx.renderTooltip(this.font, lines, mouseX, mouseY);
        *///?}
    }

    private Component zoomLabel() {
        return Component.translatable("familytree.screen.tree.zoom", Math.round(viewport.zoom * 100));
    }

    /** Sized for the widest zoom label, so zooming never rewraps the footer and moves the edge Fit just used. */
    private int footerWidth() {
        int widest = this.font.width(Component.translatable("familytree.screen.tree.zoom", 888));
        return Math.max(1, this.width - 24 - widest);
    }

    private void refreshFooterFloor() {
        footerFloor = footerTop(footerLines(status.getString().isEmpty() ? selectionHint() : status, footerWidth())) - 4;
    }

    private int footerTop(List<String> footer) {
        return this.height - 25 - 12 * (footer.size() - 2);
    }

    /** A cut-off count would show a wrong number, so a narrow slot gets the bare numbers, or nothing. */
    private String pageLabelWithin(int index, int room) {
        String full = pageLabel(index).getString();
        if (this.font.width(full) <= room) return full;
        int first = pageFamilies[index] + 1, last = pageFamilies[index + 1], total = pageFamilies[forestPages.size()];
        String compact = (first == last ? Component.translatable("familytree.screen.tree.page_one_short", first, total)
                : Component.translatable("familytree.screen.tree.page_short", first, last, total)).getString();
        return this.font.width(compact) <= room ? compact : "";
    }

    private Component pageLabel(int index) {
        int first = pageFamilies[index] + 1, last = pageFamilies[index + 1], total = pageFamilies[forestPages.size()];
        return first == last ? Component.translatable("familytree.screen.tree.page_one", first, total)
                : Component.translatable("familytree.screen.tree.page", first, last, total);
    }

    /** A tab above a card whose older generations are left out, or below one whose younger generations are. */
    private record Marker(UUID id, boolean older, String label, int x, int y, int width, int height) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    private List<Marker> markers() {
        List<Marker> markers = new ArrayList<>();
        if (tree == null) return markers;
        int height = this.font.lineHeight + 3;
        for (int pass = 0; pass < 2; pass++) {
            boolean older = pass == 0;
            for (Map.Entry<UUID, Integer> entry : (older ? tree.olderHidden : tree.youngerHidden).entrySet()) {
                TreeLayout.Node node = tree.byId.get(entry.getKey());
                if (node == null || !onCanvas(node.x, node.y - TreeLayout.WRAP_GAP, TreeLayout.NODE_WIDTH,
                        tree.cardHeight + TreeLayout.WRAP_GAP * 2)) continue;
                String label = (older ? HorseStatsText.BEATS_MARKER : HorseStatsText.TRAILS_MARKER) + " +" + entry.getValue();
                int width = this.font.width(label) + 8;
                int cardX = (int) Math.round(node.x * viewport.zoom + viewport.panX);
                int cardY = (int) Math.round(node.y * viewport.zoom + viewport.panY);
                int x = cardX + TreeViewport.nodeWidth(viewport.zoom) / 2 - width / 2;
                int y = older ? cardY - height - 1 : cardY + TreeRenderer.scaled(tree.cardHeight, viewport.zoom) + 1;
                markers.add(new Marker(node.id, older, label, x, y, width, height));
            }
        }
        return markers;
    }

    private void drawMarker(GuiGraphicsExtractor gfx, Marker marker, boolean hovered) {
        int border = hovered ? 0xFFFFD24A : 0xFFD9B25A;
        gfx.fill(marker.x(), marker.y(), marker.x() + marker.width(), marker.y() + marker.height(), border);
        gfx.fill(marker.x() + 1, marker.y() + 1, marker.x() + marker.width() - 1, marker.y() + marker.height() - 1,
                hovered ? 0xFF2A3440 : 0xFF151A21);
        gfx.text(this.font, marker.label(), marker.x() + 4, marker.y() + 2, border);
    }

    /** A snapshot of every animal lacks a parent only when it was removed; otherwise it may belong to another player. */
    private Component selectionHint() {
        AnimalRecord selected = records.get(selectedId);
        if (!MissingParents.hasMissingParent(selected, records::get))
            return Component.translatable(singlePetTree() ? "familytree.screen.tree.controls_compare_other"
                    : "familytree.screen.tree.controls_compare");
        return Component.translatable(snapshot.viewingAll() ? "familytree.screen.tree.parent_removed"
                : "familytree.screen.tree.parent_hidden", selected.name());
    }

    /** Large farm forests hold thousands of cards, so only cards on the canvas are drawn. */
    private boolean onCanvas(double x, double y, double width, double height) {
        double left = x * viewport.zoom + viewport.panX, top = y * viewport.zoom + viewport.panY;
        return left < canvasRight() && left + width * viewport.zoom >= 0
                && top < canvasBottom() && top + height * viewport.zoom >= canvasTop;
    }

    private boolean routeOnCanvas(TreeLayout.Edge edge) {
        double[] route = edge.route();
        double minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY, minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < route.length; i += 2) {
            minX = Math.min(minX, route[i]);
            maxX = Math.max(maxX, route[i]);
            minY = Math.min(minY, route[i + 1]);
            maxY = Math.max(maxY, route[i + 1]);
        }
        return onCanvas(minX, minY, maxX - minX + 1, maxY - minY + 1);
    }

    /** The relationship between the selected card and the Shift-clicked one, wrapped to the panel width. */
    private List<net.minecraft.util.FormattedCharSequence> relationLines(boolean full) {
        if (relationText.isEmpty() || tree == null) return List.of();
        int width = Math.max(80, Math.min(canvasRight() - 28, 420));
        List<net.minecraft.util.FormattedCharSequence> lines = new ArrayList<>();
        for (Component text : relationText) lines.addAll(BidiLines.split(this.font, text, width));
        if (full) for (Component text : relationHints) lines.addAll(BidiLines.split(this.font, text, width));
        return lines;
    }

    /** Like the stats panel, the relationship panel keeps to a third of the canvas: then it drops its title and hints. */
    private boolean compactRelation() {
        return (relationLines(true).size() + 1) * (this.font.lineHeight + 2) * 3 > canvasFloor() - canvasTop;
    }

    private int relationPanelHeight() {
        boolean compact = compactRelation();
        List<net.minecraft.util.FormattedCharSequence> lines = relationLines(!compact);
        return lines.isEmpty() ? 0 : (lines.size() + (compact ? 0 : 1)) * (this.font.lineHeight + 2) + 8;
    }

    private void drawRelationPanel(GuiGraphicsExtractor gfx) {
        boolean compact = compactRelation();
        List<net.minecraft.util.FormattedCharSequence> lines = relationLines(!compact);
        AnimalRecord a = records.get(selectedId), b = records.get(compareId);
        int lineHeight = this.font.lineHeight + 2;
        String title = Component.translatable("familytree.kin.title",
                PetNames.isolate(a.name()), PetNames.isolate(b.name())).getString();
        int contentWidth = compact ? 0 : this.font.width(title);
        for (var line : lines) contentWidth = Math.max(contentWidth, this.font.width(line));
        contentWidth = Math.min(contentWidth, Math.max(80, canvasRight() - 28));
        placePanel(contentWidth + 12, relationPanelHeight());
        gfx.fill(statsLeft, statsTop, statsRight, statsBottom, 0xE8151A21);
        gfx.fill(statsLeft, statsTop, statsRight, statsTop + 1, TreeRenderer.RELATION_COLOR);
        int y = statsTop + 5;
        if (!compact) {
            gfx.text(this.font, TreeRenderer.ordered(this.font.plainSubstrByWidth(title, contentWidth)), statsLeft + 6, y, 0xFFFFD24A);
            y += lineHeight;
        }
        for (int i = 0; i < lines.size(); i++) {
            gfx.text(this.font, lines.get(i), statsLeft + 6, y, i == 0 ? 0xFFFFFFFF : 0xFFB0B7C0);
            y += lineHeight;
        }
    }

    private AnimalRecord statsSubject() {
        AnimalRecord selected = records.get(selectedId);
        if (tree == null || !tree.byId.containsKey(selectedId)) return null;
        return showsStats(selected) || VariantText.shownLabel(selected) != null ? selected : null;
    }

    private boolean showsStats(AnimalRecord pet) {
        return FamilyTreeClientSettings.showHorseStats() && HorseStatsText.has(pet)
                && !HorseStatsText.details(pet, records::get).isEmpty();
    }

    private List<HorseStatsText.DetailLine> statLines(AnimalRecord pet) {
        return showsStats(pet) ? HorseStatsText.details(pet, records::get) : List.of();
    }

    private List<Component> variantLines(AnimalRecord pet) {
        MutableComponent line = VariantText.shownLine(pet);
        if (line == null) return List.of();
        List<Component> lines = new ArrayList<>();
        if (VariantText.rare(pet)) line.append(Component.literal(" " + VariantText.RARE_MARKER + " ")
                .append(Component.translatable("familytree.variant.rare"))
                .withStyle(style -> style.withColor(TextColor.fromRgb(VariantText.RARE_COLOR & 0xFFFFFF))));
        lines.add(line);
        if (!VariantText.has(pet)) return lines;
        Component parents = VariantText.parents(pet, records::get);
        if (parents != null) lines.add(parents);
        Component note = VariantText.note(pet, records::get);
        if (note != null) lines.add(note);
        return lines;
    }

    private List<HorseStatsText.Segment> compactSegments(AnimalRecord pet) {
        List<HorseStatsText.Segment> segments = new ArrayList<>(showsStats(pet) ? HorseStatsText.card(pet, records::get) : List.of());
        Component label = VariantText.shownLabel(pet);
        if (label != null) segments.add(new HorseStatsText.Segment(label.getString()
                + (VariantText.rare(pet) ? " " + VariantText.RARE_MARKER : ""), Trend.UNKNOWN));
        return segments;
    }

    /** One line of the details panel, drawn at its left edge. */
    private interface PanelRow {
        void draw(GuiGraphicsExtractor gfx, int x, int y);
    }

    private Component statsLegend() {
        return Component.translatable("familytree.stats.legend",
                Component.literal(HorseStatsText.BEATS_MARKER).withStyle(style ->
                        style.withColor(TextColor.fromRgb(HorseStatsText.BEATS_COLOR & 0xFFFFFF))),
                Component.literal(HorseStatsText.TRAILS_MARKER).withStyle(style ->
                        style.withColor(TextColor.fromRgb(HorseStatsText.TRAILS_COLOR & 0xFFFFFF))));
    }

    private String statsTitle(AnimalRecord pet) {
        return Component.translatable(statLines(pet).isEmpty() ? "familytree.variant.title" : "familytree.stats.title",
                PetNames.isolate(pet.name())).getString();
    }

    /** The width the full panel's text needs, kept inside the canvas. */
    private int statsContentWidth(AnimalRecord pet) {
        int limit = Math.max(68, canvasRight() - 28);
        List<HorseStatsText.DetailLine> lines = statLines(pet);
        boolean marked = lines.stream().anyMatch(line -> !HorseStatsText.marker(line.trend()).isEmpty());
        int width = Math.max(this.font.width(statsTitle(pet)), marked ? this.font.width(statsLegend()) : 0);
        for (HorseStatsText.DetailLine line : lines) width = Math.max(width, detailWidth(line));
        for (Component line : variantLines(pet)) width = Math.max(width, this.font.width(line));
        return Math.min(limit, width);
    }

    /** Lines that don't fit wrap: a stat moves its parents' values to the next line, and sentences break at words. */
    private List<PanelRow> statsRows(AnimalRecord pet, int width) {
        List<PanelRow> rows = new ArrayList<>();
        String title = statsTitle(pet);
        rows.add((gfx, x, y) -> gfx.text(this.font, TreeRenderer.ordered(this.font.plainSubstrByWidth(title, width)), x, y, 0xFFFFD24A));
        List<HorseStatsText.DetailLine> lines = statLines(pet);
        for (HorseStatsText.DetailLine line : lines) {
            String marker = HorseStatsText.marker(line.trend());
            boolean oneRow = detailWidth(line) <= width;
            rows.add((gfx, x, y) -> {
                String text = this.font.plainSubstrByWidth(line.text(), width - (marker.isEmpty() ? 0 : 4 + this.font.width(marker)));
                gfx.text(this.font, text, x, y, 0xFFFFFFFF);
                int cursor = x + this.font.width(text);
                if (!marker.isEmpty()) {
                    gfx.text(this.font, marker, cursor + 4, y, HorseStatsText.markerColor(line.trend()));
                    cursor += 4 + this.font.width(marker);
                }
                if (oneRow && !line.parents().isEmpty()) gfx.text(this.font, line.parents(), cursor + 8, y, 0xFFB0B7C0);
            });
            if (!oneRow && !line.parents().isEmpty()) {
                String parents = this.font.plainSubstrByWidth(line.parents(), width - 8);
                rows.add((gfx, x, y) -> gfx.text(this.font, parents, x + 8, y, 0xFFB0B7C0));
            }
        }
        if (lines.stream().anyMatch(line -> !HorseStatsText.marker(line.trend()).isEmpty()))
            for (var legend : BidiLines.split(this.font, statsLegend(), width))
                rows.add((gfx, x, y) -> gfx.text(this.font, legend, x, y, 0xFFB0B7C0));
        List<Component> variants = variantLines(pet);
        for (int i = 0; i < variants.size(); i++) {
            int color = i == 0 ? 0xFFFFFFFF : 0xFFB0B7C0;
            for (var part : BidiLines.split(this.font, variants.get(i), width))
                rows.add((gfx, x, y) -> gfx.text(this.font, part, x, y, color));
        }
        return rows;
    }

    private int fullStatsRows(AnimalRecord pet) {
        return statsRows(pet, statsContentWidth(pet)).size();
    }

    /** Short canvases, such as GUI scale 4 in a small window, get a one-line summary instead of the full panel. */
    private boolean compactStats(AnimalRecord pet) {
        return fullStatsRows(pet) * (this.font.lineHeight + 2) * 3 > canvasFloor() - canvasTop;
    }

    private int statsPanelHeight() {
        if (compareId != null) return relationPanelHeight();
        AnimalRecord pet = statsSubject();
        if (pet == null) return 0;
        int lineHeight = this.font.lineHeight + 2;
        if (!compactStats(pet)) return fullStatsRows(pet) * lineHeight + 8;
        int width = this.font.width(pet.name() + ": ") + TreeRenderer.statsWidth(this.font, compactSegments(pet));
        return (width <= canvasRight() - 28 ? 1 : 2) * lineHeight + 8;
    }

    private void drawStatsPanel(GuiGraphicsExtractor gfx) {
        statsRight = statsLeft;
        if (compareId != null && relationPanelHeight() > 0) {
            drawRelationPanel(gfx);
            return;
        }
        AnimalRecord selected = statsSubject();
        if (selected == null) return;
        int lineHeight = this.font.lineHeight + 2;
        if (compactStats(selected)) {
            int maxWidth = Math.max(80, canvasRight() - 16);
            String name = selected.name() + ": ";
            var segments = compactSegments(selected);
            int nameWidth = Math.min(this.font.width(name), maxWidth / 3);
            placePanel(Math.min(maxWidth, 12 + nameWidth + TreeRenderer.statsWidth(this.font, segments)), statsPanelHeight());
            gfx.fill(statsLeft, statsTop, statsRight, statsBottom, 0xE8151A21);
            gfx.fill(statsLeft, statsTop, statsRight, statsTop + 1, 0xFF6FB3FF);
            gfx.text(this.font, this.font.plainSubstrByWidth(name, nameWidth), statsLeft + 6, statsTop + 5, 0xFFFFD24A);
            TreeRenderer.drawStats(gfx, this.font, segments, statsLeft + 6 + nameWidth, statsTop + 5,
                    statsRight - statsLeft - 12 - nameWidth, lineHeight, 0xFFFFFFFF);
            return;
        }
        int contentWidth = statsContentWidth(selected);
        List<PanelRow> rows = statsRows(selected, contentWidth);
        placePanel(contentWidth + 12, rows.size() * lineHeight + 8);
        gfx.fill(statsLeft, statsTop, statsRight, statsBottom, 0xE8151A21);
        gfx.fill(statsLeft, statsTop, statsRight, statsTop + 1, 0xFF6FB3FF);
        for (int i = 0; i < rows.size(); i++) rows.get(i).draw(gfx, statsLeft + 6, statsTop + 5 + i * lineHeight);
    }

    /** Keeps the panel off the selected and compared cards, then off the fewest other cards. */
    private void placePanel(int width, int height) {
        List<PanelPlacement.Box> shown = new ArrayList<>(2);
        for (UUID id : new UUID[]{selectedId, compareId}) {
            TreeLayout.Node node = id == null || tree == null ? null : tree.byId.get(id);
            if (node == null) continue;
            int x = (int) Math.round(node.x * viewport.zoom + viewport.panX);
            int y = (int) Math.round(node.y * viewport.zoom + viewport.panY);
            shown.add(new PanelPlacement.Box(x, y, x + TreeViewport.nodeWidth(viewport.zoom),
                    y + TreeRenderer.scaled(tree.cardHeight, viewport.zoom)));
        }
        List<PanelPlacement.Box> others = new ArrayList<>();
        if (tree != null) for (TreeLayout.Node node : tree.nodes) {
            if (node.id.equals(selectedId) || node.id.equals(compareId)) continue;
            int x = (int) Math.round(node.x * viewport.zoom + viewport.panX);
            int y = (int) Math.round(node.y * viewport.zoom + viewport.panY);
            int right = x + TreeViewport.nodeWidth(viewport.zoom), bottom = y + TreeRenderer.scaled(tree.cardHeight, viewport.zoom);
            if (x > canvasRight() || y > canvasFloor() || right < 0 || bottom < canvasTop) continue;
            others.add(new PanelPlacement.Box(x, y, right, bottom));
        }
        PanelPlacement.Box box = PanelPlacement.place(new PanelPlacement.Box(0, treeTop(), canvasRight(), canvasFloor()),
                width, height, 6, shown, others);
        statsLeft = box.left();
        statsTop = box.top();
        statsRight = box.right();
        statsBottom = box.bottom();
    }

    private int detailWidth(HorseStatsText.DetailLine line) {
        String marker = HorseStatsText.marker(line.trend());
        return this.font.width(line.text()) + (marker.isEmpty() ? 0 : 4 + this.font.width(marker))
                + (line.parents().isEmpty() ? 0 : 8 + this.font.width(line.parents()));
    }

    private boolean inStatsPanel(double x, double y) {
        return statsRight > statsLeft && x >= statsLeft && x < statsRight && y >= statsTop && y < statsBottom;
    }

    @Override
    protected boolean onMouseClick(double mouseX, double mouseY, int button, boolean doubleClick) {
        if (drawerOpen) {
            if (!overDrawer(mouseX, mouseY)) showDrawer(false);
            return true;
        }
        if (!isLeftButton(button) || !inCanvas(mouseX, mouseY)) return false;
        if (!inStatsPanel(mouseX, mouseY)) {
            for (Marker marker : markers()) {
                if (!marker.contains(mouseX, mouseY)) continue;
                (marker.older() ? olderShown : youngerShown).add(marker.id());
                rebuildTree(marker.id());
                return true;
            }
        }
        TreeLayout.Node hit = inStatsPanel(mouseX, mouseY) ? null : findNodeAt(mouseX, mouseY);
        if (hit != null && shiftClick) {
            if (hit.id.equals(compareId)) compareId = null;
            else if (!hit.id.equals(selectedId)) compareId = hit.id;
            updateRelation();
            updateControls();
            return true;
        }
        if (hit != null) {
            boolean openTree = doubleClick && hit.id.equals(selectedId) && !(singlePetTree() && hit.id.equals(focusId));
            if (hit.id.equals(compareId)) compareId = selectedId;
            selectedId = hit.id;
            updateRelation();
            updateControls();
            if (openTree && this.minecraft != null) {
                this.minecraft.setScreen(new FamilyTreeViewScreen(this, snapshot, hit.id));
                return true;
            }
        }
        dragging = true;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        return true;
    }

    @Override
    protected void onMouseRelease(int button) {
        if (isLeftButton(button)) dragging = false;
    }

    @Override
    protected boolean onMouseDrag(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging) {
            viewport.panX += (mouseX - lastMouseX);
            viewport.panY += (mouseY - lastMouseY);
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (!inCanvas(mouseX, mouseY) || overDrawer(mouseX, mouseY)) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        viewport.zoomAt(mouseX, mouseY, verticalAmount);
        return true;
    }

    @Override
    public void onClose() {
        dragging = false;
        if (this.minecraft != null) this.minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private TreeLayout.Node findNodeAt(double mouseX, double mouseY) {
        if (tree == null) return null;
        for (TreeLayout.Node node : tree.nodes) {
            int x = (int) Math.round(node.x * viewport.zoom + viewport.panX);
            int y = (int) Math.round(node.y * viewport.zoom + viewport.panY);
            int w = TreeViewport.nodeWidth(viewport.zoom);
            int h = TreeRenderer.scaled(tree.cardHeight, viewport.zoom);
            if (mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h) {
                return node;
            }
        }
        return null;
    }
}
