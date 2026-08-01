/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class MusicPlayerToast implements Toast {

    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("toast/now_playing");
    private static final Identifier MUSIC_NOTES = Identifier.withDefaultNamespace("icon/music_notes");
    private static final int HEIGHT = 30;
    private static final long DISPLAY_TIME_MS = 5_000L;

    private final Component songName;
    private Visibility visibility = Visibility.SHOW;

    public MusicPlayerToast(Component songName) {
        this.songName = songName;
    }

    @Override
    public void update(ToastManager manager, long timeVisible) {
        double duration = DISPLAY_TIME_MS * manager.getNotificationDisplayTimeMultiplier();
        visibility = timeVisible < duration ? Visibility.SHOW : Visibility.HIDE;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, Font font, long timeVisible) {
        int width = width(font);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, 0, 0, width, HEIGHT);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, MUSIC_NOTES, 7, 7, 16, 16, 0xFFFFFFFF);
        graphics.text(font, songName, 30, 11, 0xFFE0E0E0);
    }

    private int width(Font font) {
        return 37 + font.width(songName);
    }

    @Override
    public int width() {
        return width(net.minecraft.client.Minecraft.getInstance().font);
    }

    @Override
    public int height() {
        return HEIGHT;
    }

    @Override
    public Visibility getWantedVisibility() {
        return visibility;
    }
}
