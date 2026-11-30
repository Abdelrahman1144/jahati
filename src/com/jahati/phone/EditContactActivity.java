package com.jahati.phone;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Contact editor: the full field set (names, several phones and emails with types,
 * company, address, birthday, website, notes, relation) plus a full, uncropped photo.
 */
public class EditContactActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private static final int PICK_PHOTO = 71;
    private static final int PERM_WRITE = 72;

    /** One editable data row (a phone, an email, an address, ...). */
    private static class Row {
        String mime;
        long dataId;
        int typeValue;
        int namePart;          // 1 prefix, 2 middle, 3 suffix, 0 not a name part
        EditText value;
        EditText value2;
        TextView typeChip;
        LinearLayout view;
    }

    private long contactId;
    private long rawId = -1;
    private String curType;
    private String curName;
    private String photoUri;

    private EditText givenInput;
    private EditText familyInput;
    private LinearLayout fieldsBox;
    private ImageView avatar;
    private ImageView avatarBg;
    private TextView accountValue;
    private Accounts.Item account;
    private byte[] newPhoto;

    private final List<Row> rows = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_edit);
        contactId = getIntent().getLongExtra("contactId", -1);
        givenInput = findViewById(R.id.givenInput);
        familyInput = findViewById(R.id.familyInput);
        fieldsBox = findViewById(R.id.fieldsBox);
        avatar = findViewById(R.id.avatar);
        avatarBg = findViewById(R.id.avatarBg);
        accountValue = findViewById(R.id.accountValue);

        TextView title = findViewById(R.id.editTitle);
        if (contactId <= 0) title.setText(T.of("جهة جديدة"));

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSave).setOnClickListener(v -> save());
        findViewById(R.id.photoWrap).setOnClickListener(v -> pickPhoto());
        findViewById(R.id.accountRow).setOnClickListener(v -> pickAccount());
        findViewById(R.id.btnChangeAccount).setOnClickListener(v -> pickAccount());
        findViewById(R.id.btnAddField).setOnClickListener(v -> addFieldMenu());

        account = Accounts.chosen(this);
        accountValue.setText(account == null ? "" : account.label);

        try {
            if (contactId > 0) load();
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أقرأ بيانات الجهة"), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        String prefill = getIntent().getStringExtra("number");
        if (rows.isEmpty() && prefill != null && !prefill.trim().isEmpty()) {
            addRow(ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, -1, prefill.trim(), T.of("رقم التليفون"), 0);
        }
        if (rows.isEmpty()) addRow(ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, -1, "", T.of("رقم التليفون"), 0);
        showPhoto(photoUri);
    }

    // ---------------- loading ----------------

    private void load() {
        Uri contactUri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId);
        Cursor c = null;
        try {
            c = getContentResolver().query(contactUri, new String[]{
                    ContactsContract.Contacts.PHOTO_URI
            }, null, null, null);
            if (c != null && c.moveToFirst()) photoUri = c.getString(0);
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }

        Cursor r = null;
        try {
            r = getContentResolver().query(ContactsContract.RawContacts.CONTENT_URI,
                    new String[]{
                            ContactsContract.RawContacts._ID,
                            ContactsContract.RawContacts.ACCOUNT_TYPE,
                            ContactsContract.RawContacts.ACCOUNT_NAME
                    },
                    ContactsContract.RawContacts.CONTACT_ID + "=?",
                    new String[]{String.valueOf(contactId)}, null);
            if (r != null) {
                while (r.moveToNext()) {
                    long id = r.getLong(0);
                    String t = r.getString(1);
                    if (rawId < 0 || t == null) {
                        rawId = id;
                        curType = t;
                        curName = r.getString(2);
                    }
                    if (t == null) break;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (r != null) r.close();
        }

        Cursor d = null;
        try {
            d = getContentResolver().query(ContactsContract.Data.CONTENT_URI,
                    new String[]{
                            ContactsContract.Data._ID,
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.Data.DATA1,
                            ContactsContract.Data.DATA2,
                            ContactsContract.Data.DATA4,
                            ContactsContract.Data.DATA7
                    },
                    ContactsContract.Data.RAW_CONTACT_ID + "=?",
                    new String[]{String.valueOf(rawId)}, null);
            if (d != null) {
                while (d.moveToNext()) {
                    long dataId = d.getLong(0);
                    String mime = d.getString(1);
                    String v1 = d.getString(2);
                    int t = d.getInt(3);
                    String v4 = d.getString(4);
                    String v7 = d.getString(5);
                    if (mime == null) continue;
                    if (mime.equals(ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)) {
                        String given = d.getString(2);
                        if (given != null) givenInput.setText(given);
                        continue;
                    }
                    if (mime.equals(ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)) {
                        Row row = addRow(mime, dataId, v1, T.of("رقم التليفون"), t);
                        if (row != null) row.typeValue = t;
                    } else if (mime.equals(ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)) {
                        Row row = addRow(mime, dataId, v1, T.of("البريد الإلكتروني"), t);
                        if (row != null) row.typeValue = t;
                    } else if (mime.equals(ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE)) {
                        Row row = addRow(mime, dataId, v4 != null ? v4 : v1, T.of("العنوان"), 0);
                        if (row != null) {
                            row.value2.setText(v7 == null ? "" : v7);
                            row.value2.setVisibility(View.VISIBLE);
                        }
                    } else if (mime.equals(ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE)) {
                        Row row = addRow(mime, dataId, v1, T.of("الشركة"), 0);
                        if (row != null) {
                            row.value2.setText(v4 == null ? "" : v4);
                            row.value2.setVisibility(View.VISIBLE);
                        }
                    } else if (mime.equals(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE)
                            && t == ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY) {
                        addRow(mime, dataId, v1, T.of("سنة-شهر-يوم مثال 1996-09-26"), 0);
                    } else if (mime.equals(ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)) {
                        addRow(mime, dataId, v1, T.of("الموقع"), 0);
                    } else if (mime.equals(ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)) {
                        addRow(mime, dataId, v1, T.of("ملاحظات"), 0);
                    } else if (mime.equals(ContactsContract.CommonDataKinds.Relation.CONTENT_ITEM_TYPE)) {
                        addRow(mime, dataId, v1, T.of("قريب — مثال: أخ"), 0);
                    } else if (mime.equals(ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)) {
                        addRow(mime, dataId, v1, T.of("اللقب"), 0);
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (d != null) d.close();
        }

        // family name and the name parts come from the structured name row
        Cursor n = null;
        try {
            n = getContentResolver().query(ContactsContract.Data.CONTENT_URI,
                    new String[]{
                            ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
                            ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME,
                            ContactsContract.CommonDataKinds.StructuredName.PREFIX,
                            ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME,
                            ContactsContract.CommonDataKinds.StructuredName.SUFFIX
                    },
                    ContactsContract.Data.RAW_CONTACT_ID + "=? AND " + ContactsContract.Data.MIMETYPE + "=?",
                    new String[]{String.valueOf(rawId),
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE}, null);
            if (n != null && n.moveToFirst()) {
                givenInput.setText(n.getString(0) == null ? "" : n.getString(0));
                familyInput.setText(n.getString(1) == null ? "" : n.getString(1));
                String prefix = n.getString(2);
                String middle = n.getString(3);
                String suffix = n.getString(4);
                if (prefix != null && !prefix.isEmpty()) addNamePart(1, prefix);
                if (middle != null && !middle.isEmpty()) addNamePart(2, middle);
                if (suffix != null && !suffix.isEmpty()) addNamePart(3, suffix);
            }
        } catch (Throwable ignored) {
        } finally {
            if (n != null) n.close();
        }
    }

    private Row addNamePart(final int part, String value) {
        Row row = addRow(ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE, -1, value,
                part == 1 ? T.of("اللقب قبل الاسم") : part == 2 ? T.of("الاسم الأوسط") : T.of("لاحقة الاسم"), 0);
        if (row != null) row.namePart = part;
        return row;
    }

    // ---------------- building rows ----------------

    private void addFieldMenu() {
        final String[] labels = {T.of("هاتف آخر"), T.of("إيميل"), T.of("عنوان"), T.of("الشركة والوظيفة"),
                T.of("عيد الميلاد"), T.of("موقع إلكتروني"), T.of("ملاحظات"), T.of("قريب"), T.of("لقب"), T.of("بادئة/وسط/لاحقة الاسم")};
        Sheet.show(this, T.of("إضافة حقل"), java.util.Arrays.asList(labels), new ArrayList<Runnable>() {{
            add(() -> addRow(ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, -1, "", T.of("رقم التليفون"), 0));
            add(() -> addRow(ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE, -1, "", T.of("البريد الإلكتروني"), 0));
            add(() -> {
                Row r = addRow(ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE, -1, "", T.of("العنوان"), 0);
                if (r != null) r.value2.setVisibility(View.VISIBLE);
            });
            add(() -> {
                Row r = addRow(ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE, -1, "", T.of("الشركة"), 0);
                if (r != null) {
                    r.value2.setHint(T.of("الوظيفة"));
                    r.value2.setVisibility(View.VISIBLE);
                }
            });
            add(() -> addRow(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, -1, "", T.of("سنة-شهر-يوم مثال 1996-09-26"), 0));
            add(() -> addRow(ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE, -1, "", T.of("الموقع"), 0));
            add(() -> addRow(ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE, -1, "", T.of("ملاحظات"), 0));
            add(() -> addRow(ContactsContract.CommonDataKinds.Relation.CONTENT_ITEM_TYPE, -1, "", T.of("قريب — مثال: أخ"), 0));
            add(() -> addRow(ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE, -1, "", T.of("اللقب"), 0));
            add(() -> addNamePart(1, ""));
        }});
    }

    private String typeLabel(String mime, int t) {
        if (ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE.equals(mime)) {
            if (t == ContactsContract.CommonDataKinds.Phone.TYPE_HOME) return T.of("منزل");
            if (t == ContactsContract.CommonDataKinds.Phone.TYPE_WORK) return T.of("عمل");
            return T.of("موبايل");
        }
        if (ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE.equals(mime)) {
            if (t == ContactsContract.CommonDataKinds.Email.TYPE_WORK) return T.of("عمل");
            if (t == ContactsContract.CommonDataKinds.Email.TYPE_OTHER) return T.of("آخر");
            return T.of("شخصي");
        }
        return "";
    }

    private Row addRow(final String mime, long dataId, String value, String hint, int typeValue) {
        final Row row = new Row();
        row.mime = mime;
        row.dataId = dataId;
        row.typeValue = typeValue;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(this, 10);
        card.setLayoutParams(clp);
        card.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        row.value = new EditText(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        row.value.setLayoutParams(lp);
        row.value.setText(value == null ? "" : value);
        row.value.setHint(hint);
        row.value.setTextColor(Ui.text(this));
        row.value.setHintTextColor(0xFF6B7799);
        row.value.setTextSize(16);
        boolean numeric = hint != null && hint.contains(T.of("رقم"));
        row.value.setInputType(numeric ? InputType.TYPE_CLASS_PHONE
                : hint != null && hint.contains(T.of("البريد")) ? InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                : InputType.TYPE_CLASS_TEXT);
        if (numeric || (hint != null && hint.contains(T.of("البريد")))) {
            row.value.setTextDirection(View.TEXT_DIRECTION_LTR);
        }
        row.value.setBackground(null);
        row.value.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
        top.addView(row.value);

        row.typeChip = null;
        if (ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE.equals(mime)
                || ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE.equals(mime)) {
            row.typeChip = new TextView(this);
            row.typeChip.setText(typeLabel(mime, typeValue));
            row.typeChip.setTextColor(Ui.dim(this));
            row.typeChip.setTextSize(12);
            row.typeChip.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
            row.typeChip.setOnClickListener(v -> pickType(row));
            top.addView(row.typeChip);
        }

        ImageView del = new ImageView(this);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34));
        del.setLayoutParams(dlp);
        del.setImageResource(R.drawable.ic_close);
        del.setColorFilter(Ui.dim(this));
        del.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        del.setOnClickListener(v -> {
            rows.remove(row);
            fieldsBox.removeView(card);
        });
        top.addView(del);

        card.addView(top);

        row.value2 = new EditText(this);
        row.value2.setHint(ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE.equals(mime)
                ? T.of("المدينة") : T.of("الوظيفة"));
        row.value2.setTextColor(Ui.text(this));
        row.value2.setHintTextColor(0xFF6B7799);
        row.value2.setTextSize(14);
        row.value2.setBackground(null);
        row.value2.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 10));
        row.value2.setVisibility(View.GONE);
        card.addView(row.value2);

        row.view = card;
        rows.add(row);
        fieldsBox.addView(card);
        return row;
    }

    private void pickType(final Row row) {
        final boolean phone = ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE.equals(row.mime);
        final String[] labels = phone ? new String[]{T.of("موبايل"), T.of("منزل"), T.of("عمل"), T.of("آخر")}
                : new String[]{T.of("شخصي"), T.of("عمل"), T.of("آخر")};
        final int[] values = phone
                ? new int[]{ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
                ContactsContract.CommonDataKinds.Phone.TYPE_HOME,
                ContactsContract.CommonDataKinds.Phone.TYPE_WORK,
                ContactsContract.CommonDataKinds.Phone.TYPE_OTHER}
                : new int[]{ContactsContract.CommonDataKinds.Email.TYPE_HOME,
                ContactsContract.CommonDataKinds.Email.TYPE_WORK,
                ContactsContract.CommonDataKinds.Email.TYPE_OTHER};
        new AlertDialog.Builder(this)
                .setTitle(T.of("النوع"))
                .setItems(labels, (d, which) -> {
                    row.typeValue = values[which];
                    if (row.typeChip != null) row.typeChip.setText(typeLabel(row.mime, row.typeValue));
                })
                .show();
    }

    private void pickAccount() {
        List<Accounts.Item> items = Accounts.list(this);
        final String[] labels = new String[items.size()];
        for (int i = 0; i < items.size(); i++) labels[i] = items.get(i).label;
        new AlertDialog.Builder(this)
                .setTitle(T.of("الحفظ في"))
                .setItems(labels, (d, which) -> {
                    account = items.get(which);
                    Accounts.remember(this, account);
                    accountValue.setText(account.label);
                })
                .setNegativeButton(T.of("إلغاء"), null)
                .show();
    }

    // ---------------- photo ----------------

    private void showPhoto(String uri) {
        int maxPx = (int) (getResources().getDisplayMetrics().widthPixels * 0.9f);
        Bitmap big = null;
        try {
            if (uri != null) big = Ui.photoFull(this, contactId, uri, maxPx);
        } catch (Throwable ignored) {
        }
        if (big != null) {
            avatar.setImageBitmap(big);
            avatar.setVisibility(View.VISIBLE);
            avatarBg.setVisibility(View.GONE);
        } else {
            avatarBg.setImageBitmap(Ui.letterAvatar(givenInput.getText().toString(),
                    String.valueOf(contactId), Ui.dp(this, 120) * 2));
            avatarBg.setVisibility(View.VISIBLE);
            avatar.setVisibility(View.GONE);
        }
    }

    private void pickPhoto() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, PICK_PHOTO);
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما في تطبيق صور"), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_PHOTO && res == RESULT_OK && data != null && data.getData() != null) {
            try {
                byte[] bytes = readImage(data.getData());
                if (bytes == null) {
                    Toast.makeText(this, T.of("ما قدرت أقرأ الصورة"), Toast.LENGTH_SHORT).show();
                    return;
                }
                newPhoto = bytes;
                Bitmap bm = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                // Preview keeps the whole picture, not a crop.
                avatar.setImageBitmap(bm);
                avatar.setVisibility(View.VISIBLE);
                avatarBg.setVisibility(View.GONE);
            } catch (Throwable t) {
                Toast.makeText(this, T.of("ما قدرت أقرأ الصورة"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** Keeps the whole picture, only shrinking it when it is very large. */
    private byte[] readImage(Uri uri) {
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, o);
            in.close();
            int sample = 1;
            int max = Math.max(o.outWidth, o.outHeight);
            while (max / sample > 720) sample *= 2;

            in = getContentResolver().openInputStream(uri);
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap bm = BitmapFactory.decodeStream(in, null, o2);
            if (in != null) in.close();
            if (bm == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.JPEG, 90, out);
            return out.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    // ---------------- saving ----------------

    private void save() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_CONTACTS}, PERM_WRITE);
            return;
        }
        final String given = givenInput.getText().toString().trim();
        final String family = familyInput.getText().toString().trim();
        boolean anyValue = !given.isEmpty() || !family.isEmpty();
        for (Row r : rows) {
            if (!r.value.getText().toString().trim().isEmpty()) anyValue = true;
        }
        if (!anyValue) {
            Toast.makeText(this, T.of("اكتب اسم أو رقم الأول"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (account == null) account = Accounts.chosen(this);
        Busy.show(this, T.of("بيحفظ…"));
        new java.lang.Thread(() -> {
            String error = "";
            long madeContact = -1;
            try {
                madeContact = write(given, family);
            } catch (Throwable t) {
                error = t.getClass().getSimpleName()
                        + (t.getMessage() == null ? "" : ": " + t.getMessage());
            }
            final String err = error;
            final long made = madeContact;
            runOnUiThread(() -> {
                Busy.hide();
                if (!err.isEmpty()) {
                    Fail.show(this, T.of("ما قدرت أحفظ"), err);
                    return;
                }
                ContactsRepo.invalidate();
                Photos.reset();
                Toast.makeText(this, T.of("تم الحفظ"), Toast.LENGTH_SHORT).show();
                try {
                    Intent i = new Intent(this, ContactDetailActivity.class);
                    i.putExtra("contactId", made > 0 ? made : contactId);
                    startActivity(i);
                } catch (Throwable ignored) {
                }
                finish();
            });
        }).start();
    }

    /** Runs on a worker thread. Returns the contact id it wrote to. */
    private long write(String given, String family) throws Exception {
        boolean sameAccount = rawId > 0 && eq(account.type, curType) && eq(account.name, curName);
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        int rawRef = -1;
        long targetRaw = rawId;

        if (!sameAccount) {
            rawRef = ops.size();
            ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, account.type)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, account.name)
                    .build());
        }

        // structured name: clear whatever is there, then write one clean row
        if (rawRef < 0) {
            ops.add(ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(ContactsContract.Data.RAW_CONTACT_ID + "=? AND "
                                    + ContactsContract.Data.MIMETYPE + "=?",
                            new String[]{String.valueOf(targetRaw),
                                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE})
                    .build());
        }
        ContentProviderOperation.Builder nb;
        if (rawRef >= 0) {
            nb = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawRef)
                    .withValue(ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE);
        } else {
            nb = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, targetRaw)
                    .withValue(ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE);
        }
        nb.withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, given)
                .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, family)
                .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                        (given + " " + family).trim());
        for (Row r : rows) {
            if (r.namePart == 1) nb.withValue(ContactsContract.CommonDataKinds.StructuredName.PREFIX,
                    r.value.getText().toString().trim());
            if (r.namePart == 2) nb.withValue(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME,
                    r.value.getText().toString().trim());
            if (r.namePart == 3) nb.withValue(ContactsContract.CommonDataKinds.StructuredName.SUFFIX,
                    r.value.getText().toString().trim());
        }
        ops.add(nb.build());

        for (Row r : rows) {
            String v = r.value.getText().toString().trim();
            String v2 = r.value2.getText().toString().trim();
            boolean structuredName = r.namePart > 0;
            if (structuredName) continue;
            if (v.isEmpty()) {
                if (r.dataId > 0) {
                    ops.add(ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                            .withSelection(ContactsContract.Data._ID + "=?",
                                    new String[]{String.valueOf(r.dataId)})
                            .build());
                }
                continue;
            }
            ContentProviderOperation.Builder b;
            if (r.dataId > 0) {
                b = ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                        .withSelection(ContactsContract.Data._ID + "=?",
                                new String[]{String.valueOf(r.dataId)});
            } else {
                b = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI);
                if (rawRef >= 0) {
                    b.withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawRef);
                } else {
                    b.withValue(ContactsContract.Data.RAW_CONTACT_ID, targetRaw);
                }
                b.withValue(ContactsContract.Data.MIMETYPE, r.mime);
            }
            if (ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE.equals(r.mime)) {
                b.withValue(ContactsContract.CommonDataKinds.StructuredPostal.STREET, v);
                b.withValue(ContactsContract.CommonDataKinds.StructuredPostal.CITY, v2);
            } else if (ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE.equals(r.mime)) {
                b.withValue(ContactsContract.CommonDataKinds.Organization.COMPANY, v);
                b.withValue(ContactsContract.CommonDataKinds.Organization.TITLE, v2);
            } else if (ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE.equals(r.mime)) {
                b.withValue(ContactsContract.CommonDataKinds.Event.START_DATE, v);
                b.withValue(ContactsContract.CommonDataKinds.Event.TYPE,
                        ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY);
            } else if (ContactsContract.CommonDataKinds.Relation.CONTENT_ITEM_TYPE.equals(r.mime)) {
                b.withValue(ContactsContract.CommonDataKinds.Relation.NAME, v);
                b.withValue(ContactsContract.CommonDataKinds.Relation.TYPE,
                        ContactsContract.CommonDataKinds.Relation.TYPE_CUSTOM);
                b.withValue(ContactsContract.CommonDataKinds.Relation.LABEL, T.of("قريب"));
            } else {
                b.withValue(ContactsContract.Data.DATA1, v);
                if (ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE.equals(r.mime)
                        || ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE.equals(r.mime)) {
                    b.withValue(ContactsContract.Data.DATA2,
                            r.typeValue == 0 ? (ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE.equals(r.mime)
                                    ? ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                                    : ContactsContract.CommonDataKinds.Email.TYPE_HOME) : r.typeValue);
                }
            }
            ops.add(b.build());
        }

        if (newPhoto != null) {
            if (targetRaw > 0) {
                ops.add(ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(ContactsContract.Data.RAW_CONTACT_ID + "=? AND "
                                        + ContactsContract.Data.MIMETYPE + "=?",
                                new String[]{String.valueOf(targetRaw),
                                        ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE})
                        .build());
            }
            ContentProviderOperation.Builder pb = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI);
            if (rawRef >= 0) {
                pb.withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawRef);
            } else {
                pb.withValue(ContactsContract.Data.RAW_CONTACT_ID, targetRaw);
            }
            pb.withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE);
            pb.withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, newPhoto);
            ops.add(pb.build());
        }

        if (!sameAccount && rawId > 0) {
            ops.add(ContentProviderOperation.newDelete(ContactsContract.RawContacts.CONTENT_URI)
                    .withSelection(ContactsContract.RawContacts._ID + "=?", new String[]{String.valueOf(rawId)})
                    .build());
        }

        ContentProviderResult[] res = getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
        if (rawRef >= 0 && res != null && rawRef < res.length && res[rawRef] != null && res[rawRef].uri != null) {
            targetRaw = ContentUris.parseId(res[rawRef].uri);
        }
        // find the contact id this raw contact belongs to now
        Cursor q = null;
        try {
            q = getContentResolver().query(ContactsContract.RawContacts.CONTENT_URI,
                    new String[]{ContactsContract.RawContacts.CONTACT_ID},
                    ContactsContract.RawContacts._ID + "=?", new String[]{String.valueOf(targetRaw)}, null);
            if (q != null && q.moveToFirst()) return q.getLong(0);
        } finally {
            if (q != null) q.close();
        }
        return contactId;
    }

    private boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == PERM_WRITE) {
            if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) {
                save();
            } else {
                Toast.makeText(this, T.of("من غير السماح مش هقدر أعدّل الجهة"), Toast.LENGTH_SHORT).show();
            }
        }
    }
}
