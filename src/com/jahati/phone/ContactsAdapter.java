package com.jahati.phone;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ContactsAdapter extends BaseAdapter {

    public interface Selection {
        void onEnterSelection(long id);
        void onToggle(long id);
        void onMenu(ContactItem item);
    }

    public interface RowAction {
        void call(ContactItem item);
        void message(ContactItem item);
        void open(ContactItem item);
    }

    private final Context ctx;
    private final List<ContactItem> items = new ArrayList<>();
    private final RowAction action;
    private final LruCache<String, Bitmap> cache = new LruCache<>(120);
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean selectionMode = false;
    private java.util.Set<Long> selected = new java.util.HashSet<>();
    private Selection selectionListener;

    public void setSelectionListener(Selection l) {
        this.selectionListener = l;
    }

    public void setSelectionMode(boolean on) {
        this.selectionMode = on;
        notifyDataSetChanged();
    }

    public void setSelected(java.util.Set<Long> ids) {
        this.selected = ids == null ? new java.util.HashSet<>() : ids;
        notifyDataSetChanged();
    }

    public ContactsAdapter(Context c, RowAction a) {
        this.ctx = c;
        this.action = a;
    }

    public void setData(List<ContactItem> data) {
        items.clear();
        items.addAll(data);
        notifyDataSetChanged();
    }

    /** The rows currently shown, in order: Select all works on exactly these. */
    public java.util.List<ContactItem> snapshot() {
        return new ArrayList<>(items);
    }

    @Override public int getCount() { return items.size(); }
    @Override public Object getItem(int i) { return items.get(i); }
    @Override public long getItemId(int i) { return items.get(i).id; }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View v = convertView;
        if (v == null) {
            v = LayoutInflater.from(ctx).inflate(R.layout.row_contact, parent, false);
        }
        final ContactItem item = items.get(position);
        TextView name = v.findViewById(R.id.name);
        TextView number = v.findViewById(R.id.number);
        final ImageView avatar = v.findViewById(R.id.avatar);
        final ImageView avatarBg = v.findViewById(R.id.avatarBg);
        SwipeRow row = (SwipeRow) v;

        name.setText(item.display());
        number.setText(item.number);
        TextView type = v.findViewById(R.id.type);
        if (type != null) {
            boolean saved = item.id > 0;
            type.setVisibility(saved ? View.VISIBLE : View.GONE);
            type.setText(saved ? T.of("موبايل") : T.of("رقم"));
        }
        avatar.setVisibility(View.GONE);
        avatarBg.setVisibility(View.VISIBLE);
        avatarBg.setImageBitmap(null);
        avatarBg.setBackgroundResource(R.drawable.bg_avatar);

        final int size = Ui.dp(ctx, 56);
        String key = item.photoUri != null ? item.photoUri : ("letter:" + item.display());
        Bitmap cached = cache.get(key);
        avatar.setTag(item.id);
        if (cached != null) {
            show(avatar, avatarBg, cached, item);
        } else {
            Bitmap letter = cache.get("letter:" + item.display());
            if (letter == null) {
                letter = Ui.letterAvatar(item.display(), item.number, size);
                cache.put("letter:" + item.display(), letter);
            }
            avatarBg.setImageBitmap(letter);
            if (item.photoUri == null && item.id > 0) {
                final ContactItem ci = item;
                final ImageView av = avatar;
                final ImageView bgv = avatarBg;
                pool.execute(() -> {
                    final Bitmap b = Ui.photoFromContact(ctx, ci.id, size);
                    if (b == null) return;
                    cache.put("letter:" + ci.display(), b);
                    main.post(() -> {
                        // Repaint this row only: a notifyDataSetChanged here used to rebind
                        // the whole 5000-row list once per photo, which froze the screen.
                        Object tag = av.getTag();
                        if (tag instanceof Long && ((Long) tag) == ci.id) show(av, bgv, b, ci);
                    });
                });
            }
            if (item.photoUri != null) {
                final ImageView av = avatar;
                final ImageView bg = avatarBg;
                pool.execute(() -> {
                    Bitmap b = Ui.loadPhoto(ctx, item.photoUri, size * 2);
                    if (b != null) {
                        final Bitmap cb = Ui.circle(b, size * 2);
                        cache.put(key, cb);
                        main.post(() -> show(av, bg, cb, item));
                    }
                });
            }
        }

        row.setListener(new SwipeRow.Listener() {
            @Override public void onSwipeCall() { action.call(item); }
            @Override public void onSwipeMessage() { action.message(item); }
        });
        boolean isSel = selectionMode && selected.contains(item.id);
        ImageView check = v.findViewById(R.id.check);
        if (check != null) {
            check.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
            check.setAlpha(1f);
            if (selectionMode) {
                // Selected is a solid tick, not selected is an empty ring: a faint tick
                // read as half-selected.
                check.setBackgroundResource(isSel ? R.drawable.bg_check_on : R.drawable.bg_check_ring);
                check.setImageResource(isSel ? R.drawable.ic_check : 0);
                check.setColorFilter(0xFFFFFFFF);
                int pad = Ui.dp(ctx, isSel ? 5 : 0);
                check.setPadding(pad, pad, pad, pad);
            }
        }
        // No background change on selection at all - he asked for the check alone.
        View content = v.findViewById(R.id.content);
        if (content != null) {
            content.setBackgroundResource(R.color.bg);
        }
        v.setOnClickListener(view -> {
            if (selectionMode && selectionListener != null) {
                selectionListener.onToggle(item.id);
                return;
            }
            action.open(item);
        });
        return v;
    }

    private void show(ImageView avatar, ImageView bg, Bitmap b, ContactItem item) {
        avatar.setImageBitmap(b);
        avatar.setVisibility(View.VISIBLE);
        bg.setVisibility(View.GONE);
    }
}
