/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * UI and SharedPreferences bridge for exporting and importing shareable PB1:... preset codes
 * inside PixelBoard's Advanced Settings screen.
 */
package com.akshaykadam.pixelboard.extension.settings;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Build;
import android.preference.PreferenceManager;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.akshaykadam.pixelboard.extension.keyboard.GboardSpacebarRuntime;
import com.akshaykadam.pixelboard.extension.writingtools.GboardAiWritingToolsSettings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class PixelBoardPresetUi {
    private static final String TAG = "GboardPatches";

    private PixelBoardPresetUi() {
    }

    /**
     * Appends the "预设导出与导入 / Preset Backup" section to PixelBoard's Advanced Settings screen.
     */
    public static void appendPresetSection(
            GboardPatchesSettingsContract.Host host,
            List<GboardPatchesSettingsContract.Section> sections) {
        if (host == null || sections == null) {
            return;
        }
        Context context = host.getContext();
        if (context == null) {
            return;
        }
        boolean zh = isChineseLocale();
        appendSpacebarSection(host, context, sections, zh);
        List<GboardPatchesSettingsContract.Row> rows =
                new ArrayList<GboardPatchesSettingsContract.Row>();

        rows.add(new GboardPatchesSettingsContract.CommandRow(
                zh ? "\u5bfc\u51fa\u9884\u8bbe\u4ee3\u7801" : "Export preset code",
                zh
                        ? "\u5c06\u8bed\u8a00\u3001\u4e3b\u9898\u3001\u6309\u952e\u9ad8\u5ea6\u3001Expressive look\u3001Rambler \u8bed\u97f3\u7b49\u8bbe\u7f6e\u751f\u6210\u53ef\u590d\u5236\u5b57\u7b26\u4e32"
                        : "Generate a copyable PB1 preset code for languages, theme, height, Expressive look, Rambler & gestures",
                true,
                () -> showExportDialog(host)));

        rows.add(new GboardPatchesSettingsContract.CommandRow(
                zh ? "\u5bfc\u5165\u9884\u8bbe\u4ee3\u7801" : "Import preset code",
                zh
                        ? "\u7c98\u8d34 PB1:... \u9884\u8bbe\u4ee3\u7801\uff0c\u4e00\u952e\u8fd8\u539f\u5168\u90e8\u952e\u76d8\u8bbe\u7f6e\u5e76\u91cd\u542f\u751f\u6548"
                        : "Paste a PB1:... preset code to restore all keyboard settings and restart",
                true,
                () -> showImportDialog(host)));

        sections.add(new GboardPatchesSettingsContract.Section(
                zh ? "\u9884\u8bbe\u5907\u4efd\u4e0e\u5206\u4eab" : "Preset Backup & Share",
                rows));
    }

    private static void appendSpacebarSection(
            GboardPatchesSettingsContract.Host host,
            Context context,
            List<GboardPatchesSettingsContract.Section> sections,
            boolean zh) {
        boolean trackpadMode = GboardSpacebarRuntime.isTrackpadMode(context);
        boolean holdSpaceVoice = GboardSpacebarRuntime.isHoldSpaceVoiceEnabled(context);

        List<GboardPatchesSettingsContract.Row> spacebarRows =
                new ArrayList<GboardPatchesSettingsContract.Row>();

        String modeSummary;
        if (zh) {
            modeSummary = trackpadMode
                    ? "\u5f53\u524d\uff1a\u89e6\u63a7\u677f\u6a21\u5f0f\uff08Free Cursor \u4e8c\u7ef4\u5149\u6807\uff09\u00b7 \u70b9\u51fb\u5207\u6362"
                    : "\u5f53\u524d\uff1a\u539f\u751f\u5de6\u53f3\u6ed1\u5149\u6807\uff08Gboard \u539f\u751f\u624b\u611f\uff09\u00b7 \u70b9\u51fb\u5207\u6362";
        } else {
            modeSummary = trackpadMode
                    ? "Current: Trackpad (Free Cursor 2D) \u00b7 Tap to switch"
                    : "Current: Classic Spacebar Swipe (Native Gboard) \u00b7 Tap to switch";
        }
        spacebarRows.add(new GboardPatchesSettingsContract.CommandRow(
                zh ? "\u7a7a\u683c\u5149\u6807\u6ed1\u52a8\u6a21\u5f0f" : "Spacebar cursor mode",
                modeSummary,
                true,
                () -> showSpacebarCursorModeDialog(host, zh)));

        spacebarRows.add(new GboardPatchesSettingsContract.ToggleRow(
                zh ? "\u957f\u6309\u7a7a\u683c\u6309\u4f4f\u8bf4\u8bdd" : "Hold Spacebar for Voice",
                zh
                        ? "\u957f\u6309\u7a7a\u683c\u952e\u542f\u52a8\u8bed\u97f3\u8bc6\u522b\uff08\u540c\u53f3\u4e0a\u89d2\u9ea6\u514b\u98ce\u5165\u53e3\uff09\uff0c\u677e\u5f00\u5373\u505c\u6b62\u8bc6\u522b\uff1b\u5de6\u53f3\u6ed1\u5149\u6807\u4e0d\u53d7\u5f71\u54cd"
                        : "Press and hold Spacebar to dictate (same as top-right mic), release to stop; cursor swipe stays unaffected",
                true,
                holdSpaceVoice,
                checked -> {
                    GboardSpacebarRuntime.setHoldSpaceVoiceEnabled(context, checked);
                    host.refresh();
                }));

        sections.add(new GboardPatchesSettingsContract.Section(
                zh ? "\u7a7a\u683c\u952e\u589e\u5f3a" : "Spacebar Gestures",
                spacebarRows));
    }

    private static void showSpacebarCursorModeDialog(
            GboardPatchesSettingsContract.Host host, boolean zh) {
        Context context = host.getContext();
        if (context == null) {
            return;
        }
        boolean currentTrackpad = GboardSpacebarRuntime.isTrackpadMode(context);
        int checkedIndex = currentTrackpad ? 1 : 0;
        CharSequence[] items = zh
                ? new CharSequence[] {
                        "\u539f\u751f\u5de6\u53f3\u6ed1\u5149\u6807\uff08Gboard \u539f\u751f\uff09",
                        "\u89e6\u63a7\u677f\u6a21\u5f0f\uff08Free Cursor\uff09"
                }
                : new CharSequence[] {
                        "Classic Spacebar Swipe (Native Gboard)",
                        "Trackpad Mode (Free Cursor)"
                };

        host.showManagedDialog(onDismiss -> {
            AlertDialog dialog = new AlertDialog.Builder(context)
                    .setTitle(zh ? "\u9009\u62e9\u7a7a\u683c\u5149\u6807\u6a21\u5f0f" : "Spacebar Cursor Mode")
                    .setSingleChoiceItems(items, checkedIndex, (d, which) -> {
                        boolean selectedTrackpad = (which == 1);
                        d.dismiss();
                        if (selectedTrackpad == currentTrackpad) {
                            return;
                        }
                        GboardSpacebarRuntime.setTrackpadMode(context, selectedTrackpad);
                        host.showMessage(zh
                                ? (selectedTrackpad
                                        ? "\u5df2\u5207\u6362\u4e3a\u89e6\u63a7\u677f\u6a21\u5f0f\uff0c\u6b63\u5728\u91cd\u542f\u952e\u76d8\u751f\u6548\u2026"
                                        : "\u5df2\u5207\u6362\u4e3a\u539f\u751f\u5de6\u53f3\u6ed1\u5149\u6807\uff0c\u6b63\u5728\u91cd\u542f\u952e\u76d8\u751f\u6548\u2026")
                                : (selectedTrackpad
                                        ? "Switched to Trackpad mode. Restarting keyboard\u2026"
                                        : "Switched to Classic Spacebar Swipe. Restarting keyboard\u2026"));
                        try {
                            host.requestTargetRestart();
                        } catch (Throwable restartErr) {
                            Log.w(TAG, "[spacebar] restart unavailable", restartErr);
                            host.refresh();
                        }
                    })
                    .setNegativeButton(zh ? "\u53d6\u6d88" : "Cancel", null)
                    .create();
            dialog.setOnDismissListener(d -> {
                if (onDismiss != null) {
                    onDismiss.run();
                }
            });
            dialog.show();
            return true;
        });
    }

    private static void showExportDialog(GboardPatchesSettingsContract.Host host) {
        Context context = host.getContext();
        if (context == null) {
            return;
        }
        boolean zh = isChineseLocale();
        final String code;
        final PixelBoardPresetCodec.PresetSummary summary;
        try {
            Map<String, ?> gboardMap = readGboardDeMap(context);
            Map<String, ?> patchesMap = readAllSafe(GboardPatchesSettings.preferences(context));
            Map<String, ?> writingMap = readAllSafe(GboardAiWritingToolsSettings.preferences(context));
            summary = PixelBoardPresetCodec.summarizeRaw(gboardMap, patchesMap, writingMap);
            code = PixelBoardPresetCodec.encode(gboardMap, patchesMap, writingMap);
        } catch (Throwable t) {
            Log.w(TAG, "[preset] export failed", t);
            host.showMessage(zh
                    ? "\u5bfc\u51fa\u9884\u8bbe\u5931\u8d25\uff1a" + t.getMessage()
                    : "Failed to export preset: " + t.getMessage());
            return;
        }

        host.showManagedDialog(onDismiss -> {
            LinearLayout container = new LinearLayout(context);
            container.setOrientation(LinearLayout.VERTICAL);
            int padH = dp(context, 22);
            int padV = dp(context, 10);
            container.setPadding(padH, padV, padH, dp(context, 4));

            TextView info = new TextView(context);
            info.setText(formatSummaryText(summary, code.length(), zh));
            info.setTextSize(13f);
            info.setPadding(0, 0, 0, dp(context, 10));
            container.addView(info, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));

            EditText codeBox = new EditText(context);
            codeBox.setText(code);
            codeBox.setTypeface(Typeface.MONOSPACE);
            codeBox.setTextSize(11.5f);
            codeBox.setMinLines(4);
            codeBox.setMaxLines(8);
            codeBox.setGravity(Gravity.TOP | Gravity.START);
            codeBox.setKeyListener(null);
            codeBox.setTextIsSelectable(true);
            codeBox.setHorizontallyScrolling(false);
            container.addView(codeBox, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));

            AlertDialog dialog = new AlertDialog.Builder(context)
                    .setTitle(zh ? "\u5bfc\u51fa\u9884\u8bbe\u4ee3\u7801" : "Export Preset Code")
                    .setView(container)
                    .setPositiveButton(zh ? "\u4e00\u952e\u590d\u5236" : "Copy Code", (d, w) -> {
                        copyToClipboard(context, code);
                        host.showMessage(zh
                                ? "\u5df2\u590d\u5236\u9884\u8bbe\u4ee3\u7801\uff08" + summary.totalEntries + " \u9879\u8bbe\u7f6e\uff09"
                                : "Preset code copied (" + summary.totalEntries + " settings)");
                    })
                    .setNeutralButton(zh ? "\u4fdd\u5b58\u6587\u4ef6" : "Save File", (d, w) -> {
                        host.createTextDocument(
                                "pixelboard-preset.txt",
                                "text/plain",
                                code,
                                () -> host.showMessage(zh
                                        ? "\u9884\u8bbe\u6587\u4ef6\u5df2\u4fdd\u5b58"
                                        : "Preset file saved"));
                    })
                    .setNegativeButton(zh ? "\u5173\u95ed" : "Close", null)
                    .create();
            dialog.setOnDismissListener(d -> {
                if (onDismiss != null) {
                    onDismiss.run();
                }
            });
            dialog.show();
            return true;
        });
    }

    private static void showImportDialog(GboardPatchesSettingsContract.Host host) {
        Context context = host.getContext();
        if (context == null) {
            return;
        }
        boolean zh = isChineseLocale();

        host.showManagedDialog(onDismiss -> {
            LinearLayout container = new LinearLayout(context);
            container.setOrientation(LinearLayout.VERTICAL);
            int padH = dp(context, 22);
            int padV = dp(context, 10);
            container.setPadding(padH, padV, padH, dp(context, 4));

            TextView tip = new TextView(context);
            tip.setText(zh
                    ? "\u7c98\u8d34\u4e4b\u524d\u5bfc\u51fa\u7684 PB1:... \u5b57\u7b26\u4e32\uff0c\u5bfc\u5165\u540e\u5c06\u81ea\u52a8\u91cd\u542f\u952e\u76d8\u4f7f\u8bed\u8a00\u3001\u4e3b\u9898\u3001\u9ad8\u5ea6\u4e0e\u5f00\u5173\u5168\u90e8\u751f\u6548\u3002"
                    : "Paste a PB1:... preset code below. PixelBoard will restart automatically to apply languages, theme, height, and switches.");
            tip.setTextSize(13f);
            tip.setPadding(0, 0, 0, dp(context, 10));
            container.addView(tip, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));

            EditText input = new EditText(context);
            input.setHint(zh ? "\u5728\u6b64\u7c98\u8d34 PB1:... \u9884\u8bbe\u4ee3\u7801" : "Paste PB1:... preset code here");
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            input.setTypeface(Typeface.MONOSPACE);
            input.setTextSize(11.5f);
            input.setMinLines(4);
            input.setMaxLines(8);
            input.setGravity(Gravity.TOP | Gravity.START);
            String clip = readClipboardText(context);
            if (clip != null && clip.trim().startsWith(PixelBoardPresetCodec.PREFIX)) {
                input.setText(clip.trim());
                input.setSelection(input.getText().length());
            }
            container.addView(input, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));

            AlertDialog dialog = new AlertDialog.Builder(context)
                    .setTitle(zh ? "\u5bfc\u5165\u9884\u8bbe\u4ee3\u7801" : "Import Preset Code")
                    .setView(container)
                    .setPositiveButton(zh ? "\u5bfc\u5165\u5e76\u5e94\u7528" : "Import & Apply", null)
                    .setNeutralButton(zh ? "\u7c98\u8d34\u526a\u8d34\u677f" : "Paste", null)
                    .setNegativeButton(zh ? "\u53d6\u6d88" : "Cancel", null)
                    .create();

            dialog.setOnShowListener(ignored -> {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                    String pasted = readClipboardText(context);
                    if (pasted != null && !pasted.trim().isEmpty()) {
                        input.setText(pasted.trim());
                        input.setSelection(input.getText().length());
                        input.setError(null);
                    } else {
                        host.showMessage(zh ? "\u526a\u8d34\u677f\u4e3a\u7a7a" : "Clipboard is empty");
                    }
                });
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    String raw = input.getText() == null ? "" : input.getText().toString();
                    try {
                        PixelBoardPresetCodec.PresetBundle bundle = PixelBoardPresetCodec.decode(raw);
                        int applied = applyPresetBundle(context, bundle);
                        dialog.dismiss();
                        host.showMessage(zh
                                ? "\u5df2\u5bfc\u5165 " + applied + " \u9879\u8bbe\u7f6e\uff0c\u6b63\u5728\u91cd\u542f\u952e\u76d8\u751f\u6548\u2026"
                                : "Imported " + applied + " settings. Restarting keyboard\u2026");
                        try {
                            host.requestTargetRestart();
                        } catch (Throwable restartErr) {
                            Log.w(TAG, "[preset] restart unavailable", restartErr);
                            host.refresh();
                        }
                    } catch (IllegalArgumentException e) {
                        input.setError(zh
                                ? "\u9884\u8bbe\u4ee3\u7801\u683c\u5f0f\u65e0\u6548\uff1a" + e.getMessage()
                                : "Invalid preset code: " + e.getMessage());
                    } catch (Throwable t) {
                        Log.w(TAG, "[preset] import failed", t);
                        input.setError(zh
                                ? "\u5bfc\u5165\u5931\u8d25\uff1a" + t.getMessage()
                                : "Import failed: " + t.getMessage());
                    }
                });
            });
            dialog.setOnDismissListener(d -> {
                if (onDismiss != null) {
                    onDismiss.run();
                }
            });
            dialog.show();
            return true;
        });
    }

    @SuppressWarnings("deprecation")
    private static SharedPreferences gboardDePreferences(Context context) {
        Context app = context.getApplicationContext();
        Context base = app != null ? app : context;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                if (!base.isDeviceProtectedStorage()) {
                    Context de = base.createDeviceProtectedStorageContext();
                    if (de != null) {
                        base = de;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return PreferenceManager.getDefaultSharedPreferences(base);
    }

    private static Map<String, Object> readGboardDeMap(Context context) {
        Map<String, Object> merged = new HashMap<String, Object>();
        // Read CE default prefs first as fallback, then override with authoritative DE prefs (qzm).
        try {
            SharedPreferences cePrefs = context.getSharedPreferences(
                    context.getPackageName() + "_preferences",
                    Context.MODE_PRIVATE);
            merged.putAll(readAllSafe(cePrefs));
        } catch (Throwable ignored) {
        }
        try {
            merged.putAll(readAllSafe(gboardDePreferences(context)));
        } catch (Throwable ignored) {
        }
        return merged;
    }

    private static Map<String, ?> readAllSafe(SharedPreferences prefs) {
        if (prefs == null) {
            return Collections.emptyMap();
        }
        try {
            Map<String, ?> all = prefs.getAll();
            return all == null ? Collections.emptyMap() : all;
        } catch (Throwable ignored) {
            return Collections.emptyMap();
        }
    }

    public static int applyPresetBundle(Context context, PixelBoardPresetCodec.PresetBundle bundle) {
        if (context == null || bundle == null || bundle.stores == null) {
            return 0;
        }
        int totalApplied = 0;

        Map<String, Object> gboardEntries = bundle.stores.get(PixelBoardPresetCodec.STORE_GBOARD_DE);
        if (gboardEntries != null && !gboardEntries.isEmpty()) {
            totalApplied += writeEntries(gboardDePreferences(context), gboardEntries);
            // Keep CE default preferences synced for rounded keys lookup
            Object rounded = gboardEntries.get("enable_rounded_keys");
            if (rounded instanceof Boolean) {
                GboardRoundedKeysSettings.applyToGboardPreferences(
                        context, ((Boolean) rounded).booleanValue());
            }
        }

        Map<String, Object> patchesEntries = bundle.stores.get(PixelBoardPresetCodec.STORE_PATCHES);
        if (patchesEntries != null && !patchesEntries.isEmpty()) {
            SharedPreferences patchesPrefs = GboardPatchesSettings.preferences(context);
            totalApplied += writeEntries(patchesPrefs, patchesEntries);
            GboardExpressiveLookSettings.invalidateCache();
            boolean expressiveEnabled = GboardExpressiveLookSettings.readEnabled(patchesPrefs);
            GboardRoundedKeysSettings.applyToGboardPreferences(context, expressiveEnabled);
        }

        Map<String, Object> writingEntries = bundle.stores.get(PixelBoardPresetCodec.STORE_WRITING);
        if (writingEntries != null && !writingEntries.isEmpty()) {
            SharedPreferences writingPrefs = GboardAiWritingToolsSettings.preferences(context);
            totalApplied += writeEntries(writingPrefs, writingEntries);
        }

        return totalApplied;
    }

    @SuppressWarnings("unchecked")
    private static int writeEntries(SharedPreferences prefs, Map<String, Object> entries) {
        if (prefs == null || entries == null || entries.isEmpty()) {
            return 0;
        }
        SharedPreferences.Editor editor = prefs.edit();
        int count = 0;
        for (Map.Entry<String, Object> e : entries.entrySet()) {
            String key = e.getKey();
            Object val = e.getValue();
            if (key == null || val == null) {
                continue;
            }
            if (val instanceof Boolean) {
                editor.putBoolean(key, ((Boolean) val).booleanValue());
                count++;
            } else if (val instanceof Integer) {
                editor.putInt(key, ((Integer) val).intValue());
                count++;
            } else if (val instanceof Long) {
                editor.putLong(key, ((Long) val).longValue());
                count++;
            } else if (val instanceof Float) {
                editor.putFloat(key, ((Float) val).floatValue());
                count++;
            } else if (val instanceof String) {
                editor.putString(key, (String) val);
                count++;
            } else if (val instanceof Set<?>) {
                editor.putStringSet(key, (Set<String>) val);
                count++;
            }
        }
        editor.commit();
        return count;
    }

    private static void copyToClipboard(Context context, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("PixelBoard Preset", text));
            }
        } catch (Throwable t) {
            Log.w(TAG, "[preset] copy failed", t);
        }
    }

    private static String readClipboardText(Context context) {
        try {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) {
                return null;
            }
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                return null;
            }
            CharSequence cs = clip.getItemAt(0).coerceToText(context);
            return cs == null ? null : cs.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String formatSummaryText(
            PixelBoardPresetCodec.PresetSummary s, int codeLen, boolean zh) {
        List<String> tags = new ArrayList<String>();
        if (s.hasLanguages) tags.add(zh ? "\u8bed\u8a00" : "Languages");
        if (s.hasTheme) tags.add(zh ? "\u4e3b\u9898" : "Theme");
        if (s.hasHeight) tags.add(zh ? "\u9ad8\u5ea6" : "Height");
        if (s.hasExpressive) tags.add("Expressive");
        if (s.hasVoice) tags.add(zh ? "Rambler \u8bed\u97f3" : "Rambler Voice");

        StringBuilder tagStr = new StringBuilder();
        for (int i = 0; i < tags.size(); i++) {
            if (i > 0) tagStr.append(" \u00b7 ");
            tagStr.append(tags.get(i));
        }
        if (zh) {
            String detail = tagStr.length() > 0 ? ("\uff08\u542b " + tagStr + "\uff09") : "";
            return "\u5df2\u6253\u5305 " + s.totalEntries + " \u9879\u914d\u7f6e" + detail
                    + "\uff0c\u4ee3\u7801\u957f\u5ea6 " + codeLen + " \u5b57\u7b26\u3002\u53ef\u590d\u5236\u4fdd\u5b58\u6216\u5206\u4eab\uff08\u672c\u5730\u76f8\u518c\u56fe\u7247\u4e3b\u9898\u9664\u5916\uff09\u3002";
        }
        String detail = tagStr.length() > 0 ? (" (" + tagStr + ")") : "";
        return "Captured " + s.totalEntries + " settings" + detail
                + ", " + codeLen + " chars. Copy to back up or share (custom photo images excluded).";
    }

    private static boolean isChineseLocale() {
        Locale loc = Locale.getDefault();
        return loc != null && "zh".equalsIgnoreCase(loc.getLanguage());
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
