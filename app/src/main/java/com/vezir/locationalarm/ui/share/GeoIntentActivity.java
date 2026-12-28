package com.vezir.locationalarm.ui.share;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.domain.calc.CoordinateParser;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.ui.editor.AlarmEditorActivity;

/**
 * Harici harita uygulamalarindan geo: URI veya duz metin paylasimini allowlist ile dogrulayip
 * kullanici onayi icin AlarmEditorActivity'ye yonlendirir.
 */
public final class GeoIntentActivity extends Activity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleCompat.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handleIntent(getIntent());
        finish();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
        finish();
    }

    private void handleIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        String raw = null;
        String action = intent.getAction();
        if (Intent.ACTION_VIEW.equals(action)) {
            Uri data = intent.getData();
            if (data != null) {
                String scheme = data.getScheme();
                if ("geo".equalsIgnoreCase(scheme)) {
                    raw = data.toString();
                }
            }
        } else if (Intent.ACTION_SEND.equals(action)) {
            CharSequence shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (shared != null) {
                raw = shared.toString();
            }
        }

        CoordinateParser.ParsedCoord parsed = CoordinateParser.parse(raw);
        if (parsed == null) {
            Toast.makeText(this, R.string.editor_geo_unsupported, Toast.LENGTH_LONG).show();
            return;
        }

        Intent edit = new Intent(this, AlarmEditorActivity.class);
        edit.putExtra(AlarmEditorActivity.EXTRA_INIT_LAT, parsed.lat);
        edit.putExtra(AlarmEditorActivity.EXTRA_INIT_LON, parsed.lon);
        edit.putExtra(AlarmEditorActivity.EXTRA_INIT_LABEL, parsed.label);
        edit.putExtra(AlarmEditorActivity.EXTRA_FROM_SHARE, true);
        startActivity(edit);
    }
}
