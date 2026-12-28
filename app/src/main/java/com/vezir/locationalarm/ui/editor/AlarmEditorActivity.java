package com.vezir.locationalarm.ui.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.data.local.AlarmRepositoryImpl;
import com.vezir.locationalarm.data.local.AppPrefs;
import com.vezir.locationalarm.data.local.RingtoneStore;
import com.vezir.locationalarm.data.map.AddressSearchClient;
import com.vezir.locationalarm.domain.calc.CoordinateParser;
import com.vezir.locationalarm.domain.model.AlarmNotificationType;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.domain.model.AudioPolicy;
import com.vezir.locationalarm.domain.model.DismissMode;
import com.vezir.locationalarm.domain.model.LocationPoint;
import com.vezir.locationalarm.domain.model.PreAlertConfig;
import com.vezir.locationalarm.domain.model.PreAlertStyle;
import com.vezir.locationalarm.domain.model.RearmPolicy;
import com.vezir.locationalarm.domain.model.TriggerMetric;
import com.vezir.locationalarm.domain.model.TriggerMode;
import com.vezir.locationalarm.domain.model.TunnelSafetyConfig;
import com.vezir.locationalarm.domain.repository.LocationSource;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.platform.location.AdaptiveLocationEngine;
import com.vezir.locationalarm.platform.service.LocationTrackingService;
import com.vezir.locationalarm.platform.widget.BaseLocationWidgetProvider;
import com.vezir.locationalarm.ui.common.FormatHelper;
import com.vezir.locationalarm.ui.common.ThemeHelper;
import com.vezir.locationalarm.ui.common.UiInsetsHelper;
import com.vezir.locationalarm.ui.map.NativeTileMapView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

/**
 * Hedef ekleme / duzenleme ekrani (Faz 3: mevcut konum + koordinat/link yapistirma + tum C3 kurallari).
 * Faz 4'te ust kisma NativeTileMapView ve adres arama eklenecektir.
 */
public final class AlarmEditorActivity extends Activity {

    public static final String EXTRA_TARGET_ID = "edit_target_id";
    public static final String EXTRA_INIT_LAT = "init_lat";
    public static final String EXTRA_INIT_LON = "init_lon";
    public static final String EXTRA_INIT_LABEL = "init_label";
    public static final String EXTRA_FROM_SHARE = "from_share";

    private static final int REQ_PICK_AUDIO = 2001;
    private static final long MAX_AUDIO_BYTES = 15L * 1024L * 1024L;

    private AlarmRepositoryImpl repo;
    private AppPrefs prefs;
    private ThemeHelper.Palette pal;
    private AdaptiveLocationEngine locationEngine;
    private AddressSearchClient searchClient;
    private NativeTileMapView mapView;
    private EditText searchInput;

    private AlarmTarget target;
    private boolean hasValidCoord;
    private boolean advancedExpanded;

    private EditText nameInput;
    private EditText noteInput;
    private EditText coordsInput;
    private TextView parsedCoordLabel;
    private Spinner modeSpinner;
    private LinearLayout metricBox;
    private Spinner metricSpinner;
    private TextView radiusLabel;
    private SeekBar radiusSeek;
    private LinearLayout etaBox;
    private TextView etaLabel;
    private SeekBar etaSeek;

    private Button advancedToggle;
    private LinearLayout advancedSection;
    private LinearLayout preAlertBox;
    private CheckBox preAlertCheck;
    private TextView preDistLabel;
    private SeekBar preDistSeek;
    private Spinner preStyleSpinner;
    private CheckBox tunnelSignalCheck;
    private TextView tunnelMinLabel;
    private SeekBar tunnelMinSeek;
    private LinearLayout audioOutputBox;
    private Spinner audioSpinner;
    private Spinner notifTypeSpinner;
    private LinearLayout audioDetailBox;
    private LinearLayout headsetSafetyBox;
    private CheckBox headsetSafetyCheck;
    private TextView headsetSafetyLabel;
    private SeekBar headsetSafetySeek;
    private CheckBox fadeInCheck;
    private TextView fadeInLabel;
    private SeekBar fadeInSeek;
    private Spinner dismissSpinner;
    private Spinner rearmSpinner;
    private TextView ringtoneLabel;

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
        pal = ThemeHelper.getPalette(this);
        locationEngine = new AdaptiveLocationEngine(this);
        searchClient = new AddressSearchClient(this);
        RingtoneStore.cleanupOrphans(this, repo.getAllTargets());

        long editId = getIntent().getLongExtra(EXTRA_TARGET_ID, -1L);
        if (editId > 0) {
            target = repo.getTargetById(editId);
        }
        if (target == null) {
            target = new AlarmTarget();
            setTitle(R.string.editor_new_title);
        } else {
            hasValidCoord = CoordinateParser.isValid(target.lat, target.lon);
            setTitle(R.string.editor_edit_title);
        }

        if (getIntent().hasExtra(EXTRA_INIT_LAT) && getIntent().hasExtra(EXTRA_INIT_LON)) {
            target.lat = getIntent().getDoubleExtra(EXTRA_INIT_LAT, 0.0);
            target.lon = getIntent().getDoubleExtra(EXTRA_INIT_LON, 0.0);
            hasValidCoord = CoordinateParser.isValid(target.lat, target.lon);
            String initLabel = getIntent().getStringExtra(EXTRA_INIT_LABEL);
            if (initLabel != null && !initLabel.isEmpty() && target.name.isEmpty()) {
                target.name = initLabel;
            }
            if (getIntent().getBooleanExtra(EXTRA_FROM_SHARE, false)) {
                Toast.makeText(this, R.string.editor_geo_imported, Toast.LENGTH_LONG).show();
            }
        }

