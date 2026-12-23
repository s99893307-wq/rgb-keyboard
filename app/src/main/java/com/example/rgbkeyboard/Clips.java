package com.example.rgbkeyboard;

import android.content.SharedPreferences;
import java.util.*;
import org.json.*;

/** Clipboard history without a size limit. Pinned entries stay on top and survive "clear". */
final class Clips {
    static final class Item {
        final String text;
        boolean pinned;
        Item(String text, boolean pinned) { this.text = text; this.pinned = pinned; }
    }

    final List<Item> items = new ArrayList<>();
    private final SharedPreferences store;

    Clips(SharedPreferences store) {
        this.store = store;
        try {
            JSONArray a = new JSONArray(store.getString("items", "[]"));
            for (int i = 0; i < a.length(); i++)
                items.add(new Item(a.getJSONObject(i).getString("t"), a.getJSONObject(i).getBoolean("p")));
        } catch (JSONException ignored) { }
    }

    /** fresh is true when the system reports a new copy, false when we only look again. */
    void add(String text, boolean fresh) {
        if (!fresh && text.equals(store.getString("seen", null))) return;   // do not revive deleted entries
        boolean pinned = false;
        for (int i = 0; i < items.size(); i++)
            if (items.get(i).text.equals(text)) { pinned = items.remove(i).pinned; break; }
        items.add(pinned ? 0 : pinnedCount(), new Item(text, pinned));
        store.edit().putString("seen", text).apply();
        save();
    }

    void togglePin(int i) {
        Item item = items.remove(i);
        item.pinned = !item.pinned;
        items.add(item.pinned ? 0 : pinnedCount(), item);
        save();
    }

    void remove(int i) { items.remove(i); save(); }

    void clearUnpinned() { items.removeIf(i -> !i.pinned); save(); }

    private int pinnedCount() {
        int n = 0;
        while (n < items.size() && items.get(n).pinned) n++;
        return n;
    }

    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (Item i : items) a.put(new JSONObject().put("t", i.text).put("p", i.pinned));
        } catch (JSONException ignored) { }
        store.edit().putString("items", a.toString()).apply();
    }
}
