package com.vezir.locationalarm.ui.main;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.data.local.AlarmRepositoryImpl;
import com.vezir.locationalarm.data.local.AppPrefs;
import com.vezir.locationalarm.data.local.RingtoneStore;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.domain.model.HealthStatus;
import com.vezir.locationalarm.domain.model.RearmPolicy;
import com.vezir.locationalarm.domain.model.TargetRuntimeState;
import com.vezir.locationalarm.domain.model.TrackingSnapshot;
import com.vezir.locationalarm.domain.model.TriggerMetric;
import com.vezir.locationalarm.domain.model.TriggerMode;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.platform.compat.NotificationCompat;
import com.vezir.locationalarm.platform.health.HealthChecker;
import com.vezir.locationalarm.platform.location.AdaptiveLocationEngine;
import com.vezir.locationalarm.platform.service.BackupTimerScheduler;
import com.vezir.locationalarm.platform.service.LocationTrackingService;
import com.vezir.locationalarm.platform.widget.BaseLocationWidgetProvider;
import com.vezir.locationalarm.ui.common.FormatHelper;
import com.vezir.locationalarm.ui.common.ThemeHelper;
import com.vezir.locationalarm.ui.common.UiInsetsHelper;
import com.vezir.locationalarm.ui.editor.AlarmEditorActivity;
import com.vezir.locationalarm.ui.health.HealthActivity;
import com.vezir.locationalarm.ui.settings.SettingsActivity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ana ekran: aktif takip karti, saglik uyari bandi, hizli 10 sn test butonu ve coklu hedef listesi.
 */
public final class MainActivity extends Activity {

    private static final int REQ_RUNTIME_PERMS = 1001;

    private AlarmRepositoryImpl repo;
    private AppPrefs prefs;
    private HealthChecker healthChecker;
    private ThemeHelper.Palette pal;

    private TextView trackingStatusTitle;
    private TextView trackingStatusDetail;
    private Button toggleTrackingBtn;
    private LinearLayout healthBanner;
    private TextView healthBannerTitle;
    private TextView healthBannerSub;
    private TextView healthBannerChevron;
    private TextView drillSummary;
    private LinearLayout targetsContainer;
    private TextView rebootBanner;

    private LocationTrackingService boundService;
    private boolean isBound;
    private boolean trackingRunning;
    private Map<Long, TrackingSnapshot> snapshotMap = new HashMap<Long, TrackingSnapshot>();

