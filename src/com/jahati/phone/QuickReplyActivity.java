package com.jahati.phone;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.telephony.SmsManager;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class QuickReplyActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private String number;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_quick_reply);
        CallManager.init(this);
        number = CallManager.getNumber();

        LinearLayout options = findViewById(R.id.options);
        String[] canned = {getString(R.string.qr_1), getString(R.string.qr_2), getString(R.string.qr_3)};
        for (final String text : canned) {
            TextView t = new TextView(this);
            t.setText(text);
            t.setTextColor(Ui.text(this));
            t.setTextSize(15);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 14));
            t.setBackgroundResource(R.drawable.bg_pill);
            t.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_msg, 0, 0, 0);
            t.setCompoundDrawablePadding(Ui.dp(this, 12));
            t.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(0xFF7C5CFF));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(this, 8);
            t.setLayoutParams(lp);
            t.setOnClickListener(v -> send(text));
            options.addView(t);
        }

        EditText custom = findViewById(R.id.custom);
        findViewById(R.id.btnCancel).setOnClickListener(v -> finish());
        findViewById(R.id.btnSend).setOnClickListener(v -> {
            String t = custom.getText().toString().trim();
            if (t.isEmpty()) {
                Toast.makeText(this, T.of("اكتب رسالة"), Toast.LENGTH_SHORT).show();
                return;
            }
            send(t);
        });
    }

    private void send(String text) {
        if (number == null || number.trim().isEmpty()) {
            finish();
            return;
        }
        boolean canSms = checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;
        if (canSms) {
            try {
                SmsManager sm;
                if (Build.VERSION.SDK_INT >= 31) sm = getSystemService(SmsManager.class);
                else sm = SmsManager.getDefault();
                if (sm != null) {
                    sm.sendTextMessage(number, null, text, null, null);
                    Toast.makeText(this, T.of("انبعتت الرسالة"), Toast.LENGTH_SHORT).show();
                }
            } catch (Throwable t) {
                openSms(text);
            }
        } else {
            openSms(text);
        }
        CallManager.reject();
        finish();
    }

    private void openSms(String text) {
        try {
            Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number)));
            i.putExtra("sms_body", text);
            startActivity(i);
        } catch (Throwable ignored) {
        }
    }
}
