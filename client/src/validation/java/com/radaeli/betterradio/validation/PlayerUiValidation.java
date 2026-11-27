package com.radaeli.betterradio.validation;

import com.google.gson.GsonBuilder;
import com.radaeli.betterradio.client.PlayerScreen;
import com.radaeli.betterradio.client.PlayerUiAccess;
import com.radaeli.betterradio.music.*;
import com.radaeli.ruilib.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Opt-in behavioral regression suite. Uses the real screen, font, widgets and renderer, with no world or audio. */
public final class PlayerUiValidation {
    private static final List<String> checks = new ArrayList<>();
    private static boolean finished;
    private static java.util.concurrent.CompletableFuture<Void> languageReload;
    private static String language = "en_us";

    public static void tick() {
        if (!Boolean.getBoolean("better_radio.uiValidation") || finished) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null || mc.getOverlay() != null || mc.font == null) return;
        if (languageReload != null && !languageReload.isDone()) return;
        if (!mc.options.languageCode.equals(language)) {
            mc.options.languageCode = language;
            mc.getLanguageManager().setSelected(language);
            languageReload = mc.reloadResourcePacks();
            return;
        }
        Path output = mc.gameDirectory.toPath().resolve("ui-validation/results.json");
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            if (languageReload != null) languageReload.join();
            Fixture access = new Fixture();
            PlayerScreen screen = new PlayerScreen(access);
            mc.setScreen(screen);
            test(mc, screen, access);
            if (language.equals("en_us")) {
                language = "pt_br";
                languageReload = null;
                return;
            }
            result.put("passed", true);
        } catch (Throwable failure) {
            failure.printStackTrace();
            result.put("passed", false);
            result.put("failure", failure.toString());
        }
        result.put("checks", checks);
        finished = true;
        try {
            Files.createDirectories(output.getParent());
            Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(result));
        } catch (Exception failure) { throw new IllegalStateException(failure); }
        mc.stop();
    }

    private static void check(boolean success, String name) {
        if (!success) throw new AssertionError(name);
        checks.add(Minecraft.getInstance().options.languageCode + ": " + name);
    }

    private static List<UiComponent> visible(PlayerScreen screen) {
        List<UiComponent> controls = new ArrayList<>();
        screen.root().visitFocusable(controls::add);
        return controls;
    }

    private static IconButton button(PlayerScreen screen, String key) {
        String name = Component.translatable("better_radio.player." + key).getString();
        return visible(screen).stream().filter(c -> c instanceof IconButton icon && icon.accessibleName().getString().equals(name))
                .map(c -> (IconButton) c).findFirst().orElseThrow(() -> new AssertionError("Missing button: " + key));
    }

    private static void click(PlayerScreen screen, UiComponent component) {
        Bounds b = component.bounds();
        screen.mouseClicked(b.centerX(), b.centerY(), 0);
        screen.mouseReleased(b.centerX(), b.centerY(), 0);
    }

    private static void draw(Minecraft mc, PlayerScreen screen) {
        GuiGraphics graphics = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        screen.render(graphics, -1, -1, 0);
        graphics.flush();
    }

    private static void test(Minecraft mc, PlayerScreen screen, Fixture access) {
        check(screen.theme() == UiTheme.WORKSHOP, "Workshop theme is used directly");
        Tabs tabs = visible(screen).stream().filter(Tabs.class::isInstance).map(Tabs.class::cast).findFirst().orElseThrow();
        IconButton pause = button(screen, "pause");
        for (int[] size : new int[][]{{320, 240}, {384, 280}, {640, 360}, {960, 540}}) {
            screen.resize(mc, size[0], size[1]);
            Bounds root = screen.root().bounds();
            check(root.x() >= 0 && root.y() >= 0 && root.right() <= size[0] && root.bottom() <= size[1],
                    "console fits " + size[0] + "x" + size[1]);
            for (int index = 0; index < 5; index++) {
                tabs.select(index);
                check(button(screen, "pause") == pause, "shared playback controls persist on tab " + index);
                screen.root().visitComponents(c -> {
                    if (c instanceof ItemPreview) check(c.bounds().width() == 32 && c.bounds().height() == 32,
                            "disc artwork keeps an integer 2x scale");
                });
                for (UiComponent control : visible(screen)) {
                    Bounds b = control.bounds();
                    check(b.width() > 0 && b.height() > 0 && b.x() >= root.x() && b.y() >= root.y()
                            && b.right() <= root.right() && b.bottom() <= root.bottom(),
                            "visible control stays inside console: " + control.getClass().getSimpleName());
                }
                draw(mc, screen);
            }
        }
        screen.resize(mc, 640, 480);
        // Test the outermost pixel of every protruding tab through the screen's real mouse dispatch.
        for (int i = 0; i < 5; i++) {
            int x = tabs.bounds().right() - (tabs.selectedIndex() == i ? 1 : 5);
            int y = tabs.bounds().y() + i * 26 + 10;
            screen.mouseClicked(x, y, 0); screen.mouseReleased(x, y, 0);
            check(tabs.selectedIndex() == i, "protruding tab accepts outer-edge click " + i);
        }
        tabs.select(2);
        SearchField search = visible(screen).stream().filter(SearchField.class::isInstance).map(SearchField.class::cast).findFirst().orElseThrow();
        check(search.isFocused(), "library navigation focuses search");
        screen.keyPressed(GLFW.GLFW_KEY_L, 0, 0);
        for (char c : "Lena".toCharArray()) screen.charTyped(c, 0);
        screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        check(search.value().equals("Lena"), "search accepts native text input");
        check(access.shortcuts == 0, "search does not trigger playback shortcuts");
        IconButton add = button(screen, "add");
        click(screen, add);
        check(access.playlist.size() == 2, "library action saves the filtered track");
        check(screen.toastHost().size() > 0, "save action provides feedback");
        screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        check(access.playlist.size() == 2, "removed row cannot activate again from stale keyboard focus");
        tabs.select(0);
        ScrollView queue = visibleScroll(screen);
        check(queue.maxScrollOffset() > 0, "queue reserves a scrollable viewport");
        screen.mouseScrolled(queue.bounds().centerX(), queue.bounds().centerY(), 0, -3);
        int offset = queue.scrollOffset();
        tabs.select(3); tabs.select(0);
        check(queue.scrollOffset() == offset && offset > 0, "tab navigation preserves independent queue scroll");
        click(screen, button(screen, "pause"));
        check(access.paused, "transport pauses through PlayerUiAccess");
        check(visible(screen).stream().noneMatch(c -> c instanceof IconButton icon
                && icon.accessibleName().getString().equals(Component.translatable("better_radio.player.skip_to").getString())),
                "paused queue actions are not focusable");
        click(screen, button(screen, "play"));
        check(!access.paused, "transport resumes through PlayerUiAccess");
        Select<?> mode = visible(screen).stream().filter(c -> c instanceof Select<?> s && s.value() instanceof PlayerSession.Mode)
                .map(c -> (Select<?>) c).findFirst().orElseThrow();
        click(screen, mode);
        screen.keyPressed(GLFW.GLFW_KEY_HOME, 0, 0); screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        check(access.mode == PlayerSession.Mode.FREE_FLOW, "footer selects Free flow");
        click(screen, mode);
        screen.keyPressed(GLFW.GLFW_KEY_END, 0, 0); screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        check(access.mode == PlayerSession.Mode.PLAYLIST, "footer activates saved playlist");
        tabs.select(4);
        Select<?> setting = visible(screen).stream().filter(Select.class::isInstance).map(Select.class::cast).findFirst().orElseThrow();
        click(screen, setting);
        check(setting.isOpen(), "settings dropdown opens through screen input");
        access.current = access.catalog.get(2); access.revision++;
        screen.tick();
        check(setting.isOpen() && visible(screen).contains(setting), "track changes preserve mounted settings and popup focus");
        screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
        check(!setting.isOpen() && mc.screen == screen, "Escape closes popup before player");
        int queries = access.progressQueries;
        draw(mc, screen); draw(mc, screen);
        check(access.progressQueries == queries, "rendering does not query audio progress");
        access.current = null; access.revision++; screen.tick(); draw(mc, screen);
        check(button(screen, "play").isEnabled(), "idle player can start available music");
        access.catalog.clear(); access.current = null; access.playlist.clear(); access.revision++; screen.tick();
        draw(mc, screen);
        check(visible(screen).stream().noneMatch(c -> c instanceof IconButton icon
                && icon.accessibleName().getString().equals(Component.translatable("better_radio.player.play").getString())),
                "empty catalog disables transport");
    }

    private static ScrollView visibleScroll(PlayerScreen screen) {
        List<ScrollView> views = new ArrayList<>();
        screen.root().visitComponents(c -> { if (c instanceof ScrollView view && view.bounds().width() > 0) views.add(view); });
        return views.get(0);
    }

    private static final class Fixture implements PlayerUiAccess {
        final List<MusicTrack> catalog = new ArrayList<>();
        final List<MusicTrack> playlist = new ArrayList<>();
        MusicTrack current;
        boolean paused;
        boolean shuffle;
        long revision;
        int shortcuts;
        int progressQueries;
        MusicFrequency music = MusicFrequency.BALANCED;
        MusicFrequency playlistFrequency = MusicFrequency.NON_STOP;
        StartupMode startup = StartupMode.LAST_USED;
        int bias = 100;
        PlayerSession.Mode mode = PlayerSession.Mode.PLAYLIST;
        Fixture() {
            for (int i = 0; i < 20; i++) catalog.add(new MusicTrack("example:track_" + i, Set.of(), Set.of("record:minecraft:music_disc_pigstep")));
            playlist.add(catalog.get(0)); current = catalog.get(0);
        }
        public boolean inWorld() { return true; }
        public UiTheme theme() { return UiTheme.WORKSHOP; }
        public boolean handleScreenKey(int key, int scan) { shortcuts++; return true; }
        public PlayerSession.Snapshot snapshot() {
            List<PlayerSession.QueueEntry> queue = catalog.stream().skip(1)
                    .map(t -> new PlayerSession.QueueEntry(catalog.indexOf(t), t, PlayerSession.Source.MANUAL)).toList();
            return new PlayerSession.Snapshot(Optional.ofNullable(current), paused, mode, shuffle,
                    queue, List.copyOf(catalog), List.copyOf(playlist), false, true, music, bias, startup, playlistFrequency);
        }
        public List<MusicTrack> catalog() { return List.copyOf(catalog); }
        public long revision() { return revision; }
        public String idleStateKey() { return "starting"; }
        public Component trackName(MusicTrack track) {
            return Component.literal((catalog.indexOf(track) == 1 ? "Lena Raine" : "C418") + " - A long localized song title " + track.id());
        }
        public ItemStack trackIcon(MusicTrack track) { return new ItemStack(Items.MUSIC_DISC_PIGSTEP); }
        public Component toastMessage(Component message) { return message; }
        public Progress playbackProgress() { progressQueries++; return new Progress(36, OptionalDouble.of(148)); }
        public void playPrevious() { current = catalog.get(0); revision++; }
        public void playNext() { current = catalog.get(1); revision++; }
        public void togglePause() { paused = !paused; revision++; }
        public void freeFlow() { mode = PlayerSession.Mode.FREE_FLOW; revision++; }
        public void activatePlaylist() { mode = PlayerSession.Mode.PLAYLIST; revision++; }
        public void setShuffle(boolean value) { shuffle = value; revision++; }
        public void skipTo(long key) { current = catalog.get((int) key); revision++; }
        public void setMusicFrequency(MusicFrequency value) { music = value; revision++; }
        public void setPlaylistFrequency(MusicFrequency value) { playlistFrequency = value; revision++; }
        public void setBiomeBiasPercent(int value) { bias = value; revision++; }
        public void setStartupMode(StartupMode value) { startup = value; revision++; }
        public void enqueue(MusicTrack track) { revision++; }
        public void playNow(MusicTrack track) { current = track; revision++; }
        public void addToPlaylist(MusicTrack track) { if (!playlist.contains(track)) playlist.add(track); revision++; }
        public void removeFromPlaylist(MusicTrack track) { playlist.remove(track); revision++; }
    }
}
