package com.egakh.familytree.client.screen;

import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.client.settings.FamilyTreeClientSettings;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;
import com.egakh.familytree.network.payloads.DiscoverPetsRequest;
import com.egakh.familytree.network.payloads.LinkParentsRequest;
import com.egakh.familytree.permissions.PetAccess;
import com.egakh.familytree.client.platform.ClientTransport;
import com.egakh.familytree.util.AnimalCategory;
import com.egakh.familytree.util.HorseStatUnits.Stat;
import com.egakh.familytree.util.Onboarding;
import com.egakh.familytree.util.VariantText;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

public class FamilyTreeBrowserScreen extends FamilyTreeScreen {
    private static WeakReference<FamilyTreeBrowserScreen> ACTIVE = new WeakReference<>(null);

    private FamilyTreeSnapshotPayload snapshot;
    private final List<AnimalRecord> filtered = new ArrayList<>();

    private EditBox search;
    private Button filterAll;
    private Button filterAlive;
    private Button filterDeceased;
    private Button statusButton;
    private Button discoverButton;
    private Button plannerButton;
    private boolean viewingAll = true;
    // Remembers the chosen tab while the game runs. Null shows every animal.
    private static AnimalCategory lastCategory = AnimalCategory.PETS;
    private AnimalCategory category = lastCategory;
    private List<AnimalCategory> tabs = List.of();

    private enum Filter { ALL, ALIVE, DECEASED }
    private Filter filter = Filter.ALL;

    private static final Stat[] SORTS = {null, Stat.SPEED, Stat.JUMP, Stat.HEALTH};
    private int sort = 0;

    private int scroll = 0;
    private static final int ROW_HEIGHT = 42;
    private static final int HINT_HEIGHT = 20;
    private static final int CARD_BG_ALIVE = 0x99202830;
    private static final int CARD_BG_DECEASED = 0x991A1A1A;
    private static final int CARD_HOVER_OVERLAY = 0x22FFFFFF;
    private static final int AVATAR_SIZE = 28;
    private static final int PILL_ALIVE = 0xFF3A9D5B;
    private static final int PILL_DECEASED = 0xFF9E3B3B;
    private static final int TEXT_PRIMARY = 0xFFFFFFFF;
    private static final int TEXT_PRIMARY_DIM = 0xFFBBBBBB;
    private static final int TEXT_SECONDARY = 0xFFAAB1BB;
    private static final int TEXT_MUTED = 0xFF8A909A;
    private static final int TEXT_LINK = 0xFF8CC8FF;
    private static final int STATUS_INFO = 0xFFCCCCCC;
    private static final int STATUS_WARNING = 0xFFFFB35C;
    private static final int GUIDE_TEXT = 0xFFFFD27A;
    private static final int PILL_EXAMPLE = 0xFFB07A1E;
    private static final int CARD_BG_EXAMPLE = 0x99302814;
    private static final int SPECIES_LABEL = 0xFFAAB1BB;
    private static final int NAV_DIVIDER = 0x40FFFFFF;
    private static final int TAB_MARK = 0xFFFFD24A;
    private static final int HINT_COLOR = 0xFF808080;
    private int listTop = 84;
    private HeaderFlow.Slot speciesLabelSlot;
    private HeaderFlow.Slot currentTabSlot;
    private int navTop = -1;
    private boolean titleCentered;
    private boolean searchHadFocus;
    private int speciesOffset;
    private int discoveryTicks;
    private boolean loadingFailed;

    private final Map<AnimalCategory, Integer> otherTabMatches = new EnumMap<>(AnimalCategory.class);
    private final List<String> leadLines = new ArrayList<>();
    private int guideFrom;
    private boolean exampleShown;
    private AnimalRecord examplePreview;
    private Set<UUID> discoveryBaseline;
    private Component status;
    private int statusColor;
    private int statusTicks;

    public static void loadingFailed() {
        FamilyTreeBrowserScreen screen = ACTIVE.get();
        if (screen != null) {
            screen.loadingFailed = true;
            screen.discoveryTicks = 0;
            if (screen.discoveryBaseline != null) {
                screen.discoveryBaseline = null;
                screen.showStatus(Component.translatable("familytree.discover.refused"), STATUS_WARNING);
            }
            if (screen.discoverButton != null) screen.discoverButton.active = ClientTransport.canSend(DiscoverPetsRequest.TYPE);
        }
    }

    public FamilyTreeBrowserScreen() {
        super(Component.translatable("familytree.screen.browser.title"));
        ACTIVE = new WeakReference<>(this);
    }

    public static void deliverSnapshot(FamilyTreeSnapshotPayload payload) {
        FamilyTreeBrowserScreen screen = ACTIVE.get();
        if (screen != null) screen.applySnapshot(payload);
    }

    public static void deliverRename(AnimalRecord updated) {
        FamilyTreeBrowserScreen screen = ACTIVE.get();
        if (screen == null || screen.snapshot == null) return;
        for (AnimalRecord record : screen.snapshot.records()) {
            if (!record.id().equals(updated.id())) continue;
            record.rename(updated.originalName(), updated.nameAutogenerated());
            record.setTreeName(updated.treeName());
        }
        screen.recompute();
    }

