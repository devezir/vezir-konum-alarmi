package com.vezir.locationalarm.ui.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.data.local.AlarmRepositoryImpl;
import com.vezir.locationalarm.data.local.AppPrefs;
import com.vezir.locationalarm.data.local.JsonBackupCodec;
import com.vezir.locationalarm.data.local.RingtoneStore;
import com.vezir.locationalarm.data.local.TileDiskCache;
import com.vezir.locationalarm.domain.model.AlarmNotificationType;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.domain.model.AudioPolicy;
import com.vezir.locationalarm.domain.model.DismissMode;
import com.vezir.locationalarm.domain.model.RearmPolicy;
import com.vezir.locationalarm.domain.model.SnoozeMode;
import com.vezir.locationalarm.domain.model.UnitSystem;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.platform.compat.NotificationCompat;
import com.vezir.locationalarm.platform.service.LocationTrackingService;
import com.vezir.locationalarm.platform.widget.BaseLocationWidgetProvider;
import com.vezir.locationalarm.ui.about.AboutActivity;
import com.vezir.locationalarm.ui.common.ThemeHelper;
import com.vezir.locationalarm.ui.common.UiInsetsHelper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;

/**
 * Genel alarm varsayilanlari, birim, tema, dil ve SAF JSON yedekleme/geri yukleme.
 */
public final class SettingsActivity extends Activity {

    private static final int REQ_EXPORT_JSON = 3001;
    private static final int REQ_IMPORT_JSON = 3002;

    private AppPrefs prefs;
    private AlarmRepositoryImpl repo;
    private ThemeHelper.Palette pal;

    private Spinner audioSpinner;
    private Spinner notifTypeSpinner;
    private LinearLayout audioOutputBox;
    private LinearLayout headsetSafetyBox;
    private CheckBox headsetSafetyCheck;
    private TextView headsetSafetyLabel;
    private android.widget.SeekBar headsetSafetySeek;
    private LinearLayout fadeInBox;
    private CheckBox fadeInCheck;
    private TextView fadeInLabel;
    private android.widget.SeekBar fadeInSeek;
    private Spinner dismissSpinner;
    private Spinner rearmSpinner;
    private Spinner snoozeModeSpinner;
    private Spinner unitSpinner;
    private Spinner themeSpinner;
    private Spinner langSpinner;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleCompat.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applyActivityTheme(this);
        super.onCreate(savedInstanceState);

        prefs = new AppPrefs(this);
        repo = new AlarmRepositoryImpl(this);
        pal = ThemeHelper.getPalette(this);
        setTitle(R.string.title_settings);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(pal.pageBg);
        UiInsetsHelper.applySystemBarAndImeInsets(scroll);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeHelper.dp(this, 16);
        root.setPadding(pad, pad, pad, ThemeHelper.dp(this, 24));
        scroll.addView(root);

        // Genel Alarm Varsayilanlari
        LinearLayout defCard = makeCard(root);
        defCard.addView(makeSectionTitle(getString(R.string.settings_defaults_header)));
        TextView defDesc = makeHint(getString(R.string.settings_defaults_desc));
        defCard.addView(defDesc);

