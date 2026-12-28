package com.example.rgbkeyboard;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import java.io.*;

/** The photo behind the keys: a reduced copy kept in the app's own storage. */
final class Background {
    static File file(Context c) { return new File(c.getFilesDir(), "background.jpg"); }

    static boolean save(Context c, Uri uri) {
        return save(c, uri, file(c), Bitmap.CompressFormat.JPEG);
    }

    /** PNG keeps the transparent parts of a picture. */
    static boolean save(Context c, Uri uri, File target, Bitmap.CompressFormat format) {
        try {
            Bitmap b;
            if (Build.VERSION.SDK_INT >= 28) {            // also applies the photo's rotation
                b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), uri),
                        (decoder, info, source) -> {
                            int longest = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                            decoder.setTargetSampleSize(Math.max(1, longest / 1400));
                            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        });
            } else {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(in, null, o);
                }
                o.inSampleSize = Math.max(1, Math.max(o.outWidth, o.outHeight) / 1400);
                o.inJustDecodeBounds = false;
                try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                    b = BitmapFactory.decodeStream(in, null, o);
                }
            }
            if (b == null) return false;
            try (OutputStream out = new FileOutputStream(target)) {
                return b.compress(format, 90, out);
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
