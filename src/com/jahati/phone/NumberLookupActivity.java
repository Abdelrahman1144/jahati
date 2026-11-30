package com.jahati.phone;

import android.app.Activity;
import android.database.Cursor;
import android.os.Bundle;
import android.provider.CallLog;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;

/**
 * Looking a number up without leaving the app.
 *
 * Two parts, and the split matters: the top card is our own data (the contact that owns the
 * number and how many calls the log has for it), and below it a WebView runs a normal web
 * search for the number. The number is therefore sent to a search engine - nothing else from
 * the phone is - and the screen says so in plain words. Truecaller has no public API, so its
 * own results can never be shown here; that row stays a separate, optional shortcut.
 */
public class NumberLookupActivity extends Activity {

    /**
     * Bing, because its result page renders inside a WebView without a bot check. DuckDuckGo's
     * plain endpoints came back empty when tested, and Google often refuses a WebView outright.
     */
    private static final String SEARCH = "https://www.bing.com/search?q=";

    private String number = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_number_lookup);

        number = getIntent() == null ? "" : getIntent().getStringExtra("number");
        if (number == null) number = "";

        TextView title = findViewById(R.id.title);
        if (title != null) title.setText(MainActivity.formatNumber(number));

        View back = findViewById(R.id.btnBack);
        if (back != null) back.setOnClickListener(v -> finish());

        final TextView nameView = findViewById(R.id.phoneName);
        final TextView callsView = findViewById(R.id.phoneCalls);
        new Thread(() -> {
            String name = "";
            try {
                ContactItem ci = ContactsRepo.lookup(NumberLookupActivity.this, number);
                if (ci != null && ci.name != null) name = ci.name.trim();
            } catch (Throwable ignored) {
            }
            final int calls = countCalls(number);
            final String found = name;
            runOnUiThread(() -> {
                if (nameView != null) {
                    nameView.setText(found.isEmpty() ? getString(R.string.lookup_none) : found);
                }
                if (callsView != null) {
                    callsView.setText(calls > 0
                            ? getString(R.string.lookup_calls, calls)
                            : getString(R.string.lookup_no_calls));
                }
            });
        }).start();

        WebView web = findViewById(R.id.web);
        if (web != null) {
            try {
                WebSettings st = web.getSettings();
                st.setJavaScriptEnabled(true);
                st.setDomStorageEnabled(true);
                st.setLoadWithOverviewMode(true);
                st.setUseWideViewPort(true);
                // Every link stays inside this screen: no browser is ever opened from here.
                web.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, String url) {
                        return false;
                    }

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v,
                                                            android.webkit.WebResourceRequest r) {
                        return false;
                    }
                });
                web.loadUrl(SEARCH + android.net.Uri.encode("\"" + number + "\""));
            } catch (Throwable ignored) {
            }
        }
    }

    /** Calls in the log for this number, matched the same way the contact screen matches. */
    private int countCalls(String num) {
        String self = tail(num);
        if (self.isEmpty()) return 0;
        Cursor c = null;
        int n = 0;
        try {
            c = getContentResolver().query(CallLog.Calls.CONTENT_URI,
                    new String[]{CallLog.Calls.NUMBER}, null, null, null);
            if (c != null) {
                while (c.moveToNext()) {
                    if (tail(c.getString(0)).equals(self)) n++;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        return n;
    }

    private static String tail(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch >= '0' && ch <= '9') sb.append(ch);
        }
        String d = sb.toString();
        if (d.startsWith("00")) d = d.substring(2);
        if (d.length() < 7) return "";
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }

    @Override
    public void onBackPressed() {
        WebView web = findViewById(R.id.web);
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        super.onBackPressed();
    }
}