    private final LocationTrackingService.TrackingListener trackingListener =
            new LocationTrackingService.TrackingListener() {
                @Override
                public void onTrackingStateChanged(final boolean running,
                                                   final List<TrackingSnapshot> snapshots,
                                                   final int visibleSats,
                                                   final int usedSats) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            trackingRunning = running;
                            snapshotMap.clear();
                            if (snapshots != null) {
                                for (int i = 0; i < snapshots.size(); i++) {
                                    TrackingSnapshot s = snapshots.get(i);
                                    snapshotMap.put(s.targetId, s);
                                }
                            }
                            renderTrackingCard();
                            renderTargets();
                        }
                    });
                }
            };

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            LocationTrackingService.LocalBinder b = (LocationTrackingService.LocalBinder) service;
            boundService = b.getService();
            isBound = true;
            boundService.setTrackingListener(trackingListener);
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            boundService = null;
            isBound = false;
        }
    };

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleCompat.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applyActivityTheme(this);
        super.onCreate(savedInstanceState);

        repo = new AlarmRepositoryImpl(this);
        prefs = new AppPrefs(this);
        healthChecker = new HealthChecker(this);
        pal = ThemeHelper.getPalette(this);
        RingtoneStore.cleanupOrphans(this, repo.getAllTargets());
        NotificationCompat.ensureChannels(this);
        setTitle(R.string.app_name);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(pal.pageBg);
        UiInsetsHelper.applySystemBarAndImeInsets(scroll);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeHelper.dp(this, 16);
        root.setPadding(pad, pad, pad, ThemeHelper.dp(this, 24));
        scroll.addView(root);

        // Reboot bilgilendirme bandi
        rebootBanner = new TextView(this);
        rebootBanner.setText(R.string.main_reboot_notice);
        rebootBanner.setTextColor(pal.statusWarn);
        rebootBanner.setTextSize(13);
        int bPad = ThemeHelper.dp(this, 12);
        rebootBanner.setPadding(bPad, bPad, bPad, bPad);
        ThemeHelper.styleTintedBox(rebootBanner, pal.badgeWarnBg, pal.statusWarn, 10);
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rbLp.bottomMargin = ThemeHelper.dp(this, 12);
        rebootBanner.setLayoutParams(rbLp);
        rebootBanner.setVisibility(View.GONE);
        rebootBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.setRebootStoppedFlag(false);
                rebootBanner.setVisibility(View.GONE);
            }
        });
        root.addView(rebootBanner);

        // Aktif takip karti
        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setPadding(pad, pad, pad, pad);
        ThemeHelper.styleTintedBox(statusCard, pal.accentBg, pal.cardStroke, 12);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        scLp.bottomMargin = ThemeHelper.dp(this, 12);
        statusCard.setLayoutParams(scLp);

        trackingStatusTitle = new TextView(this);
        trackingStatusTitle.setTextColor(pal.textAccent);
        trackingStatusTitle.setTextSize(19);
        trackingStatusTitle.setTypeface(null, Typeface.BOLD);
        statusCard.addView(trackingStatusTitle);

        trackingStatusDetail = new TextView(this);
        trackingStatusDetail.setTextColor(pal.textSecondary);
        trackingStatusDetail.setTextSize(14);
        trackingStatusDetail.setPadding(0, ThemeHelper.dp(this, 4), 0, ThemeHelper.dp(this, 12));
        statusCard.addView(trackingStatusDetail);

        toggleTrackingBtn = new Button(this);
        ThemeHelper.stylePrimaryButton(toggleTrackingBtn, pal);
        toggleTrackingBtn.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ThemeHelper.dp(this, 48)));
        toggleTrackingBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onToggleTracking();
            }
        });
        statusCard.addView(toggleTrackingBtn);
        root.addView(statusCard);

        // Saglik / guvenilirlik karti: tek tikanabilir saglik girisi
        healthBanner = new LinearLayout(this);
        healthBanner.setOrientation(LinearLayout.HORIZONTAL);
        healthBanner.setGravity(Gravity.CENTER_VERTICAL);
        healthBanner.setPadding(bPad, bPad, bPad, bPad);
        healthBanner.setClickable(true);
        healthBanner.setFocusable(true);
        healthBanner.setMinimumHeight(ThemeHelper.dp(this, 48));
        LinearLayout.LayoutParams hbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hbLp.bottomMargin = ThemeHelper.dp(this, 12);
        healthBanner.setLayoutParams(hbLp);
        healthBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, HealthActivity.class));
            }
        });

        LinearLayout healthTextCol = new LinearLayout(this);
        healthTextCol.setOrientation(LinearLayout.VERTICAL);
        healthTextCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        healthBannerTitle = new TextView(this);
        healthBannerTitle.setTextSize(14);
        healthBannerTitle.setTypeface(null, Typeface.BOLD);
        healthTextCol.addView(healthBannerTitle);

        healthBannerSub = new TextView(this);
        healthBannerSub.setTextSize(12);
        healthBannerSub.setPadding(0, ThemeHelper.dp(this, 2), 0, 0);
        healthTextCol.addView(healthBannerSub);
        healthBanner.addView(healthTextCol);

        healthBannerChevron = new TextView(this);
        healthBannerChevron.setText("\u203A");
        healthBannerChevron.setTextSize(22);
        healthBannerChevron.setPadding(ThemeHelper.dp(this, 8), 0, 0, 0);
        healthBanner.addView(healthBannerChevron);
        root.addView(healthBanner);

        // Hizli hedef ekleme butonu (tam genislik)
        Button addBtn = new Button(this);
        addBtn.setText(R.string.nav_add_target);
        ThemeHelper.stylePrimaryButton(addBtn, pal);
        LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ThemeHelper.dp(this, 48));
        abLp.bottomMargin = ThemeHelper.dp(this, 10);
        addBtn.setLayoutParams(abLp);
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, AlarmEditorActivity.class));
            }
        });
        root.addView(addBtn);

        // Hizli 10 sn test tatbikati satiri
        LinearLayout drillCard = new LinearLayout(this);
        drillCard.setOrientation(LinearLayout.HORIZONTAL);
        drillCard.setGravity(Gravity.CENTER_VERTICAL);
        drillCard.setPadding(bPad, bPad, bPad, bPad);
        ThemeHelper.styleCard(drillCard, pal);
        LinearLayout.LayoutParams dcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dcLp.bottomMargin = ThemeHelper.dp(this, 16);
        drillCard.setLayoutParams(dcLp);

        drillSummary = new TextView(this);
        drillSummary.setTextColor(pal.textSecondary);
        drillSummary.setTextSize(13);
        drillSummary.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        drillCard.addView(drillSummary);

        Button test10Btn = new Button(this);
        test10Btn.setText(R.string.btn_test_alarm_10s);
        ThemeHelper.styleButton(test10Btn, pal);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, ThemeHelper.dp(this, 48));
        tbLp.setMarginStart(ThemeHelper.dp(this, 8));
        test10Btn.setLayoutParams(tbLp);
        test10Btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BackupTimerScheduler.scheduleDrill(MainActivity.this, 10);
                Toast.makeText(MainActivity.this,
                        getString(R.string.main_test_scheduled, 10), Toast.LENGTH_LONG).show();
            }
        });
        drillCard.addView(test10Btn);
        root.addView(drillCard);

        // Kayitli hedefler basligi
        TextView listHeader = new TextView(this);
        listHeader.setText(R.string.main_targets_header);
        listHeader.setTextColor(pal.textPrimary);
        listHeader.setTextSize(16);
        listHeader.setTypeface(null, Typeface.BOLD);
        listHeader.setPadding(0, 0, 0, ThemeHelper.dp(this, 8));
        root.addView(listHeader);

        targetsContainer = new LinearLayout(this);
        targetsContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(targetsContainer);

        Button settingsFooterBtn = new Button(this);
        settingsFooterBtn.setText(R.string.nav_settings);
        ThemeHelper.styleButton(settingsFooterBtn, pal);
        LinearLayout.LayoutParams sfLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ThemeHelper.dp(this, 48));
        sfLp.topMargin = ThemeHelper.dp(this, 16);
        settingsFooterBtn.setLayoutParams(sfLp);
        settingsFooterBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        root.addView(settingsFooterBtn);

        setContentView(scroll);
    }

    @Override
    protected void onStart() {
        super.onStart();
        Intent bindIntent = new Intent(this, LocationTrackingService.class);
        bindService(bindIntent, serviceConnection, Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs.isRebootStoppedFlag()) {
            rebootBanner.setVisibility(View.VISIBLE);
        }
        renderHealthBanner();
        renderDrillSummary();
        renderTrackingCard();
        renderTargets();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (isBound) {
            if (boundService != null) {
                boundService.setTrackingListener(null);
            }
            unbindService(serviceConnection);
            isBound = false;
            boundService = null;
        }
    }

    private void onToggleTracking() {
        if (trackingRunning) {
            LocationTrackingService.stopTracking(this);
            return;
        }
        if (repo.getActiveTargets().isEmpty()) {
            Toast.makeText(this, R.string.main_no_active_target, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!AdaptiveLocationEngine.hasAnyLocationPermission(this)) {
            showPermissionRationale();
            return;
        }
        if (!AdaptiveLocationEngine.hasFineLocationPermission(this)) {
            Toast.makeText(this, R.string.main_permission_coarse_warn, Toast.LENGTH_LONG).show();
        }
        LocationTrackingService.startTracking(this);
    }

    private void showPermissionRationale() {
        if (Build.VERSION.SDK_INT >= 23) {
            final boolean needNotif = Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED;
            new AlertDialog.Builder(this)
                    .setTitle(R.string.main_permission_needed_title)
                    .setMessage(R.string.main_permission_needed_msg)
                    .setPositiveButton(R.string.btn_ok, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            if (Build.VERSION.SDK_INT >= 23) {
                                String[] perms = needNotif
                                        ? new String[]{
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                                Manifest.permission.POST_NOTIFICATIONS}
                                        : new String[]{
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION};
                                Api23Impl.requestPerms(MainActivity.this, perms, REQ_RUNTIME_PERMS);
                            }
                        }
                    })
                    .setNegativeButton(R.string.btn_cancel, null)
                    .show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_RUNTIME_PERMS) {
            renderHealthBanner();
            if (AdaptiveLocationEngine.hasAnyLocationPermission(this)
                    && !repo.getActiveTargets().isEmpty()) {
                LocationTrackingService.startTracking(this);
            }
        }
    }

    private void renderHealthBanner() {
        HealthStatus hs = healthChecker.check();
        int severity = hs.overallSeverity();
        String title;
        String sub;
        int accent;
        int fill;
        if (severity == HealthStatus.SEVERITY_OK) {
            title = getString(R.string.main_health_banner_ok_title);
            sub = getString(R.string.main_health_banner_ok_sub);
            accent = pal.statusOk;
            fill = pal.badgeOkBg;
        } else {
            if (severity == HealthStatus.SEVERITY_CRITICAL) {
                title = getString(R.string.main_health_banner_critical_title, hs.countCriticalIssues());
                accent = pal.statusError;
                fill = pal.badgeErrorBg;
            } else {
                title = getString(R.string.main_health_banner_warn_title, hs.countIssues());
                accent = pal.statusWarn;
                fill = pal.badgeWarnBg;
            }
            sub = getString(R.string.main_health_banner_issue_sub, buildIssueSummary(hs));
        }
        healthBannerTitle.setText(title);
        healthBannerTitle.setTextColor(accent);
        healthBannerSub.setText(sub);
        healthBannerSub.setTextColor(pal.textSecondary);
        healthBannerChevron.setTextColor(accent);
        ThemeHelper.styleTintedBox(healthBanner, fill, accent, 10);
        healthBanner.setContentDescription(title + ". " + sub);
    }

    private String buildIssueSummary(HealthStatus hs) {
        List<String> criticalNames = new ArrayList<String>();
        List<String> warningNames = new ArrayList<String>();
        if (hs.locationSeverity() == HealthStatus.SEVERITY_CRITICAL) {
            criticalNames.add(getString(R.string.health_item_location));
        }
        if (hs.notificationsSeverity() == HealthStatus.SEVERITY_CRITICAL) {
            criticalNames.add(getString(R.string.health_item_notifications));
        }
        if (hs.fullScreenIntentSeverity() == HealthStatus.SEVERITY_CRITICAL) {
            criticalNames.add(getString(R.string.health_item_fsi));
        }
        if (hs.batteryOptSeverity() == HealthStatus.SEVERITY_CRITICAL) {
            criticalNames.add(getString(R.string.health_item_battery));
        }
        if (hs.locationProviderSeverity() == HealthStatus.SEVERITY_CRITICAL) {
            criticalNames.add(getString(R.string.health_item_gps));
        }
        if (hs.alarmVolumeSeverity() == HealthStatus.SEVERITY_CRITICAL) {
            criticalNames.add(getString(R.string.health_item_alarm_vol));
        }
        if (hs.exactAlarmSeverity() == HealthStatus.SEVERITY_WARN) {
            warningNames.add(getString(R.string.health_item_exact_alarm));
        }
        List<String> names = new ArrayList<String>();
        names.addAll(criticalNames);
        names.addAll(warningNames);
        if (names.isEmpty()) {
            return "";
        }
        StringBuilder shown = new StringBuilder(names.get(0));
        if (names.size() > 1) {
            shown.append(" \u2022 ").append(names.get(1));
        }
        int extra = names.size() - 2;
        if (extra > 0) {
            return getString(R.string.main_health_banner_issue_more, shown.toString(), extra);
        }
        return shown.toString();
    }

    private void renderDrillSummary() {
        long last = prefs.getLastDrillSuccessMs();
        if (last > 0) {
            drillSummary.setText(getString(
                    R.string.main_last_drill_format, FormatHelper.formatTime(this, last)));
        } else {
            drillSummary.setText(R.string.main_last_drill_never);
        }
    }

    private void renderTrackingCard() {
        if (trackingRunning) {
            trackingStatusTitle.setText(R.string.main_tracking_active);
            TrackingSnapshot nearest = null;
            for (TrackingSnapshot s : snapshotMap.values()) {
                if (s.distanceM >= 0 && (nearest == null || s.distanceM < nearest.distanceM)) {
                    nearest = s;
                }
            }
            if (nearest != null) {
                String dist = FormatHelper.formatDistance(this, nearest.distanceM, prefs.getUnitSystem());
                String eta = FormatHelper.formatEta(this, nearest.etaSec);
                String spd = FormatHelper.formatSpeed(this, nearest.radialSpeedMps, prefs.getUnitSystem());
                trackingStatusDetail.setText(
                        nearest.targetName + " • "
                                + getString(R.string.main_distance_format, dist) + " • "
                                + getString(R.string.main_eta_format, eta) + "\n"
                                + getString(R.string.main_speed_format, spd));
            } else {
                trackingStatusDetail.setText(R.string.notif_tracking_waiting);
            }
            toggleTrackingBtn.setText(R.string.main_stop_tracking);
            ThemeHelper.styleDangerButton(toggleTrackingBtn, pal);
        } else {
            trackingStatusTitle.setText(R.string.main_tracking_idle);
            trackingStatusDetail.setText(R.string.main_tracking_hint);
            toggleTrackingBtn.setText(R.string.main_start_tracking);
            ThemeHelper.stylePrimaryButton(toggleTrackingBtn, pal);
        }
    }

    private void renderTargets() {
        targetsContainer.removeAllViews();
        List<AlarmTarget> list = repo.getAllTargets();
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.main_empty_targets);
            empty.setTextColor(pal.textSecondary);
            empty.setTextSize(14);
            int p = ThemeHelper.dp(this, 16);
            empty.setPadding(p, p, p, p);
            ThemeHelper.styleAltCard(empty, pal);
            targetsContainer.addView(empty);
            return;
        }

        for (int i = 0; i < list.size(); i++) {
            final AlarmTarget t = list.get(i);
            targetsContainer.addView(buildTargetCard(t));
        }
    }

    private View buildTargetCard(final AlarmTarget t) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeHelper.dp(this, 14);
        card.setPadding(pad, pad, pad, pad);
        ThemeHelper.styleCard(card, pal);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = ThemeHelper.dp(this, 10);
        card.setLayoutParams(lp);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView nameTv = new TextView(this);
        nameTv.setText(t.name);
        nameTv.setTextColor(pal.textPrimary);
        nameTv.setTextSize(16);
        nameTv.setTypeface(null, Typeface.BOLD);
        nameTv.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(nameTv);

        Switch sw = new Switch(this);
        sw.setChecked(t.active);
        ThemeHelper.styleSwitch(sw, pal);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                repo.setTargetActive(t.id, isChecked);
                t.active = isChecked;
                if (trackingRunning) {
                    LocationTrackingService.refreshTargets(MainActivity.this);
                }
                BaseLocationWidgetProvider.updateAllWidgets(MainActivity.this);
            }
        });
        header.addView(sw);
        card.addView(header);

        // Rozet satiri
        LinearLayout badges = new LinearLayout(this);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badges.setPadding(0, ThemeHelper.dp(this, 6), 0, ThemeHelper.dp(this, 6));

        addBadge(badges, getString(t.triggerMode == TriggerMode.EXIT
                ? R.string.main_badge_exit : R.string.main_badge_enter));
        if (t.triggerMetric == TriggerMetric.ETA) {
            addBadge(badges, getString(R.string.main_badge_eta));
        } else if (t.triggerMetric == TriggerMetric.HYBRID) {
            addBadge(badges, getString(R.string.main_badge_hybrid));
        }
        RearmPolicy rearm = prefs.resolveRearmPolicy(t);
        addBadge(badges, getString(rearm == RearmPolicy.ONE_SHOT
                ? R.string.main_badge_one_shot : R.string.main_badge_reusable));
        card.addView(badges);

        String radiusText = FormatHelper.formatDistance(this, t.radiusM, prefs.getUnitSystem());
        TextView meta = new TextView(this);
        meta.setText(FormatHelper.formatCoords(this, t.lat, t.lon) + "  •  " + radiusText);
        meta.setTextColor(pal.textSecondary);
        meta.setTextSize(12);
        card.addView(meta);

        // Canli durum varsa goster
        TrackingSnapshot snap = snapshotMap.get(t.id);
        if (trackingRunning && snap != null) {
            TextView live = new TextView(this);
            String stateText = getString(stateLabelRes(snap.state));
            String distText = snap.distanceM >= 0
                    ? " • " + FormatHelper.formatDistance(this, snap.distanceM, prefs.getUnitSystem())
                    : "";
            String sigText = snap.signalLost ? " • " + getString(R.string.main_signal_lost_badge) : "";
            live.setText(stateText + distText + sigText);
            live.setTextColor(snap.signalLost ? pal.statusWarn : pal.textAccent);
            live.setTextSize(13);
            live.setTypeface(null, Typeface.BOLD);
            live.setPadding(0, ThemeHelper.dp(this, 6), 0, 0);
            card.addView(live);
        }

        // Alt buton satiri: Duzenle / Sil
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = ThemeHelper.dp(this, 10);
        actions.setLayoutParams(actLp);

        Button editBtn = new Button(this);
        editBtn.setText(R.string.btn_edit);
        ThemeHelper.styleButton(editBtn, pal);
        editBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ThemeHelper.dp(this, 48), 1f));
        editBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, AlarmEditorActivity.class);
                i.putExtra(AlarmEditorActivity.EXTRA_TARGET_ID, t.id);
                startActivity(i);
            }
        });
        actions.addView(editBtn);

        Button delBtn = new Button(this);
        delBtn.setText(R.string.btn_delete);
        ThemeHelper.styleDangerButton(delBtn, pal);
        LinearLayout.LayoutParams dbLp = new LinearLayout.LayoutParams(0, ThemeHelper.dp(this, 48), 1f);
        dbLp.setMarginStart(ThemeHelper.dp(this, 8));
        delBtn.setLayoutParams(dbLp);
        delBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDelete(t);
            }
        });
        actions.addView(delBtn);

        card.addView(actions);
        return card;
    }

    private void addBadge(LinearLayout row, String label) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(11);
        b.setTypeface(null, Typeface.BOLD);
        ThemeHelper.styleBadge(b, pal.badgeInfoBg, pal.badgeInfoFg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(ThemeHelper.dp(this, 6));
        b.setLayoutParams(lp);
        row.addView(b);
    }

    private void confirmDelete(final AlarmTarget t) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.main_delete_confirm_title)
                .setMessage(getString(R.string.main_delete_confirm_msg, t.name))
                .setPositiveButton(R.string.btn_delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        repo.deleteTarget(t.id);
                        BackupTimerScheduler.cancelBackup(MainActivity.this, t.id);
                        BackupTimerScheduler.cancelSnooze(MainActivity.this, t.id);
                        if (trackingRunning) {
                            LocationTrackingService.refreshTargets(MainActivity.this);
                        }
                        BaseLocationWidgetProvider.updateAllWidgets(MainActivity.this);
                        renderTargets();
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private int stateLabelRes(TargetRuntimeState state) {
        switch (state) {
            case ARMED_OUTSIDE:
                return R.string.state_armed_outside;
            case ARMED_INSIDE:
                return R.string.state_armed_inside;
            case EXIT_LOCKED:
                return R.string.state_exit_locked;
            case CONFIRMING_ENTER:
                return R.string.state_confirming_enter;
            case CONFIRMING_EXIT:
                return R.string.state_confirming_exit;
            case PRE_ALERTED:
                return R.string.state_pre_alerted;
            case TRIGGERED:
                return R.string.state_triggered;
            case SNOOZED:
                return R.string.state_snoozed;
            case COOLDOWN_REARM:
                return R.string.state_cooldown_rearm;
            case DISARMED:
            default:
                return R.string.state_disarmed;
        }
    }

    private static final class Api23Impl {
        static void requestPerms(Activity a, String[] perms, int code) {
            if (Build.VERSION.SDK_INT >= 23) {
                a.requestPermissions(perms, code);
            }
        }
    }
}