    private void applySnapshot(FamilyTreeSnapshotPayload payload) {
        loadingFailed = false;
        if (discoveryBaseline != null) {
            int added = 0;
            for (AnimalRecord record : payload.records()) if (!discoveryBaseline.contains(record.id())) added++;
            discoveryBaseline = null;
            showStatus(added > 0 ? Component.translatable("familytree.discover.found", added)
                    : Component.translatable("familytree.discover.none"), STATUS_INFO);
        }
        this.snapshot = payload;
        discoveryTicks = 0;
        this.viewingAll = payload.viewingAll();
        if (!sortAvailable()) sort = 0;
        if (this.minecraft != null) relayout();
    }

    private void showStatus(Component message, int color) {
        status = message;
        statusColor = color;
        statusTicks = 160;
    }

    private Component scopeLabel(boolean all) {
        return Component.translatable(all ? "familytree.screen.scope.all" : "familytree.screen.scope.mine");
    }

    Component scopeLabel() { return scopeLabel(viewingAll); }

    /**
     * In singleplayer with nobody else's animals the toggle changes nothing, so it stays hidden. It stays while Mine is
     * chosen, since a Mine snapshot never holds the other owners' animals that would bring it back.
     */
    boolean scopeAvailable() {
        if (snapshot == null || !snapshot.mayViewAll()) return false;
        if (!viewingAll || this.minecraft == null || this.minecraft.player == null) return true;
        var server = this.minecraft.getSingleplayerServer();
        if (server == null || server.isPublished()) return true;
        UUID viewer = this.minecraft.player.getUUID();
        return snapshot.records().stream().anyMatch(record -> record.ownerId() != null && !viewer.equals(record.ownerId()));
    }

    Component sortLabel() { return sortLabel(sort); }

    void cycleSort() {
        sort = (sort + 1) % SORTS.length;
        scroll = 0;
        recompute();
    }

    boolean sortAvailable() {
        return snapshot != null && FamilyTreeClientSettings.showHorseStats()
                && snapshot.records().stream().anyMatch(HorseStatsText::has);
    }

    /** Newer games move keyboard focus to the first widget after rebuilding, so the search box takes it back after. */
    private void relayout() {
        searchHadFocus = search != null && search.isFocused();
        rebuildWidgets();
        if (searchHadFocus && search != null) setFocused(search);
    }

