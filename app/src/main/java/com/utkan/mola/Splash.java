package com.utkan.mola;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Kullanıcının seçtiği karşılama fotoğrafı (uygulamanın kendi klasöründe saklanır). */
public final class Splash {
    private Splash() {}

    private static File file(Context c) {
        return new File(c.getApplicationContext().getFilesDir(), "karsilama.jpg");
    }

    public static boolean save(Context c, Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / sample > 2400) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                bmp = BitmapFactory.decodeStream(in, null, o2);
            }
            if (bmp == null) return false;
            try (FileOutputStream out = new FileOutputStream(file(c))) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, out);
            }
            bmp.recycle();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void clear(Context c) {
        //noinspection ResultOfMethodCallIgnored
        file(c).delete();
    }

    /** Sayfanın kullanacağı adres; fotoğraf yoksa boş. */
    public static String url(Context c) {
        File f = file(c);
        return f.exists() ? "file://" + f.getAbsolutePath() + "?v=" + f.lastModified() : "";
    }
}
