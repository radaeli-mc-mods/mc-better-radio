package com.radaeli.betterradio.client;

import com.radaeli.betterradio.music.MusicFrequency;
import com.radaeli.betterradio.music.MusicTrack;
import com.radaeli.betterradio.music.PlayerSession;
import com.radaeli.betterradio.music.StartupMode;
import com.radaeli.ruilib.ui.*;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Personal music console composed with the R-UI Workshop theme on both loaders. */
public final class PlayerScreen extends UiScreen {
    private static final long SEARCH_DEBOUNCE_MS = 200;
    private static final int LIBRARY_TAB = 2;
    private final PlayerUiAccess access;
    private final Tabs tabs = new Tabs().setPlacement(Tabs.Placement.RIGHT);
    private final Page queue = new Page("up_next");
    private final Page playlist = new Page("playlist");
    private final Page library = new Page("library");
    private final Page history = new Page("recently_played");
    private final Page settings = new Page("settings");
    private final SearchField search = new SearchField(text("search_music"));
    private final NowPlaying nowPlaying;
    private final Select<PlayerSession.Mode> mode;
    private final Label savedCount = label(Component.empty());
    private final Map<String, IconButton> rowActions = new HashMap<>();
    private final Map<String, Boolean> historySaveEnabled = new HashMap<>();
    private boolean historySaveCacheInitialized;
    private Select<MusicFrequency> musicFrequencyInput;
    private Select<MusicFrequency> playlistFrequencyInput;
    private Slider biomeBiasInput;
    private Select<StartupMode> startupModeInput;
    private PlayerSession.Snapshot lastState;
    private List<MusicTrack> lastCatalog = List.of();
    private long lastRevision = -1;
    private String lastIdleStateKey = "nothing_playing";
    private String pendingSearch = "";
    private String appliedSearch = "";
    private long searchChangedAt;

    public PlayerScreen(PlayerUiAccess access) { this(access, new Console()); }

    private PlayerScreen(PlayerUiAccess access, Console console) {
        super(Component.literal("Better Radio"), console, UiTheme.WORKSHOP);
        this.access = access;
        nowPlaying = new NowPlaying();
        mode = new Select<>(List.of(
                new Select.Option<>(PlayerSession.Mode.FREE_FLOW, text("free_flow"),
                        Tooltip.of(text("free_flow_mode_title"), text("free_flow_mode_help"))),
                new Select.Option<>(PlayerSession.Mode.PLAYLIST, text("playlist"),
                        Tooltip.of(text("playlist_mode_title"), text("playlist_mode_help")))),
                PlayerSession.Mode.FREE_FLOW, this::changeMode);
        search.setResponder(query -> {
            pendingSearch = query;
            searchChangedAt = net.minecraft.Util.getMillis();
        });
        tabs.addTab(text("queue"), UiIcons.QUEUE, queue)
                .addTab(text("playlist"), UiIcons.SAVE, playlist)
                .addTab(text("library"), UiIcons.SEARCH, library)
                .addTab(text("history"), UiIcons.HISTORY, history)
                .addTab(text("settings"), UiIcons.SETTINGS, settings);
        tabs.setOnSelectionChanged(index -> {
            // A dropdown or a removed row must not retain invisible keyboard focus.
            focusComponent(tabs);
            if (index == LIBRARY_TAB) focusComponent(search);
        });
        playlist.header.add(new Button(text("add_music"), () -> tabs.select(LIBRARY_TAB)));
        library.header.add(search);
        console.mount(tabs, nowPlaying, mode, savedCount, this::onClose);
    }

    private void changeMode(PlayerSession.Mode selected) {
        PlayerSession.Snapshot state = access.snapshot();
        if (state.paused()) { mode.setValue(state.mode()); return; }
        if (selected == PlayerSession.Mode.PLAYLIST) {
            if (state.playlist().stream().noneMatch(access.catalog()::contains)) {
                mode.setValue(state.mode());
                toastHost().show(Toast.info(text("empty_playlist")));
                return;
            }
            access.activatePlaylist();
        } else access.freeFlow();
        refresh(true);
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable("better_radio.player." + key, arguments);
    }

