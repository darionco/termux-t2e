package com.termux.app.activities;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;

import com.termux.app.TermuxActivity;
import com.termux.app.TermuxService;
import com.termux.shared.android.PermissionUtils;
import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE;
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences;
import com.termux.shared.theme.NightMode;
import com.termux.shared.activity.media.AppCompatActivityUtils;
import com.termux.view.T2eConfig;
import com.termux.view.T2eConfig.KeyAction;
import com.termux.view.T2eConfig.KeyProfile;
import com.termux.view.T2eConfig.KeyTrigger;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

public final class T2eSettingsActivity extends AppCompatActivity {
    private static final int THRESHOLD_MIN = 30;
    private static final int THRESHOLD_STEP = 5;
    private static final int THRESHOLD_MAX = 300;

    private static final int COOLDOWN_MIN = 0;
    private static final int COOLDOWN_STEP = 25;
    private static final int COOLDOWN_MAX = 1000;

    private static final int GAIN_MIN = 50;
    private static final int GAIN_STEP = 10;
    private static final int GAIN_MAX = 350;

    private static final String[] EXTRA_KEY_PRESET_NAMES = {
        "T2E Default (Sticky CTRL + TAB + Symbols + Arrows)",
        "Minimal (Sticky CTRL + ESC + TAB + Arrows)",
        "Symbols + Arrows (No CTRL)",
        "Hidden (Remove Virtual Keys Bar)"
    };

    private static final String[] EXTRA_KEY_PRESET_VALUES = {
        "[[\"CTRL\", \"TAB\", \"<\", \">\", \"|\", \"&\", \";\", \"=\", \"$\", \"~\", \"/\"], [\"[\", \"]\", \"{\", \"}\", \"'\", \"`\", \"^\", \"%\", \"LEFT\", \"DOWN\", \"UP\", \"RIGHT\"]]",
        "[[\"CTRL\", \"ESC\", \"TAB\", \"LEFT\", \"DOWN\", \"UP\", \"RIGHT\"]]",
        "[[\"<\", \">\", \"|\", \"&\", \";\", \"=\", \"$\", \"~\", \"/\"], [\"[\", \"]\", \"{\", \"}\", \"'\", \"`\", \"^\", \"%\", \"LEFT\", \"DOWN\", \"UP\", \"RIGHT\"]]",
        ""
    };

    private T2eConfig mConfig;
    private boolean mBinding;

    private TextView mProfileButton;
    private Switch mAltLayerSwitch;
    private final EnumMap<KeyAction, TextView> mActionValueViews = new EnumMap<>(KeyAction.class);

    private Switch mShowToolbarSwitch;

    private Switch mScrollFilterSwitch;
    private SeekBar mThresholdBar;
    private TextView mThresholdValueView;
    private SeekBar mCooldownBar;
    private TextView mCooldownValueView;
    private SeekBar mGainBar;
    private TextView mGainValueView;
    private Switch mHorizontalSwitch;

    private Switch mWakeLockNowSwitch;
    private Switch mAutoWakeLockSwitch;
    private TextView mBatteryStatusView;
    private Button mBatteryOptButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppCompatActivityUtils.setNightMode(this, NightMode.getAppNightMode().getName(), true);

        ActionBar bar = getSupportActionBar();
        if (bar != null) {
            bar.setDisplayHomeAsUpEnabled(true);
            bar.setTitle("Titan 2 Elite (T2E)");
        }

        mConfig = T2eConfig.load(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, dp(16), pad, dp(32));
        scroll.addView(root);

        buildKeyboardSection(root);
        addSectionSpacer(root);
        buildVirtualKeysSection(root);
        addSectionSpacer(root);
        buildScrollSection(root);
        addSectionSpacer(root);
        buildPowerSection(root);

