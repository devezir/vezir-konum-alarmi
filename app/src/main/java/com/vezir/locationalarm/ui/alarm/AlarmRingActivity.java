package com.vezir.locationalarm.ui.alarm;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.domain.calc.TrackingSession;
import com.vezir.locationalarm.domain.model.DismissMode;
import com.vezir.locationalarm.domain.model.SnoozeMode;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.platform.service.AlarmPlaybackController;
import com.vezir.locationalarm.platform.service.LocationTrackingService;
import com.vezir.locationalarm.ui.common.BackCompatHelper;
import com.vezir.locationalarm.ui.common.ThemeHelper;
import com.vezir.locationalarm.ui.common.UiInsetsHelper;

/**
 * Yalnizca gorunum ve komut katmani; tum ses/titresim/kuyruk AlarmPlaybackController'da yasar.
 * 3 kapatma modu (Tek Dokunus, 2 sn Basili Tut, Kaydirarak Kapat + TalkBack alternatifi),
 * "Indim / Hedefi Kapat" kisayolu, Ertele ve FIFO "1/2" gostergesi sunar.
 */
public final class AlarmRingActivity extends Activity {

    public static final String EXTRA_TARGET_ID = "alarm_target_id";
    public static final String EXTRA_TITLE = "alarm_title";
    public static final String EXTRA_MESSAGE = "alarm_message";
    public static final String EXTRA_IS_DRILL = "alarm_is_drill";

    private final Handler holdHandler = new Handler(Looper.getMainLooper());
    private AlarmPlaybackController controller;
    private TextView queueBadge;
    private TextView titleView;
    private TextView msgView;
    private TextView stageView;
    private LinearLayout dismissContainer;
    private LinearLayout snoozeContainer;
    private LinearLayout snRow;
    private Button completeBtn;

    private boolean isDrill;
    private long currentTargetId = -1L;
    private boolean holdingDismiss;

    private final Runnable holdCompleteTask = new Runnable() {
        @Override
        public void run() {
            if (holdingDismiss) {
                holdingDismiss = false;
                performDismiss(false);
            }
        }
    };