        buildUi();
        populateFromTarget();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(pal.pageBg);
        UiInsetsHelper.applySystemBarAndImeInsets(scroll);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeHelper.dp(this, 16);
        root.setPadding(pad, pad, pad, ThemeHelper.dp(this, 24));
        scroll.addView(root);

        // Saf Native OpenStreetMap Harita + Butonla Adres Arama Karti
        LinearLayout mapCard = makeCard(root);
        FrameLayout mapFrame = new FrameLayout(this);
        mapView = new NativeTileMapView(this);
        mapView.setContentDescription(getString(R.string.map_content_desc));
        mapView.setOnMapTapListener(new NativeTileMapView.OnMapTapListener() {
            @Override
            public void onMapTap(double lat, double lon) {
                applyCoordinate(lat, lon, false, null);
            }
        });
        mapFrame.addView(mapView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Sag ust: + / - / mevcut konum butonlari
        LinearLayout zoomCol = new LinearLayout(this);
        zoomCol.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams zcLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        int zm = ThemeHelper.dp(this, 8);
        zcLp.setMargins(zm, zm, zm, zm);
        zoomCol.setLayoutParams(zcLp);

        Button zoomInBtn = makeMapOverlayButton("+", getString(R.string.map_zoom_in_desc));
        zoomInBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mapView.zoomIn();
            }
        });
        zoomCol.addView(zoomInBtn);

        Button zoomOutBtn = makeMapOverlayButton("−", getString(R.string.map_zoom_out_desc));
        LinearLayout.LayoutParams zoLp = new LinearLayout.LayoutParams(
                ThemeHelper.dp(this, 48), ThemeHelper.dp(this, 48));
        zoLp.topMargin = ThemeHelper.dp(this, 6);
        zoomOutBtn.setLayoutParams(zoLp);
        zoomOutBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mapView.zoomOut();
            }
        });
        zoomCol.addView(zoomOutBtn);

        Button locBtn = makeMapOverlayButton("◎", getString(R.string.map_center_user_desc));
        LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(
                ThemeHelper.dp(this, 48), ThemeHelper.dp(this, 48));
        lbLp.topMargin = ThemeHelper.dp(this, 6);
        locBtn.setLayoutParams(lbLp);
        locBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                fetchCurrentLocation();
            }
        });
        zoomCol.addView(locBtn);
        mapFrame.addView(zoomCol);

        // Sol alt: zorunlu ve tiklanabilir OSM telif etiketi
        TextView osmAttr = new TextView(this);
        osmAttr.setText(R.string.map_attribution);
        osmAttr.setTextColor(Color.parseColor("#0F172A"));
        osmAttr.setTextSize(10);
        int ap = ThemeHelper.dp(this, 5);
        osmAttr.setPadding(ap, ap / 2, ap, ap / 2);
        osmAttr.setBackgroundColor(Color.argb(200, 255, 255, 255));
        FrameLayout.LayoutParams attrLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.START);
        attrLp.setMargins(ThemeHelper.dp(this, 6), 0, 0, ThemeHelper.dp(this, 6));
        osmAttr.setLayoutParams(attrLp);
        osmAttr.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(mapView.getCopyrightUrl())));
                } catch (Exception ignored) {
                }
            }
        });
        mapFrame.addView(osmAttr);

        mapCard.addView(mapFrame, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ThemeHelper.dp(this, 260)));

        TextView mapHint = new TextView(this);
        mapHint.setText(R.string.map_tap_hint);
        mapHint.setTextColor(pal.textSecondary);
        mapHint.setTextSize(11);
        mapHint.setPadding(0, ThemeHelper.dp(this, 6), 0, ThemeHelper.dp(this, 8));
        mapCard.addView(mapHint);

        // Butonla adres arama (autocomplete YOK - Nominatim politikasina uygun)
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchInput = new EditText(this);
        searchInput.setHint(R.string.map_search_hint);
        searchInput.setSingleLine(true);
        ThemeHelper.styleInput(searchInput, pal);
        searchRow.addView(searchInput, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button searchBtn = new Button(this);
        searchBtn.setText(R.string.map_search_btn);
        ThemeHelper.stylePrimaryButton(searchBtn, pal);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, ThemeHelper.dp(this, 48));
        sbLp.setMarginStart(ThemeHelper.dp(this, 8));
        searchBtn.setLayoutParams(sbLp);
        searchBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                performAddressSearch();
            }
        });
        searchRow.addView(searchBtn);
        mapCard.addView(searchRow);

        // Temel bilgiler karti
        LinearLayout basicCard = makeCard(root);
        nameInput = new EditText(this);
        nameInput.setHint(R.string.editor_name_hint);
        ThemeHelper.styleInput(nameInput, pal);
        basicCard.addView(nameInput, matchWrap(0, 10));

        noteInput = new EditText(this);
        noteInput.setHint(R.string.editor_note_hint);
        ThemeHelper.styleInput(noteInput, pal);
        basicCard.addView(noteInput, matchWrap(0, 12));

        basicCard.addView(makeLabel(getString(R.string.editor_coords_label)));
        LinearLayout coordRow = new LinearLayout(this);
        coordRow.setOrientation(LinearLayout.HORIZONTAL);
        coordsInput = new EditText(this);
        coordsInput.setHint(R.string.editor_coords_hint);
        ThemeHelper.styleInput(coordsInput, pal);
        coordRow.addView(coordsInput, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button parseBtn = new Button(this);
        parseBtn.setText(R.string.editor_btn_parse_coords);
        ThemeHelper.styleButton(parseBtn, pal);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, ThemeHelper.dp(this, 48));
        pbLp.setMarginStart(ThemeHelper.dp(this, 8));
        parseBtn.setLayoutParams(pbLp);
        parseBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                parseCoordsInput();
            }
        });
        coordRow.addView(parseBtn);
        basicCard.addView(coordRow, matchWrap(4, 8));

        Button currentLocBtn = new Button(this);
        currentLocBtn.setText(R.string.editor_btn_use_current);
        ThemeHelper.styleButton(currentLocBtn, pal);
        currentLocBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                fetchCurrentLocation();
            }
        });
        basicCard.addView(currentLocBtn, matchWrap(0, 6));

        parsedCoordLabel = new TextView(this);
        parsedCoordLabel.setTextColor(pal.textAccent);
        parsedCoordLabel.setTextSize(12);
        basicCard.addView(parsedCoordLabel);

        // Tetikleme karti
        LinearLayout triggerCard = makeCard(root);
        triggerCard.addView(makeSectionTitle(getString(R.string.editor_section_trigger)));

        triggerCard.addView(makeLabel(getString(R.string.editor_trigger_mode)));
        modeSpinner = new Spinner(this);
        modeSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.mode_enter),
                getString(R.string.mode_exit)), pal));
        triggerCard.addView(modeSpinner, matchWrap(2, 10));

        metricBox = new LinearLayout(this);
        metricBox.setOrientation(LinearLayout.VERTICAL);
        metricBox.addView(makeLabel(getString(R.string.editor_trigger_metric)));
        metricSpinner = new Spinner(this);
        metricSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.metric_radius),
                getString(R.string.metric_eta),
                getString(R.string.metric_hybrid)), pal));
        metricBox.addView(metricSpinner, matchWrap(2, 10));
        triggerCard.addView(metricBox);

        radiusLabel = makeLabel("");
        triggerCard.addView(radiusLabel);
        radiusSeek = new SeekBar(this);
        radiusSeek.setMax(19); // 100m .. 2000m (100m adim)
        radiusSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int r = AlarmTarget.MIN_RADIUS_M + progress * AlarmTarget.RADIUS_STEP_M;
                radiusLabel.setText(getString(R.string.editor_radius_label,
                        FormatHelper.formatDistance(AlarmEditorActivity.this, r, prefs.getUnitSystem())));
                updatePreAlertLabel();
                if (mapView != null) {
                    mapView.setRadiusMeters(r);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        triggerCard.addView(radiusSeek, matchWrap(0, 10));

        etaBox = new LinearLayout(this);
        etaBox.setOrientation(LinearLayout.VERTICAL);
        etaLabel = makeLabel("");
        etaBox.addView(etaLabel);
        etaSeek = new SeekBar(this);
        etaSeek.setMax(14); // 1 .. 15 dk
        etaSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                etaLabel.setText(getString(R.string.editor_eta_label, progress + 1));
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        etaBox.addView(etaSeek);
        TextView etaHint = new TextView(this);
        etaHint.setText(R.string.editor_eta_hint);
        etaHint.setTextColor(pal.textSecondary);
        etaHint.setTextSize(11);
        etaBox.addView(etaHint);
        triggerCard.addView(etaBox, matchWrap(0, 6));

        metricSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                updateModeVisibility();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
        modeSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                updateModeVisibility();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });

        // Katlanabilir Gelismis C3 secenekleri
        advancedToggle = new Button(this);
        advancedToggle.setText(R.string.editor_advanced_toggle_closed);
        ThemeHelper.styleButton(advancedToggle, pal);
        advancedToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                advancedExpanded = !advancedExpanded;
                advancedSection.setVisibility(advancedExpanded ? View.VISIBLE : View.GONE);
                advancedToggle.setText(advancedExpanded
                        ? R.string.editor_advanced_toggle_open
                        : R.string.editor_advanced_toggle_closed);
            }
        });
        root.addView(advancedToggle, matchWrap(4, 8));

        advancedSection = makeCard(root);
        advancedSection.setVisibility(View.GONE);
        buildAdvancedSection(advancedSection);

        // Kaydet / Iptal satiri
        LinearLayout saveRow = new LinearLayout(this);
        saveRow.setOrientation(LinearLayout.HORIZONTAL);
        Button cancelBtn = new Button(this);
        cancelBtn.setText(R.string.btn_cancel);
        ThemeHelper.styleButton(cancelBtn, pal);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        saveRow.addView(cancelBtn, new LinearLayout.LayoutParams(0, ThemeHelper.dp(this, 50), 1f));

        Button saveBtn = new Button(this);
        saveBtn.setText(R.string.btn_save);
        ThemeHelper.stylePrimaryButton(saveBtn, pal);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, ThemeHelper.dp(this, 50), 1.6f);
        spLp.setMarginStart(ThemeHelper.dp(this, 10));
        saveBtn.setLayoutParams(spLp);
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveTarget();
            }
        });
        saveRow.addView(saveBtn);
        root.addView(saveRow, matchWrap(12, 16));

        setContentView(scroll);
    }

    private void buildAdvancedSection(LinearLayout c) {
        // On uyari (yalnizca giris/varis modunda aktif)
        preAlertBox = new LinearLayout(this);
        preAlertBox.setOrientation(LinearLayout.VERTICAL);
        preAlertCheck = new CheckBox(this);
        preAlertCheck.setText(R.string.editor_pre_alert_enable);
        ThemeHelper.styleCheckBox(preAlertCheck, pal);
        preAlertCheck.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                updateModeVisibility();
            }
        });
        preAlertBox.addView(preAlertCheck);

        preDistLabel = makeLabel("");
        preAlertBox.addView(preDistLabel);
        preDistSeek = new SeekBar(this);
        preDistSeek.setMax(19); // X = 100m .. 2000m (100m adim)
        preDistSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                updatePreAlertLabel();
                if (mapView != null && preAlertCheck != null) {
                    int x = PreAlertConfig.MIN_EXTRA_M + progress * PreAlertConfig.EXTRA_STEP_M;
                    boolean show = modeSpinner.getSelectedItemPosition() == 0 && preAlertCheck.isChecked();
                    mapView.setPreAlert(show, x);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        preAlertBox.addView(preDistSeek, matchWrap(0, 6));

        preAlertBox.addView(makeLabel(getString(R.string.editor_pre_alert_style)));
        preStyleSpinner = new Spinner(this);
        preStyleSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.pre_alert_gentle_vibrate),
                getString(R.string.pre_alert_short_sound),
                getString(R.string.pre_alert_silent)), pal));
        preAlertBox.addView(preStyleSpinner, matchWrap(2, 12));
        c.addView(preAlertBox);

        // Tunel / Sinyal kaybi
        tunnelSignalCheck = new CheckBox(this);
        tunnelSignalCheck.setText(R.string.editor_tunnel_signal_enable);
        ThemeHelper.styleCheckBox(tunnelSignalCheck, pal);
        c.addView(tunnelSignalCheck);

        tunnelMinLabel = makeLabel("");
        c.addView(tunnelMinLabel);
        tunnelMinSeek = new SeekBar(this);
        tunnelMinSeek.setMax(9); // 1 .. 10 dk
        tunnelMinSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                tunnelMinLabel.setText(getString(R.string.editor_tunnel_signal_min, progress + 1));
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        tunnelSignalCheck.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                setTunnelDetailVisible(isChecked);
            }
        });
        c.addView(tunnelMinSeek, matchWrap(0, 12));

        // Bildirim turu (alarm dahil): Sadece ses / Sadece titresim / Ses + titresim
        c.addView(makeLabel(getString(R.string.editor_notification_type)));
        notifTypeSpinner = new Spinner(this);
        notifTypeSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.editor_use_global_default),
                getString(R.string.notif_type_sound_vibrate),
                getString(R.string.notif_type_sound_only),
                getString(R.string.notif_type_vibrate_only)), pal));
        c.addView(notifTypeSpinner, matchWrap(2, 8));

        // Ses cikisi (0 = Genel varsayilan; Sadece titresim seciliyse gizlenir)
        audioOutputBox = new LinearLayout(this);
        audioOutputBox.setOrientation(LinearLayout.VERTICAL);
        audioOutputBox.addView(makeLabel(getString(R.string.editor_audio_output)));
        audioSpinner = new Spinner(this);
        audioSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.editor_use_global_default),
                getString(R.string.audio_speaker_only_label),
                getString(R.string.audio_headset_first)), pal));
        audioOutputBox.addView(audioSpinner, matchWrap(2, 8));
        c.addView(audioOutputBox);

        audioDetailBox = new LinearLayout(this);
        audioDetailBox.setOrientation(LinearLayout.VERTICAL);

        headsetSafetyBox = new LinearLayout(this);
        headsetSafetyBox.setOrientation(LinearLayout.VERTICAL);
        headsetSafetyCheck = new CheckBox(this);
        headsetSafetyCheck.setText(R.string.editor_headset_safety);
        ThemeHelper.styleCheckBox(headsetSafetyCheck, pal);
        headsetSafetyBox.addView(headsetSafetyCheck);

        headsetSafetyLabel = makeLabel("");
        headsetSafetyBox.addView(headsetSafetyLabel);
        headsetSafetySeek = new SeekBar(this);
        headsetSafetySeek.setMax(50); // 10 .. 60 sn
        headsetSafetySeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                headsetSafetyLabel.setText(getString(R.string.editor_headset_safety_sec, progress + 10));
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        headsetSafetyBox.addView(headsetSafetySeek, matchWrap(0, 8));
        audioDetailBox.addView(headsetSafetyBox);

        fadeInCheck = new CheckBox(this);
        fadeInCheck.setText(R.string.editor_fade_in);
        ThemeHelper.styleCheckBox(fadeInCheck, pal);
        audioDetailBox.addView(fadeInCheck);

        fadeInLabel = makeLabel("");
        audioDetailBox.addView(fadeInLabel);
        fadeInSeek = new SeekBar(this);
        fadeInSeek.setMax(55); // 5 .. 60 sn
        fadeInSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                fadeInLabel.setText(getString(R.string.editor_fade_in_sec, progress + 5));
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        audioDetailBox.addView(fadeInSeek, matchWrap(0, 10));

        c.addView(audioDetailBox, matchWrap(0, 4));
        android.widget.AdapterView.OnItemSelectedListener audioVisListener =
                new android.widget.AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                        updateAudioVisibility();
                    }

                    @Override
                    public void onNothingSelected(android.widget.AdapterView<?> parent) {
                    }
                };
        notifTypeSpinner.setOnItemSelectedListener(audioVisListener);
        audioSpinner.setOnItemSelectedListener(audioVisListener);

        c.addView(makeLabel(getString(R.string.editor_dismiss_mode)));
        dismissSpinner = new Spinner(this);
        dismissSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.editor_use_global_default),
                getString(R.string.dismiss_tap),
                getString(R.string.dismiss_long_press),
                getString(R.string.dismiss_slide)), pal));
        c.addView(dismissSpinner, matchWrap(2, 10));

        c.addView(makeLabel(getString(R.string.editor_rearm_policy)));
        rearmSpinner = new Spinner(this);
        rearmSpinner.setAdapter(ThemeHelper.makeSpinnerAdapter(this, Arrays.asList(
                getString(R.string.editor_use_global_default),
                getString(R.string.rearm_reusable),
                getString(R.string.rearm_one_shot)), pal));
        c.addView(rearmSpinner, matchWrap(2, 12));

        // Ozel zil sesi
        c.addView(makeLabel(getString(R.string.editor_custom_ringtone)));
        ringtoneLabel = new TextView(this);
        ringtoneLabel.setTextColor(pal.textSecondary);
        ringtoneLabel.setTextSize(12);
        c.addView(ringtoneLabel, matchWrap(2, 6));

        LinearLayout rtRow = new LinearLayout(this);
        rtRow.setOrientation(LinearLayout.HORIZONTAL);
        Button pickAudio = new Button(this);
        pickAudio.setText(R.string.editor_ringtone_pick);
        ThemeHelper.styleButton(pickAudio, pal);
        pickAudio.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("audio/*");
                try {
                    startActivityForResult(i, REQ_PICK_AUDIO);
                } catch (Exception ignored) {
                }
            }
        });
        rtRow.addView(pickAudio, new LinearLayout.LayoutParams(0, ThemeHelper.dp(this, 48), 1f));

        Button resetAudio = new Button(this);
        resetAudio.setText(R.string.editor_ringtone_reset);
        ThemeHelper.styleButton(resetAudio, pal);
        LinearLayout.LayoutParams raLp = new LinearLayout.LayoutParams(0, ThemeHelper.dp(this, 48), 1f);
        raLp.setMarginStart(ThemeHelper.dp(this, 8));
        resetAudio.setLayoutParams(raLp);
        resetAudio.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String oldPath = target.customRingtonePath;
                target.customRingtonePath = null;
                RingtoneStore.deleteOwned(AlarmEditorActivity.this, oldPath);
                updateRingtoneLabel();
            }
        });
        rtRow.addView(resetAudio);
        c.addView(rtRow);
    }

    private void populateFromTarget() {
        nameInput.setText(target.name);
        noteInput.setText(target.note);
        if (hasValidCoord) {
            String fmt = FormatHelper.formatCoords(this, target.lat, target.lon);
            coordsInput.setText(fmt);
            parsedCoordLabel.setText(getString(R.string.editor_coords_parsed, fmt));
            mapView.setTarget(target.lat, target.lon, true);
        } else {
            LocationPoint last = locationEngine.getLastKnownForUiOnly();
            if (last != null && last.isValidCoordinate()) {
                mapView.setUserLocation(last.lat, last.lon, last.accuracyM);
                mapView.centerOn(last.lat, last.lon, 14);
            }
        }
        mapView.setRadiusMeters(AlarmTarget.clampRadius(target.radiusM));
        PreAlertConfig initPre = target.preAlert != null ? target.preAlert : PreAlertConfig.defaultConfig();
        mapView.setPreAlert(initPre.enabled, initPre.extraDistanceM);

        modeSpinner.setSelection(target.triggerMode == TriggerMode.EXIT ? 1 : 0);
        metricSpinner.setSelection(target.triggerMetric == TriggerMetric.ETA ? 1
                : (target.triggerMetric == TriggerMetric.HYBRID ? 2 : 0));

        int radius = AlarmTarget.clampRadius(target.radiusM);
        int rProg = Math.max(0, Math.min(19, (radius - AlarmTarget.MIN_RADIUS_M) / AlarmTarget.RADIUS_STEP_M));
        radiusSeek.setProgress(rProg);
        radiusLabel.setText(getString(R.string.editor_radius_label,
                FormatHelper.formatDistance(this,
                        AlarmTarget.MIN_RADIUS_M + rProg * AlarmTarget.RADIUS_STEP_M, prefs.getUnitSystem())));

        int etaMin = Math.max(1, Math.min(15, target.etaTargetSec / 60));
        etaSeek.setProgress(etaMin - 1);
        etaLabel.setText(getString(R.string.editor_eta_label, etaMin));

        PreAlertConfig pre = target.preAlert != null ? target.preAlert : PreAlertConfig.defaultConfig();
        preAlertCheck.setChecked(pre.enabled);
        int preProg = Math.max(0, Math.min(19,
                (pre.extraDistanceM - PreAlertConfig.MIN_EXTRA_M) / PreAlertConfig.EXTRA_STEP_M));
        preDistSeek.setProgress(preProg);
        updatePreAlertLabel();
        preStyleSpinner.setSelection(pre.style == PreAlertStyle.SHORT_SOUND ? 1
                : (pre.style == PreAlertStyle.SILENT_NOTIFICATION ? 2 : 0));

        TunnelSafetyConfig tun = target.tunnelSafety != null ? target.tunnelSafety : TunnelSafetyConfig.defaultConfig();
        tunnelSignalCheck.setChecked(tun.signalLossEnabled);
        setTunnelDetailVisible(tun.signalLossEnabled);
        int tMin = Math.max(1, Math.min(10, tun.signalLossSec / 60));
        tunnelMinSeek.setProgress(tMin - 1);
        tunnelMinLabel.setText(getString(R.string.editor_tunnel_signal_min, tMin));

        notifTypeSpinner.setSelection(target.notificationType == null ? 0
                : (target.notificationType == AlarmNotificationType.SOUND_AND_VIBRATE ? 1
                : (target.notificationType == AlarmNotificationType.SOUND_ONLY ? 2 : 3)));
        audioSpinner.setSelection(target.audioPolicy == null ? 0
                : (target.audioPolicy == AudioPolicy.HEADSET_FIRST ? 2 : 1));
        headsetSafetyCheck.setChecked(prefs.resolveHeadsetSafetyEnabled(target));
        int hsSec = Math.max(10, Math.min(60, prefs.resolveHeadsetSafetySec(target)));
        headsetSafetySeek.setProgress(hsSec - 10);
        headsetSafetyLabel.setText(getString(R.string.editor_headset_safety_sec, hsSec));
        fadeInCheck.setChecked(prefs.resolveFadeInEnabled(target));
        int fadeSec = AlarmTarget.clampFadeInSec(prefs.resolveFadeInSec(target));
        fadeInSeek.setProgress(fadeSec - 5);
        fadeInLabel.setText(getString(R.string.editor_fade_in_sec, fadeSec));

        updateModeVisibility();
        updateAudioVisibility();

        dismissSpinner.setSelection(target.dismissMode == null ? 0
                : (target.dismissMode == DismissMode.TAP ? 1
                : (target.dismissMode == DismissMode.LONG_PRESS ? 2 : 3)));
        rearmSpinner.setSelection(target.rearmPolicy == null ? 0
                : (target.rearmPolicy == RearmPolicy.REUSABLE ? 1 : 2));
        updateRingtoneLabel();
    }

    private void updatePreAlertLabel() {
        if (preDistLabel == null || preDistSeek == null || radiusSeek == null) {
            return;
        }
        int r = AlarmTarget.MIN_RADIUS_M + radiusSeek.getProgress() * AlarmTarget.RADIUS_STEP_M;
        int x = PreAlertConfig.MIN_EXTRA_M + preDistSeek.getProgress() * PreAlertConfig.EXTRA_STEP_M;
        preDistLabel.setText(getString(R.string.editor_pre_alert_distance,
                FormatHelper.formatDistance(this, x, prefs.getUnitSystem()),
                FormatHelper.formatDistance(this, r + x, prefs.getUnitSystem())));
    }

    private void updateModeVisibility() {
        boolean isEnter = modeSpinner == null || modeSpinner.getSelectedItemPosition() == 0;
        if (metricBox != null) {
            metricBox.setVisibility(isEnter ? View.VISIBLE : View.GONE);
        }
        if (etaBox != null && metricSpinner != null) {
            etaBox.setVisibility(isEnter && metricSpinner.getSelectedItemPosition() != 0
                    ? View.VISIBLE : View.GONE);
        }
        if (preAlertBox != null) {
            preAlertBox.setVisibility(isEnter ? View.VISIBLE : View.GONE);
        }
        if (mapView != null && preAlertCheck != null && preDistSeek != null) {
            int x = PreAlertConfig.MIN_EXTRA_M + preDistSeek.getProgress() * PreAlertConfig.EXTRA_STEP_M;
            mapView.setPreAlert(isEnter && preAlertCheck.isChecked(), x);
        }
    }

    private void updateAudioVisibility() {
        boolean vibrateOnly = notifTypeSpinner != null && notifTypeSpinner.getSelectedItemPosition() == 3;
        if (audioOutputBox != null) {
            audioOutputBox.setVisibility(vibrateOnly ? View.GONE : View.VISIBLE);
        }
        int ap = audioSpinner != null ? audioSpinner.getSelectedItemPosition() : 0;
        if (audioDetailBox != null) {
            audioDetailBox.setVisibility(!vibrateOnly && ap != 0 ? View.VISIBLE : View.GONE);
        }
        if (headsetSafetyBox != null) {
            headsetSafetyBox.setVisibility(!vibrateOnly && ap == 2 ? View.VISIBLE : View.GONE);
        }
    }

    private void setTunnelDetailVisible(boolean visible) {
        int vis = visible ? View.VISIBLE : View.GONE;
        if (tunnelMinLabel != null) {
            tunnelMinLabel.setVisibility(vis);
        }
        if (tunnelMinSeek != null) {
            tunnelMinSeek.setVisibility(vis);
        }
    }

    private void updateRingtoneLabel() {
        ringtoneLabel.setText(target.customRingtonePath != null && !target.customRingtonePath.isEmpty()
                ? R.string.editor_ringtone_custom
                : R.string.editor_ringtone_default);
    }

    private void parseCoordsInput() {
        String raw = coordsInput.getText().toString();
        CoordinateParser.ParsedCoord p = CoordinateParser.parse(raw);
        if (p == null) {
            Toast.makeText(this, R.string.editor_coords_invalid, Toast.LENGTH_SHORT).show();
            return;
        }
        target.lat = p.lat;
        target.lon = p.lon;
        hasValidCoord = true;
        applyCoordinate(p.lat, p.lon, true, p.label);
    }

    private void applyCoordinate(double lat, double lon, boolean recenter, String label) {
        target.lat = lat;
        target.lon = lon;
        hasValidCoord = true;
        String fmt = FormatHelper.formatCoords(this, lat, lon);
        coordsInput.setText(fmt);
        parsedCoordLabel.setText(getString(R.string.editor_coords_parsed, fmt));
        if (mapView != null) {
            mapView.setTarget(lat, lon, recenter);
        }
        if (label != null && !label.isEmpty() && nameInput.getText().toString().trim().isEmpty()) {
            nameInput.setText(label);
        }
    }

    private void performAddressSearch() {
        String q = searchInput.getText().toString().trim();
        if (q.length() < 2) {
            return;
        }
        Toast.makeText(this, R.string.map_searching, Toast.LENGTH_SHORT).show();
        searchClient.search(q, new AddressSearchClient.Callback() {
            @Override
            public void onResults(final List<AddressSearchClient.SearchResult> results) {
                if (results == null || results.isEmpty()) {
                    Toast.makeText(AlarmEditorActivity.this, R.string.map_search_empty, Toast.LENGTH_SHORT).show();
                    return;
                }
                CharSequence[] labels = new CharSequence[results.size()];
                for (int i = 0; i < results.size(); i++) {
                    labels[i] = results.get(i).displayName;
                }
                new AlertDialog.Builder(AlarmEditorActivity.this)
                        .setTitle(R.string.map_search_pick_title)
                        .setItems(labels, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                AddressSearchClient.SearchResult sel = results.get(which);
                                String shortLabel = sel.displayName.contains(",")
                                        ? sel.displayName.substring(0, sel.displayName.indexOf(',')).trim()
                                        : sel.displayName;
                                applyCoordinate(sel.lat, sel.lon, true, shortLabel);
                                mapView.centerOn(sel.lat, sel.lon, 15);
                            }
                        })
                        .setNegativeButton(R.string.btn_cancel, null)
                        .show();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(AlarmEditorActivity.this, R.string.map_search_failed, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private Button makeMapOverlayButton(String symbol, String desc) {
        Button b = new Button(this);
        b.setText(symbol);
        b.setTextSize(18);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(Color.parseColor("#0F172A"));
        b.setContentDescription(desc);
        b.setAllCaps(false);
        b.setBackground(ThemeHelper.roundedRect(
                Color.argb(230, 255, 255, 255), Color.parseColor("#94A3B8"),
                ThemeHelper.dp(this, 1), ThemeHelper.dp(this, 10)));
        b.setLayoutParams(new LinearLayout.LayoutParams(
                ThemeHelper.dp(this, 48), ThemeHelper.dp(this, 48)));
        return b;
    }

    @Override
    protected void onDestroy() {
        if (searchClient != null) {
            searchClient.shutdown();
        }
        super.onDestroy();
    }

    private void fetchCurrentLocation() {
        if (!AdaptiveLocationEngine.hasAnyLocationPermission(this)) {
            Toast.makeText(this, R.string.editor_current_loc_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        parsedCoordLabel.setText(R.string.editor_current_loc_fetching);
        locationEngine.requestSingleProbe(new LocationSource.Listener() {
            @Override
            public void onLocationUpdate(final LocationPoint point) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (point != null && point.isValidCoordinate()) {
                            mapView.setUserLocation(point.lat, point.lon, point.accuracyM);
                            applyCoordinate(point.lat, point.lon, true, null);
                            mapView.centerOn(point.lat, point.lon, 15);
                        } else {
                            parsedCoordLabel.setText(R.string.editor_current_loc_failed);
                        }
                    }
                });
            }

            @Override
            public void onProviderStateChanged(boolean enabled) {
            }

            @Override
            public void onGnssStatusChanged(int visibleSatellites, int usedSatellites) {
            }
        });
    }

    private void saveTarget() {
        String name = nameInput.getText().toString().trim();
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.editor_name_required, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!hasValidCoord) {
            parseCoordsInput();
        }
        if (!hasValidCoord || !CoordinateParser.isValid(target.lat, target.lon)) {
            Toast.makeText(this, R.string.editor_coords_required, Toast.LENGTH_SHORT).show();
            return;
        }

        target.name = name;
        target.note = noteInput.getText().toString().trim();
        target.triggerMode = modeSpinner.getSelectedItemPosition() == 1 ? TriggerMode.EXIT : TriggerMode.ENTER;
        int mp = metricSpinner.getSelectedItemPosition();
        target.triggerMetric = target.triggerMode == TriggerMode.EXIT
                ? TriggerMetric.RADIUS
                : (mp == 1 ? TriggerMetric.ETA : (mp == 2 ? TriggerMetric.HYBRID : TriggerMetric.RADIUS));
        target.radiusM = AlarmTarget.clampRadius(
                AlarmTarget.MIN_RADIUS_M + radiusSeek.getProgress() * AlarmTarget.RADIUS_STEP_M);
        target.etaTargetSec = (etaSeek.getProgress() + 1) * 60;

        PreAlertStyle style = preStyleSpinner.getSelectedItemPosition() == 1 ? PreAlertStyle.SHORT_SOUND
                : (preStyleSpinner.getSelectedItemPosition() == 2 ? PreAlertStyle.SILENT_NOTIFICATION
                : PreAlertStyle.GENTLE_VIBRATE);
        target.preAlert = new PreAlertConfig(
                target.triggerMode == TriggerMode.ENTER && preAlertCheck.isChecked(),
                PreAlertConfig.MIN_EXTRA_M + preDistSeek.getProgress() * PreAlertConfig.EXTRA_STEP_M,
                style);

        target.tunnelSafety = new TunnelSafetyConfig(
                tunnelSignalCheck.isChecked(),
                (tunnelMinSeek.getProgress() + 1) * 60);

        int np = notifTypeSpinner.getSelectedItemPosition();
        target.notificationType = np == 0 ? null
                : (np == 1 ? AlarmNotificationType.SOUND_AND_VIBRATE
                : (np == 2 ? AlarmNotificationType.SOUND_ONLY : AlarmNotificationType.VIBRATE_ONLY));

        int ap = audioSpinner.getSelectedItemPosition();
        if (np == 3 || ap == 0) {
            // Sadece titresim veya global varsayilan seciliyken hedef bazli ses override'lari temizlenir.
            target.audioPolicy = null;
            target.headsetSafetyNetEnabled = null;
            target.headsetSafetyNetSec = null;
            target.fadeInEnabled = null;
            target.fadeInSec = null;
        } else {
            target.audioPolicy = ap == 2 ? AudioPolicy.HEADSET_FIRST : AudioPolicy.SPEAKER_AND_VIBRATE;
            target.headsetSafetyNetEnabled = ap == 2 ? Boolean.valueOf(headsetSafetyCheck.isChecked()) : null;
            target.headsetSafetyNetSec = ap == 2 ? Integer.valueOf(headsetSafetySeek.getProgress() + 10) : null;
            target.fadeInEnabled = Boolean.valueOf(fadeInCheck.isChecked());
            target.fadeInSec = Integer.valueOf(
                    AlarmTarget.clampFadeInSec(fadeInSeek.getProgress() + 5));
        }

        int dp = dismissSpinner.getSelectedItemPosition();
        target.dismissMode = dp == 0 ? null
                : (dp == 1 ? DismissMode.TAP : (dp == 2 ? DismissMode.LONG_PRESS : DismissMode.SLIDE));

        int rp = rearmSpinner.getSelectedItemPosition();
        target.rearmPolicy = rp == 0 ? null : (rp == 1 ? RearmPolicy.REUSABLE : RearmPolicy.ONE_SHOT);

        target.normalize();
        repo.saveTarget(target);
        RingtoneStore.cleanupOrphans(this, repo.getAllTargets());
        LocationTrackingService.refreshTargets(this);
        BaseLocationWidgetProvider.updateAllWidgets(this);
        Toast.makeText(this, R.string.editor_saved, Toast.LENGTH_SHORT).show();
        finish();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_AUDIO && resultCode == RESULT_OK && data != null && data.getData() != null) {
            copyAudioToInternal(data.getData());
        }
    }

    private void copyAudioToInternal(Uri uri) {
        InputStream in = null;
        FileOutputStream out = null;
        File dest = null;
        try {
            File dir = RingtoneStore.dir(this);
            if (!dir.exists()) {
                dir.mkdirs();
            }
            dest = new File(dir, "custom_" + System.currentTimeMillis() + ".audio");
            in = getContentResolver().openInputStream(uri);
            if (in == null) {
                throw new IllegalStateException("null stream");
            }
            out = new FileOutputStream(dest);
            byte[] buf = new byte[8192];
            long total = 0L;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_AUDIO_BYTES) {
                    throw new IllegalStateException("file too large");
                }
                out.write(buf, 0, n);
            }
            out.flush();
            String oldPath = target.customRingtonePath;
            target.customRingtonePath = dest.getAbsolutePath();
            if (oldPath != null && !oldPath.equals(target.customRingtonePath)) {
                RingtoneStore.deleteOwned(this, oldPath);
            }
            updateRingtoneLabel();
        } catch (Exception e) {
            if (dest != null && dest.exists()) {
                RingtoneStore.deleteOwned(this, dest.getAbsolutePath());
            }
            Toast.makeText(this, R.string.editor_ringtone_copy_failed, Toast.LENGTH_LONG).show();
        } finally {
            try {
                if (in != null) in.close();
            } catch (Exception ignored) {
            }
            try {
                if (out != null) out.close();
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
        tv.setPadding(0, 0, 0, ThemeHelper.dp(this, 8));
        return tv;
    }

    private TextView makeLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(pal.textSecondary);
        tv.setTextSize(13);
        return tv;
    }

    private LinearLayout.LayoutParams matchWrap(int topDp, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = ThemeHelper.dp(this, topDp);
        lp.bottomMargin = ThemeHelper.dp(this, bottomDp);
        return lp;
    }
}