        setContentView(scroll);
        bindUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPowerUi();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void buildKeyboardSection(LinearLayout root) {
        addSectionHeader(root, "Keyboard Profiles & Remapping");

        LinearLayout profileRow = new LinearLayout(this);
        profileRow.setOrientation(LinearLayout.HORIZONTAL);
        profileRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView profileLabel = new TextView(this);
        profileLabel.setText("Active Profile:");
        profileLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        profileLabel.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lblLp.rightMargin = dp(10);
        profileRow.addView(profileLabel, lblLp);

        Button profilePicker = new Button(this);
        profilePicker.setAllCaps(false);
        profilePicker.setOnClickListener(v -> showProfilePicker());
        mProfileButton = profilePicker;
        profileRow.addView(profilePicker, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(profileRow, marginBottom(dp(8)));

        LinearLayout profileActions = new LinearLayout(this);
        profileActions.setOrientation(LinearLayout.HORIZONTAL);

        Button saveAsBtn = new Button(this);
        saveAsBtn.setText("Save As…");
        saveAsBtn.setAllCaps(false);
        saveAsBtn.setOnClickListener(v -> showSaveProfileAsDialog());
        profileActions.addView(saveAsBtn, weightLp(1f, dp(6)));

        Button resetBtn = new Button(this);
        resetBtn.setText("Reset");
        resetBtn.setAllCaps(false);
        resetBtn.setOnClickListener(v -> {
            if (T2eConfig.createBuiltInProfile(mConfig.activeProfileName) != null) {
                mConfig.resetProfile(mConfig.activeProfileName);
                mConfig.save(this);
                bindUi();
                Toast.makeText(this, "Profile reset to defaults", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Only built-in profiles can be reset", Toast.LENGTH_SHORT).show();
            }
        });
        profileActions.addView(resetBtn, weightLp(1f, dp(6)));

        Button deleteBtn = new Button(this);
        deleteBtn.setText("Delete");
        deleteBtn.setAllCaps(false);
        deleteBtn.setOnClickListener(v -> {
            KeyProfile active = mConfig.getActiveProfile();
            if (active.builtIn) {
                Toast.makeText(this, "Built-in profiles cannot be deleted", Toast.LENGTH_SHORT).show();
                return;
            }
            mConfig.profiles.remove(active.name);
            mConfig.activeProfileName = T2eConfig.PROFILE_DEFAULT;
            mConfig.save(this);
            bindUi();
            Toast.makeText(this, "Deleted profile", Toast.LENGTH_SHORT).show();
        });
        profileActions.addView(deleteBtn, weightLp(1f, 0));
        root.addView(profileActions, marginBottom(dp(12)));

        mAltLayerSwitch = addSwitchRow(
            root,
            "Alt / Shift+Alt Symbol Layer",
            "Use Titan 2 Elite printed Alt & Shift+Alt symbols",
            checked -> {
                mConfig.getActiveProfile().altSymbolLayer = checked;
                mConfig.save(this);
            }
        );

        TextView hint = new TextView(this);
        hint.setText("Tap any action below, then press the physical key or combo to assign:");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setAlpha(0.75f);
        root.addView(hint, marginBottom(dp(8)));

        for (KeyAction action : KeyAction.values()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(10), dp(8), dp(10));
            TypedValue outVal = new TypedValue();
            if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outVal, true)) {
                row.setBackgroundResource(outVal.resourceId);
            }
            row.setClickable(true);
            row.setOnClickListener(v -> showKeyCaptureDialog(action));

            TextView nameView = new TextView(this);
            nameView.setText(action.label);
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            row.addView(nameView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView valView = new TextView(this);
            valView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            valView.setTypeface(Typeface.MONOSPACE);
            valView.setAlpha(0.85f);
            row.addView(valView);

            mActionValueViews.put(action, valView);
            root.addView(row);
            addThinDivider(root);
        }
    }

    private void buildVirtualKeysSection(LinearLayout root) {
        addSectionHeader(root, "Virtual Keys (Extra Keys Bar)");

        mShowToolbarSwitch = addSwitchRow(
            root,
            "Show Virtual Keys Bar",
            "Turn off to reclaim full screen when using physical keys only",
            checked -> {
                TermuxAppSharedPreferences prefs = TermuxAppSharedPreferences.build(this);
                if (prefs != null) {
                    prefs.setShowTerminalToolbar(checked);
                    T2eConfig.markNeedsUiReload();
                    TermuxActivity.updateTermuxActivityStyling(this, true);
                }
            }
        );

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        Button presetBtn = new Button(this);
        presetBtn.setText("Choose Preset…");
        presetBtn.setAllCaps(false);
        presetBtn.setOnClickListener(v -> showExtraKeysPresetDialog());
        btnRow.addView(presetBtn, weightLp(1f, dp(8)));

        Button customBtn = new Button(this);
        customBtn.setText("Edit Custom…");
        customBtn.setAllCaps(false);
        customBtn.setOnClickListener(v -> showCustomExtraKeysDialog());
        btnRow.addView(customBtn, weightLp(1f, 0));

        root.addView(btnRow, marginBottom(dp(8)));
    }

