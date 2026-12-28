package com.vezir.locationalarm.ui.health;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.domain.calc.DiagnosticRingBuffer;
import com.vezir.locationalarm.domain.model.DiagnosticEvent;
import com.vezir.locationalarm.domain.model.HealthStatus;
import com.vezir.locationalarm.platform.compat.AlarmCompat;
import com.vezir.locationalarm.platform.compat.BatteryCompat;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.platform.compat.NotificationCompat;
import com.vezir.locationalarm.platform.health.HealthChecker;
import com.vezir.locationalarm.platform.service.BackupTimerScheduler;
import com.vezir.locationalarm.platform.service.LocationTrackingService;
import com.vezir.locationalarm.ui.common.FormatHelper;
import com.vezir.locationalarm.ui.common.ThemeHelper;
import com.vezir.locationalarm.ui.common.UiInsetsHelper;
import java.util.List;
import java.util.Locale;

/**
 * Uygulama sagligi, kritik izin yonlendirmeleri, OEM rehberi,
 * 10/30/60 sn Guvenilirlik Tatbikati ve son 50 olaylik Yerel Tanilama Gunlugu.
 */
public final class HealthActivity extends Activity {

    private HealthChecker healthChecker;
    private ThemeHelper.Palette pal;
    private LinearLayout itemsContainer;
    private TextView drillLastView;
    private TextView diagLogView;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleCompat.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applyActivityTheme(this);
        super.onCreate(savedInstanceState);

        healthChecker = new HealthChecker(this);
        pal = ThemeHelper.getPalette(this);
        setTitle(R.string.title_health);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(pal.pageBg);
        UiInsetsHelper.applySystemBarAndImeInsets(scroll);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeHelper.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        itemsContainer = new LinearLayout(this);
        itemsContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(itemsContainer);

        // 10 / 30 / 60 sn Guvenilirlik Tatbikati
        LinearLayout drillCard = makeCard(root);
        TextView dh = makeSectionTitle(getString(R.string.health_drill_header));
        drillCard.addView(dh);
        TextView dd = new TextView(this);
        dd.setText(R.string.health_drill_desc);
        dd.setTextColor(pal.textSecondary);
        dd.setTextSize(13);
        drillCard.addView(dd);

        drillLastView = new TextView(this);
        drillLastView.setTextColor(pal.textAccent);
        drillLastView.setTextSize(13);
        drillLastView.setTypeface(null, Typeface.BOLD);
        drillLastView.setPadding(0, ThemeHelper.dp(this, 8), 0, ThemeHelper.dp(this, 8));
        drillCard.addView(drillLastView);

        LinearLayout drillBtns = new LinearLayout(this);
        drillBtns.setOrientation(LinearLayout.HORIZONTAL);
        addDrillBtn(drillBtns, getString(R.string.health_drill_10s), 10, false);
        addDrillBtn(drillBtns, getString(R.string.health_drill_30s), 30, true);
        addDrillBtn(drillBtns, getString(R.string.health_drill_60s), 60, true);
        drillCard.addView(drillBtns);

        // OEM rehberi
        LinearLayout oemCard = makeCard(root);
        String maker = android.os.Build.MANUFACTURER != null ? android.os.Build.MANUFACTURER : "";
        oemCard.addView(makeSectionTitle(getString(R.string.health_oem_header, maker)));
        TextView oemDesc = new TextView(this);
        oemDesc.setText(pickOemTip(maker));
        oemDesc.setTextColor(pal.textSecondary);
        oemDesc.setTextSize(13);
        oemDesc.setPadding(0, 0, 0, ThemeHelper.dp(this, 10));
        oemCard.addView(oemDesc);

