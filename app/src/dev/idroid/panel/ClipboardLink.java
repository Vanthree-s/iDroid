// SPDX-License-Identifier: GPL-3.0-or-later
package dev.idroid.panel;

import android.app.Activity;
import android.content.Context;

/**
 * 剪贴板桥接的开关：iOS 侧能不能读 Android 的剪贴板，以及文本往哪个方向走。
 *
 * 开关默认关闭，打开前先问一次：app 自己的确认框说明桥接读什么、什么时候读。
 *
 * 关于系统权限：Android 13 起有 {@code READ_CLIPBOARD_IN_BACKGROUND}，但它的保护级别是
 * {@code signature|role}，只授予系统默认输入法这类角色持有者 —— 普通三方 app 永远拿不到，
 * {@code pm grant} 也会被系统直接拒绝。桥接的每一次读写都在前台、都在用户点完之后才发生，
 * 前台读剪贴板本来就不需要任何权限，所以这个开关只认用户自己的这一次确认。
 *
 * 文本本身由 guest 的 helper 搬运（GuestClipboard），这个类只管开关、方向和确认，不碰文本。
 */
final class ClipboardLink {
    /** app 自己的偏好文件。 */
    private static final String PREFS = "clipboard";
    /** 开关的键。 */
    private static final String KEY_ENABLED = "enabled";
    /** 方向的键。 */
    private static final String KEY_DIRECTION = "direction";

    /** 文本走的哪个方向。 */
    enum Direction {
        /** 双向：Android 的剪贴板进 guest，guest 的回 Android。 */
        BOTH,
        /** 只进 guest：Android 的剪贴板到 guest。 */
        TO_GUEST,
        /** 只出 guest：guest 的剪贴板到 Android。 */
        FROM_GUEST;

        /** 用户选的方向；没有选过就是双向。 */
        static Direction of(Context c) {
            String name = prefs(c).getString(KEY_DIRECTION, BOTH.name());
            try {
                return valueOf(name);
            } catch (IllegalArgumentException e) {
                return BOTH;
            }
        }
    }

    private ClipboardLink() { }

    private static android.content.SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** 用户要过这个桥接没有。默认没有。 */
    static boolean optedIn(Context c) {
        return prefs(c).getBoolean(KEY_ENABLED, false);
    }

    /** 桥接现在能不能用：用户说过可以。 */
    static boolean enabled(Context c) {
        return optedIn(c);
    }

    /** 记下用户的决定。开关在没有这个之前是关的。 */
    static void setEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_ENABLED, on).apply();
    }

    /** 关掉开关，方向也一起忘掉。 */
    static void disable(Context c) {
        prefs(c).edit().putBoolean(KEY_ENABLED, false).remove(KEY_DIRECTION).apply();
    }

    /** 记下方向。 */
    static void setDirection(Context c, Direction direction) {
        prefs(c).edit().putString(KEY_DIRECTION, direction.name()).apply();
    }

    /**
     * 开关的动作：开着就关掉，关着就先问一次。问过、用户允许，开关才真的打开。
     */
    static void toggle(Activity a) {
        if (optedIn(a)) {
            disable(a);
            return;
        }
        // 先说清楚读什么、什么时候读，用户允许了再打开。
        new android.app.AlertDialog.Builder(a)
                .setTitle(R.string.clip_consent_title)
                .setMessage(R.string.clip_consent_message)
                .setNegativeButton(R.string.clip_cancel, null)
                .setPositiveButton(R.string.clip_allow, (dialog, which) -> setEnabled(a, true))
                .show();
    }
}