    private void buildScrollSection(LinearLayout root) {
        addSectionHeader(root, "TouchPad Scroll Filter");

        mScrollFilterSwitch = addSwitchRow(
            root,
            "Enable TouchPad Scroll Filter",
            "Prevents accidental text highlighting while resting fingers on keys",
            checked -> {
                mConfig.scrollFilterEnabled = checked;
                mConfig.save(this);
            }
        );

        SliderViews thresholdViews = addSliderSection(
            root,
            "Scroll Activation Threshold",
            "Vertical drag distance before scrolling begins",
            (THRESHOLD_MAX - THRESHOLD_MIN) / THRESHOLD_STEP,
            p -> {
                mConfig.scrollThresholdPx = THRESHOLD_MIN + p * THRESHOLD_STEP;
                mThresholdValueView.setText(mConfig.scrollThresholdPx + " px");
            },
            () -> mConfig.save(this)
        );
        mThresholdBar = thresholdViews.bar;
        mThresholdValueView = thresholdViews.valueView;

        SliderViews cooldownViews = addSliderSection(
            root,
            "Typing Cooldown",
            "Ignore capacitive touches briefly after any physical keypress",
            (COOLDOWN_MAX - COOLDOWN_MIN) / COOLDOWN_STEP,
            p -> {
                mConfig.typingCooldownMs = COOLDOWN_MIN + p * COOLDOWN_STEP;
                mCooldownValueView.setText(mConfig.typingCooldownMs == 0 ? "Off" : mConfig.typingCooldownMs + " ms");
            },
            () -> mConfig.save(this)
        );
        mCooldownBar = cooldownViews.bar;
        mCooldownValueView = cooldownViews.valueView;

        SliderViews gainViews = addSliderSection(
            root,
            "Scroll Speed Multiplier",
            "Sensitivity once scrolling is active",
            (GAIN_MAX - GAIN_MIN) / GAIN_STEP,
            p -> {
                mConfig.scrollGainPct = GAIN_MIN + p * GAIN_STEP;
                mGainValueView.setText(mConfig.scrollGainPct + "%");
            },
            () -> mConfig.save(this)
        );
        mGainBar = gainViews.bar;
        mGainValueView = gainViews.valueView;

        mHorizontalSwitch = addSwitchRow(
            root,
            "Allow Horizontal Scrolling",
            "When off, sliding fingers sideways never triggers scroll",
            checked -> {
                mConfig.allowHorizontalScroll = checked;
                mConfig.save(this);
            }
        );
    }

