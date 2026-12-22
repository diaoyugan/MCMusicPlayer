/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.integration;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.loader.api.FabricLoader;
import top.diaoyugan.music_player.client.ui.MusicPlayerScreen;

public final class MusicPlayerModMenu implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        if (!FabricLoader.getInstance().isModLoaded("enchanted_ui")) {
            return ModMenuApi.super.getModConfigScreenFactory();
        }
        return MusicPlayerScreen::new;
    }
}
