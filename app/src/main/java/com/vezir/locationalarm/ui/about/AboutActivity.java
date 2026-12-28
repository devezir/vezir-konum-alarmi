package com.vezir.locationalarm.ui.about;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.vezir.locationalarm.BuildConfig;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.data.map.MapTileSource;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.ui.common.ThemeHelper;
import com.vezir.locationalarm.ui.common.UiInsetsHelper;

/**
 * Uygulama surumu, durust gizlilik ozeti, OSM ODbL telif bilgisi ve baglantilar.
 */
public final class AboutActivity extends Activity {

    private static final String REPO_URL = "https://github.com/devezir/vezir-konum-alarmi";
    private static final String privacyPolicyUrl = "https://github.com/devezir/vezir-konum-alarmi/blob/main/PRIVACY_POLICY.md";

    private ThemeHelper.Palette pal;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleCompat.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applyActivityTheme(this);
        super.onCreate(savedInstanceState);

        pal = ThemeHelper.getPalette(this);
        setTitle(R.string.title_about);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(pal.pageBg);
        UiInsetsHelper.applySystemBarAndImeInsets(scroll);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeHelper.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        // Baslik karti
        LinearLayout headerCard = makeCard(root);
        TextView appTitle = new TextView(this);
        appTitle.setText(R.string.app_name);
        appTitle.setTextColor(pal.textAccent);
        appTitle.setTextSize(22);
        appTitle.setTypeface(null, Typeface.BOLD);
        headerCard.addView(appTitle);

        TextView ver = new TextView(this);
        ver.setText(getString(R.string.about_version_format, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE));
        ver.setTextColor(pal.textSecondary);
        ver.setTextSize(13);
        ver.setPadding(0, ThemeHelper.dp(this, 4), 0, ThemeHelper.dp(this, 8));
        headerCard.addView(ver);

        TextView tag = new TextView(this);
        tag.setText(R.string.about_tagline);
        tag.setTextColor(pal.textPrimary);
        tag.setTextSize(14);
        headerCard.addView(tag);

        // Gizlilik karti (durust beyan)
        LinearLayout privCard = makeCard(root);
        privCard.addView(makeSectionTitle(getString(R.string.about_privacy_header)));
        TextView privText = new TextView(this);
        privText.setText(R.string.about_privacy_body);
        privText.setTextColor(pal.textSecondary);
        privText.setTextSize(13);
        privCard.addView(privText);

        Button privBtn = new Button(this);
        privBtn.setText(R.string.about_btn_privacy_policy);
        privBtn.setMinimumHeight(ThemeHelper.dp(this, 48));
        ThemeHelper.styleButton(privBtn, pal);
        privBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUrl(privacyPolicyUrl);
            }
        });
        privCard.addView(privBtn, matchWrap(10, 0));

        // Harita telifi (OSM ODbL)
        LinearLayout osmCard = makeCard(root);
        osmCard.addView(makeSectionTitle(getString(R.string.about_osm_header)));
        TextView osmText = new TextView(this);
        osmText.setText(R.string.about_osm_body);
        osmText.setTextColor(pal.textSecondary);
        osmText.setTextSize(13);
        osmCard.addView(osmText);

        Button osmBtn = new Button(this);
        osmBtn.setText(R.string.about_btn_osm_copyright);
        osmBtn.setMinimumHeight(ThemeHelper.dp(this, 48));
        ThemeHelper.styleButton(osmBtn, pal);
        osmBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUrl(MapTileSource.COPYRIGHT_URL);
            }
        });
        osmCard.addView(osmBtn, matchWrap(10, 0));

        // Proje baglantisi
        LinearLayout linksCard = makeCard(root);
        linksCard.addView(makeSectionTitle(getString(R.string.about_links_header)));
        Button repoBtn = new Button(this);
        repoBtn.setText(R.string.about_btn_github);
        repoBtn.setMinimumHeight(ThemeHelper.dp(this, 48));
        ThemeHelper.stylePrimaryButton(repoBtn, pal);
        repoBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUrl(REPO_URL);
            }
        });
        linksCard.addView(repoBtn, matchWrap(4, 0));

        setContentView(scroll);
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(i);
        } catch (Exception ignored) {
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

    private LinearLayout.LayoutParams matchWrap(int topDp, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = ThemeHelper.dp(this, topDp);
        lp.bottomMargin = ThemeHelper.dp(this, bottomDp);
        return lp;
    }
}
