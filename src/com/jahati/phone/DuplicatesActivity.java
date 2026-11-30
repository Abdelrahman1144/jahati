package com.jahati.phone;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Contacts that were glued together from several raw contacts, with a way to split them. */
public class DuplicatesActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private LinearLayout container;
    private TextView subtitle;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_duplicates);
        container = findViewById(R.id.container);
        subtitle = findViewById(R.id.subtitle);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        load();
    }

    private void load() {
        Busy.show(this, T.of("بيدور على المكررين…"));
        new Thread(() -> {
            List<Duplicates.JoinedGroup> groups = null;
            List<Duplicates.NameGroup> names = null;
            try {
                groups = Duplicates.findJoined(this);
            } catch (Throwable ignored) {
            }
            try {
                names = Duplicates.sameNameGroups(this);
            } catch (Throwable ignored) {
            }
            final List<Duplicates.JoinedGroup> g0 = groups;
            final List<Duplicates.NameGroup> n0 = names;
            runOnUiThread(() -> {
                Busy.hide();
                try {
                    build(g0, n0);
                } catch (Throwable t) {
                    Toast.makeText(this, T.of("العرض وقف: ") + t.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private static final int PAGE = 20;
    private List<Duplicates.JoinedGroup> joined = new ArrayList<>();
    private List<Duplicates.NameGroup> names = new ArrayList<>();
    private int shownJoined;
    private int shownNames;

    private void build(List<Duplicates.JoinedGroup> groups, List<Duplicates.NameGroup> nm) {
        container.removeAllViews();
        joined = groups == null ? new ArrayList<Duplicates.JoinedGroup>() : groups;
        names = nm == null ? new ArrayList<Duplicates.NameGroup>() : nm;
        shownJoined = 0;
        shownNames = 0;
        if (joined.isEmpty() && names.isEmpty()) {
            subtitle.setText(T.of("مفيش مكررين"));
            TextView empty = new TextView(this);
            empty.setText(T.of("مفيش أسماء متلاصقة ولا أسماء مكررة"));
            empty.setTextColor(Ui.dim(this));
            empty.setTextSize(14);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(Ui.dp(this, 20), Ui.dp(this, 40), Ui.dp(this, 20), 0);
            container.addView(empty);
            return;
        }
        subtitle.setText(T.of("متلاصقة: ") + joined.size() + T.of(" · نفس الاسم: ") + names.size());
        if (!joined.isEmpty()) container.addView(sectionTitle(T.of("متلاصقة — افصلها")));
        if (!names.isEmpty()) container.addView(sectionTitle(T.of("نفس الاسم — ادمجها")));
        more();
    }

    /** Adds the next page of cards, so a long list never builds thousands of views at once. */
    private void more() {
        // remove a previous "show more" button
        View last = container.getChildCount() > 0 ? container.getChildAt(container.getChildCount() - 1) : null;
        if (last != null && last.getTag() != null && "more".equals(last.getTag())) {
            container.removeView(last);
        }
        int jEnd = Math.min(joined.size(), shownJoined + PAGE);
        for (int i = shownJoined; i < jEnd; i++) {
            try {
                container.addView(groupCard(joined.get(i)));
            } catch (Throwable ignored) {
            }
        }
        shownJoined = jEnd;
        int nEnd = Math.min(names.size(), shownNames + PAGE);
        for (int i = shownNames; i < nEnd; i++) {
            try {
                container.addView(nameCard(names.get(i)));
            } catch (Throwable ignored) {
            }
        }
        shownNames = nEnd;
        int left = (joined.size() - shownJoined) + (names.size() - shownNames);
        if (left > 0) {
            TextView btn = new TextView(this);
            btn.setTag("more");
            btn.setText(T.of("عرض المزيد (") + left + ")");
            btn.setTextColor(Ui.onAccent(this));
            btn.setTextSize(14);
            btn.setGravity(Gravity.CENTER);
            btn.setBackgroundResource(R.drawable.bg_circle_green);
            btn.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 16);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> more());
            container.addView(btn);
        }
    }

    private View sectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Ui.dim(this));
        tv.setTextSize(12);
        tv.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 18);
        lp.leftMargin = Ui.dp(this, 6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private View nameCard(final Duplicates.NameGroup g) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 10);
        card.setLayoutParams(lp);
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(g.label);
        title.setTextColor(Ui.text(this));
        title.setTextSize(16);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        title.setLayoutParams(tlp);
        head.addView(title);

        TextView merge = new TextView(this);
        merge.setText(T.of("دمج الكل"));
        merge.setTextColor(Ui.onAccent(this));
        merge.setTextSize(13);
        merge.setBackgroundResource(R.drawable.bg_circle_green);
        merge.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        merge.setOnClickListener(v -> {
            merge.setEnabled(false);
            merge.setAlpha(0.5f);
            Busy.show(this, T.of("بيدمج… سيب التطبيق شغال"));
            new Thread(() -> {
                boolean ok = false;
                String why = "";
                try {
                    List<Long> raws = new ArrayList<>();
                    if (g.entries != null) {
                        for (Duplicates.Entry e : g.entries) {
                            if (e == null) continue;
                            long r = Duplicates.rawIdOf(this, e.contactId);
                            if (r > 0) raws.add(r);
                        }
                    }
                    ok = Duplicates.merge(this, raws, new Duplicates.Progress() {
                        @Override public void step(int done, int total) {
                            Busy.text(DuplicatesActivity.this, T.of("بيدمج… ") + done + "/" + total);
                        }
                    });
                    if (!ok) why = Duplicates.lastError;
                } catch (Throwable t) {
                    why = t.getClass().getSimpleName();
                }
                final boolean done = ok;
                final String reason = why;
                runOnUiThread(() -> {
                    Busy.hide();
                    merge.setEnabled(true);
                    merge.setAlpha(1f);
                    if (done) {
                        Toast.makeText(this, T.of("تم الدمج"), Toast.LENGTH_SHORT).show();
                        ContactsRepo.invalidate();
                        load();
                    } else {
                        Fail.show(this, T.of("الدمج فشل"), reason);
                    }
                });
            }).start();
        });
        head.addView(merge);
        card.addView(head);

        for (final Duplicates.Entry e : g.entries) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(this, 10), 0, 0);

            LinearLayout text = new LinearLayout(this);
            text.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            text.setLayoutParams(xlp);

            TextView n1 = new TextView(this);
            n1.setText(e.name == null ? "" : e.name);
            n1.setTextColor(Ui.text(this));
            n1.setTextSize(14);
            text.addView(n1);

            TextView n2 = new TextView(this);
            n2.setText(e.numbersText());
            n2.setTextColor(Ui.dim(this));
            n2.setTextSize(11);
            n2.setTextDirection(View.TEXT_DIRECTION_LTR);
            text.addView(n2);
            row.addView(text);

            TextView open = new TextView(this);
            open.setText(T.of("افتح"));
            open.setTextColor(0xFF3B82F6);
            open.setTextSize(12);
            open.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
            open.setOnClickListener(v -> {
                try {
                    Intent i = new Intent(this, ContactDetailActivity.class);
                    i.putExtra("contactId", e.contactId);
                    i.putExtra("number", e.numbers.isEmpty() ? null : e.numbers.get(0));
                    startActivity(i);
                } catch (Throwable ignored) {
                }
            });
            row.addView(open);
            card.addView(row);
        }
        return card;
    }

    private View groupCard(final Duplicates.JoinedGroup g) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 10);
        card.setLayoutParams(lp);
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(g.label == null || g.label.isEmpty() ? T.of("من غير اسم") : g.label);
        title.setTextColor(Ui.text(this));
        title.setTextSize(16);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        title.setLayoutParams(tlp);
        head.addView(title);

        TextView splitAll = new TextView(this);
        splitAll.setText(T.of("فصل الكل"));
        splitAll.setTextColor(Ui.onAccent(this));
        splitAll.setTextSize(13);
        splitAll.setBackgroundResource(R.drawable.bg_circle_green);
        splitAll.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        splitAll.setOnClickListener(v -> {
            List<Long> raws = new ArrayList<>();
            for (Duplicates.RawEntry r : g.raws) raws.add(r.rawId);
            boolean ok = Duplicates.splitAll(this, raws);
            Toast.makeText(this, ok ? T.of("تم الفصل") : T.of("ما قدرت أفصل"), Toast.LENGTH_SHORT).show();
            load();
        });
        head.addView(splitAll);
        card.addView(head);

        for (final Duplicates.RawEntry r : g.raws) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(this, 12), 0, 0);

            LinearLayout text = new LinearLayout(this);
            text.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            text.setLayoutParams(xlp);

            TextView n1 = new TextView(this);
            n1.setText(r.name == null || r.name.isEmpty() ? T.of("من غير اسم") : r.name);
            n1.setTextColor(Ui.text(this));
            n1.setTextSize(14);
            text.addView(n1);

            TextView n2 = new TextView(this);
            String sub = r.numbersText();
            if (r.account != null && !r.account.isEmpty()) sub = sub.isEmpty() ? r.account : sub + " · " + r.account;
            n2.setText(sub);
            n2.setTextColor(Ui.dim(this));
            n2.setTextSize(11);
            text.addView(n2);
            row.addView(text);

            TextView split = new TextView(this);
            split.setText(T.of("فصل"));
            split.setTextColor(0xFF3B82F6);
            split.setTextSize(13);
            split.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
            split.setOnClickListener(v -> {
                List<Long> others = new ArrayList<>();
                for (Duplicates.RawEntry o : g.raws) {
                    if (o.rawId != r.rawId) others.add(o.rawId);
                }
                boolean ok = Duplicates.split(this, r.rawId, others);
                Toast.makeText(this, ok ? T.of("اتفصلت") : T.of("ما قدرت أفصل"), Toast.LENGTH_SHORT).show();
                load();
            });
            row.addView(split);

            row.setOnClickListener(v -> {
                try {
                    Intent i = new Intent(this, ContactDetailActivity.class);
                    i.putExtra("contactId", r.contactId);
                    i.putExtra("number", r.numbers.isEmpty() ? null : r.numbers.get(0));
                    startActivity(i);
                } catch (Throwable ignored) {
                }
            });
            card.addView(row);
        }
        return card;
    }
}
