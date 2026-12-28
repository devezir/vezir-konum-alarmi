package com.vezir.locationalarm.data.local;

import android.content.Context;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ozel alarm sesi dosyalarinin tek yonetim noktasi.
 * Yalnizca uygulamanin kendi files/ringtones klasorundeki dosyalara dokunur.
 */
public final class RingtoneStore {

    public static final String DIR_NAME = "ringtones";

    private RingtoneStore() {
    }

    public static File dir(Context context) {
        return new File(context.getApplicationContext().getFilesDir(), DIR_NAME);
    }

    /** Hedef silinince / ses degistirilince yalnizca bize ait eski dosyayi siler. */
    public static void deleteOwned(Context context, String path) {
        if (context == null || path == null || path.trim().isEmpty()) {
            return;
        }
        try {
            File dir = dir(context).getCanonicalFile();
            File f = new File(path).getCanonicalFile();
            File parent = f.getParentFile();
            if (parent != null && (parent.equals(dir) || isUnder(f, dir))) {
                if (f.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean isUnder(File file, File dir) {
        try {
            String fp = file.getCanonicalPath();
            String dp = dir.getCanonicalPath();
            return fp.startsWith(dp + File.separator);
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Açılışta hiçbir hedefin referans vermediği yetim ses dosyalarini temizler. */
    public static void cleanupOrphans(Context context, List<AlarmTarget> targets) {
        if (context == null) {
            return;
        }
        Set<String> referenced = new HashSet<String>();
        if (targets != null) {
            for (int i = 0; i < targets.size(); i++) {
                String p = targets.get(i).customRingtonePath;
                if (p != null && !p.isEmpty()) {
                    try {
                        referenced.add(new File(p).getCanonicalPath());
                    } catch (Exception ignored) {
                        referenced.add(p);
                    }
                }
            }
        }
        File[] files = dir(context).listFiles();
        if (files == null) {
            return;
        }
        for (int i = 0; i < files.length; i++) {
            try {
                if (files[i].isFile() && !referenced.contains(files[i].getCanonicalPath())) {
                    //noinspection ResultOfMethodCallIgnored
                    files[i].delete();
                }
            } catch (Exception ignored) {
            }
        }
    }
}
