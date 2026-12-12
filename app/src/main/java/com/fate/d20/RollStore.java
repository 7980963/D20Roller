package com.fate.d20;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import static com.fate.d20.DiceEngine.*;

/** Small, local-only ledger. Bad entries are skipped without discarding other history. */
final class RollStore {
    static final int HISTORY_LIMIT = 50;
    private final SharedPreferences preferences;

    RollStore(Context context) { preferences = context.getSharedPreferences("dice_ledger_v1", Context.MODE_PRIVATE); }

    Settings loadSettings() {
        try { return decodeSettings(new JSONObject(preferences.getString("settings", "{}"))); }
        catch (JSONException | IllegalArgumentException ex) { return Settings.defaults(); }
    }

    void saveSettings(Settings settings) {
        preferences.edit().putString("settings", encodeSettings(settings).toString()).apply();
    }

    boolean haptics() { return preferences.getBoolean("haptics", true); }
    void setHaptics(boolean value) { preferences.edit().putBoolean("haptics", value).apply(); }

    List<Batch> loadHistory() {
        List<Batch> batches = new ArrayList<>();
        try {
            JSONArray json = new JSONArray(preferences.getString("history", "[]"));
            for (int i = 0; i < Math.min(json.length(), HISTORY_LIMIT); i++) {
                try {
                    JSONObject item = json.getJSONObject(i);
                    Settings settings = decodeSettings(item.getJSONObject("settings"));
                    JSONArray raw = item.getJSONArray("dice");
                    List<DieResult> results = new ArrayList<>();
                    for (int j = 0; j < raw.length(); j++) {
                        JSONArray pair = raw.getJSONArray(j);
                        results.add(restoreResult(pair.getInt(0), pair.getInt(1), settings));
                    }
                    batches.add(new Batch(item.getLong("time"), settings, results));
                } catch (JSONException | IllegalArgumentException ignored) { /* Retain other valid entries. */ }
            }
        } catch (JSONException ignored) { /* Fresh ledger. */ }
        return batches;
    }

    void saveHistory(List<Batch> history) {
        JSONArray json = new JSONArray();
        try {
            for (int i = 0; i < Math.min(history.size(), HISTORY_LIMIT); i++) {
                Batch batch = history.get(i);
                JSONArray dice = new JSONArray();
                for (DieResult result : batch.results) dice.put(new JSONArray().put(result.first).put(result.second));
                json.put(new JSONObject().put("time", batch.timestamp).put("settings", encodeSettings(batch.settings)).put("dice", dice));
            }
        } catch (JSONException ex) { throw new IllegalStateException(ex); }
        preferences.edit().putString("history", json.toString()).apply();
    }

    private static JSONObject encodeSettings(Settings s) {
        try {
            return new JSONObject().put("count", s.count).put("modifier", s.modifier).put("mode", s.mode.name())
                    .put("type", s.type.name()).put("target", s.target == null ? JSONObject.NULL : s.target);
        } catch (JSONException ex) { throw new IllegalStateException(ex); }
    }

    private static Settings decodeSettings(JSONObject json) throws JSONException {
        return new Settings(json.getInt("count"), json.getInt("modifier"), Mode.valueOf(json.getString("mode")),
                CheckType.valueOf(json.getString("type")), json.isNull("target") ? null : json.getInt("target"));
    }
}