        Button oemBtn = new Button(this);
        oemBtn.setText(R.string.health_oem_open_btn);
        ThemeHelper.styleButton(oemBtn, pal);
        oemBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BatteryCompat.openOemAutostartOrAppSettings(HealthActivity.this);
            }
        });
        oemCard.addView(oemBtn);

        // Yerel Tanilama Gunlugu (Son 50 Olay)
        LinearLayout diagCard = makeCard(root);
        diagCard.addView(makeSectionTitle(getString(R.string.health_diag_header)));
        TextView diagDesc = new TextView(this);
        diagDesc.setText(R.string.health_diag_desc);
        diagDesc.setTextColor(pal.textSecondary);
        diagDesc.setTextSize(12);
        diagDesc.setPadding(0, 0, 0, ThemeHelper.dp(this, 8));
        diagCard.addView(diagDesc);

        diagLogView = new TextView(this);
        diagLogView.setTextColor(pal.textPrimary);
        diagLogView.setTextSize(11);
        diagLogView.setTypeface(Typeface.MONOSPACE);
        int lp = ThemeHelper.dp(this, 10);
        diagLogView.setPadding(lp, lp, lp, lp);
        ThemeHelper.styleAltCard(diagLogView, pal);
        diagCard.addView(diagLogView);

        LinearLayout diagBtns = new LinearLayout(this);
        diagBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams dbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dbLp.topMargin = ThemeHelper.dp(this, 8);
        diagBtns.setLayoutParams(dbLp);

        Button shareLog = new Button(this);
        shareLog.setText(R.string.btn_share_log);
        ThemeHelper.styleButton(shareLog, pal);
        shareLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareDiagnostics();
            }
        });
        diagBtns.addView(shareLog, new LinearLayout.LayoutParams(0, ThemeHelper.dp(this, 48), 1f));

        Button clearLog = new Button(this);
        clearLog.setText(R.string.btn_clear_log);
        ThemeHelper.styleButton(clearLog, pal);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ThemeHelper.dp(this, 48), 1f);
        clp.setMarginStart(ThemeHelper.dp(this, 8));
        clearLog.setLayoutParams(clp);
        clearLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                LocationTrackingService.getSharedDiagnostics().clear();
                renderDiagnostics();
            }
        });
        diagBtns.addView(clearLog);
        diagCard.addView(diagBtns);

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderHealth();
        renderDiagnostics();
    }

    private void openSoundSettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_SOUND_SETTINGS));
        } catch (Exception e) {
            NotificationCompat.openNotificationSettings(this);
        }
    }

    private void renderHealth() {
        itemsContainer.removeAllViews();
        HealthStatus hs = healthChecker.check();

        addHealthRow(getString(R.string.health_item_location),
                hs.locationSeverity(),
                hs.coarseOnly ? getString(R.string.health_coarse_detail) : getString(R.string.health_why_location),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        BatteryCompat.openAppDetailsSettings(HealthActivity.this);
                    }
                });

        addHealthRow(getString(R.string.health_item_notifications),
                hs.notificationsSeverity(),
                getString(R.string.health_why_notifications),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        NotificationCompat.openNotificationSettings(HealthActivity.this);
                    }
                });

        addHealthRow(getString(R.string.health_item_fsi),
                hs.fullScreenIntentSeverity(),
                getString(R.string.health_why_fsi),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        NotificationCompat.openFullScreenIntentSettings(HealthActivity.this);
                    }
                });

        addHealthRow(getString(R.string.health_item_exact_alarm),
                hs.exactAlarmSeverity(),
                getString(R.string.health_why_exact_alarm),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        AlarmCompat.openExactAlarmSettings(HealthActivity.this);
                    }
                });

        addHealthRow(getString(R.string.health_item_battery),
                hs.batteryOptSeverity(),
                getString(R.string.health_why_battery),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        BatteryCompat.openBatterySettings(HealthActivity.this);
                    }
                });

        addHealthRow(getString(R.string.health_item_gps),
                hs.locationProviderSeverity(),
                getString(R.string.health_why_gps),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        BatteryCompat.openLocationSettings(HealthActivity.this);
                    }
                });

        addHealthRow(getString(R.string.health_item_alarm_vol),
                hs.alarmVolumeSeverity(),
                getString(R.string.health_why_alarm_vol),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openSoundSettings();
                    }
                });

        if (hs.lastDrillSuccessMs > 0) {
            drillLastView.setText(getString(
                    R.string.main_last_drill_format, FormatHelper.formatTime(this, hs.lastDrillSuccessMs)));
        } else {
            drillLastView.setText(R.string.main_last_drill_never);
        }
    }

    private void addHealthRow(String title,
                              int severity,
                              String why,
                              View.OnClickListener fixAction) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = ThemeHelper.dp(this, 12);
        card.setPadding(p, p, p, p);
        ThemeHelper.styleCard(card, pal);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = ThemeHelper.dp(this, 8);
        card.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(pal.textPrimary);
        tvTitle.setTextSize(15);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(tvTitle);

        TextView badge = new TextView(this);
        badge.setTextSize(11);
        badge.setTypeface(null, Typeface.BOLD);
        if (severity == HealthStatus.SEVERITY_OK) {
            badge.setText(R.string.health_status_ok);
            ThemeHelper.styleBadge(badge, pal.badgeOkBg, pal.statusOk);
        } else if (severity == HealthStatus.SEVERITY_CRITICAL) {
            badge.setText(R.string.health_status_critical);
            ThemeHelper.styleBadge(badge, pal.badgeErrorBg, pal.statusError);
        } else {
            badge.setText(R.string.health_status_warn);
            ThemeHelper.styleBadge(badge, pal.badgeWarnBg, pal.statusWarn);
        }
        top.addView(badge);
        card.addView(top);

        TextView tvWhy = new TextView(this);
        tvWhy.setText(why);
        tvWhy.setTextColor(pal.textSecondary);
        tvWhy.setTextSize(12);
        tvWhy.setPadding(0, ThemeHelper.dp(this, 6), 0, 0);
        card.addView(tvWhy);

        if (severity != HealthStatus.SEVERITY_OK && fixAction != null) {
            Button btn = new Button(this);
            btn.setText(R.string.health_fix_action);
            ThemeHelper.stylePrimaryButton(btn, pal);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, ThemeHelper.dp(this, 48));
            bp.topMargin = ThemeHelper.dp(this, 8);
            btn.setLayoutParams(bp);
            btn.setOnClickListener(fixAction);
            card.addView(btn);
        }
        itemsContainer.addView(card);
    }

    private void addDrillBtn(LinearLayout row, String label, final int sec, boolean marginStart) {
        Button b = new Button(this);
        b.setText(label);
        ThemeHelper.stylePrimaryButton(b, pal);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ThemeHelper.dp(this, 48), 1f);
        if (marginStart) {
            lp.setMarginStart(ThemeHelper.dp(this, 8));
        }
        b.setLayoutParams(lp);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BackupTimerScheduler.scheduleDrill(HealthActivity.this, sec);
                Toast.makeText(HealthActivity.this,
                        getString(R.string.main_test_scheduled, sec), Toast.LENGTH_LONG).show();
            }
        });
        row.addView(b);
    }

    private void renderDiagnostics() {
        DiagnosticRingBuffer buf = LocationTrackingService.getSharedDiagnostics();
        List<DiagnosticEvent> events = buf.snapshot();
        if (events.isEmpty()) {
            diagLogView.setText(R.string.health_diag_empty);
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = events.size() - 1; i >= 0; i--) {
            DiagnosticEvent e = events.get(i);
            sb.append(FormatHelper.formatClockTime(this, e.timestampMs))
                    .append(" [").append(e.tag).append("] ");
            if (e.targetId != 0) {
                sb.append("#").append(e.targetId).append(" ");
            }
            sb.append(e.detail).append('\n');
        }
        diagLogView.setText(sb.toString().trim());
    }

    private void shareDiagnostics() {
        CharSequence text = diagLogView.getText();
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_TEXT, text != null ? text.toString() : "");
        startActivity(Intent.createChooser(share, getString(R.string.btn_share_log)));
    }

    private int pickOemTip(String manufacturer) {
        String m = manufacturer != null ? manufacturer.toLowerCase(Locale.US) : "";
        if (m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")) {
            return R.string.health_oem_xiaomi;
        }
        if (m.contains("samsung")) {
            return R.string.health_oem_samsung;
        }
        if (m.contains("huawei") || m.contains("honor")) {
            return R.string.health_oem_huawei;
        }
        if (m.contains("oppo") || m.contains("realme") || m.contains("oneplus")) {
            return R.string.health_oem_oppo;
        }
        return R.string.health_oem_generic;
    }

    private LinearLayout makeCard(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = ThemeHelper.dp(this, 14);
        card.setPadding(p, p, p, p);
        ThemeHelper.styleCard(card, pal);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = ThemeHelper.dp(this, 12);
        card.setLayoutParams(lp);
        parent.addView(card);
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
}