    private void buildPowerSection(LinearLayout root) {
        addSectionHeader(root, "Power & Background (No Root Needed)");

        mWakeLockNowSwitch = addSwitchRow(
            root,
            "Keep Termux Awake Now",
            "Holds CPU & Wi-Fi WakeLock while locked (also available as Quick Settings tile 'Termux Awake')",
            checked -> {
                Intent intent = new Intent(this, TermuxService.class);
                intent.setAction(checked ? TERMUX_SERVICE.ACTION_WAKE_LOCK : TERMUX_SERVICE.ACTION_WAKE_UNLOCK);
                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent);
                } else {
                    startService(intent);
                }
            }
        );

        mAutoWakeLockSwitch = addSwitchRow(
            root,
            "Auto-Acquire WakeLock on Startup",
            "Automatically keeps Termux awake whenever Termux starts",
            checked -> {
                mConfig.autoWakeLock = checked;
                mConfig.save(this);
            }
        );

        mBatteryStatusView = new TextView(this);
        mBatteryStatusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        mBatteryStatusView.setAlpha(0.8f);
        root.addView(mBatteryStatusView, marginBottom(dp(8)));

        mBatteryOptButton = new Button(this);
        mBatteryOptButton.setText("Allow Unrestricted Battery Usage");
        mBatteryOptButton.setAllCaps(false);
        mBatteryOptButton.setOnClickListener(v -> PermissionUtils.requestDisableBatteryOptimizations(this));
        root.addView(mBatteryOptButton, marginBottom(dp(8)));
    }

    private void bindUi() {
        mBinding = true;

        KeyProfile active = mConfig.getActiveProfile();
        mProfileButton.setText(active.name);
        mAltLayerSwitch.setChecked(active.altSymbolLayer);
        for (KeyAction action : KeyAction.values()) {
            TextView tv = mActionValueViews.get(action);
            if (tv != null) {
                tv.setText(active.get(action).format());
            }
        }

        TermuxAppSharedPreferences prefs = TermuxAppSharedPreferences.build(this);
        mShowToolbarSwitch.setChecked(prefs == null || prefs.shouldShowTerminalToolbar());

        mScrollFilterSwitch.setChecked(mConfig.scrollFilterEnabled);
        mThresholdBar.setProgress(clamp((mConfig.scrollThresholdPx - THRESHOLD_MIN) / THRESHOLD_STEP, 0, mThresholdBar.getMax()));
        mThresholdValueView.setText(mConfig.scrollThresholdPx + " px");
        mCooldownBar.setProgress(clamp((mConfig.typingCooldownMs - COOLDOWN_MIN) / COOLDOWN_STEP, 0, mCooldownBar.getMax()));
        mCooldownValueView.setText(mConfig.typingCooldownMs == 0 ? "Off" : mConfig.typingCooldownMs + " ms");
        mGainBar.setProgress(clamp((mConfig.scrollGainPct - GAIN_MIN) / GAIN_STEP, 0, mGainBar.getMax()));
        mGainValueView.setText(mConfig.scrollGainPct + "%");
        mHorizontalSwitch.setChecked(mConfig.allowHorizontalScroll);

        mAutoWakeLockSwitch.setChecked(mConfig.autoWakeLock);
        refreshPowerUi();

        mBinding = false;
    }

    private void refreshPowerUi() {
        boolean prev = mBinding;
        mBinding = true;
        if (mWakeLockNowSwitch != null) {
            mWakeLockNowSwitch.setChecked(TermuxService.isWakeLockHeld());
        }
        boolean unrestricted = PermissionUtils.checkIfBatteryOptimizationsDisabled(this);
        if (mBatteryStatusView != null) {
            mBatteryStatusView.setText(unrestricted
                ? "Battery optimization: Unrestricted (recommended)"
                : "Battery optimization: Restricted — tap below to allow background execution");
        }
        if (mBatteryOptButton != null) {
            mBatteryOptButton.setVisibility(unrestricted ? View.GONE : View.VISIBLE);
        }
        mBinding = prev;
    }

    private void showProfilePicker() {
        List<String> names = mConfig.getProfileNames();
        CharSequence[] items = names.toArray(new CharSequence[0]);
        int checked = Math.max(0, names.indexOf(mConfig.activeProfileName));
        new AlertDialog.Builder(this)
            .setTitle("Select Keyboard Profile")
            .setSingleChoiceItems(items, checked, (dialog, which) -> {
                mConfig.activeProfileName = names.get(which);
                mConfig.save(this);
                bindUi();
                dialog.dismiss();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void showSaveProfileAsDialog() {
        EditText input = new EditText(this);
        input.setHint("Profile name");
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this)
            .setTitle("Save Current Bindings As Profile")
            .setView(input)
            .setPositiveButton("Save", (dialog, which) -> {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) return;
                KeyProfile copy = mConfig.getActiveProfile().copy(name, false);
                mConfig.profiles.put(name, copy);
                mConfig.activeProfileName = name;
                mConfig.save(this);
                bindUi();
                Toast.makeText(this, "Saved profile: " + name, Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void showKeyCaptureDialog(KeyAction action) {
        final KeyTrigger[] captured = { mConfig.getActiveProfile().get(action) };
        final int[] heldMods = { 0 };

        TextView preview = new TextView(this);
        preview.setPadding(dp(24), dp(20), dp(24), dp(12));
        preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        preview.setTypeface(Typeface.MONOSPACE);
        preview.setGravity(Gravity.CENTER);
        preview.setText("Current: " + captured[0].format() + "\n\nPress a physical key or combo…");

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Map: " + action.label)
            .setView(preview)
            .setPositiveButton("Save", (d, w) -> {
                mConfig.getActiveProfile().bindings.put(action, captured[0]);
                mConfig.save(this);
                bindUi();
            })
            .setNeutralButton("Clear", (d, w) -> {
                mConfig.getActiveProfile().bindings.put(action, new KeyTrigger(0, 0));
                mConfig.save(this);
                bindUi();
            })
            .setNegativeButton("Cancel", null)
            .create();

        dialog.setOnKeyListener((d, keyCode, event) -> {
            int scan = event.getScanCode();
            if (scan <= 0) return false;
            boolean down = event.getAction() == KeyEvent.ACTION_DOWN;

            if (action.isModifier) {
                if (down) {
                    captured[0] = new KeyTrigger(scan, 0);
                    preview.setText("Captured:\n" + captured[0].format());
                }
                return true;
            }

            if (scan == T2eConfig.SCAN_LEFT_SHIFT || scan == T2eConfig.SCAN_RIGHT_SHIFT) {
                if (down) {
                    heldMods[0] |= T2eConfig.MOD_SHIFT;
                    captured[0] = new KeyTrigger(scan, 0);
                    preview.setText("Captured:\n" + captured[0].format() + "\n(or hold + press another key)");
                } else {
                    heldMods[0] &= ~T2eConfig.MOD_SHIFT;
                }
                return true;
            }
            if (scan == T2eConfig.SCAN_ALT) {
                if (down) heldMods[0] |= T2eConfig.MOD_ALT; else heldMods[0] &= ~T2eConfig.MOD_ALT;
                return true;
            }
            if (scan == T2eConfig.SCAN_SYM) {
                if (down) heldMods[0] |= T2eConfig.MOD_CTRL; else heldMods[0] &= ~T2eConfig.MOD_CTRL;
                return true;
            }
            if (scan == T2eConfig.SCAN_FN) {
                if (down) {
                    heldMods[0] |= T2eConfig.MOD_FN;
                    captured[0] = new KeyTrigger(scan, 0);
                    preview.setText("Captured:\n" + captured[0].format() + "\n(or hold + press another key)");
                } else {
                    heldMods[0] &= ~T2eConfig.MOD_FN;
                }
                return true;
            }

            if (down) {
                int mask = heldMods[0];
                if (event.isShiftPressed()) mask |= T2eConfig.MOD_SHIFT;
                if (event.isAltPressed()) mask |= T2eConfig.MOD_ALT;
                if (event.isCtrlPressed()) mask |= T2eConfig.MOD_CTRL;
                captured[0] = new KeyTrigger(scan, mask);
                preview.setText("Captured:\n" + captured[0].format());
            }
            return true;
        });

        dialog.show();
    }

    private void showExtraKeysPresetDialog() {
        new AlertDialog.Builder(this)
            .setTitle("Virtual Keys Preset")
            .setItems(EXTRA_KEY_PRESET_NAMES, (dialog, which) -> {
                TermuxAppSharedPreferences prefs = TermuxAppSharedPreferences.build(this);
                if (which == EXTRA_KEY_PRESET_VALUES.length - 1) {
                    if (prefs != null) prefs.setShowTerminalToolbar(false);
                    mShowToolbarSwitch.setChecked(false);
                    T2eConfig.markNeedsUiReload();
                    TermuxActivity.updateTermuxActivityStyling(this, true);
                    Toast.makeText(this, "Virtual keys bar hidden", Toast.LENGTH_SHORT).show();
                } else {
                    writeExtraKeysProperty(EXTRA_KEY_PRESET_VALUES[which]);
                    if (prefs != null) prefs.setShowTerminalToolbar(true);
                    mShowToolbarSwitch.setChecked(true);
                    T2eConfig.markNeedsUiReload();
                    TermuxActivity.updateTermuxActivityStyling(this, true);
                    Toast.makeText(this, "Virtual keys preset applied", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void showCustomExtraKeysDialog() {
        EditText input = new EditText(this);
        input.setTypeface(Typeface.MONOSPACE);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        input.setText(readExtraKeysProperty());
        input.setMinLines(4);

        new AlertDialog.Builder(this)
            .setTitle("Custom extra-keys JSON")
            .setView(input)
            .setPositiveButton("Apply", (dialog, which) -> {
                String value = input.getText().toString().trim();
                writeExtraKeysProperty(value);
                TermuxAppSharedPreferences prefs = TermuxAppSharedPreferences.build(this);
                if (prefs != null) prefs.setShowTerminalToolbar(!value.isEmpty());
                mShowToolbarSwitch.setChecked(!value.isEmpty());
                T2eConfig.markNeedsUiReload();
                TermuxActivity.updateTermuxActivityStyling(this, true);
                Toast.makeText(this, "Custom virtual keys applied", Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private File getTermuxPropertiesFile() {
        File dir = new File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".termux");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, "termux.properties");
    }

    private String readExtraKeysProperty() {
        File f = getTermuxPropertiesFile();
        if (!f.exists()) return EXTRA_KEY_PRESET_VALUES[0];
        StringBuilder extra = new StringBuilder();
        boolean inExtra = false;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                String trimmed = line.trim();
                if (!inExtra && trimmed.startsWith("extra-keys")) {
                    int eq = trimmed.indexOf('=');
                    if (eq >= 0) {
                        String rhs = trimmed.substring(eq + 1).trim();
                        if (rhs.endsWith("\\")) {
                            inExtra = true;
                            extra.append(rhs.substring(0, rhs.length() - 1).trim());
                        } else {
                            return rhs;
                        }
                    }
                } else if (inExtra) {
                    if (trimmed.endsWith("\\")) {
                        extra.append(" ").append(trimmed.substring(0, trimmed.length() - 1).trim());
                    } else {
                        extra.append(" ").append(trimmed);
                        inExtra = false;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return extra.length() > 0 ? extra.toString() : EXTRA_KEY_PRESET_VALUES[0];
    }

    private void writeExtraKeysProperty(String extraKeysValue) {
        File f = getTermuxPropertiesFile();
        List<String> keptLines = new ArrayList<>();
        boolean skippingExtra = false;

        if (f.exists()) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String trimmed = line.trim();
                    if (!skippingExtra && trimmed.startsWith("extra-keys")) {
                        skippingExtra = trimmed.endsWith("\\");
                        continue;
                    }
                    if (skippingExtra) {
                        if (!trimmed.endsWith("\\")) {
                            skippingExtra = false;
                        }
                        continue;
                    }
                    keptLines.add(line);
                }
            } catch (Exception ignored) {
            }
        }

        StringBuilder out = new StringBuilder();
        for (String l : keptLines) {
            out.append(l).append('\n');
        }
        if (extraKeysValue != null && !extraKeysValue.isEmpty()) {
            out.append("extra-keys = ").append(extraKeysValue.replace("\n", " ")).append('\n');
        }

        try (FileOutputStream fos = new FileOutputStream(f, false)) {
            fos.write(out.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            Toast.makeText(this, "Failed writing termux.properties", Toast.LENGTH_SHORT).show();
        }
    }

    private interface BooleanConsumer {
        void accept(boolean value);
    }

    private interface IntConsumer {
        void accept(int value);
    }

    private static final class SliderViews {
        final SeekBar bar;
        final TextView valueView;

        SliderViews(SeekBar bar, TextView valueView) {
            this.bar = bar;
            this.valueView = valueView;
        }
    }

    private void addSectionHeader(LinearLayout parent, String title) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setAllCaps(true);
        tv.setAlpha(0.7f);
        parent.addView(tv, marginBottom(dp(10)));
    }

    private void addSectionSpacer(LinearLayout parent) {
        View div = new View(this);
        div.setBackgroundColor(0x33888888);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(12);
        lp.bottomMargin = dp(18);
        parent.addView(div, lp);
    }

    private void addThinDivider(LinearLayout parent) {
        View div = new View(this);
        div.setBackgroundColor(0x1A888888);
        parent.addView(div, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
    }

    private Switch addSwitchRow(LinearLayout parent, String title, String subtitle, BooleanConsumer onChanged) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(titleView);

        TextView subView = new TextView(this);
        subView.setText(subtitle);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subView.setAlpha(0.75f);
        textCol.addView(subView);

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        textLp.rightMargin = dp(12);
        row.addView(textCol, textLp);

        Switch sw = new Switch(this);
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!mBinding) {
                onChanged.accept(isChecked);
            }
        });
        row.addView(sw);

        parent.addView(row, marginBottom(dp(12)));
        return sw;
    }

    private SliderViews addSliderSection(
            LinearLayout parent,
            String title,
            String subtitle,
            int maxSteps,
            IntConsumer onProgress,
            Runnable onStop
    ) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(titleView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView valueView = new TextView(this);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        valueView.setTypeface(Typeface.MONOSPACE);
        header.addView(valueView);

        parent.addView(header);

        TextView subView = new TextView(this);
        subView.setText(subtitle);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subView.setAlpha(0.75f);
        parent.addView(subView, marginBottom(dp(6)));

        SeekBar bar = new SeekBar(this);
        bar.setMax(maxSteps);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && !mBinding) {
                    onProgress.accept(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (!mBinding) {
                    onStop.run();
                }
            }
        });
        parent.addView(bar, marginBottom(dp(16)));

        return new SliderViews(bar, valueView);
    }

    private LinearLayout.LayoutParams weightLp(float weight, int rightMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight);
        lp.rightMargin = rightMargin;
        return lp;
    }

    private LinearLayout.LayoutParams marginBottom(int px) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px;
        return lp;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
