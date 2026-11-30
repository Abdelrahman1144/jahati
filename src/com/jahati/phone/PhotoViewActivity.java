package com.jahati.phone;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;

public class PhotoViewActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private String photoUri;
    private long contactId = -1;
    private Bitmap bitmap;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_photo);
        photoUri = getIntent().getStringExtra("photo");
        contactId = getIntent().getLongExtra("contactId", -1);
        ZoomableImageView img = findViewById(R.id.img);
        bitmap = load();
        if (bitmap != null) {
            img.setImageBitmap(bitmap);
        } else {
            Toast.makeText(this, T.of("الصورة لسه ما نزلتش على الجهاز"), Toast.LENGTH_LONG).show();
        }
        findViewById(R.id.btnClose).setOnClickListener(v -> finish());
        findViewById(R.id.btnSave).setOnClickListener(v -> save());
    }

    private Bitmap load() {
        Bitmap fromUri = loadUri();
        if (fromUri != null) return fromUri;
        try {
            return Ui.photoFromContact(this, contactId, 2000);
        } catch (Throwable t) {
            return null;
        }
    }

    private Bitmap loadUri() {
        try {
            if (photoUri == null) return null;
            InputStream in = getContentResolver().openInputStream(Uri.parse(photoUri));
            if (in == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, o);
            in.close();
            int sample = 1;
            while (o.outWidth / (sample * 2) > 1400) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            in = getContentResolver().openInputStream(Uri.parse(photoUri));
            Bitmap b = BitmapFactory.decodeStream(in, null, o2);
            if (in != null) in.close();
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private void save() {
        if (Build.VERSION.SDK_INT < 29
                && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 81);
            return;
        }
        Bitmap bmp = bitmap != null ? bitmap : load();
        if (bmp == null) {
            Toast.makeText(this, T.of("ما في صورة"), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            ContentValues v = new ContentValues();
            String name = "jahati_" + System.currentTimeMillis() + ".jpg";
            v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= 29) {
                v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Jahati");
                v.put(MediaStore.Images.Media.IS_PENDING, 1);
            }
            Uri out = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (out == null) throw new Exception("no uri");
            OutputStream os = getContentResolver().openOutputStream(out);
            bmp.compress(Bitmap.CompressFormat.JPEG, 95, os);
            if (os != null) os.close();
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues done = new ContentValues();
                done.put(MediaStore.Images.Media.IS_PENDING, 0);
                getContentResolver().update(out, done, null, null);
            }
            Toast.makeText(this, T.of("انحفظت الصورة بالمعرض"), Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أحفظ الصورة"), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == 81) {
            if (r.length > 0 && r[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                save();
            } else {
                Toast.makeText(this, T.of("من غير السماح مش هقدر أحفظ الصورة"), Toast.LENGTH_SHORT).show();
            }
        }
    }
}