    private static Label label(Component text) {
        return new Label(text).setOverflow(UiText.Overflow.ELLIPSIS, 1);
    }

    private static IconButton icon(UiIcon glyph, String name, Runnable action) {
        IconButton button = new IconButton(text(name), glyph, action);
        button.setPreferredSize(20, 18);
        return button;
    }

    private Runnable action(Runnable action) {
        return () -> { action.run(); refresh(false); };
    }

    private IconButton rowAction(String id, UiIcon glyph, String name, Runnable action) {
        IconButton button = icon(glyph, name, action(action));
        rowActions.put(id, button);
        return button;
    }

    @Override protected void init() {
        super.init();
        if (!historySaveCacheInitialized) {
            refreshHistorySaveCache();
            historySaveCacheInitialized = true;
        }
        refresh(true);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void tick() {
        super.tick();
        if (!access.inWorld()) { onClose(); return; }
        refresh(false);
        refreshSearch();
        if (modal() == null) nowPlaying.progress.update();
    }

    @Override protected void layoutRoot(UiTheme theme) {
        int w = Math.max(0, Math.min(370, width - 12));
        int h = Math.max(0, Math.min(264, height - 12));
        root().layout(font, theme, new Bounds((width - w) / 2, (height - h) / 2, w, h));
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // EditBox and open dropdowns own their keys before playback shortcuts do.
        if (openSelect() != null) return super.keyPressed(keyCode, scanCode, modifiers);
        if (search.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) { tabs.select(0); return true; }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                applySearch();
                focusComponent(tabs);
                return true;
            }
            if (keyCode >= GLFW.GLFW_KEY_F1 && keyCode <= GLFW.GLFW_KEY_F25
                    && access.handleScreenKey(keyCode, scanCode)) return true;
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (modal() == null && keyCode != GLFW.GLFW_KEY_ESCAPE
                && access.handleScreenKey(keyCode, scanCode)) return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void refresh(boolean force) {
        if (!access.inWorld()) return;
        PlayerSession.Snapshot state = access.snapshot();
        List<MusicTrack> catalog = access.catalog();
        long revision = access.revision();
        String idle = access.idleStateKey();
        if (!force && revision == lastRevision && state.equals(lastState) && catalog.equals(lastCatalog)
                && idle.equals(lastIdleStateKey)) return;
        String focusId = rowActions.entrySet().stream().filter(e -> e.getValue() == focusedComponent())
                .map(Map.Entry::getKey).findFirst().orElse(null);
        rowActions.clear();
        lastState = state;
        lastCatalog = List.copyOf(catalog);
        lastRevision = revision;
        lastIdleStateKey = idle;
        nowPlaying.update(state);
        buildQueue(state);
        buildPlaylist(state);
        buildHistory(state);
        buildLibrary(state);
        buildSettings(state);
        if (mode.value() != state.mode()) mode.setValue(state.mode());
        mode.setEnabled(!state.paused());
        savedCount.setText(text("saved_count", state.playlist().size()));
        layoutRoot(theme());
        queue.restoreScroll();
        playlist.restoreScroll();
        library.restoreScroll();
        history.restoreScroll();
        if (focusId != null) {
            IconButton replacement = rowActions.get(focusId);
            focusComponent(replacement != null && replacement.isEnabled() ? replacement : tabs);
        }
        if (modal() == null) nowPlaying.progress.update();
    }

    private void buildQueue(PlayerSession.Snapshot state) {
        queue.clear();
        for (PlayerSession.QueueEntry entry : state.upcoming()) {
            IconButton skip = rowAction("queue:" + entry.key(), UiIcons.PLAY, "skip_to",
                    () -> access.skipTo(entry.key()));
            skip.setEnabled(!state.paused());
            if (state.paused()) skip.tooltip(text("resume_to_change"));
            queue.addTrack(entry.track(), true, skip);
        }
        if (lastCatalog.isEmpty()) queue.message("empty_catalog");
        else if (state.randomNext()) queue.message("random_next");
        else if (state.upcoming().isEmpty()) queue.message("empty_queue");
    }

    private void buildPlaylist(PlayerSession.Snapshot state) {
        playlist.clear();
        if (state.playlist().isEmpty()) playlist.message("empty_playlist");
        for (MusicTrack track : state.playlist()) {
            IconButton remove = rowAction("playlist:" + track.id(), UiIcons.CLOSE, "remove", () -> {
                access.removeFromPlaylist(track);
                toastHost().show(Toast.info(text("removed", access.trackTitle(track))));
            });
            playlist.addTrack(track, lastCatalog.contains(track), remove);
        }
    }

    private void buildHistory(PlayerSession.Snapshot state) {
        history.clear();
        List<MusicTrack> recent = new ArrayList<>(state.history());
        Collections.reverse(recent);
        if (recent.isEmpty()) history.message("empty_history");
        for (int i = 0; i < recent.size(); i++) {
            MusicTrack track = recent.get(i);
            boolean available = lastCatalog.contains(track);
            String key = "history:" + i + ":" + track.id();
            IconButton enqueue = rowAction(key + ":queue", UiIcons.PLUS, "enqueue", () -> {
                access.enqueue(track);
                toastHost().show(Toast.info(text("enqueued", access.trackTitle(track))));
            });
            IconButton play = rowAction(key + ":play", UiIcons.PLAY, "play_now", () -> access.playNow(track));
            boolean canSave = historySaveEnabled.getOrDefault(track.id(), true);
            IconButton save = rowAction(key + ":save", UiIcons.SAVE, "save_to_playlist", () -> {
                saveTrack(track);
                refreshHistorySaveCache();
            });
            enqueue.setEnabled(available && !state.paused());
            play.setEnabled(available && !state.paused());
            save.setEnabled(available && canSave);
            if (!available) {
                enqueue.tooltip(text("unavailable"));
                play.tooltip(text("unavailable"));
                save.tooltip(text("unavailable"));
            } else {
                if (state.paused()) { enqueue.tooltip(text("resume_to_change")); play.tooltip(text("resume_to_change")); }
                if (!canSave) save.tooltip(text("already_added"));
            }
            history.addTrack(track, available, enqueue, play, save);
        }
    }

    private void refreshHistorySaveCache() {
        historySaveEnabled.clear();
        for (MusicTrack track : access.snapshot().playlist()) historySaveEnabled.put(track.id(), false);
    }

    private void saveTrack(MusicTrack track) {
        access.addToPlaylist(track);
        if (access.snapshot().playlist().contains(track)) {
            toastHost().show(Toast.success(text("saved", access.trackTitle(track))));
        }
    }

    private void buildLibrary(PlayerSession.Snapshot state) {
        library.clear();
        String query = appliedSearch.strip().toLowerCase(Locale.ROOT);
        List<MusicTrack> tracks = lastCatalog.stream().filter(track -> !state.playlist().contains(track))
                .filter(track -> query.isEmpty() || (access.trackTitle(track).getString() + " "
                        + access.trackSubtitle(track).getString()).toLowerCase(Locale.ROOT).contains(query))
                .sorted(Comparator.comparing(track -> access.trackTitle(track).getString(), String.CASE_INSENSITIVE_ORDER))
                .toList();
        if (tracks.isEmpty()) library.message(!query.isEmpty() ? "no_search_results"
                : lastCatalog.isEmpty() ? "empty_catalog" : "all_music_added");
        for (MusicTrack track : tracks) {
            library.addTrack(track, true, rowAction("library:" + track.id(), UiIcons.PLUS, "add", () -> saveTrack(track)));
        }
    }

    private void refreshSearch() {
        if (!pendingSearch.equals(appliedSearch) && net.minecraft.Util.getMillis() - searchChangedAt >= SEARCH_DEBOUNCE_MS) {
            applySearch();
        }
    }

    private void applySearch() {
        if (pendingSearch.equals(appliedSearch)) return;
        appliedSearch = pendingSearch;
        rowActions.keySet().removeIf(key -> key.startsWith("library:"));
        buildLibrary(access.snapshot());
        layoutRoot(theme());
        library.list.setScrollOffset(0);
    }

    /** Controls remain mounted across music changes, preserving drag state and open dropdowns. */
    private void buildSettings(PlayerSession.Snapshot state) {
        if (musicFrequencyInput == null) {
            List<Select.Option<MusicFrequency>> frequencies = new ArrayList<>();
            for (MusicFrequency frequency : MusicFrequency.values()) {
                String key = "frequency." + frequency.name().toLowerCase(Locale.ROOT);
                frequencies.add(new Select.Option<>(frequency, text(key), Tooltip.of(text(key + "_help"))));
            }
            musicFrequencyInput = new Select<>(frequencies, state.musicFrequency(), access::setMusicFrequency);
            playlistFrequencyInput = new Select<>(frequencies, state.playlistFrequency(), access::setPlaylistFrequency);
            biomeBiasInput = new Slider(0, 100, state.biomeBiasPercent(), 5,
                    value -> access.setBiomeBiasPercent((int) Math.round(value)))
                    .setValueFormatter(value -> Math.round(value) + "%");
            List<Select.Option<StartupMode>> startupModes = new ArrayList<>();
            for (StartupMode startup : StartupMode.values()) {
                String key = "startup." + startup.name().toLowerCase(Locale.ROOT);
                startupModes.add(new Select.Option<>(startup, text(key), Tooltip.of(text(key + "_help"))));
            }
            startupModeInput = new Select<>(startupModes, state.startupMode(), access::setStartupMode);
            settings.list.add(new SettingRow("free_flow_interval", musicFrequencyInput));
            settings.list.add(new SettingRow("playlist_interval", playlistFrequencyInput));
            settings.list.add(new SettingRow("biome_bias", biomeBiasInput));
            settings.list.add(new SettingRow("startup_mode", startupModeInput));
        }
        if (musicFrequencyInput.value() != state.musicFrequency()) musicFrequencyInput.setValue(state.musicFrequency());
        if (playlistFrequencyInput.value() != state.playlistFrequency()) playlistFrequencyInput.setValue(state.playlistFrequency());
        if (biomeBiasInput.value() != state.biomeBiasPercent()) biomeBiasInput.setValue(state.biomeBiasPercent());
        if (startupModeInput.value() != state.startupMode()) startupModeInput.setValue(state.startupMode());
    }

    public void showSaveError() {
        toastHost().show(Toast.error(access.toastMessage(text("save_error"))));
    }

    private final class NowPlaying extends UiContainer {
        private final ItemPreview artwork = new ItemPreview(ItemStack.EMPTY, 32);
        private final Panel artworkFrame = add(new Panel(artwork, Insets.all(3)).setSurface(SurfaceVariant.INSET));
        private final Label status = add(label(Component.empty()));
        private final Label title = add(label(Component.empty()));
        private final Label subtitle = add(new Label(Component.empty(), theme().palette().mutedText())
                .setOverflow(UiText.Overflow.ELLIPSIS, 1));
        private final PlaybackProgressView progress = add(new PlaybackProgressView(access));
        private final IconButton previous = add(icon(UiIcons.PREVIOUS, "previous", action(access::playPrevious)));
        private final IconButton playPause = add(icon(UiIcons.PLAY, "play", action(access::togglePause)));
        private final IconButton next = add(icon(UiIcons.NEXT, "next", action(access::playNext)));
        private final IconButton shuffle = add(icon(UiIcons.SHUFFLE, "shuffle", action(() ->
                access.setShuffle(!access.snapshot().shuffle()))));
        private MusicTrack displayedTrack;

        void update(PlayerSession.Snapshot state) {
            MusicTrack track = state.current().orElse(null);
            status.setText(text(track == null ? lastIdleStateKey : state.paused() ? "paused" : "now_playing"));
            title.setText(track == null ? Component.empty() : access.trackTitle(track));
            subtitle.setText(track == null ? Component.empty() : access.trackSubtitle(track));
            if (!Objects.equals(displayedTrack, track)) {
                displayedTrack = track;
                ItemStack stack = track == null ? ItemStack.EMPTY : access.trackIcon(track);
                artwork.setItem(track == null ? stack : stack.isEmpty() ? new ItemStack(Items.JUKEBOX) : stack);
                progress.reset();
            }
            previous.setEnabled(!state.paused() && state.canPrevious());
            boolean playing = track != null && !state.paused();
            playPause.setIcon(playing ? UiIcons.PAUSE : UiIcons.PLAY)
                    .setAccessibleName(text(playing ? "pause" : "play")).setSelected(playing);
            playPause.setEnabled(track != null || !lastCatalog.isEmpty());
            next.setEnabled(!state.paused() && !lastCatalog.isEmpty());
            shuffle.setSelected(state.shuffle());
            shuffle.tooltip(text("shuffle_help"));
            if (state.paused()) {
                previous.tooltip(text("resume_to_change")); next.tooltip(text("resume_to_change"));
            } else {
                previous.tooltip(text(state.canPrevious() ? "previous" : "no_previous"));
                next.tooltip(text(lastCatalog.isEmpty() ? "empty_catalog" : "next"));
            }
        }

        @Override protected UiSize measureIntrinsic(Font font, UiTheme theme, int w, int h) {
            return new UiSize(w, 67).constrain(w, h);
        }

        @Override protected void layoutChildren(Font font, UiTheme theme) {
            Bounds b = bounds();
            artworkFrame.layout(font, theme, new Bounds(b.x() + 5, b.y() + 5, 38, 38));
            int textWidth = Math.max(0, b.width() - 54);
            status.layout(font, theme, new Bounds(b.x() + 49, b.y() + 6, textWidth, 10));
            title.layout(font, theme, new Bounds(b.x() + 49, b.y() + 19, textWidth, 10));
            subtitle.layout(font, theme, new Bounds(b.x() + 49, b.y() + 31, textWidth, 10));
            int x = b.right() - 103;
            previous.layout(font, theme, new Bounds(x, b.y() + 44, 20, 18));
            playPause.layout(font, theme, new Bounds(x + 23, b.y() + 42, 24, 22));
            next.layout(font, theme, new Bounds(x + 50, b.y() + 44, 20, 18));
            shuffle.layout(font, theme, new Bounds(x + 78, b.y() + 44, 20, 18));
            progress.layout(font, theme, new Bounds(b.x() + 7, b.y() + 49, Math.max(0, x - b.x() - 14), 10));
        }

        @Override public void render(UiContext context) {
            context.theme().skin().surface(context, bounds(), SurfaceVariant.INSET, context.theme().palette().card());
            super.render(context);
        }
    }

    /** Reserves the shared playback viewport while letting each list keep its own scroll position. */
    private final class Page extends UiContainer {
        private final Label heading;
        private final Row header = add(new Row(3, Alignment.END, Alignment.CENTER));
        private final ScrollView list = add(new ScrollView(0));
        private int savedOffset;
        private int rowIndex;

        Page(String key) { heading = add(label(text(key))); }
        void clear() {
            savedOffset = list.scrollOffset();
            for (UiComponent child : List.copyOf(list.children())) list.remove(child);
            rowIndex = 0;
        }
        void restoreScroll() { list.setScrollOffset(savedOffset); }
        void message(String key) {
            Label message = label(text(key)).setOverflow(UiText.Overflow.WRAP, 3);
            list.add(new Panel(message, Insets.all(7)).setSurface(SurfaceVariant.PLAIN));
        }
        void addTrack(MusicTrack track, boolean available, IconButton... actions) {
            list.add(new TrackRow(track, available, rowIndex++ % 2 == 0, actions));
        }
        @Override protected UiSize measureIntrinsic(Font font, UiTheme theme, int w, int h) { return new UiSize(w, h); }
        @Override protected void layoutChildren(Font font, UiTheme theme) {
            Bounds b = bounds().inset(new Insets(0, 8, 0, 0));
            int y = Math.min(b.bottom(), b.y() + 74);
            int headerHeight = this == library ? 36 : 18;
            int headingWidth = this == playlist ? Math.max(0, b.width() - 100) : b.width();
            heading.layout(font, theme, new Bounds(b.x() + 1, y + 2, headingWidth, Math.min(10, Math.max(0, b.bottom() - y))));
            header.layout(font, theme, this == library
                    ? new Bounds(b.x(), y + 15, b.width(), 18)
                    : new Bounds(b.x(), y - 1, b.width(), 17));
            if (this == library) search.layout(font, theme, new Bounds(b.x(), y + 15, b.width(), 18));
            int top = Math.min(b.bottom(), y + headerHeight);
            list.layout(font, theme, new Bounds(b.x(), top, b.width(), Math.max(0, b.bottom() - top)));
        }
    }

    private final class TrackRow extends UiContainer {
        private final Label title;
        private final Label subtitle;
        private final Row actions = add(new Row(3, Alignment.END, Alignment.CENTER));
        private final boolean stripe;
        private final boolean current;

        TrackRow(MusicTrack track, boolean available, boolean stripe, IconButton... buttons) {
            this.stripe = stripe;
            current = lastState.current().filter(track::equals).isPresent();
            title = add(label(access.trackTitle(track)));
            subtitle = add(new Label(available ? access.trackSubtitle(track) : text("unavailable"),
                    available ? theme().palette().mutedText() : theme().palette().error())
                    .setOverflow(UiText.Overflow.ELLIPSIS, 1));
            title.tooltip(access.trackName(track));
            for (IconButton button : buttons) actions.add(button);
        }
        @Override protected UiSize measureIntrinsic(Font font, UiTheme theme, int w, int h) {
            return new UiSize(w, Math.min(22, h));
        }
        @Override protected void layoutChildren(Font font, UiTheme theme) {
            Bounds b = bounds();
            int actionWidth = actions.measure(font, theme, b.width(), b.height()).width();
            actions.layout(font, theme, new Bounds(b.right() - actionWidth - 3, b.y(), actionWidth, b.height()));
            int textWidth = Math.max(0, b.width() - actionWidth - 13);
            title.layout(font, theme, new Bounds(b.x() + 6, b.y() + 2, textWidth, 10));
            subtitle.layout(font, theme, new Bounds(b.x() + 6, b.y() + 12, textWidth, 10));
        }
        @Override public void render(UiContext context) {
            int fill = UiPaint.mixColor(context.theme().palette().panel(), context.theme().palette().card(), stripe ? .35 : .55);
            UiPaint.rect(context, bounds(), fill);
            if (current) UiPaint.rect(context, new Bounds(bounds().x(), bounds().y(), 2, bounds().height()),
                    context.theme().palette().buttonPressed());
            super.render(context);
        }
    }

    private static final class SettingRow extends UiContainer {
        private final Label label;
        private final UiComponent input;
        SettingRow(String key, UiComponent input) {
            label = add(PlayerScreen.label(text(key)));
            label.tooltip(text(key + "_help"));
            this.input = add(input);
        }
        @Override protected UiSize measureIntrinsic(Font font, UiTheme theme, int w, int h) {
            return new UiSize(w, Math.min(w < 270 ? 39 : 27, h));
        }
        @Override protected void layoutChildren(Font font, UiTheme theme) {
            Bounds b = bounds();
            if (b.width() < 270) {
                label.layout(font, theme, new Bounds(b.x() + 6, b.y() + 3, Math.max(0, b.width() - 12), 10));
                input.layout(font, theme, new Bounds(b.x() + 6, b.y() + 16, Math.max(0, b.width() - 12), 20));
            } else {
                int inputWidth = Math.min(120, b.width() / 2);
                label.layout(font, theme, new Bounds(b.x() + 6, b.y() + 9, Math.max(0, b.width() - inputWidth - 16), 10));
                input.layout(font, theme, new Bounds(b.right() - inputWidth - 5, b.y() + 4, inputWidth, 20));
            }
        }
    }

    /** The component tree includes the protruding tabs in both hit testing and JEI bounds. */
    private static final class Console extends UiContainer {
        private final Panel frame = add(new Panel(Spacer.fixed(0, 0), Insets.ZERO));
        private Tabs tabs;
        private UiComponent nowPlaying;
        private final Panel title = new Panel(label(Component.literal("Better Radio")), Insets.symmetric(6, 4))
                .setSurface(SurfaceVariant.TITLE_PLATE);
        private IconButton close;
        private final Label modeLabel = label(text("mode"));
        private Select<PlayerSession.Mode> mode;
        private Label savedCount;
        private Button done;

        void mount(Tabs tabs, UiComponent nowPlaying, Select<PlayerSession.Mode> mode, Label savedCount, Runnable onClose) {
            this.tabs = add(tabs);
            add(title);
            close = add(icon(UiIcons.CLOSE, "close", onClose));
            this.nowPlaying = add(nowPlaying);
            add(modeLabel);
            this.mode = add(mode);
            this.savedCount = add(savedCount);
            done = add(new Button(text("done"), onClose));
        }
        @Override protected UiSize measureIntrinsic(Font font, UiTheme theme, int w, int h) {
            return new UiSize(370, 264).constrain(w, h);
        }
        @Override protected void layoutChildren(Font font, UiTheme theme) {
            Bounds b = bounds();
            int panelWidth = Math.max(0, b.width() - 26);
            frame.layout(font, theme, new Bounds(b.x(), b.y(), panelWidth, b.height()));
            title.layout(font, theme, new Bounds(b.x() + 9, b.y() + 6, Math.min(167, Math.max(0, panelWidth - 43)), 17));
            close.layout(font, theme, new Bounds(b.x() + panelWidth - 22, b.y() + 8, 14, 14));
            int contentWidth = Math.max(0, panelWidth - 20);
            tabs.layout(font, theme, new Bounds(b.x() + 10, b.y() + 29, contentWidth + 36, Math.max(0, b.height() - 56)));
            nowPlaying.layout(font, theme, new Bounds(b.x() + 10, b.y() + 29, contentWidth, 67));
            int footerY = b.bottom() - 21;
            int labelWidth = UiText.width(font, text("mode"), theme);
            modeLabel.layout(font, theme, new Bounds(b.x() + 11, footerY + 4, labelWidth, 10));
            int modeWidth = Math.min(96, Math.max(0, contentWidth - labelWidth - 70));
            mode.layout(font, theme, new Bounds(b.x() + 15 + labelWidth, footerY, modeWidth, 17));
            int doneWidth = Math.max(41, UiText.width(font, text("done"), theme) + 12);
            done.layout(font, theme, new Bounds(b.x() + panelWidth - 10 - doneWidth, footerY, doneWidth, 17));
            int countX = mode.bounds().right() + 6;
            savedCount.layout(font, theme, new Bounds(countX, footerY + 4, Math.max(0, done.bounds().x() - countX - 6), 10));
        }
    }
}