    @Override
    protected void init() {
        tabs = computeTabs();
        List<Map.Entry<String, Component>> species = new ArrayList<>(collectSpecies(snapshot == null ? List.of()
                : snapshot.records().stream().filter(record -> tabs.isEmpty() || category == null
                        || PetFaceRenderer.category(record.speciesId()) == category).toList()).entrySet());

        Component discoverLabel = Component.translatable("familytree.discover.button");
        Component[] filterLabels = {Component.translatable("familytree.screen.filter.all"),
                Component.translatable("familytree.screen.filter.alive"), Component.translatable("familytree.screen.filter.deceased")};
        boolean sortShown = sortAvailable();
        if (!sortShown) sort = 0;
        boolean scopeShown = scopeAvailable();
        Component settingsLabel = Component.translatable("familytree.screen.settings");
        Component helpLabel = Component.translatable("familytree.help.button");
        Component refreshLabel = Component.translatable("familytree.refresh");
        Component moreLabel = Component.translatable("familytree.screen.more");
        Component speciesLabel = Component.translatable("familytree.screen.species_trees");
        Component plannerLabel = Component.translatable("familytree.planner.title");
        List<Component> tabLabels = tabs.stream().<Component>map(tab -> Component.translatable(
                "familytree.screen.category." + (tab == null ? "all" : tab.key()))).toList();

        int sortWidth = 0;
        if (sortShown) for (int i = 0; i < SORTS.length; i++) sortWidth = Math.max(sortWidth, labelWidth(sortLabel(i), 60));
        int[] filterWidths = new int[filterLabels.length];
        for (int i = 0; i < filterLabels.length; i++) filterWidths[i] = labelWidth(filterLabels[i], 36);
        int statusWidth = 0;
        for (Filter option : Filter.values()) statusWidth = Math.max(statusWidth, labelWidth(statusLabel(option), 60));
        int[] tabWidths = tabLabels.stream().mapToInt(label -> labelWidth(label, 40)).toArray();
        int tabCycleWidth = tabLabels.stream().mapToInt(label -> labelWidth(cycleLabel(label), 40)).max().orElse(0);
        int[] speciesWidths = species.stream().mapToInt(entry -> labelWidth(entry.getValue(), 40)).toArray();
        // Every tab's species size the header, so switching tabs never moves the buttons.
        int[] layoutSpecies = collectSpecies(snapshot == null ? List.of() : snapshot.records()).values().stream()
                .mapToInt(label -> labelWidth(label, 40)).toArray();
        int plannerWidth = Math.min(this.width / 2, labelWidth(plannerLabel, 80));
        BrowserLayout.Plan plan = BrowserLayout.plan(new BrowserLayout.Widths(this.font.width(this.title), plannerWidth,
                labelWidth(discoverLabel, 60), filterWidths, statusWidth, sortWidth,
                scopeShown ? Math.max(labelWidth(scopeLabel(true), 60), labelWidth(scopeLabel(false), 60)) : 0,
                labelWidth(settingsLabel, 40), labelWidth(helpLabel, 40), labelWidth(refreshLabel, 40), labelWidth(moreLabel, 40),
                tabWidths, tabCycleWidth, this.font.width(speciesLabel), layoutSpecies), this.width, this.height);
        listTop = plan.listTop();
        titleCentered = !plan.titleSlots().isEmpty();

        HeaderFlow.Slot slot = plan.slot("search");
        boolean searchFocused = searchHadFocus || (search != null && search.isFocused());
        String previousSearch = search == null ? "" : search.getValue();
        this.search = new EditBox(this.font, slot.x(), slot.y(), slot.width(), 18,
                Component.translatable("familytree.screen.search"));
        this.search.setMaxLength(64);
        this.search.setValue(previousSearch);
        this.search.setResponder(s -> { scroll = 0; recompute(); });
        this.addRenderableWidget(this.search);
        if (searchFocused) this.setInitialFocus(this.search);

        discoverButton = plan.slot("discover") == null ? null : addAt(plan, "discover", discoverLabel, button -> discover());
        if (discoverButton != null) discoverButton.active = discoveryAvailable();

        filterAll = filterAlive = filterDeceased = statusButton = null;
        if (plan.statusCycle()) {
            statusButton = addAt(plan, "status", statusLabel(filter), b -> chooseFilter(Filter.values()[(filter.ordinal() + 1) % Filter.values().length]));
        } else {
            filterAll = addAt(plan, "filter0", filterLabels[0], b -> chooseFilter(Filter.ALL));
            filterAlive = addAt(plan, "filter1", filterLabels[1], b -> chooseFilter(Filter.ALIVE));
            filterDeceased = addAt(plan, "filter2", filterLabels[2], b -> chooseFilter(Filter.DECEASED));
        }
        if (sortShown && plan.slot("sort") != null) addAt(plan, "sort", sortLabel(sort), button -> {
            cycleSort();
            button.setMessage(sortLabel());
        });
        if (scopeShown && plan.slot("scope") != null) addAt(plan, "scope", scopeLabel(viewingAll), b -> toggleScope());
        if (plan.collapsed()) addAt(plan, "more", moreLabel, b -> minecraft.setScreen(new BrowserMoreScreen(this, plan.inMore())));
        if (plan.slot("settings") != null) {
            addAt(plan, "settings", settingsLabel, b -> openSettings());
            addAt(plan, "help", helpLabel, b -> openHelp());
            addAt(plan, "refresh", refreshLabel, b -> refresh());
        }
        currentTabSlot = null;
        if (plan.tabCycle()) {
            int current = Math.max(0, tabs.indexOf(category));
            AnimalCategory next = tabs.get((current + 1) % tabs.size());
            addAt(plan, "tabs", cycleLabel(tabLabels.get(current)), b -> chooseCategory(next));
        } else {
            for (int i = 0; i < tabs.size(); i++) {
                AnimalCategory tab = tabs.get(i);
                addAt(plan, "tab" + i, tabLabels.get(i), b -> chooseCategory(tab)).active = tab != category;
                if (tab == category) currentTabSlot = plan.slot("tab" + i);
            }
        }
        speciesLabelSlot = plan.slot("speciesLabel");
        HeaderFlow.Slot firstTab = plan.slot(plan.tabCycle() ? "tabs" : "tab0");
        navTop = firstTab != null ? firstTab.y() : speciesLabelSlot != null ? speciesLabelSlot.y() : -1;
        HeaderFlow.Slot strip = plan.slot("species");
        if (strip != null) addSpeciesStrip(strip, species, speciesWidths);

        plannerButton = addRenderableWidget(Button.builder(plannerLabel, button -> {
            if (snapshot != null) minecraft.setScreen(new BreedingPlannerScreen(this, snapshot, null, null));
        }).bounds(this.width - 16 - plannerWidth, BrowserLayout.TITLE_Y, plannerWidth, 18).build());
        plannerButton.active = snapshot != null;
        recompute();
    }

    boolean discoveryAvailable() {
        return discoveryTicks == 0 && ClientTransport.canSend(DiscoverPetsRequest.TYPE);
    }

    void discover() {
        if (discoverButton != null) discoverButton.active = false;
        discoveryTicks = 200;
        discoveryBaseline = new HashSet<>();
        if (snapshot != null) for (AnimalRecord record : snapshot.records()) discoveryBaseline.add(record.id());
        showStatus(Component.translatable("familytree.discover.searching"), STATUS_INFO);
        FamilyTreeClient.discover(viewingAll);
    }

    private static Component statusLabel(Filter option) {
        return Component.translatable("familytree.screen.status_filter", Component.translatable(switch (option) {
            case ALL -> "familytree.screen.filter.all";
            case ALIVE -> "familytree.screen.filter.alive";
            case DECEASED -> "familytree.screen.filter.deceased";
        }));
    }

    /** On the smallest screens one button stands for the tabs and moves to the next tab on each press. */
    private static Component cycleLabel(Component tab) {
        return Component.literal("< ").append(tab).append(" >");
    }

