package com.radaeli.betterradio.client;

import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.ProgressBar;
import com.radaeli.ruilib.ui.UiContainer;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;

/** Updates independently of the screen's lists, selection and layout. Rendering only draws cached data. */
final class PlaybackProgressView extends UiContainer {
    private final PlayerUiAccess access;
    private final ProgressBar bar = add(new ProgressBar(0, 1, 0).setBarHeight(6));
    private long nextUpdateNanos;
    private long displayedPosition = -1;
    private long displayedDuration = -2;
    private String position = "--:--";
    private String duration = "--:--";
    private Font lastFont;
    private UiTheme lastTheme;

    PlaybackProgressView(PlayerUiAccess access) { this.access = access; }

    void reset() {
        displayedPosition = -1;
        displayedDuration = -2;
        position = duration = "--:--";
        bar.setValue(0);
        if (lastFont != null) layoutChildren(lastFont, lastTheme);
    }

    void update() {
        long now = System.nanoTime();
        if (now < nextUpdateNanos) return;
        nextUpdateNanos = now + 250_000_000L;
        var progress = access.playbackProgress();
        double duration = progress.durationSeconds().orElse(-1);
        bar.setRange(0, duration > 0 ? duration : 1).setValue(duration > 0 ? progress.positionSeconds() : 0);
        long positionSeconds = duration >= 0 ? (long) progress.positionSeconds() : -1;
        long durationSeconds = (long) duration;
        if (positionSeconds != displayedPosition || durationSeconds != displayedDuration) {
            displayedPosition = positionSeconds;
            displayedDuration = durationSeconds;
            position = durationSeconds >= 0 ? formatTime(positionSeconds) : "--:--";
            this.duration = durationSeconds >= 0 ? formatTime(durationSeconds) : "--:--";
            if (lastFont != null) layoutChildren(lastFont, lastTheme);
        }
    }

    private static String formatTime(long seconds) {
        long minutes = seconds / 60;
        long remainder = seconds % 60;
        return minutes + ":" + (remainder < 10 ? "0" : "") + remainder;
    }

    @Override
    protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
        return new UiSize(Math.min(180, maxWidth), Math.min(10, maxHeight));
    }

    @Override
    protected void layoutChildren(Font font, UiTheme theme) {
        lastFont = font;
        lastTheme = theme;
        int left = Math.max(UiText.width(font, position, theme), UiText.width(font, "--:--", theme)) + 6;
        int right = Math.max(UiText.width(font, duration, theme), UiText.width(font, "--:--", theme)) + 6;
        bar.layout(font, theme, new Bounds(bounds().x() + left, bounds().y() + 1,
                Math.max(0, bounds().width() - left - right), 6));
    }

    @Override
    public void render(UiContext context) {
        if (bounds().width() <= 0 || bounds().height() <= 0) return;
        UiText.draw(context, position, bounds().x(), bounds().y(), context.theme().palette().mutedText());
        UiText.draw(context, duration, bounds().right() - UiText.width(context, duration), bounds().y(),
                context.theme().palette().mutedText());
        bar.render(context);
    }
}
