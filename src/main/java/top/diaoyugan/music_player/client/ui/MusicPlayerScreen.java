/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIMusicPlayerScreen;
import top.diaoyugan.music_player.client.MusicPlayerClient;

public final class MusicPlayerScreen extends UIMusicPlayerScreen implements MusicPlayerScreenMarker {

    private final MusicPlayerUiModel uiModel;

    public MusicPlayerScreen(Screen parent) {
        this(parent, createModel());
    }

    private static MusicPlayerUiModel createModel() {
        return new MusicPlayerUiModel(MusicPlayerClient.player(), MusicPlayerClient.config());
    }

    private MusicPlayerScreen(Screen parent, MusicPlayerUiModel uiModel) {
        super(
                parent,
                Component.translatableWithFallback("music_player.screen.title", "Music Player"),
                uiModel
        );
        this.uiModel = uiModel;
    }

    @Override
    protected void init() {
        super.init();
        Button legal = Button.builder(Component.literal("©"), ignored ->
                        Minecraft.getInstance().setScreenAndShow(new MusicPlayerLegalScreen(this)))
                .bounds(width - 32, 8, 24, 20)
                .build();
        legal.setTooltip(Tooltip.create(Component.translatableWithFallback(
                "music_player.legal.open", "Copyright & licenses"
        )));
        add(legal);
    }

    @Override
    public void tick() {
        uiModel.tick();
        super.tick();
    }
}
