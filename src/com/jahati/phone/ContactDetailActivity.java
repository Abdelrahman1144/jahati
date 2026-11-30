package com.jahati.phone;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;
import android.telecom.VideoProfile;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ContactDetailActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private long contactId;
    private String number;
    private String photoUrl;
    private Uri contactUri;
    private boolean starred;
    private final List<String> allNumbers = new ArrayList<>();
    private ImageView starBtn;
    private TextView errLine;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Theme.markStyled(this);
        setContentView(R.layout.activity_contact);
        contactId = getIntent().getLongExtra("contactId", -1);
        number = getIntent().getStringExtra("number");
        if (contactId <= 0) {
            finish();
            return;
        }
        contactUri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId);
        starBtn = findViewById(R.id.btnStar);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnStar).setOnClickListener(v -> toggleStar());
        findViewById(R.id.btnEdit).setOnClickListener(v -> editContact());
        View gBtn = findViewById(R.id.btnGoogle);
        if (gBtn != null) gBtn.setOnClickListener(v -> openInGoogleContacts());
        findViewById(R.id.actCall).setOnClickListener(v -> Chooser.call(this, number));
        findViewById(R.id.actSms).setOnClickListener(v -> Chooser.message(this, number));
        findViewById(R.id.actVideo).setOnClickListener(v -> videoCall());
        findViewById(R.id.actWhats).setOnClickListener(v -> whatsapp());
        View emailBtn = findViewById(R.id.actEmail);
        if (emailBtn != null) emailBtn.setOnClickListener(v -> emailFirst());
        View shareBtn = findViewById(R.id.actShare);
        if (shareBtn != null) shareBtn.setOnClickListener(v -> shareLocation());
        View shield = findViewById(R.id.btnShield);
        if (shield != null) {
            shield.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(this, SetupActivity.class));
                } catch (Throwable t) {
                    Toast.makeText(this, T.of("ما قدرت أفتح الإعدادات"), Toast.LENGTH_SHORT).show();
                }
            });
        }

        try {
            bind();
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أقرأ بيانات الجهة"), Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private void bind() {
        String name = "";
        String photo = null;
        Cursor c = null;
        try {
            c = getContentResolver().query(contactUri, new String[]{
                    ContactsContract.Contacts.DISPLAY_NAME,
                    ContactsContract.Contacts.PHOTO_URI,
                    ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
                    ContactsContract.Contacts.STARRED
            }, null, null, null);
            if (c != null && c.moveToFirst()) {
                name = c.getString(0);
                photo = c.getString(1) != null ? c.getString(1) : c.getString(2);
                starred = c.getInt(3) == 1;
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }

        TextView nameView = findViewById(R.id.name);
        TextView sub = findViewById(R.id.sub);
        nameView.setText(name == null || name.isEmpty() ? number : name);
        sub.setText(starred ? T.of("مفضّل ★") : T.of("جهة اتصال"));
        starBtn.setColorFilter(starred ? 0xFFFFC94D : Ui.text(this));

        ImageView avatar = findViewById(R.id.avatar);
        ImageView avatarBg = findViewById(R.id.avatarBg);
        View avatarBox = findViewById(R.id.avatarBox);
        if (avatarBox != null) avatarBox.setVisibility(View.VISIBLE);
        int px = Ui.dp(this, 24);
        Bitmap circle = null;
        try {
            if (photo != null) circle = Ui.circle(Ui.loadPhoto(this, photo, px * 2), px * 2);
            if (circle == null) circle = Ui.circle(Ui.photoFromContact(this, contactId, px * 2), px * 2);
        } catch (Throwable ignored) {
        }
        photoUrl = photo;
        if (circle != null) {
            avatar.setImageBitmap(circle);
            avatar.setVisibility(View.VISIBLE);
            avatarBg.setVisibility(View.GONE);
            View.OnClickListener open = v -> {
                try {
                    Intent i = new Intent(this, PhotoViewActivity.class);
                    i.putExtra("photo", photoUrl);
                    i.putExtra("contactId", contactId);
                    startActivity(i);
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                } catch (Throwable t) {
                    Toast.makeText(this, T.of("ما قدرت أفتح الصورة"), Toast.LENGTH_SHORT).show();
                }
            };
            avatar.setOnClickListener(open);
            avatarBg.setOnClickListener(open);
            if (avatarBox != null) avatarBox.setOnClickListener(open);
        } else {
            avatarBg.setImageBitmap(Ui.letterAvatar(name, number, Ui.dp(this, 48) * 2));
            if (avatarBox != null) {
                avatarBox.setOnClickListener(v -> {
                    try {
                        Intent i = new Intent(this, PhotoViewActivity.class);
                        i.putExtra("contactId", contactId);
                        i.putExtra("name", nameView.getText().toString());
                        startActivity(i);
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    } catch (Throwable t) {
                        Toast.makeText(this, T.of("ما في صورة"), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }

        ImageView hero = findViewById(R.id.heroPhoto);
        if (hero != null) {
            // A tint on this view tints the photo itself, so every picture came out as
            // one flat slab of colour and the big photo looked gone. The layout no
            // longer carries a tint; clear any leftover one here as well.
            try {
                hero.setImageTintList(null);
                hero.setColorFilter(null);
            } catch (Throwable ignored) {
            }
            // Whole photo visible, never cropped: height follows the image, capped at
            // 60% of the screen so the rest of the page stays reachable.
            int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.6f);
            hero.setMaxHeight(maxH);
            Bitmap big = null;
            try {
                // The stored photo first: openContactPhotoInputStream(preferHighres) is
                // the real image, while PHOTO_THUMBNAIL_URI is only a small thumbnail.
                big = Ui.photoFromContact(this, contactId, 1400);
                if (big == null && photo != null) big = Ui.loadPhoto(this, photo, 1400);
            } catch (Throwable ignored) {
            }
            android.view.ViewGroup.LayoutParams hlp = hero.getLayoutParams();
            if (big != null) {
                // Like Google Contacts: the photo fills the full width of the header, cropped
                // from the centre to a fixed height, so no bars at the sides.
                hero.setAdjustViewBounds(false);
                hero.setScaleType(ImageView.ScaleType.CENTER_CROP);
                hlp.height = (int) (getResources().getDisplayMetrics().widthPixels * 0.95f);
                hero.setLayoutParams(hlp);
                hero.setImageBitmap(big);
            } else {
                // No photo: a short band with the letter circle centred in it, instead
                // of a tall empty block.
                hero.setAdjustViewBounds(false);
                hero.setScaleType(ImageView.ScaleType.CENTER);
                hlp.height = Ui.dp(this, 190);
                hero.setLayoutParams(hlp);
                // scaleType CENTER draws the bitmap at its own pixel size, so the
                // circle is built at exactly 88dp - a 2x bitmap would double it.
                hero.setImageBitmap(Ui.letterAvatar(name, number, Ui.dp(this, 88)));
            }
        }

        final android.widget.ScrollView sv = findViewById(R.id.scroll);
        final android.view.View topBar = findViewById(R.id.topBar);
        if (sv != null && topBar != null) {
            final int solidFrom = Ui.dp(this, 170);
            sv.setOnScrollChangeListener(new android.view.View.OnScrollChangeListener() {
                @Override public void onScrollChange(android.view.View v, int x, int y, int ox, int oy) {
                    boolean solid = y > solidFrom;
                    if (solid != (topBar.getTag() != null)) {
                        topBar.setTag(solid ? "solid" : null);
                        topBar.setBackgroundResource(solid
                                ? R.drawable.bg_topbar_solid : R.drawable.bg_top_scrim);
                    }
                }
            });
        }

        loadNumbers();
        loadAddress();
        loadAppActions();
        loadInstalledApps();
        loadEmails();
        loadSameName(name);
        setupCallHistory();
    }

    private void loadNumbers() {
        LinearLayout card = findViewById(R.id.numbersCard);
        card.removeAllViews();
        List<String[]> rows = new ArrayList<>();
        Cursor c = null;
        try {
            c = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{
                            ContactsContract.CommonDataKinds.Phone.NUMBER,
                            ContactsContract.CommonDataKinds.Phone.TYPE,
                            ContactsContract.CommonDataKinds.Phone.LABEL
                    },
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID + "=?",
                    new String[]{String.valueOf(contactId)}, null);
            if (c != null) {
                while (c.moveToNext()) {
                    String num = c.getString(0);
                    int type = c.getInt(1);
                    String label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(getResources(), type, c.getString(2)).toString();
                    if (num != null && !num.trim().isEmpty()) rows.add(new String[]{num, label});
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }

        if (rows.size() > 25) rows = new ArrayList<>(rows.subList(0, 25));
        if (rows.isEmpty() && number != null) rows.add(new String[]{number, T.of("جوال")});
        if (number == null && !rows.isEmpty()) number = rows.get(0)[0];

        for (String[] r : rows) {
            allNumbers.add(r[0]);
            card.addView(numberRow(r[0], r[1]));
        }
    }

    private View numberRow(final String num, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        text.setLayoutParams(tlp);

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(Ui.dim(this));
        lbl.setTextSize(11);
        text.addView(lbl);

        TextView n = new TextView(this);
        n.setText(num);
        n.setTextColor(Ui.text(this));
        n.setTextSize(16);
        n.setTextDirection(View.TEXT_DIRECTION_LTR);
        text.addView(n);
        row.addView(text);

        row.addView(smallIcon(R.drawable.ic_call, 0xFF2ECC71, v -> callNumber(num)));
        row.addView(smallIcon(R.drawable.ic_msg, 0xFF3B82F6, v -> smsNumber(num)));
        row.addView(smallIcon(R.drawable.ic_whatsapp, 0xFF1E8E4E, v -> whatsappNumber(num)));
        return row;
    }

    private View smallIcon(int res, int color, View.OnClickListener l) {
        ImageView iv = new ImageView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
        lp.setMarginStart(Ui.dp(this, 6));
        iv.setLayoutParams(lp);
        iv.setImageResource(res);
        iv.setColorFilter(color);
        iv.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        iv.setOnClickListener(l);
        return iv;
    }

    private String firstEmail() {
        Cursor c = null;
        try {
            c = getContentResolver().query(ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Email.ADDRESS},
                    ContactsContract.CommonDataKinds.Email.CONTACT_ID + "=?",
                    new String[]{String.valueOf(contactId)}, null);
            if (c != null && c.moveToFirst()) {
                String m = c.getString(0);
                if (m != null && !m.trim().isEmpty()) return m.trim();
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    private void emailFirst() {
        String mail = firstEmail();
        if (mail == null) {
            Toast.makeText(this, T.of("الجهة ملهاش إيميل"), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(mail)));
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما في تطبيق إيميل"), Toast.LENGTH_SHORT).show();
        }
    }

    private String firstAddress() {
        Cursor c = null;
        try {
            c = getContentResolver().query(ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS},
                    ContactsContract.CommonDataKinds.StructuredPostal.CONTACT_ID + "=?",
                    new String[]{String.valueOf(contactId)}, null);
            if (c != null) {
                while (c.moveToNext()) {
                    String a = c.getString(0);
                    if (a != null && !a.trim().isEmpty()) return a.trim();
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    private void openMaps(String query) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query)));
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما في تطبيق خرائط"), Toast.LENGTH_SHORT).show();
        }
    }

    private void shareLocation() {
        String addr = firstAddress();
        String target = addr != null ? addr : (number == null ? null : number);
        if (target == null) {
            Toast.makeText(this, T.of("مفيش عنوان للجهة"), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, target + "\nhttps://maps.google.com/?q=" + Uri.encode(target));
            startActivity(Intent.createChooser(i, T.of("مشاركة الموقع")));
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أشارك الموقع"), Toast.LENGTH_SHORT).show();
        }
    }

    // ---------------- bottom sheets ----------------

    private void copyText(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText(T.of("جهاتي"), text));
            Toast.makeText(this, T.of("اتنسخ"), Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أنسخ"), Toast.LENGTH_SHORT).show();
        }
    }

    private void showSheet(String title, List<String> labels, List<Runnable> actions) {
        try {
            final Dialog d = new Dialog(this);
            LinearLayout root = new LinearLayout(this);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundResource(R.drawable.bg_sheet);
            root.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 18));

            TextView t = new TextView(this);
            t.setText(title);
            t.setTextColor(Ui.dim(this));
            t.setTextSize(12);
            t.setPadding(Ui.dp(this, 20), Ui.dp(this, 4), Ui.dp(this, 20), Ui.dp(this, 10));
            root.addView(t);

            for (int i = 0; i < labels.size(); i++) {
                final Runnable r = actions.get(i);
                TextView row = new TextView(this);
                row.setText(labels.get(i));
                row.setTextColor(Ui.text(this));
                row.setTextSize(15);
                row.setPadding(Ui.dp(this, 20), Ui.dp(this, 14), Ui.dp(this, 20), Ui.dp(this, 14));
                row.setOnClickListener(v -> {
                    try {
                        d.dismiss();
                    } catch (Throwable ignored) {
                    }
                    try {
                        if (r != null) r.run();
                    } catch (Throwable e) {
                        Toast.makeText(this, T.of("ما قدرت أنفّذ: ") + e.getClass().getSimpleName(),
                                Toast.LENGTH_SHORT).show();
                    }
                });
                root.addView(row);
            }

            d.setContentView(root);
            Window w = d.getWindow();
            if (w != null) {
                w.setGravity(Gravity.BOTTOM);
                w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            d.show();
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أفتح القائمة: ") + t.getClass().getSimpleName(), Toast.LENGTH_SHORT).show();
        }
    }

    private boolean installed(String pkg) {
        try {
            return getPackageManager().getLaunchIntentForPackage(pkg) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private void openPkg(String pkg, String fallbackUrl) {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) throw new RuntimeException("not installed");
            startActivity(i);
        } catch (Throwable t) {
            if (fallbackUrl != null) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)));
                    return;
                } catch (Throwable ignored) {
                }
            }
            Toast.makeText(this, T.of("التطبيق مش مثبّت"), Toast.LENGTH_SHORT).show();
        }
    }

    private void emailSheet(final String mail) {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        labels.add(T.of("إرسال إيميل"));
        actions.add(() -> {
            try {
                startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(mail))));
            } catch (Throwable t) {
                Toast.makeText(this, T.of("ما في تطبيق إيميل"), Toast.LENGTH_SHORT).show();
            }
        });

        labels.add(T.of("مكالمة فيديو Google Meet"));
        actions.add(() -> {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://meet.google.com/?authuser=" + Uri.encode(mail)));
                i.setPackage("com.google.android.apps.tachyon");
                startActivity(i);
            } catch (Throwable t) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://meet.google.com/?authuser=" + Uri.encode(mail))));
                } catch (Throwable e) {
                    Toast.makeText(this, T.of("Meet مش مثبّت"), Toast.LENGTH_SHORT).show();
                }
            }
        });

        labels.add(T.of("نسخ الإيميل"));
        actions.add(() -> copyText(mail));

        showSheet(T.of("الإيميل · ") + mail, labels, actions);
    }

    private void locationSheet(final String addr) {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        labels.add(T.of("فتح في الخرائط"));
        actions.add(() -> openMaps(addr));

        labels.add(T.of("نسخ العنوان"));
        actions.add(() -> copyText(addr));

        if (installed("com.ubercab")) {
            labels.add(T.of("أوبر"));
            actions.add(() -> {
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW,
                            Uri.parse("uber://?action=setPickup&dropoff[formatted_address]=" + Uri.encode(addr)));
                    i.setPackage("com.ubercab");
                    startActivity(i);
                } catch (Throwable t) {
                    openMaps(addr);
                }
            });
        }
        if (installed("com.careem.acma")) {
            labels.add(T.of("كريم"));
            actions.add(() -> openPkg("com.careem.acma", null));
        }
        if (installed("sinet.startup.inDriver")) {
            labels.add("inDrive");
            actions.add(() -> openPkg("sinet.startup.inDriver", null));
        }
        if (installed("com.bolt.driver")) {
            labels.add("Bolt");
            actions.add(() -> openPkg("com.bolt.driver", null));
        }

        showSheet(T.of("الموقع · ") + addr, labels, actions);
    }

    private void loadAddress() {
        LinearLayout card = findViewById(R.id.addressCard);
        View title = findViewById(R.id.addressTitle);
        if (card == null || title == null) return;
        card.removeAllViews();
        final String addr = firstAddress();
        if (addr == null) {
            title.setVisibility(View.GONE);
            card.setVisibility(View.GONE);
            return;
        }
        title.setVisibility(View.VISIBLE);
        card.setVisibility(View.VISIBLE);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        text.setLayoutParams(tlp);

        TextView t1 = new TextView(this);
        t1.setText(addr);
        t1.setTextColor(Ui.text(this));
        t1.setTextSize(15);
        text.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText(T.of("العنوان"));
        t2.setTextColor(Ui.dim(this));
        t2.setTextSize(11);
        text.addView(t2);
        row.addView(text);

        row.addView(smallIcon(R.drawable.ic_location, 0xFFF59E0B, v -> locationSheet(addr)));
        row.setOnClickListener(v -> locationSheet(addr));
        card.addView(row);
    }

    /** Connected apps: one row per app, tapping it reveals that app's own actions. */
    private void loadAppActions() {
        LinearLayout card = findViewById(R.id.appsCard);
        View title = findViewById(R.id.appsTitle);
        if (card == null || title == null) return;
        card.removeAllViews();
        int count = 0;
        Cursor c = null;
        java.util.LinkedHashMap<String, List<String[]>> groups = new java.util.LinkedHashMap<>();
        final java.util.HashMap<Long, String> rawAccountTypes = new java.util.HashMap<>();
        Cursor rc = null;
        try {
            rc = getContentResolver().query(ContactsContract.RawContacts.CONTENT_URI,
                    new String[]{ContactsContract.RawContacts._ID, ContactsContract.RawContacts.ACCOUNT_TYPE},
                    ContactsContract.RawContacts.CONTACT_ID + "=?",
                    new String[]{String.valueOf(contactId)}, null);
            if (rc != null) {
                while (rc.moveToNext()) {
                    rawAccountTypes.put(rc.getLong(0), rc.getString(1));
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (rc != null) rc.close();
        }
        try {
            c = getContentResolver().query(ContactsContract.Data.CONTENT_URI,
                    new String[]{
                            ContactsContract.Data._ID,
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.Data.DATA3,
                            ContactsContract.Data.RAW_CONTACT_ID
                    },
                    ContactsContract.Data.CONTACT_ID + "=?",
                    new String[]{String.valueOf(contactId)}, null);
            if (c != null) {
                while (c.moveToNext()) {
                    String mime = c.getString(1);
                    if (mime == null || !mime.startsWith("vnd.android.cursor.item/vnd.")) continue;
                    long dataId = c.getLong(0);
                    String label = c.getString(2);
                    if (label == null || label.trim().isEmpty()) continue;
                    String acct = null;
                    try {
                        acct = rawAccountTypes.get(c.getLong(3));
                    } catch (Throwable ignored) {
                    }
                    String app = appKey((acct != null && !acct.trim().isEmpty()) ? acct.trim() : mime);
                    List<String[]> rows = groups.get(app);
                    if (rows == null) {
                        rows = new ArrayList<>();
                        groups.put(app, rows);
                    }
                    rows.add(new String[]{label.trim(), mime, String.valueOf(dataId)});
                }
            }
        } catch (Throwable t) {
            card.addView(appRow(null, T.of("قراءة تطبيقات الجهة وقفت"), t.getClass().getSimpleName(), null));
            count++;
        } finally {
            if (c != null) c.close();
        }

        String addr = firstAddress();
        String digits = number == null ? "" : number.replaceAll("[^0-9]", "");
        if (digits.startsWith("00")) digits = digits.substring(2);

        if (digits.length() >= 6) {
            String waUrl = "https://wa.me/" + digits;
            List<String[]> wa = groups.get("com.whatsapp");
            if (wa == null) {
                wa = new ArrayList<>();
                groups.put("com.whatsapp", wa);
            }
            wa.add(new String[]{T.of("رسالة واتساب"), waUrl, "0"});
            List<String[]> wab = groups.get("com.whatsapp.w4b");
            if (wab != null) {
                wab.add(new String[]{T.of("رسالة واتساب بزنس"), waUrl, "0"});
            }
            List<String[]> tg = groups.get("org.telegram.messenger");
            if (tg == null) {
                tg = new ArrayList<>();
                groups.put("org.telegram.messenger", tg);
            }
            tg.add(new String[]{T.of("محادثة تلجرام"), "tg://resolve?phone=" + digits, "0"});
        }

        if (addr != null) {
            List<String[]> maps = new ArrayList<>();
            maps.add(new String[]{T.of("فتح الموقع على الخريطة"), "geo:" + Uri.encode(addr), "0"});
            groups.put("maps", maps);
        }

        for (java.util.Map.Entry<String, List<String[]>> e : groups.entrySet()) {
            card.addView(appGroup(e.getKey(), e.getValue()));
            count++;
        }

        if (count == 0) {
            title.setVisibility(View.GONE);
            card.setVisibility(View.GONE);
            return;
        }
        title.setVisibility(View.VISIBLE);
        card.setVisibility(View.VISIBLE);
    }

    /** One canonical key per app, whether it comes from an account type or a mimetype. */
    private String appKey(String raw) {
        String m = raw == null ? "" : raw.toLowerCase();
        if (m.contains("whatsapp")) return m.contains("w4b") ? "com.whatsapp.w4b" : "com.whatsapp";
        if (m.contains("challegram")) return "org.thunderdog.challegram";
        if (m.contains("telegram")) return "org.telegram.messenger";
        if (m.contains("viber")) return "com.viber.voip";
        if (m.contains("skype")) return "com.skype.raider";
        if (m.contains("signal")) return "org.thoughtcrime.securesms";
        if (m.contains("tachyon") || m.contains("meet")) return "com.google.android.apps.tachyon";
        if (m.contains("vnd.")) {
            int i = m.lastIndexOf("vnd.");
            String tail = m.substring(i + 4);
            if (tail.length() > 24) tail = tail.substring(0, 24);
            return tail;
        }
        return m;
    }

    private View appGroup(String app, List<String[]> actions) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));

        ImageView iv = new ImageView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34));
        iv.setLayoutParams(lp);
        int res = app.startsWith("com.whatsapp") ? R.drawable.ic_whatsapp : 0;
        android.graphics.drawable.Drawable real = null;
        try {
            real = getPackageManager().getApplicationIcon(app);
        } catch (Throwable ignored) {
        }
        if (real != null) {
            iv.setImageDrawable(real);
        } else if (res != 0) {
            iv.setImageResource(res);
            iv.setColorFilter("com.whatsapp.w4b".equals(app) ? 0xFF075E54 : 0xFF25D366);
        } else if ("maps".equalsIgnoreCase(app)) {
            iv.setImageResource(R.drawable.ic_location);
            iv.setColorFilter(Ui.dim(this));
        } else {
            // no installed app behind it: the first letter of the name it is shown under
            String nm = appName2(app);
            iv.setImageBitmap(Ui.letterAvatar(nm, nm, Ui.dp(this, 34)));
        }
        head.addView(iv);

        TextView tv = new TextView(this);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(this, 12));
        tv.setLayoutParams(tlp);
        tv.setText(appName2(app));
        tv.setTextColor(Ui.text(this));
        tv.setTextSize(15);
        head.addView(tv);

        final ImageView chev = new ImageView(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20));
        chev.setLayoutParams(clp);
        chev.setImageResource(R.drawable.ic_chevron);
        chev.setColorFilter(Ui.dim(this));
        head.addView(chev);

        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setVisibility(View.GONE);
        for (final String[] a : actions) {
            TextView act = new TextView(this);
            act.setText(a[0]);
            act.setTextColor(Ui.dim(this));
            act.setTextSize(13);
            act.setPadding(Ui.dp(this, 58), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
            act.setOnClickListener(v -> {
                try {
                    Intent i;
                    if (a[2] != null && !"0".equals(a[2])) {
                        Uri u = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, Long.parseLong(a[2]));
                        i = new Intent(Intent.ACTION_VIEW);
                        i.setDataAndType(u, a[1]);
                    } else {
                        i = new Intent(Intent.ACTION_VIEW, Uri.parse(a[1]));
                    }
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Throwable t) {
                    Toast.makeText(this, T.of("ما قدرت أفتح ") + appName2(app) + T.of(" — يمكن مش مثبّت"),
                            Toast.LENGTH_SHORT).show();
                }
            });
            body.addView(act);
        }

        head.setOnClickListener(v -> {
            boolean open = body.getVisibility() != View.VISIBLE;
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            chev.setRotation(open ? 90f : 0f);
        });

        wrap.addView(head);
        wrap.addView(body);
        return wrap;
    }

    private String appName2(String app) {
        String a = app == null ? "" : app.toLowerCase();
        if (a.equals("com.whatsapp")) return T.of("واتساب");
        if (a.equals("com.whatsapp.w4b")) return T.of("واتساب بزنس");
        if (a.equals("org.telegram.messenger")) return T.of("تلجرام");
        if (a.equals("org.thunderdog.challegram")) return "Telegram X";
        if (a.equals("com.viber.voip")) return T.of("فايبر");
        if (a.equals("org.thoughtcrime.securesms")) return "Signal";
        if (a.equals("com.skype.raider")) return T.of("سكايب");
        if (a.contains("tachyon") || a.contains("meet")) return "Google Meet";
        if (a.equals("com.google.android.gm")) return "Gmail";
        if (a.equals("maps")) return T.of("خرائط");
        if (a.contains("whatsapp")) return a.contains("w4b") ? T.of("واتساب بزنس") : T.of("واتساب");
        if (a.contains("telegram")) return T.of("تلجرام");
        return app;
    }

    private int appIcon(String mime) {
        String m = mime == null ? "" : mime.toLowerCase();
        if (m.contains("whatsapp")) return R.drawable.ic_whatsapp;
        return 0;
    }

    private String appName(String mime) {
        String m = mime == null ? "" : mime.toLowerCase();
        if (m.contains("whatsapp")) return "WhatsApp";
        if (m.contains("telegram")) return "Telegram";
        if (m.contains("viber")) return "Viber";
        if (m.contains("skype")) return "Skype";
        if (m.contains("tachyon") || m.contains("meet")) return "Google Meet";
        if (m.contains("signal")) return "Signal";
        int i = m.lastIndexOf("vnd.");
        String tail = i >= 0 ? m.substring(i + 4) : m;
        return tail.length() > 24 ? tail.substring(0, 24) : tail;
    }

    private View appRow(int iconRes, String label, String appName, final Intent intent) {
        Drawable d = null;
        try {
            if (iconRes != 0) d = getDrawable(iconRes);
        } catch (Throwable ignored) {
        }
        return appRow(d, label, appName, intent);
    }

    private View appRow(Drawable icon, String label, String appName, final Intent intent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));

        ImageView iv = new ImageView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36));
        iv.setLayoutParams(lp);
        if (icon != null) {
            iv.setImageDrawable(icon);
        } else {
            iv.setImageBitmap(Ui.letterAvatar(appName, appName, Ui.dp(this, 36)));
        }
        row.addView(iv);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(this, 12));
        text.setLayoutParams(tlp);

        TextView t1 = new TextView(this);
        t1.setText(label);
        t1.setTextColor(Ui.text(this));
        t1.setTextSize(15);
        text.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText(appName);
        t2.setTextColor(Ui.dim(this));
        t2.setTextSize(11);
        text.addView(t2);
        row.addView(text);

        row.setOnClickListener(v -> {
            if (intent == null) return;
            try {
                Intent send = new Intent(intent);
                send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(send);
            } catch (Throwable t) {
                Toast.makeText(this, T.of("ما قدرت أفتح ") + appName + T.of(" — يمكن مش مثبّت"), Toast.LENGTH_SHORT).show();
            }
        });
        return row;
    }



    // ---------------- email ----------------

    private void loadEmails() {
        LinearLayout card = findViewById(R.id.emailsCard);
        View title = findViewById(R.id.emailsTitle);
        if (card == null || title == null) return;
        card.removeAllViews();
        List<String> mails = new ArrayList<>();
        Cursor c = null;
        try {
            c = getContentResolver().query(ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Email.ADDRESS},
                    ContactsContract.CommonDataKinds.Email.CONTACT_ID + "=?",
                    new String[]{String.valueOf(contactId)}, null);
            if (c != null) {
                while (c.moveToNext()) {
                    String m = c.getString(0);
                    if (m != null && !m.trim().isEmpty() && !mails.contains(m)) mails.add(m);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        if (mails.isEmpty()) {
            title.setVisibility(View.GONE);
            card.setVisibility(View.GONE);
            return;
        }
        title.setVisibility(View.VISIBLE);
        card.setVisibility(View.VISIBLE);
        for (final String m : mails) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));

            ImageView iv = new ImageView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34));
            iv.setLayoutParams(lp);
            iv.setImageResource(R.drawable.ic_mail);
            iv.setColorFilter(0xFF3B82F6);
            row.setOnClickListener(v -> emailSheet(m));
            iv.setPadding(Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7));
            row.addView(iv);

            TextView tv = new TextView(this);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMarginStart(Ui.dp(this, 10));
            tv.setLayoutParams(tlp);
            tv.setText(m);
            tv.setTextColor(Ui.text(this));
            tv.setTextSize(15);
            tv.setTextDirection(View.TEXT_DIRECTION_LTR);
            row.addView(tv);

            row.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(m))));
                } catch (Throwable t) {
                    Toast.makeText(this, T.of("ما في تطبيق إيميل"), Toast.LENGTH_SHORT).show();
                }
            });
            card.addView(row);
        }
    }

    // ---------------- contacts with the same name ----------------

    /** The same-name scan walks the whole address book, so it runs off the UI thread. */
    private void loadSameName(final String name) {
        final LinearLayout card = findViewById(R.id.sameCard);
        final View title = findViewById(R.id.sameTitle);
        if (card == null || title == null) return;
        new Thread(() -> {
            List<Duplicates.Entry> found;
            try {
                found = Duplicates.sameName(this, contactId, name);
            } catch (Throwable t) {
                found = new ArrayList<>();
            }
            final List<Duplicates.Entry> others = found;
            runOnUiThread(() -> {
                try {
                    buildSameName(others);
                } catch (Throwable ignored) {
                }
            });
        }).start();
    }

    private void buildSameName(List<Duplicates.Entry> others) {
        LinearLayout card = findViewById(R.id.sameCard);
        View title = findViewById(R.id.sameTitle);
        if (card == null || title == null) return;
        card.removeAllViews();
        if (others.isEmpty()) {
            title.setVisibility(View.GONE);
            card.setVisibility(View.GONE);
            return;
        }
        title.setVisibility(View.VISIBLE);
        card.setVisibility(View.VISIBLE);
        errLine = new TextView(this);
        errLine.setTextColor(0xFFFF6B6B);
        errLine.setTextSize(12);
        errLine.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        errLine.setVisibility(View.GONE);
        card.addView(errLine);
        for (final Duplicates.Entry e : others) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));

            LinearLayout text = new LinearLayout(this);
            text.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            text.setLayoutParams(tlp);

            TextView t1 = new TextView(this);
            t1.setText(e.name == null ? "" : e.name);
            t1.setTextColor(Ui.text(this));
            t1.setTextSize(15);
            text.addView(t1);

            TextView t2 = new TextView(this);
            t2.setText(e.numbersText());
            t2.setTextColor(Ui.dim(this));
            t2.setTextSize(11);
            t2.setTextDirection(View.TEXT_DIRECTION_LTR);
            text.addView(t2);
            row.addView(text);

            TextView mergeBtn = new TextView(this);
            mergeBtn.setText(T.of("دمج"));
            mergeBtn.setTextColor(0xFF22C55E);
            mergeBtn.setTextSize(13);
            mergeBtn.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
            mergeBtn.setOnClickListener(v -> {
                mergeBtn.setEnabled(false);
                mergeBtn.setAlpha(0.5f);
                Busy.show(this, T.of("بيدمج…"));
                new Thread(() -> {
                    boolean ok = false;
                    String why = "";
                    String how = "keep-together";
                    try {
                        List<Long> raws = new ArrayList<>();
                        long mine = Duplicates.rawIdOf(this, contactId);
                        if (mine > 0) raws.add(mine);
                        long theirs = Duplicates.rawIdOf(this, e.contactId);
                        if (theirs > 0) raws.add(theirs);
                        ok = Duplicates.merge(this, raws);
                        if (!ok) {
                            ok = Duplicates.mergeHard(this, contactId, e.contactId);
                            how = "copy+delete";
                        }
                        if (!ok) why = Duplicates.lastError;
                    } catch (Throwable t) {
                        why = t.getClass().getSimpleName()
                                + (t.getMessage() == null ? "" : ": " + t.getMessage());
                    }
                    final boolean done = ok;
                    final String reason = why;
                    final String method = how;
                    runOnUiThread(() -> {
                        Busy.hide();
                        mergeBtn.setEnabled(true);
                        mergeBtn.setAlpha(1f);
                        if (done) {
                            Toast.makeText(this, T.of("تم الدمج (") + method + ")", Toast.LENGTH_SHORT).show();
                            ContactsRepo.invalidate();
                            try {
                                bind();
                            } catch (Throwable t) {
                                finish();
                            }
                        } else {
                            String msg = T.of("ما قدرت أدمج") + (reason.isEmpty() ? "" : ": " + reason);
                            if (errLine != null) {
                                errLine.setText(msg);
                                errLine.setVisibility(View.VISIBLE);
                            }
                            Fail.show(this, T.of("الدمج فشل"), reason);
                        }
                    });
                }).start();
            });
            row.addView(mergeBtn);

            row.setOnClickListener(v -> {
                try {
                    Intent i = new Intent(this, ContactDetailActivity.class);
                    i.putExtra("contactId", e.contactId);
                    i.putExtra("number", e.numbers.isEmpty() ? null : e.numbers.get(0));
                    startActivity(i);
                } catch (Throwable ignored) {
                }
            });
            card.addView(row);
        }
    }

    // ---------------- call history ----------------

    private void setupCallHistory() {
        View allow = findViewById(R.id.btnAllowCalls);
        if (allow != null) allow.setOnClickListener(v -> askCalls());
        if (hasCalls()) {
            loadCallHistory();
        } else {
            showCallsPrompt(true);
        }
    }

    private boolean hasCalls() {
        return Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED;
    }

    private void askCalls() {
        if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{Manifest.permission.READ_CALL_LOG}, 62);
        }
    }

    private void showCallsPrompt(boolean show) {
        View p = findViewById(R.id.callsPerm);
        if (p != null) p.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void loadCallHistory() {
        LinearLayout card = findViewById(R.id.callsCard);
        card.removeAllViews();
        showCallsPrompt(false);

        List<String[]> rows = new ArrayList<>();
        Cursor c = null;
        try {
            long since = System.currentTimeMillis() - 120L * 24L * 60L * 60L * 1000L;
            c = getContentResolver().query(CallLog.Calls.CONTENT_URI,
                    new String[]{
                            CallLog.Calls.NUMBER,
                            CallLog.Calls.TYPE,
                            CallLog.Calls.DATE,
                            CallLog.Calls.DURATION
                    },
                    CallLog.Calls.DATE + ">?",
                    new String[]{String.valueOf(since)},
                    CallLog.Calls.DATE + " DESC");
            if (c != null) {
                while (c.moveToNext() && rows.size() < 5) {
                    String num = c.getString(0);
                    if (!sameNumber(num)) continue;
                    rows.add(new String[]{
                            String.valueOf(c.getInt(1)),
                            String.valueOf(c.getLong(2)),
                            String.valueOf(c.getLong(3))
                    });
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }

        if (rows.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(T.of("مفيش مكالمات مسجّلة"));
            empty.setTextColor(Ui.dim(this));
            empty.setTextSize(13);
            empty.setPadding(Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14));
            card.addView(empty);
            return;
        }
        for (String[] r : rows) {
            card.addView(callRow(Integer.parseInt(r[0]), Long.parseLong(r[1]), Long.parseLong(r[2])));
        }
    }

    private boolean sameNumber(String other) {
        String a = digits(other);
        if (a.length() < 7) return false;
        final String ta = a.length() > 9 ? a.substring(a.length() - 9) : a;
        for (String mine : allNumbers) {
            String b = digits(mine);
            if (b.length() < 7) continue;
            String tb = b.length() > 9 ? b.substring(b.length() - 9) : b;
            if (ta.equals(tb)) return true;
        }
        // A number that is not saved has nothing in allNumbers, so the log looked empty
        // even when it was full of calls to exactly this number.
        String self = digits(number);
        if (self.length() >= 7) {
            String ts = self.length() > 9 ? self.substring(self.length() - 9) : self;
            if (ta.equals(ts)) return true;
        }
        return false;
    }

    private String digits(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch >= '0' && ch <= '9') sb.append(ch);
        }
        String d = sb.toString();
        if (d.startsWith("00")) d = d.substring(2);
        return d;
    }

    private View callRow(int type, long date, long secs) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));

        int color;
        String label;
        int icon = R.drawable.ic_call;
        if (type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE || type == CallLog.Calls.BLOCKED_TYPE) {
            color = 0xFFEF4444;
            label = type == CallLog.Calls.MISSED_TYPE ? T.of("فائتة") : (type == CallLog.Calls.REJECTED_TYPE ? T.of("مرفوضة") : T.of("محظورة"));
            icon = R.drawable.ic_call_missed;
        } else if (type == CallLog.Calls.OUTGOING_TYPE) {
            color = 0xFF22C55E;
            label = T.of("صادرة");
        } else if (type == CallLog.Calls.INCOMING_TYPE) {
            color = 0xFF3B82F6;
            label = T.of("واردة");
        } else {
            color = Ui.dim(this);
            label = T.of("مكالمة");
        }

        ImageView iv = new ImageView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34));
        iv.setLayoutParams(lp);
        iv.setImageResource(icon);
        iv.setColorFilter(color);
        iv.setPadding(Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7));
        row.addView(iv);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(this, 12));
        text.setLayoutParams(tlp);

        TextView t1 = new TextView(this);
        t1.setText(label + " · " + when(date));
        t1.setTextColor(Ui.text(this));
        t1.setTextSize(14);
        text.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText(secs > 0 ? T.of("المدة ") + duration(secs) : (type == CallLog.Calls.MISSED_TYPE ? T.of("لم يتم الرد") : T.of("بدون مدة")));
        t2.setTextColor(Ui.dim(this));
        t2.setTextSize(11);
        text.addView(t2);
        row.addView(text);

        row.setOnClickListener(v -> callNumber(number));
        return row;
    }

    private String when(long ms) {
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(ms);
        SimpleDateFormat f;
        if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) {
            f = new SimpleDateFormat(T.of("'اليوم' HH:mm"), Locale.US);
        } else {
            Calendar y = Calendar.getInstance();
            y.add(Calendar.DAY_OF_YEAR, -1);
            if (y.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                    && y.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) {
                f = new SimpleDateFormat(T.of("'أمس' HH:mm"), Locale.US);
            } else {
                f = new SimpleDateFormat("d/M HH:mm", Locale.US);
            }
        }
        return f.format(new Date(ms));
    }

    private String duration(long secs) {
        long m = secs / 60;
        long s = secs % 60;
        if (m >= 60) return (m / 60) + ":" + String.format(Locale.US, "%02d", m % 60) + ":" + String.format(Locale.US, "%02d", s);
        return m + ":" + String.format(Locale.US, "%02d", s);
    }

    // ---------------- other installed apps ----------------

    private static final String[][] KNOWN_APPS = {
            {"org.telegram.messenger", "تيليجرام", "tg"},
            {"org.telegram.plus", "تيليجرام بلس", "tg"},
            {"com.viber.voip", T.of("فايبر"), "viber"},
            {"org.thoughtcrime.securesms", T.of("سيجنال"), ""},
            {"com.facebook.orca", T.of("ماسنجر"), ""},
            {"com.instagram.android", T.of("إنستجرام"), ""},
            {"jp.naver.line.android", T.of("لاين"), ""},
            {"com.snapchat.android", T.of("سناب شات"), ""},
            {"com.skype.raider", T.of("سكايب"), ""},
            {"com.discord", T.of("ديسكورد"), ""},
            {"com.google.android.apps.messaging", T.of("رسائل جوجل"), ""},
            {"com.microsoft.teams", T.of("تيمز"), ""}
    };

    private void loadInstalledApps() {
        LinearLayout card = findViewById(R.id.appsOtherCard);
        View title = findViewById(R.id.appsOtherTitle);
        if (card == null || title == null) return;
        card.removeAllViews();

        Set<String> already = new HashSet<>();
        try {
            Cursor c = getContentResolver().query(ContactsContract.Data.CONTENT_URI,
                    new String[]{ContactsContract.Data.MIMETYPE},
                    ContactsContract.Data.CONTACT_ID + "=?",
                    new String[]{String.valueOf(contactId)}, null);
            if (c != null) {
                while (c.moveToNext()) {
                    String m = c.getString(0);
                    if (m != null) already.add(m);
                }
                c.close();
            }
        } catch (Throwable ignored) {
        }

        int added = 0;
        // Our own lookup first: it stays inside the app, and it is the only row here that
        // can show anything we actually know about the number.
        Drawable searchIcon = null;
        try {
            searchIcon = getDrawable(R.drawable.ic_search);
            if (searchIcon != null) searchIcon.setTint(Ui.text(this));
        } catch (Throwable ignored) {
        }
        card.addView(installedRow(searchIcon, T.of("ابحث عن الرقم جوه التطبيق"),
                T.of("من غير ما تخرج من جهاتي"), v -> openNumberLookup()));
        added++;
        if (Truecaller.installed(this)) {
            Drawable tcIcon = null;
            try {
                tcIcon = getPackageManager().getApplicationIcon("com.truecaller");
            } catch (Throwable ignored) {
            }
            card.addView(installedRow(tcIcon, T.of("تروكولر"), T.of("بيفتح تطبيق تروكولر"),
                    v -> Truecaller.open(this, number)));
            added++;
        }
        for (String[] app : KNOWN_APPS) {
            String pkg = app[0];
            try {
                if (getPackageManager().getPackageInfo(pkg, 0) == null) continue;
            } catch (Throwable t) {
                continue;
            }
            if (pkg.equals("com.google.android.apps.messaging") && already.size() > 0) {
                // already handled by the SMS action button
            }
            Drawable icon;
            String appName;
            try {
                icon = getPackageManager().getApplicationIcon(pkg);
                appName = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString();
            } catch (Throwable t) {
                continue;
            }
            final String target = app[2];
            final String pkgFinal = pkg;
            final String nameFinal = appName;
            String sub = target.isEmpty() ? T.of("افتح التطبيق") : T.of("افتح المحادثة");
            if (appName == null || appName.trim().isEmpty()) appName = T.of(app[1]);
            card.addView(installedRow(icon, appName, sub, v -> openApp(pkgFinal, nameFinal, target)));
            added++;
            if (added >= 8) break;
        }

        boolean show = added > 0;
        title.setVisibility(show ? View.VISIBLE : View.GONE);
        card.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void openNumberLookup() {
        try {
            Intent i = new Intent(this, NumberLookupActivity.class);
            i.putExtra("number", number);
            startActivity(i);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أفتح البحث"), Toast.LENGTH_SHORT).show();
        }
    }

    private void openApp(String pkg, String name, String scheme) {
        String num = number;
        String d = digits(num);
        try {
            if ("tg".equals(scheme)) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?phone=" + d)));
                return;
            }
            if ("viber".equals(scheme)) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("viber://chat?number=%2B" + d)));
                return;
            }
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                startActivity(launch);
                Toast.makeText(this, T.of("افتح ") + name + T.of(" وابحث عن ") + name, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, T.of("ما قدرت أفتح ") + name, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable t) {
            try {
                Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch != null) startActivity(launch);
            } catch (Throwable ignored) {
                Toast.makeText(this, T.of("ما قدرت أفتح ") + name, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private View installedRow(Drawable icon, String label, String sub, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 11), Ui.dp(this, 12), Ui.dp(this, 11));

        ImageView iv = new ImageView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34));
        iv.setLayoutParams(lp);
        if (icon != null) iv.setImageDrawable(icon);
        row.addView(iv);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(this, 12));
        text.setLayoutParams(tlp);

        TextView t1 = new TextView(this);
        t1.setText(label);
        t1.setTextColor(Ui.text(this));
        t1.setTextSize(15);
        text.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText(sub);
        t2.setTextColor(Ui.dim(this));
        t2.setTextSize(11);
        text.addView(t2);
        row.addView(text);

        row.setOnClickListener(l);
        return row;
    }

    private void toggleStar() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_CONTACTS}, 61);
            return;
        }
        try {
            ContentValues v = new ContentValues();
            v.put(ContactsContract.Contacts.STARRED, starred ? 0 : 1);
            getContentResolver().update(contactUri, v, null, null);
            starred = !starred;
            starBtn.setColorFilter(starred ? 0xFFFFC94D : Ui.text(this));
            ((TextView) findViewById(R.id.sub)).setText(starred ? T.of("مفضّل ★") : T.of("جهة اتصال"));
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أحفظ التفضيل"), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == 61 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) toggleStar();
        if (code == 62) {
            if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) {
                loadCallHistory();
            } else {
                showCallsPrompt(true);
                Toast.makeText(this, T.of("من غير السماح مش هقدر أعرض سجل المكالمات"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void editContact() {
        try {
            Intent i = new Intent(this, EditContactActivity.class);
            i.putExtra("contactId", contactId);
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أفتح شاشة التعديل"), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // A display setting changed while this screen was in the background: rebuild it
        // so the new font size and colour actually show here.
        if (Theme.stale(this)) {
            recreate();
            return;
        }
        Theme.markStyled(this);
        if (contactId <= 0) return;
        try {
            allNumbers.clear();
            bind();
        } catch (Throwable ignored) {
        }
    }

    private void call() { callNumber(number); }
    private void sms() { smsNumber(number); }
    private void videoCall() { videoCallNumber(number); }
    private void whatsapp() { whatsappNumber(number); }

    private void callNumber(String num) {
        if (num == null) return;
        Sims.call(this, num, null);
    }

    private void videoCallNumber(String num) {
        if (num == null) return;
        try {
            Intent i = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(num)));
            if (Build.VERSION.SDK_INT >= 26) {
                i.putExtra(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL);
            }
            startActivity(i);
        } catch (Throwable t) {
            callNumber(num);
        }
    }

    private void smsNumber(String num) {
        if (num == null) return;
        try {
            startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num))));
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما في تطبيق رسائل"), Toast.LENGTH_SHORT).show();
        }
    }

    private void whatsappNumber(String num) {
        if (num == null) return;
        String digits = num.replaceAll("[^0-9]", "");
        if (digits.startsWith("00")) digits = digits.substring(2);
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + digits));
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, T.of("واتساب مش مثبّت"), Toast.LENGTH_SHORT).show();
        }
    }

    /** Opens this same person in the Google Contacts app, or in the phone's own contacts. */
    private void openInGoogleContacts() {
        Uri target = contactUri;
        try {
            Uri lookup = ContactsContract.Contacts.getLookupUri(getContentResolver(), contactUri);
            if (lookup != null) target = lookup;
        } catch (Throwable ignored) {
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, target);
            i.setPackage("com.google.android.contacts");
            startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, target));
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أفتح تطبيق جهات الاتصال"), Toast.LENGTH_SHORT).show();
        }
    }
}
