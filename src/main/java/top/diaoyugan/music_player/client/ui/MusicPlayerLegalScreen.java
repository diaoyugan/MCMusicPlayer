/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.ui;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import top.diaoyugan.enchanted_ui.api.client.gui.UIBottomBar;
import top.diaoyugan.enchanted_ui.api.client.gui.UIBuildContext;
import top.diaoyugan.enchanted_ui.api.client.gui.UIPage;
import top.diaoyugan.enchanted_ui.api.client.gui.UIScrollPane;
import top.diaoyugan.enchanted_ui.api.client.gui.UITabLayout;
import top.diaoyugan.enchanted_ui.api.client.gui.UITabbedScreen;

import java.util.List;

/** In-game summary of the notices distributed with the mod JAR. */
public final class MusicPlayerLegalScreen extends UITabbedScreen implements MusicPlayerScreenMarker {
    private static final int CONTENT_TOP = 60;
    private static final int CONTENT_BOTTOM_MARGIN = 38;

    public MusicPlayerLegalScreen(@Nullable Screen parent) {
        super(parent, text("music_player.legal.title", "Copyright & licenses"));
        headerTitle(text("music_player.legal.title", "Copyright & licenses"));
        tabLayout(UITabLayout.top());
        contentViewport(10, CONTENT_TOP, 10, CONTENT_BOTTOM_MARGIN);
        tab(0, 0, 20, text("music_player.legal.tab.overview", "Overview"), new LegalPage(overview()));
        tab(0, 0, 20, text("music_player.legal.tab.third_party", "Third-party"), new LegalPage(thirdParty()));
        tab(0, 0, 20, text("music_player.legal.tab.usage", "Usage"), new LegalPage(usage()));
        tab(0, 0, 20, text("music_player.legal.tab.contributions", "Contributions"), new LegalPage(contributions()));
        bottomBar(UIBottomBar.closeOnly(text("music_player.screen.close", "Close")));
    }

    private static List<Component> overview() {
        return List.of(
                heading("music_player.legal.copyright", "Copyright © 2026 diaoyugan (钓鱼竿呀)"),
                heading("music_player.legal.license", "GNU GPL v3 or later (GPL-3.0-or-later)"),
                text("music_player.legal.license.summary",
                        "Project-authored code, documentation, translations, and original assets may be used, modified, and redistributed under the GPL. Distributions must follow its source, notice, and same-license requirements. The complete LICENSE.txt included in the JAR controls."),
                text("music_player.legal.user_content",
                        "Music, cover art, metadata, and other content supplied by users or resource packs are not relicensed by Music Player. Generating a resource pack does not grant permission to distribute its contents."),
                text("music_player.legal.trademark",
                        "Minecraft is a trademark of Microsoft Corporation. Music Player is not affiliated with, sponsored by, or approved by Microsoft or Mojang Studios."),
                text("music_player.legal.warranty",
                        "This software is provided without warranty to the extent permitted by law; see GPL sections 15–17.")
        );
    }

    private static List<Component> thirdParty() {
        return List.of(
                text("music_player.legal.third_party.intro",
                        "Bundled components retain their own copyrights and licenses:"),
                Component.literal("MP3SPI 1.9.5.4 (JavaZOOM)"),
                Component.literal("JLayer 1.0.1.4 (JavaZOOM)"),
                Component.literal("Tritonus Share 0.3.7.4"),
                Component.literal("jFLAC Codec 1.5.2"),
                Component.literal("Jaudiotagger 3.0.1"),
                text("music_player.legal.third_party.runtime",
                        "Minecraft, Fabric, LWJGL/SDL, EnchantedUI, and Mod Menu are runtime or optional dependencies and retain their upstream terms."),
                text("music_player.legal.third_party.files",
                        "See THIRD_PARTY_NOTICES.txt in the mod JAR for exact source versions and file-level notices. The third-party license texts are in LICENSES/.")
        );
    }

    private static List<Component> usage() {
        return List.of(
                text("music_player.legal.usage.permissions",
                        "Check your rights before importing music, recordings, cover art, or other third-party material. Playing a track or generating a resource pack grants no permission to copy or distribute it."),
                text("music_player.legal.usage.distribution",
                        "Check the rights to each work and recording before sharing a pack with others or distributing it through a server. Free sharing or crediting the creator does not by itself grant permission."),
                text("music_player.legal.usage.responsibility",
                        "Users are responsible under applicable law for the materials they obtain, use, and distribute. The project's software warranty and liability terms are in LICENSE.txt."),
                text("music_player.legal.usage.statement",
                        "See DISCLAIMER.md in the mod JAR for the full statement and copyright reporting channels.")
        );
    }

    private static List<Component> contributions() {
        return List.of(
                heading("music_player.legal.contributions.title", "Contribution licensing"),
                text("music_player.legal.contributions.body",
                        "Contributors retain copyright in their work unless separately assigned. By intentionally submitting a contribution for inclusion, they agree to license it under GPL-3.0-or-later and confirm that they have the right to do so."),
                text("music_player.legal.contributions.content",
                        "Do not submit music, artwork, Minecraft assets, or other third-party material without authorization. Third-party material must identify its source and license."),
                text("music_player.legal.informational",
                        "This screen is an informational summary. The complete license and notice files distributed with the JAR take precedence.")
        );
    }

    private static Component text(String key, String fallback) {
        return Component.translatableWithFallback(key, fallback);
    }

    private static Component heading(String key, String fallback) {
        return text(key, fallback).copy().withStyle(ChatFormatting.BOLD);
    }

    private static final class LegalPage implements UIPage {
        private final List<Component> paragraphs;

        private LegalPage(List<Component> paragraphs) {
            this.paragraphs = paragraphs;
        }

        @Override
        public List<AbstractWidget> build(UIBuildContext context) {
            int left = context.viewportLeft();
            int width = context.availableWidth();
            int height = Math.max(20, context.screenHeight() - CONTENT_TOP - CONTENT_BOTTOM_MARGIN);
            int contentWidth = Math.max(1, width - 18);
            int y = CONTENT_TOP + 4;
            UIScrollPane pane = new UIScrollPane(left, CONTENT_TOP, width, height);
            for (Component paragraph : paragraphs) {
                MultiLineTextWidget widget = new MultiLineTextWidget(paragraph, Minecraft.getInstance().font)
                        .setMaxWidth(contentWidth);
                widget.setX(left + 4);
                widget.setY(y);
                pane.add(widget);
                y += widget.getHeight() + 9;
            }
            return List.of(pane);
        }
    }
}