    private final AlarmPlaybackController.StateListener playbackListener =
            new AlarmPlaybackController.StateListener() {
                @Override
                public void onPlaybackChanged(final TrackingSession.QueuedAlarm current,
                                              final int displayIndex,
                                              final int totalInWave,
                                              final boolean headsetStage,
                                              final boolean vibrateOnly,
                                              final boolean vibrateEnabled,
                                              final DismissMode dismissMode,
                                              final int safetyNetSec,
                                              final SnoozeMode snoozeMode) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (current == null) {
                                finish();
                                return;
                            }
                            renderAlarm(current, displayIndex, totalInWave,
                                    headsetStage, vibrateOnly, vibrateEnabled,
                                    dismissMode, safetyNetSec, snoozeMode);
                        }
                    });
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
        applyLockScreenFlags();

        BackCompatHelper.registerBackBlocker(this, new BackCompatHelper.BackHandler() {
            @Override
            public boolean onBackIntercepted() {
                Toast.makeText(AlarmRingActivity.this,
                        R.string.alarm_back_blocked, Toast.LENGTH_SHORT).show();
                return true;
            }
        });

        controller = AlarmPlaybackController.getInstance(this);
        ThemeHelper.Palette pal = ThemeHelper.getPalette(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(pal.alarmBg);
        int pad = ThemeHelper.dp(this, 20);
        root.setPadding(pad, pad, pad, pad);
        UiInsetsHelper.applySystemBarAndImeInsets(root);

        // Ust alan: Uygulama adi, kuyruk rozeti, baslik, mesaj, ses asamasi
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.CENTER);
        top.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.2f));

        TextView brand = new TextView(this);
        brand.setText(R.string.app_name);
        brand.setTextColor(pal.alarmAccent);
        brand.setTextSize(15);
        brand.setTypeface(null, Typeface.BOLD);
        brand.setGravity(Gravity.CENTER);
        top.addView(brand);

        queueBadge = new TextView(this);
        queueBadge.setTextSize(13);
        queueBadge.setTypeface(null, Typeface.BOLD);
        queueBadge.setVisibility(View.GONE);
        LinearLayout.LayoutParams qbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        qbLp.topMargin = ThemeHelper.dp(this, 8);
        queueBadge.setLayoutParams(qbLp);
        ThemeHelper.styleBadge(queueBadge, pal.alarmAccent, Color.parseColor("#0F172A"));
        top.addView(queueBadge);

        titleView = new TextView(this);
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(30);
        titleView.setTypeface(null, Typeface.BOLD);
        titleView.setGravity(Gravity.CENTER);
        titleView.setPadding(0, ThemeHelper.dp(this, 14), 0, ThemeHelper.dp(this, 8));
        top.addView(titleView);

        msgView = new TextView(this);
        msgView.setTextColor(Color.parseColor("#E2E8F0"));
        msgView.setTextSize(16);
        msgView.setGravity(Gravity.CENTER);
        top.addView(msgView);

        stageView = new TextView(this);
        stageView.setTextColor(pal.alarmAccent);
        stageView.setTextSize(13);
        stageView.setGravity(Gravity.CENTER);
        stageView.setPadding(0, ThemeHelper.dp(this, 12), 0, 0);
        top.addView(stageView);

        root.addView(top);

        // Erteleme (Snooze) karti
        snoozeContainer = new LinearLayout(this);
        snoozeContainer.setOrientation(LinearLayout.VERTICAL);
        snoozeContainer.setGravity(Gravity.CENTER);
        int cardPad = ThemeHelper.dp(this, 14);
        snoozeContainer.setPadding(cardPad, cardPad, cardPad, cardPad);
        snoozeContainer.setBackground(ThemeHelper.roundedRect(
                Color.parseColor("#1E3A5F"), Color.parseColor("#3B82F6"),
                ThemeHelper.dp(this, 1), ThemeHelper.dp(this, 12)));
        LinearLayout.LayoutParams snLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        snLp.bottomMargin = ThemeHelper.dp(this, 16);
        snoozeContainer.setLayoutParams(snLp);

        TextView snTitle = new TextView(this);
        snTitle.setText(R.string.alarm_snooze_header);
        snTitle.setTextColor(Color.WHITE);
        snTitle.setTextSize(14);
        snTitle.setTypeface(null, Typeface.BOLD);
        snTitle.setGravity(Gravity.CENTER);
        snTitle.setPadding(0, 0, 0, ThemeHelper.dp(this, 8));
        snoozeContainer.addView(snTitle);

        snRow = new LinearLayout(this);
        snRow.setOrientation(LinearLayout.HORIZONTAL);
        snoozeContainer.addView(snRow);
        root.addView(snoozeContainer);

        // Kapatma alani (3 moda gore dinamik olusturulur)
        dismissContainer = new LinearLayout(this);
        dismissContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(dismissContainer);

        // "Indim / Hedefi Kapat" kisayolu
        completeBtn = new Button(this);
        completeBtn.setAllCaps(false);
        completeBtn.setText(R.string.alarm_btn_complete);
        completeBtn.setTextColor(Color.WHITE);
        completeBtn.setTextSize(15);
        completeBtn.setBackground(ThemeHelper.roundedRect(
                Color.parseColor("#166534"), Color.parseColor("#4ADE80"),
                ThemeHelper.dp(this, 1), ThemeHelper.dp(this, 10)));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ThemeHelper.dp(this, 52));
        cp.topMargin = ThemeHelper.dp(this, 12);
        completeBtn.setLayoutParams(cp);
        completeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                performDismiss(true);
            }
        });
        root.addView(completeBtn);

        setContentView(root);
        controller.setListener(playbackListener);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override
    protected void onDestroy() {
        holdHandler.removeCallbacks(holdCompleteTask);
        if (controller != null) {
            controller.setListener(null);
        }
        super.onDestroy();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            Toast.makeText(this, R.string.alarm_back_blocked, Toast.LENGTH_SHORT).show();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void renderAlarm(TrackingSession.QueuedAlarm current,
                             int displayIndex,
                             int totalInWave,
                             boolean headsetStage,
                             boolean vibrateOnly,
                             boolean vibrateEnabled,
                             DismissMode dismissMode,
                             int safetyNetSec,
                             SnoozeMode snoozeMode) {
        isDrill = current.isDrill;
        currentTargetId = current.targetId;

        if (totalInWave > 1) {
            queueBadge.setVisibility(View.VISIBLE);
            queueBadge.setText(getString(R.string.alarm_queue_badge, displayIndex, totalInWave));
        } else {
            queueBadge.setVisibility(View.GONE);
        }

        titleView.setText(current.title != null && !current.title.isEmpty()
                ? current.title
                : getString(R.string.alarm_default_title));
        msgView.setText(current.reason != null ? current.reason : "");

        if (vibrateOnly) {
            stageView.setText(R.string.alarm_vibrate_stage);
        } else if (headsetStage) {
            if (safetyNetSec > 0) {
                stageView.setText(getString(R.string.alarm_headset_stage, safetyNetSec));
            } else {
                stageView.setText(R.string.alarm_headset_stage_no_backup);
            }
        } else if (!vibrateEnabled) {
            stageView.setText(R.string.alarm_speaker_only_stage);
        } else {
            stageView.setText(R.string.alarm_speaker_stage);
        }

        configureSnooze(isDrill, snoozeMode);
        completeBtn.setVisibility(isDrill ? View.GONE : View.VISIBLE);

        buildDismissControls(isDrill ? DismissMode.TAP : dismissMode);
    }

    private void configureSnooze(boolean drill, SnoozeMode snoozeMode) {
        boolean show = !drill && snoozeMode != null && snoozeMode != SnoozeMode.OFF;
        snoozeContainer.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) {
            return;
        }
        snRow.removeAllViews();
        if (snoozeMode == SnoozeMode.ON_APPROACH) {
            Button sb = makeSnoozeButton(getString(R.string.alarm_snooze_approach_action));
            sb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    controller.snoozeCurrent(1);
                }
            });
            snRow.addView(sb, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, ThemeHelper.dp(this, 48)));
            return;
        }
        int[] mins = new int[]{1, 3, 5};
        for (int i = 0; i < mins.length; i++) {
            final int m = mins[i];
            Button sb = makeSnoozeButton(getString(R.string.alarm_snooze_min, m));
            sb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    controller.snoozeCurrent(m);
                }
            });
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                    0, ThemeHelper.dp(this, 48), 1f);
            if (i > 0) {
                bp.setMarginStart(ThemeHelper.dp(this, 8));
            }
            sb.setLayoutParams(bp);
            snRow.addView(sb);
        }
    }

    private Button makeSnoozeButton(String text) {
        Button sb = new Button(this);
        sb.setAllCaps(false);
        sb.setText(text);
        sb.setTextColor(Color.parseColor("#0F172A"));
        sb.setBackground(ThemeHelper.roundedRect(
                Color.WHITE, Color.TRANSPARENT, 0, ThemeHelper.dp(this, 8)));
        return sb;
    }

    private void buildDismissControls(DismissMode mode) {
        dismissContainer.removeAllViews();

        if (mode == DismissMode.SLIDE) {
            TextView hint = new TextView(this);
            hint.setText(R.string.alarm_slide_hint);
            hint.setTextColor(Color.WHITE);
            hint.setTextSize(15);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(0, 0, 0, ThemeHelper.dp(this, 6));
            dismissContainer.addView(hint);

            SeekBar slider = new SeekBar(this);
            slider.setMax(100);
            slider.setProgress(0);
            slider.setMinimumHeight(ThemeHelper.dp(this, 56));
            slider.setBackground(ThemeHelper.roundedRect(
                    Color.parseColor("#991B1B"), Color.parseColor("#F87171"),
                    ThemeHelper.dp(this, 1), ThemeHelper.dp(this, 28)));
            int p = ThemeHelper.dp(this, 8);
            slider.setPadding(p, p, p, p);
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    if (fromUser && progress >= 92) {
                        performDismiss(false);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar sb) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar sb) {
                    if (sb.getProgress() < 92) {
                        sb.setProgress(0);
                    }
                }
            });
            dismissContainer.addView(slider, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, ThemeHelper.dp(this, 60)));

            // TalkBack etkinse erisilebilir alternatif buton da goster
            if (isTalkBackEnabled()) {
                Button a11yBtn = makeDismissButton(getString(R.string.alarm_btn_a11y_dismiss));
                a11yBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        performDismiss(false);
                    }
                });
                LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, ThemeHelper.dp(this, 52));
                ap.topMargin = ThemeHelper.dp(this, 8);
                dismissContainer.addView(a11yBtn, ap);
            }
            return;
        }

        if (mode == DismissMode.LONG_PRESS) {
            Button holdBtn = makeDismissButton(getString(R.string.alarm_btn_hold_dismiss));
            holdBtn.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    int action = event.getAction();
                    if (action == MotionEvent.ACTION_DOWN) {
                        holdingDismiss = true;
                        holdHandler.postDelayed(holdCompleteTask, 2000L);
                        return true;
                    } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        holdingDismiss = false;
                        holdHandler.removeCallbacks(holdCompleteTask);
                        v.performClick();
                        return true;
                    }
                    return false;
                }
            });
            dismissContainer.addView(holdBtn, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, ThemeHelper.dp(this, 64)));
            return;
        }

        Button tapBtn = makeDismissButton(getString(R.string.alarm_btn_dismiss));
        tapBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                performDismiss(false);
            }
        });
        dismissContainer.addView(tapBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ThemeHelper.dp(this, 64)));
    }

    private Button makeDismissButton(String text) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(18);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackground(ThemeHelper.roundedRect(
                Color.parseColor("#B91C1C"), Color.parseColor("#FCA5A5"),
                ThemeHelper.dp(this, 1), ThemeHelper.dp(this, 12)));
        return b;
    }

    private void performDismiss(boolean disableTarget) {
        boolean wasDrill = isDrill;
        long tid = currentTargetId;
        controller.dismissCurrent(disableTarget);
        if (wasDrill) {
            Toast.makeText(this, R.string.alarm_drill_passed_toast, Toast.LENGTH_LONG).show();
        } else if (tid > 0) {
            Intent svc = new Intent(this, LocationTrackingService.class);
            svc.setAction(LocationTrackingService.ACTION_ALARM_DISMISSED);
            svc.putExtra(LocationTrackingService.EXTRA_TARGET_ID, tid);
            svc.putExtra(LocationTrackingService.EXTRA_DISABLE_TARGET, disableTarget);
            try {
                startService(svc);
            } catch (Exception ignored) {
            }
        }
        if (controller.getQueueSize() == 0) {
            finish();
        }
    }

    private boolean isTalkBackEnabled() {
        try {
            AccessibilityManager am = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
            return am != null && am.isEnabled() && am.isTouchExplorationEnabled();
        } catch (Exception ignored) {
            return false;
        }
    }

    private void applyLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= 27) {
            Api27Impl.apply(this);
        } else {
            applyLegacyFlags();
        }
    }

    @SuppressWarnings("deprecation")
    private void applyLegacyFlags() {
        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private static final class Api27Impl {
        static void apply(Activity a) {
            if (Build.VERSION.SDK_INT >= 27) {
                a.setShowWhenLocked(true);
                a.setTurnScreenOn(true);
                a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
        }
    }
}