    private Button addAt(BrowserLayout.Plan plan, String key, Component label, Button.OnPress action) {
        HeaderFlow.Slot slot = plan.slot(key);
        return addRenderableWidget(Button.builder(label, action).bounds(slot.x(), slot.y(), slot.width(), 18).build());
    }

    private void addSpeciesStrip(HeaderFlow.Slot strip, List<Map.Entry<String, Component>> species, int[] widths) {
        speciesOffset = Math.max(0, Math.min(speciesOffset, species.size() - 1));
        int[] shown = BrowserLayout.visibleSpecies(widths, speciesOffset, strip.width());
        boolean arrows = shown[0] > 0 || shown[1] < species.size();
        int x = strip.x() + (arrows ? BrowserLayout.ARROW + HeaderFlow.GAP : 0);
        for (int i = shown[0]; i < shown[1]; i++) {
            Map.Entry<String, Component> entry = species.get(i);
            int width = Math.min(widths[i], strip.width() - (arrows ? 2 * (BrowserLayout.ARROW + HeaderFlow.GAP) : 0));
            addRenderableWidget(Button.builder(entry.getValue(), b -> openSpeciesForest(entry.getKey(), entry.getValue()))
                    .bounds(x, strip.y(), width, 18).build());
            x += width + HeaderFlow.GAP;
        }
        if (!arrows) return;
        int first = shown[0], end = shown[1];
        addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            speciesOffset = BrowserLayout.previousPage(widths, first, strip.width());
            relayout();
        }).bounds(strip.x(), strip.y(), BrowserLayout.ARROW, 18).build()).active = first > 0;
        addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            speciesOffset = end;
            relayout();
        }).bounds(strip.x() + strip.width() - BrowserLayout.ARROW, strip.y(), BrowserLayout.ARROW, 18).build()).active = end < species.size();
    }

    private void openSettings() { minecraft.setScreen(new FamilyTreeSettingsScreen(this)); }

    private void openHelp() { minecraft.setScreen(new FamilyTreeHelpScreen(this)); }

    void refresh() {
        discoveryBaseline = null;
        FamilyTreeClient.requestSnapshot(viewingAll);
    }

    private void chooseFilter(Filter chosen) {
        filter = chosen;
        scroll = 0;
        recompute();
    }

    private Component sortLabel(int index) {
        Stat stat = SORTS[index];
        return Component.translatable("familytree.screen.sort",
                stat == null ? Component.translatable("familytree.screen.sort.name").getString() : HorseStatsText.sortValueLabel(stat));
    }

    private void recompute() {
        filtered.clear();
        otherTabMatches.clear();
        if (snapshot == null) return;
        String q = search == null ? "" : search.getValue().toLowerCase(Locale.ROOT).trim();
        for (AnimalRecord r : snapshot.records()) {
            if (filter == Filter.ALIVE && r.deceased()) continue;
            if (filter == Filter.DECEASED && !r.deceased()) continue;
            if (!q.isEmpty() && !matches(r, q)) continue;
            if (!tabs.isEmpty() && category != null) {
                AnimalCategory recordCategory = PetFaceRenderer.category(r.speciesId());
                if (recordCategory != category) {
                    if (!q.isEmpty()) otherTabMatches.merge(recordCategory, 1, Integer::sum);
                    continue;
                }
            }
            filtered.add(r);
        }
        if (filterAll != null) {
            filterAll.active = filter != Filter.ALL;
            filterAlive.active = filter != Filter.ALIVE;
            filterDeceased.active = filter != Filter.DECEASED;
        }
        if (statusButton != null) statusButton.setMessage(statusLabel(filter));
        Comparator<AnimalRecord> byName = Comparator.comparing(AnimalRecord::name, String.CASE_INSENSITIVE_ORDER);
        Stat stat = SORTS[sort];
        filtered.sort(stat == null ? byName : Comparator.comparing((AnimalRecord pet) -> stat.value(pet.horseStats()),
                Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(byName));
        updateOnboarding(q);
        scroll = Math.min(scroll, maxScroll());
    }

    /** The lines above the rows: why the list is empty, then the Add parents guidance for a near-empty history. */
    private void updateOnboarding(String query) {
        leadLines.clear();
        exampleShown = FamilyTreeClientSettings.showExample() && Onboarding.showExample(snapshot.records(), query);
        var player = this.minecraft == null ? null : this.minecraft.player;
        Predicate<AnimalRecord> editable = player == null ? pet -> false
                : pet -> PetAccess.canManage(pet, player.getUUID(), snapshot.mayManageAll());
        boolean guideShown = query.isEmpty() && ClientTransport.canSend(LinkParentsRequest.TYPE)
                && Onboarding.suggestAddParents(snapshot.records(), editable) && filtered.stream().anyMatch(editable);
        if (this.font == null) return;
        int width = this.width - 64;
        if (filtered.isEmpty()) leadLines.addAll(wrap(snapshot.records().isEmpty()
                ? Component.translatable("familytree.screen.empty") : noMatches(query), width));
        guideFrom = leadLines.size();
        if (guideShown) leadLines.addAll(wrap(Component.translatable("familytree.onboarding.parents"), width));
    }

    /** Names the filters actually in effect, so the advice fits the tab, the status filter, and the search. */
    private Component noMatches(String query) {
        String status = switch (filter) {
            case ALL -> "";
            case ALIVE -> ".alive";
            case DECEASED -> ".deceased";
        };
        if (!query.isEmpty()) return Component.translatable("familytree.screen.no_matches.search" + status, search.getValue().trim());
        return Component.translatable(filter == Filter.ALL ? "familytree.screen.no_matches.tab" : "familytree.screen.no_matches" + status);
    }

    private int leadHeight() {
        return leadLines.isEmpty() ? 0 : 8 + leadLines.size() * (this.font.lineHeight + 3) + 4;
    }

    private static boolean matches(AnimalRecord r, String query) {
        Component variant = VariantText.shownLabel(r);
        String hay = (r.name() + " " + r.speciesId() + " " + speciesName(r.speciesId()).getString()
                + (variant == null ? "" : " " + variant.getString())).toLowerCase(Locale.ROOT);
        return hay.contains(query);
    }

    private int otherTabTotal() {
        int total = 0;
        for (int count : otherTabMatches.values()) total += count;
        return total;
    }

    private int contentHeight() {
        return leadHeight() + filtered.size() * ROW_HEIGHT + (otherTabTotal() > 0 ? HINT_HEIGHT : 0)
                + (exampleShown ? ROW_HEIGHT : 0);
    }

    private int rowsTop() {
        return listTop + 4 - scroll + leadHeight();
    }

    private int hintTop() {
        return otherTabTotal() > 0 ? rowsTop() + filtered.size() * ROW_HEIGHT : -1;
    }

    private int exampleTop() {
        return exampleShown ? rowsTop() + filtered.size() * ROW_HEIGHT + (otherTabTotal() > 0 ? HINT_HEIGHT : 0) : -1;
    }

    private int maxScroll() {
        return Math.max(0, contentHeight() + 4 - (this.height - 16 - listTop));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        searchHadFocus = search != null && search.isFocused();
        super.extractRenderState(gfx, mouseX, mouseY, delta);
        drawTitle(gfx);
        drawNavigation(gfx);
        drawSearchHint(gfx);

        int listBottom = this.height - 16;
        int listLeft = 16;
        int listRight = this.width - 16;

        gfx.fill(listLeft, listTop, listRight, listBottom, 0x80000000);
        drawBorder(gfx, listLeft, listTop, listRight, listBottom, 0x40FFFFFF);
        drawStatus(gfx);

        if (snapshot == null) {
            gfx.centeredText(this.font, Component.translatable(loadingFailed ? "familytree.screen.load_failed" : "familytree.screen.loading"),
                    this.width / 2, listTop + 24, 0xFFCCCCCC);
            return;
        }

        gfx.enableScissor(listLeft, listTop, listRight, listBottom);
        int lineY = listTop + 4 - scroll + 8;
        for (int i = 0; i < leadLines.size(); i++) {
            String line = leadLines.get(i);
            gfx.text(this.font, line, (this.width - this.font.width(line)) / 2, lineY, i >= guideFrom ? GUIDE_TEXT : 0xFFCCCCCC);
            lineY += this.font.lineHeight + 3;
        }
        int y = rowsTop();
        for (int i = 0; i < filtered.size(); i++) {
            AnimalRecord r = filtered.get(i);
            int rowTop = y + i * ROW_HEIGHT;
            int rowBottom = rowTop + ROW_HEIGHT - 2;
            if (rowBottom < listTop || rowTop > listBottom) continue;
            boolean hover = mouseX >= listLeft && mouseX <= listRight && mouseY >= Math.max(rowTop, listTop)
                    && mouseY <= Math.min(rowBottom, listBottom);
            drawCard(gfx, r, listLeft + 4, rowTop, listRight - 4, rowBottom, hover);
        }
        int others = otherTabTotal();
        int hintTop = hintTop();
        if (others > 0) {
            boolean hover = mouseY >= Math.max(hintTop, listTop) && mouseY < Math.min(hintTop + HINT_HEIGHT, listBottom)
                    && mouseX >= listLeft && mouseX <= listRight;
            String text = trimToWidth(Component.translatable("familytree.screen.other_tabs", others).getString(), listRight - listLeft - 16);
            gfx.text(this.font, Component.literal(text).withStyle(ChatFormatting.UNDERLINE).getVisualOrderText(),
                    (this.width - this.font.width(text)) / 2, hintTop + 6, hover ? TEXT_PRIMARY : TEXT_LINK);
        }
        if (exampleShown) {
            int exampleTop = exampleTop();
            int exampleBottom = exampleTop + ROW_HEIGHT - 2;
            boolean hover = mouseX >= listLeft && mouseX <= listRight && mouseY >= Math.max(exampleTop, listTop)
                    && mouseY <= Math.min(exampleBottom, listBottom);
            if (exampleBottom >= listTop && exampleTop <= listBottom)
                drawExampleCard(gfx, listLeft + 4, exampleTop, listRight - 4, exampleBottom, hover);
        }
        gfx.disableScissor();
    }

    /** Centered when it clears the planner button, otherwise left-aligned and shortened. */
    private void drawTitle(GuiGraphicsExtractor gfx) {
        int right = plannerButton == null ? this.width - 16 : plannerButton.getX() - 8;
        int titleWidth = this.font.width(this.title);
        if (titleCentered || (this.width + titleWidth) / 2 <= right) {
            gfx.centeredText(this.font, this.title, this.width / 2, 13, 0xFFFFFFFF);
        } else {
            gfx.text(this.font, trimToWidth(this.title.getString(), right - 16), 16, 13, 0xFFFFFFFF);
        }
    }

    /**
     * A divider sets the tabs and species trees apart from the search and filter buttons, a mark under the chosen tab
     * tells it from a disabled button, and a label says the species buttons open trees.
     */
    private void drawNavigation(GuiGraphicsExtractor gfx) {
        if (navTop < 0) return;
        gfx.fill(16, navTop - 3, this.width - 16, navTop - 2, NAV_DIVIDER);
        if (currentTabSlot != null)
            gfx.fill(currentTabSlot.x() + 2, currentTabSlot.y() + 19, currentTabSlot.x() + currentTabSlot.width() - 2,
                    currentTabSlot.y() + 21, TAB_MARK);
        if (speciesLabelSlot != null)
            gfx.text(this.font, Component.translatable("familytree.screen.species_trees"), speciesLabelSlot.x(),
                    speciesLabelSlot.y() + 5, SPECIES_LABEL);
    }

    /** The game's own hint hides once the box has focus and isn't trimmed to it; this one stays until the player types. */
    private void drawSearchHint(GuiGraphicsExtractor gfx) {
        if (search == null || !search.getValue().isEmpty()) return;
        int cursor = search.isFocused() ? this.font.width("_") : 0;
        String hint = trimToWidth(Component.translatable("familytree.screen.search").getString(), search.getWidth() - 8 - cursor);
        gfx.text(this.font, hint, search.getX() + 4 + cursor, search.getY() + 5, HINT_COLOR);
    }

    /** The key that opens Family Tree closes it too, unless the player is typing a search. */
    @Override
    protected boolean onKeyPress(int key) {
        if (!openTreeKey || (search != null && search.isFocused())) return false;
        onClose();
        return true;
    }

    private void drawStatus(GuiGraphicsExtractor gfx) {
        if (status == null || statusTicks <= 0) return;
        String text = trimToWidth(status.getString(), this.width - 40);
        int x = (this.width - this.font.width(text)) / 2;
        gfx.fill(x - 4, this.height - 14, x + this.font.width(text) + 4, this.height - 2, 0xC0101418);
        gfx.text(this.font, text, x, this.height - 12, statusColor);
    }

    @Override
    protected boolean onMouseClick(double mouseX, double mouseY, int button, boolean doubleClick) {
        if (!isLeftButton(button)) return false;
        if (snapshot == null) return false;

        int listBottom = this.height - 16;
        int listLeft = 16;
        int listRight = this.width - 16;

        if (mouseX < listLeft || mouseX > listRight || mouseY < listTop || mouseY > listBottom) {
            return false;
        }
        int hintTop = hintTop();
        if (otherTabTotal() > 0 && mouseY >= hintTop && mouseY < hintTop + HINT_HEIGHT) {
            showOtherTabs();
            return true;
        }
        int exampleTop = exampleTop();
        if (exampleShown && mouseY >= exampleTop && mouseY <= exampleTop + ROW_HEIGHT - 2) {
            if (this.minecraft != null) this.minecraft.setScreen(FamilyTreeViewScreen.example(this));
            return true;
        }
        if (filtered.isEmpty()) return false;

        double relY = mouseY - rowsTop();
        int idx = (int) Math.floor(relY / ROW_HEIGHT);
        if (relY < 0 || idx >= filtered.size()) return false;
        AnimalRecord clicked = filtered.get(idx);
        if (this.minecraft != null) {
            this.minecraft.setScreen(new FamilyTreeViewScreen(this, snapshot, clicked.id()));
        }
        return true;
    }

    /** Opens the one tab that holds the other matches, or All animals when they are spread over several. */
    private void showOtherTabs() {
        AnimalCategory target = otherTabMatches.size() == 1 && filtered.isEmpty() ? otherTabMatches.keySet().iterator().next() : null;
        chooseCategory(target);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) (verticalAmount * ROW_HEIGHT)));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static String shortSpecies(String id) {
        int colon = id.indexOf(':');
        return colon >= 0 ? id.substring(colon + 1) : id;
    }

    @Override public void tick() {
        super.tick();
        if (statusTicks > 0) statusTicks--;
        if (discoveryTicks > 0 && --discoveryTicks == 0 && discoverButton != null)
            discoverButton.active = ClientTransport.canSend(DiscoverPetsRequest.TYPE);
    }

    void toggleScope() {
        if (snapshot == null || !snapshot.mayViewAll()) return;
        discoveryBaseline = null;
        FamilyTreeClient.requestSnapshot(!viewingAll);
    }

    private void openSpeciesForest(String speciesId, Component title) {
        if (this.minecraft == null || snapshot == null) return;
        this.minecraft.setScreen(FamilyTreeViewScreen.forSpecies(this, snapshot, speciesId, title));
    }

    /** Tabs appear once a player has more than one kind of animal, so a pet-only history looks as it did before. */
    private List<AnimalCategory> computeTabs() {
        if (snapshot == null) return List.of();
        EnumSet<AnimalCategory> present = EnumSet.noneOf(AnimalCategory.class);
        for (AnimalRecord record : snapshot.records()) present.add(PetFaceRenderer.category(record.speciesId()));
        if (present.size() < 2) return List.of();
        if (category != null && !present.contains(category)) category = present.iterator().next();
        List<AnimalCategory> result = new ArrayList<>(present);
        result.add(null);
        return result;
    }

    private void chooseCategory(AnimalCategory chosen) {
        category = chosen;
        lastCategory = chosen;
        scroll = 0;
        speciesOffset = 0;
        relayout();
    }

    private Map<String, Component> collectSpecies(Collection<AnimalRecord> records) {
        Map<String, Component> species = new LinkedHashMap<>();
        records.stream()
                .sorted(Comparator.comparing(record -> speciesSortKey(record.speciesId())))
                .forEach(record -> species.putIfAbsent(record.speciesId(), speciesName(record.speciesId())));

        return species;
    }

    private static String speciesSortKey(String speciesId) {
        return switch (speciesId) {
            case "minecraft:wolf" -> "01_wolf";
            case "minecraft:cat" -> "02_cat";
            case "minecraft:parrot" -> "03_parrot";
            default -> "99_" + shortSpecies(speciesId);
        };
    }

    /** The game's own entity name, so the label follows the player's language. */
    static Component speciesName(String speciesId) {
        int colon = speciesId.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : speciesId.substring(0, colon);
        String path = colon < 0 ? speciesId : speciesId.substring(colon + 1);
        return Component.translatableWithFallback("entity." + namespace + "." + path, path.replace('_', ' '));
    }

    private static String buildAgeSummary(long birthDay, long worldAge) {
        boolean showBirthDay = FamilyTreeClientSettings.showBirthDay();
        boolean showAge = FamilyTreeClientSettings.showAge();
        if (showBirthDay && showAge) {
            return Component.translatable("familytree.screen.age_summary", birthDay, worldAge).getString();
        }
        if (showBirthDay) {
            return Component.translatable("familytree.node.born_world", birthDay).getString();
        }
        if (showAge) {
            return Component.translatable("familytree.screen.age_days", worldAge).getString();
        }
        return "";
    }

    private void drawCard(GuiGraphicsExtractor gfx, AnimalRecord r,
                          int left, int top, int right, int bottom, boolean hover) {
        int height = bottom - top;
        int accent = speciesAccentColor(r.speciesId());

        gfx.fill(left, top, right, bottom, r.deceased() ? CARD_BG_DECEASED : CARD_BG_ALIVE);
        if (hover) {
            gfx.fill(left, top, right, bottom, CARD_HOVER_OVERLAY);
        }
        gfx.fill(left, top, left + 3, bottom, accent);

        int avatarX = left + 10;
        int avatarY = top + (height - AVATAR_SIZE) / 2;
        drawAvatar(gfx, r, accent, avatarX, avatarY);

        boolean deceased = r.deceased();
        String statusText = Component.translatable(deceased
                ? "familytree.screen.status.deceased"
                : "familytree.screen.status.alive").getString();
        int pillW = this.font.width(statusText) + 12;
        int pillH = 14;
        int pillX = right - 10 - pillW;
        int pillY = top + 8;
        drawPill(gfx, pillX, pillY, pillW, pillH, statusText,
                deceased ? PILL_DECEASED : PILL_ALIVE);

        int textLeft = avatarX + AVATAR_SIZE + 10;
        long worldAge = deceased && r.deathWorldDay() != null
                ? r.deathWorldDay() - r.birthWorldDay()
                : snapshot.currentWorldDay() - r.birthWorldDay();
        String ageStr = buildAgeSummary(r.birthWorldDay(), worldAge);
        int subtitleRight = pillX;
        if (!ageStr.isEmpty()) {
            ageStr = trimToWidth(ageStr, Math.max(10, right - 10 - textLeft - 40));
            int ageX = right - 10 - this.font.width(ageStr);
            gfx.text(this.font, Component.literal(ageStr), ageX, pillY + pillH + 4, TEXT_MUTED);
            subtitleRight = Math.min(subtitleRight, ageX);
        }

        gfx.text(this.font, Component.literal(trimToWidth(r.name(), Math.max(10, pillX - 8 - textLeft))),
                textLeft, top + 9, deceased ? TEXT_PRIMARY_DIM : TEXT_PRIMARY);
        drawSubtitle(gfx, trimToWidth(buildSubtitle(r), Math.max(10, subtitleRight - 8 - textLeft)), textLeft, top + 22);
    }

    /** Marked Example in its pill, its colors, and its text, so nobody takes it for one of their own animals. */
    private void drawExampleCard(GuiGraphicsExtractor gfx, int left, int top, int right, int bottom, boolean hover) {
        if (examplePreview == null) examplePreview = ExampleFamily.records().stream()
                .filter(pet -> pet.id().equals(ExampleFamily.focus())).findFirst().orElseThrow();
        gfx.fill(left, top, right, bottom, CARD_BG_EXAMPLE);
        if (hover) gfx.fill(left, top, right, bottom, CARD_HOVER_OVERLAY);
        gfx.fill(left, top, left + 3, bottom, PILL_EXAMPLE);
        int avatarX = left + 10;
        drawAvatar(gfx, examplePreview, PILL_EXAMPLE, avatarX, top + (bottom - top - AVATAR_SIZE) / 2);
        String badge = Component.translatable("familytree.example.badge").getString();
        int pillW = this.font.width(badge) + 12;
        int pillX = right - 10 - pillW;
        drawPill(gfx, pillX, top + 8, pillW, 14, badge, PILL_EXAMPLE);
        int textLeft = avatarX + AVATAR_SIZE + 10;
        gfx.text(this.font, Component.literal(trimToWidth(Component.translatable("familytree.example.row").getString(),
                Math.max(10, pillX - 8 - textLeft))), textLeft, top + 9, GUIDE_TEXT);
        gfx.text(this.font, Component.literal(trimToWidth(Component.translatable("familytree.example.subtitle").getString(),
                Math.max(10, right - 10 - textLeft))), textLeft, top + 22, TEXT_SECONDARY);
    }

    private void drawAvatar(GuiGraphicsExtractor gfx, AnimalRecord r, int accent, int x, int y) {
        if (PetFaceRenderer.hasFace(r)) {
            gfx.fill(x, y, x + AVATAR_SIZE, y + AVATAR_SIZE, 0xFF2A2A2A);
            drawBorder(gfx, x, y, x + AVATAR_SIZE, y + AVATAR_SIZE, accent);
            PetFaceRenderer.drawFace(gfx, this.font, r, x + 3, y + 3, AVATAR_SIZE - 6);
            return;
        }
        gfx.fill(x, y, x + AVATAR_SIZE, y + AVATAR_SIZE, accent);
        gfx.fill(x, y, x + AVATAR_SIZE, y + 1, 0x33FFFFFF);
        String initial = avatarInitial(r.name());
        gfx.centeredText(this.font, Component.literal(initial),
                x + AVATAR_SIZE / 2, y + (AVATAR_SIZE - this.font.lineHeight) / 2 + 1, 0xFFFFFFFF);
    }

    private void drawPill(GuiGraphicsExtractor gfx, int x, int y, int w, int h, String text, int bg) {
        gfx.fill(x, y, x + w, y + h, bg);
        gfx.fill(x, y, x + w, y + 1, 0x33FFFFFF);
        gfx.centeredText(this.font, Component.literal(text),
                x + w / 2, y + (h - this.font.lineHeight) / 2 + 1, 0xFFFFFFFF);
    }

    static void drawBorder(GuiGraphicsExtractor gfx, int l, int t, int r, int b, int color) {
        gfx.fill(l, t, r, t + 1, color);
        gfx.fill(l, b - 1, r, b, color);
        gfx.fill(l, t, l + 1, b, color);
        gfx.fill(r - 1, t, r, b, color);
    }

    static int speciesAccentColor(String speciesId) {
        return switch (speciesId) {
            case "minecraft:wolf" -> 0xFF9AA0A8;
            case "minecraft:cat" -> 0xFFE0883B;
            case "minecraft:parrot" -> 0xFF4FAE5A;
            default -> 0xFF5B8DEF;
        };
    }

    private static String avatarInitial(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) return "?";
        return trimmed.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    /** The rare marker in gold, as on tree cards, and the rest in the subtitle color. */
    private void drawSubtitle(GuiGraphicsExtractor gfx, String text, int x, int y) {
        int star = text.indexOf(VariantText.RARE_MARKER);
        String before = star < 0 ? text : text.substring(0, star);
        gfx.text(this.font, Component.literal(before), x, y, TEXT_SECONDARY);
        if (star < 0) return;
        x += this.font.width(before);
        gfx.text(this.font, Component.literal(VariantText.RARE_MARKER), x, y, VariantText.RARE_COLOR);
        gfx.text(this.font, Component.literal(text.substring(star + VariantText.RARE_MARKER.length())),
                x + this.font.width(VariantText.RARE_MARKER), y, TEXT_SECONDARY);
    }

    private String buildSubtitle(AnimalRecord r) {
        String subtitle = speciesName(r.speciesId()).getString();
        Component variant = VariantText.shownLabel(r);
        if (variant != null) subtitle += "  ·  " + variant.getString() + (VariantText.rare(r) ? " " + VariantText.RARE_MARKER : "");
        if (FamilyTreeClientSettings.showHorseStats() && HorseStatsText.has(r)) {
            for (HorseStatsText.Segment segment : HorseStatsText.card(r, id -> null)) subtitle += "  ·  " + segment.text();
        }
        String tamedBy = TreeRenderer.buildTamedByLine(r);
        return tamedBy.isEmpty() ? subtitle : subtitle + "  ·  " + tamedBy;
    }
}