        defCard.addView(makeLabel(getString(R.string.editor_notification_type)));
        notifTypeSpinner = new Spinner(this);
        notifTypeSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.notif_type_sound_vibrate),
                getString(R.string.notif_type_sound_only),
                getString(R.string.notif_type_vibrate_only)), pal));
        defCard.addView(notifTypeSpinner, matchWrap(2, 8));

        audioOutputBox = new LinearLayout(this);
        audioOutputBox.setOrientation(LinearLayout.VERTICAL);
        audioOutputBox.addView(makeLabel(getString(R.string.editor_audio_output)));
        audioSpinner = new Spinner(this);
        audioSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.audio_speaker_only_label),
                getString(R.string.audio_headset_first)), pal));
        audioOutputBox.addView(audioSpinner, matchWrap(2, 8));
        defCard.addView(audioOutputBox);

        headsetSafetyBox = new LinearLayout(this);
        headsetSafetyBox.setOrientation(LinearLayout.VERTICAL);
        headsetSafetyCheck = new CheckBox(this);
        headsetSafetyCheck.setText(R.string.editor_headset_safety);
        ThemeHelper.styleCheckBox(headsetSafetyCheck, pal);
        headsetSafetyBox.addView(headsetSafetyCheck);

        headsetSafetyLabel = makeLabel("");
        headsetSafetyBox.addView(headsetSafetyLabel);
        headsetSafetySeek = new android.widget.SeekBar(this);
        headsetSafetySeek.setMax(50); // 10 .. 60 sn
        headsetSafetySeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                headsetSafetyLabel.setText(getString(R.string.editor_headset_safety_sec, progress + 10));
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar sb) {
            }
        });
        headsetSafetyBox.addView(headsetSafetySeek, matchWrap(0, 8));
        defCard.addView(headsetSafetyBox);

        fadeInBox = new LinearLayout(this);
        fadeInBox.setOrientation(LinearLayout.VERTICAL);
        fadeInCheck = new CheckBox(this);
        fadeInCheck.setText(R.string.editor_fade_in);
        ThemeHelper.styleCheckBox(fadeInCheck, pal);
        fadeInBox.addView(fadeInCheck);

        fadeInLabel = makeLabel("");
        fadeInBox.addView(fadeInLabel);
        fadeInSeek = new android.widget.SeekBar(this);
        fadeInSeek.setMax(55); // 5 .. 60 sn
        fadeInSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                fadeInLabel.setText(getString(R.string.editor_fade_in_sec, progress + 5));
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar sb) {
            }
        });
        fadeInBox.addView(fadeInSeek, matchWrap(0, 8));
        defCard.addView(fadeInBox);

        android.widget.AdapterView.OnItemSelectedListener visListener =
                new android.widget.AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                        updateAudioVisibility();
                    }

                    @Override
                    public void onNothingSelected(android.widget.AdapterView<?> parent) {
                    }
                };
        notifTypeSpinner.setOnItemSelectedListener(visListener);
        audioSpinner.setOnItemSelectedListener(visListener);

        defCard.addView(makeLabel(getString(R.string.editor_dismiss_mode)));
        dismissSpinner = new Spinner(this);
        dismissSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.dismiss_tap),
                getString(R.string.dismiss_long_press),
                getString(R.string.dismiss_slide)), pal));
        defCard.addView(dismissSpinner, matchWrap(2, 8));

        defCard.addView(makeLabel(getString(R.string.editor_rearm_policy)));
        rearmSpinner = new Spinner(this);
        rearmSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.rearm_reusable),
                getString(R.string.rearm_one_shot)), pal));
        defCard.addView(rearmSpinner, matchWrap(2, 8));

        defCard.addView(makeLabel(getString(R.string.settings_snooze_mode_label)));
        snoozeModeSpinner = new Spinner(this);
        snoozeModeSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.snooze_mode_off),
                getString(R.string.snooze_mode_duration),
                getString(R.string.snooze_mode_on_approach)), pal));
        defCard.addView(snoozeModeSpinner, matchWrap(2, 4));

        // Gorunum, Birimler, Dil
        LinearLayout appCard = makeCard(root);
        appCard.addView(makeSectionTitle(getString(R.string.settings_app_header)));

        appCard.addView(makeLabel(getString(R.string.settings_unit_label)));
        unitSpinner = new Spinner(this);
        unitSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.unit_auto),
                getString(R.string.unit_metric),
                getString(R.string.unit_imperial)), pal));
        appCard.addView(unitSpinner, matchWrap(2, 8));

        appCard.addView(makeLabel(getString(R.string.settings_theme_label)));
        themeSpinner = new Spinner(this);
        themeSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.theme_system),
                getString(R.string.theme_light),
                getString(R.string.theme_dark)), pal));
        appCard.addView(themeSpinner, matchWrap(2, 8));

        appCard.addView(makeLabel(getString(R.string.settings_lang_label)));
        langSpinner = new Spinner(this);
        langSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.lang_system),
                getString(R.string.lang_en),
                getString(R.string.lang_tr)), pal));
        appCard.addView(langSpinner, matchWrap(2, 10));

        Button saveBtn = new Button(this);
        saveBtn.setText(R.string.btn_save);
        ThemeHelper.stylePrimaryButton(saveBtn, pal);
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveSettings();
            }
        });
        appCard.addView(saveBtn, matchWrap(4, 0));

        // SAF JSON Yedekleme
        LinearLayout backupCard = makeCard(root);
        backupCard.addView(makeSectionTitle(getString(R.string.settings_backup_header)));
        backupCard.addView(makeHint(getString(R.string.settings_backup_desc)));

        Button exportBtn = new Button(this);
        exportBtn.setText(R.string.settings_backup_export);
        ThemeHelper.styleButton(exportBtn, pal);
        exportBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                i.putExtra(Intent.EXTRA_TITLE, "vezir_location_targets.json");
                try {
                    startActivityForResult(i, REQ_EXPORT_JSON);
                } catch (Exception ignored) {
                }
            }
        });
        backupCard.addView(exportBtn, matchWrap(6, 8));

        Button importBtn = new Button(this);
        importBtn.setText(R.string.settings_backup_import);
        ThemeHelper.styleButton(importBtn, pal);
        importBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try {
                    startActivityForResult(i, REQ_IMPORT_JSON);
                } catch (Exception ignored) {
                }
            }
        });
        backupCard.addView(importBtn, matchWrap(0, 4));

        // Harita Onbellegi Karti
        LinearLayout cacheCard = makeCard(root);
        cacheCard.addView(makeSectionTitle(getString(R.string.map_cache_header)));
        final TileDiskCache diskCache = new TileDiskCache(this);
        final TextView cacheSizeTv = makeHint(getString(
                R.string.map_cache_size, formatBytes(diskCache.getCacheSizeBytes())));
        cacheCard.addView(cacheSizeTv);

        Button clearCacheBtn = new Button(this);
        clearCacheBtn.setText(R.string.map_cache_clear);
        ThemeHelper.styleButton(clearCacheBtn, pal);
        clearCacheBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                diskCache.clear();
                cacheSizeTv.setText(getString(R.string.map_cache_size, formatBytes(0L)));
                Toast.makeText(SettingsActivity.this, R.string.map_cache_cleared, Toast.LENGTH_SHORT).show();
            }
        });
        cacheCard.addView(clearCacheBtn, matchWrap(4, 0));

        // Gizlilik ve exact alarm notu
        LinearLayout infoCard = makeCard(root);
        infoCard.addView(makeHint(getString(R.string.settings_privacy_note)));
        infoCard.addView(makeHint(getString(R.string.settings_exact_alarm_note)));

        // Hakkinda: Ayarlar ekraninin en altinda ayri tam genislik buton
        Button aboutBtn = new Button(this);
        aboutBtn.setText(R.string.nav_about);
        ThemeHelper.styleButton(aboutBtn, pal);
        aboutBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, AboutActivity.class));
            }
        });
        root.addView(aboutBtn, matchWrap(4, 0));

        setContentView(scroll);
        populate();
    }

    private void populate() {
        AlarmNotificationType nt = prefs.getDefaultNotificationType();
        notifTypeSpinner.setSelection(nt == AlarmNotificationType.SOUND_ONLY ? 1
                : (nt == AlarmNotificationType.VIBRATE_ONLY ? 2 : 0));

        AudioPolicy ap = prefs.getDefaultAudioPolicy();
        audioSpinner.setSelection(ap == AudioPolicy.HEADSET_FIRST ? 1 : 0);
        headsetSafetyCheck.setChecked(prefs.isDefaultHeadsetSafetyEnabled());
        int hsSec = AlarmTarget.clampHeadsetSafetySec(prefs.getDefaultHeadsetSafetySec());
        int hsProg = Math.max(0, Math.min(50, hsSec - 10));
        headsetSafetySeek.setProgress(hsProg);
        headsetSafetyLabel.setText(getString(R.string.editor_headset_safety_sec, hsProg + 10));
        fadeInCheck.setChecked(prefs.isDefaultFadeInEnabled());
        int fadeSec = AlarmTarget.clampFadeInSec(prefs.getDefaultFadeInSec());
        fadeInSeek.setProgress(fadeSec - 5);
        fadeInLabel.setText(getString(R.string.editor_fade_in_sec, fadeSec));
        updateAudioVisibility();

        DismissMode dm = prefs.getDefaultDismissMode();
        dismissSpinner.setSelection(dm == DismissMode.TAP ? 0
                : (dm == DismissMode.LONG_PRESS ? 1 : 2));

        RearmPolicy rp = prefs.getDefaultRearmPolicy();
        rearmSpinner.setSelection(rp == RearmPolicy.ONE_SHOT ? 1 : 0);

        SnoozeMode sm = prefs.getSnoozeMode();
        snoozeModeSpinner.setSelection(sm == SnoozeMode.OFF ? 0
                : (sm == SnoozeMode.ON_APPROACH ? 2 : 1));

        UnitSystem us = prefs.getUnitSystem();
        unitSpinner.setSelection(us == UnitSystem.METRIC ? 1
                : (us == UnitSystem.IMPERIAL ? 2 : 0));

        String tm = ThemeHelper.getThemeMode(this);
        themeSpinner.setSelection(ThemeHelper.THEME_LIGHT.equals(tm) ? 1
                : (ThemeHelper.THEME_DARK.equals(tm) ? 2 : 0));

        String lg = LocaleCompat.getSavedLanguage(this);
        langSpinner.setSelection(LocaleCompat.LANG_EN.equals(lg) ? 1
                : (LocaleCompat.LANG_TR.equals(lg) ? 2 : 0));
    }

    private void saveSettings() {
        String oldTheme = ThemeHelper.getThemeMode(this);
        String oldLang = LocaleCompat.getSavedLanguage(this);

        int nt = notifTypeSpinner.getSelectedItemPosition();
        prefs.setDefaultNotificationType(nt == 1 ? AlarmNotificationType.SOUND_ONLY
                : (nt == 2 ? AlarmNotificationType.VIBRATE_ONLY : AlarmNotificationType.SOUND_AND_VIBRATE));

        int ap = audioSpinner.getSelectedItemPosition();
        prefs.setDefaultAudioPolicy(ap == 1 ? AudioPolicy.HEADSET_FIRST : AudioPolicy.SPEAKER_AND_VIBRATE);
        prefs.setDefaultHeadsetSafetyEnabled(headsetSafetyCheck.isChecked());
        prefs.setDefaultHeadsetSafetySec(AlarmTarget.clampHeadsetSafetySec(headsetSafetySeek.getProgress() + 10));
        prefs.setDefaultFadeInEnabled(fadeInCheck.isChecked());
        prefs.setDefaultFadeInSec(AlarmTarget.clampFadeInSec(fadeInSeek.getProgress() + 5));

        int dm = dismissSpinner.getSelectedItemPosition();
        prefs.setDefaultDismissMode(dm == 0 ? DismissMode.TAP
                : (dm == 1 ? DismissMode.LONG_PRESS : DismissMode.SLIDE));

        prefs.setDefaultRearmPolicy(rearmSpinner.getSelectedItemPosition() == 1
                ? RearmPolicy.ONE_SHOT : RearmPolicy.REUSABLE);

        int sm = snoozeModeSpinner.getSelectedItemPosition();
        prefs.setSnoozeMode(sm == 0 ? SnoozeMode.OFF
                : (sm == 2 ? SnoozeMode.ON_APPROACH : SnoozeMode.DURATION));

        int us = unitSpinner.getSelectedItemPosition();
        prefs.setUnitSystem(us == 1 ? UnitSystem.METRIC
                : (us == 2 ? UnitSystem.IMPERIAL : UnitSystem.AUTO));

        int tm = themeSpinner.getSelectedItemPosition();
        String newTheme = tm == 1 ? ThemeHelper.THEME_LIGHT
                : (tm == 2 ? ThemeHelper.THEME_DARK : ThemeHelper.THEME_SYSTEM);
        ThemeHelper.setThemeMode(this, newTheme);

        int lg = langSpinner.getSelectedItemPosition();
        String newLang = lg == 1 ? LocaleCompat.LANG_EN
                : (lg == 2 ? LocaleCompat.LANG_TR : LocaleCompat.LANG_SYSTEM);
        LocaleCompat.setSavedLanguage(this, newLang);

        NotificationCompat.ensureChannels(this);
        BaseLocationWidgetProvider.updateAllWidgets(this);
        Toast.makeText(this, R.string.editor_saved, Toast.LENGTH_SHORT).show();

        if (!oldTheme.equals(newTheme) || !oldLang.equals(newLang)) {
            recreate();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT_JSON) {
            exportBackup(uri);
        } else if (requestCode == REQ_IMPORT_JSON) {
            importBackup(uri);
        }
    }

    private void exportBackup(Uri uri) {
        OutputStream out = null;
        try {
            String json = JsonBackupCodec.encodeTargets(repo.getAllTargets());
            out = getContentResolver().openOutputStream(uri);
            if (out == null) {
                throw new IllegalStateException("null stream");
            }
            out.write(json.getBytes("UTF-8"));
            Toast.makeText(this, R.string.settings_backup_exported, Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this,
                    getString(R.string.settings_backup_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        } finally {
            try {
                if (out != null) out.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void importBackup(Uri uri) {
        InputStream in = null;
        try {
            in = getContentResolver().openInputStream(uri);
            if (in == null) {
                throw new IllegalStateException("null stream");
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > JsonBackupCodec.MAX_BACKUP_BYTES) {
                    throw new IllegalStateException("File exceeds 2MB");
                }
                baos.write(buf, 0, n);
            }
            final List<AlarmTarget> parsed = JsonBackupCodec.decodeTargets(baos.toString("UTF-8"));
            int existing = repo.getAllTargets().size();
            new AlertDialog.Builder(this)
                    .setTitle(R.string.settings_backup_replace_title)
                    .setMessage(getString(R.string.settings_backup_replace_msg, existing, parsed.size()))
                    .setPositiveButton(R.string.btn_ok, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            repo.replaceAllTargets(parsed);
                            RingtoneStore.cleanupOrphans(SettingsActivity.this, repo.getAllTargets());
                            LocationTrackingService.refreshTargets(SettingsActivity.this);
                            BaseLocationWidgetProvider.updateAllWidgets(SettingsActivity.this);
                            Toast.makeText(SettingsActivity.this,
                                    getString(R.string.settings_backup_imported, parsed.size()),
                                    Toast.LENGTH_LONG).show();
                        }
                    })
                    .setNegativeButton(R.string.btn_cancel, null)
                    .show();
        } catch (Exception e) {
            Toast.makeText(this,
                    getString(R.string.settings_backup_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        } finally {
            try {
                if (in != null) in.close();
            } catch (Exception ignored) {
            }
        }
    }

    private LinearLayout makeCard(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = ThemeHelper.dp(this, 14);
        card.setPadding(p, p, p, p);
        ThemeHelper.styleCard(card, pal);
        parent.addView(card, matchWrap(0, 12));
        return card;
    }

    private TextView makeSectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(pal.textAccent);
        tv.setTextSize(15);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, 0, 0, ThemeHelper.dp(this, 6));
        return tv;
    }

    private TextView makeLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(pal.textSecondary);
        tv.setTextSize(13);
        return tv;
    }

    private TextView makeHint(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(pal.textSecondary);
        tv.setTextSize(12);
        tv.setPadding(0, 0, 0, ThemeHelper.dp(this, 8));
        return tv;
    }

    private void updateAudioVisibility() {
        boolean vibrateOnly = notifTypeSpinner.getSelectedItemPosition() == 2;
        if (audioOutputBox != null) {
            audioOutputBox.setVisibility(vibrateOnly ? View.GONE : View.VISIBLE);
        }
        if (fadeInBox != null) {
            fadeInBox.setVisibility(vibrateOnly ? View.GONE : View.VISIBLE);
        }
        if (headsetSafetyBox != null) {
            boolean showHeadset = !vibrateOnly && audioSpinner.getSelectedItemPosition() == 1;
            headsetSafetyBox.setVisibility(showHeadset ? View.VISIBLE : View.GONE);
        }
    }

    private static String formatBytes(long bytes) {
        if (bytes >= 1024L * 1024L) {
            return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0);
    }

    private LinearLayout.LayoutParams matchWrap(int topDp, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = ThemeHelper.dp(this, topDp);
        lp.bottomMargin = ThemeHelper.dp(this, bottomDp);
        return lp;
    }
}
