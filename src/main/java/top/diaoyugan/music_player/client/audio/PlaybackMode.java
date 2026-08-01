/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.audio;

import java.util.Locale;

public enum PlaybackMode {
    SEQUENTIAL,
    ALL_LOOP,
    SINGLE_LOOP,
    SHUFFLE;

    public static PlaybackMode parse(String value) {
        return valueOf(value.strip().replace('-', '_').toUpperCase(Locale.ROOT));
    }
}
