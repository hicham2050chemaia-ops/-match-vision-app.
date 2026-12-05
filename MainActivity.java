package com.matchvision.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    static final String BASE = "https://v3.football.api-sports.io/";
    static final String TZ = "Africa/Casablanca";
    static final String[] LEAGUES = {"كل الدوريات", "دوري الأبطال", "الدوري الإنجليزي",
            "الدوري الإسباني", "الدوري الفرنسي", "الدوري الألماني", "الدوري الإيطالي"};
    static final int[] LEAGUE_IDS = {0, 2, 39, 140, 61, 78, 135};

    final ExecutorService ex = Executors.newSingleThreadExecutor();
    final Calendar cal = Calendar.getInstance(TimeZone.getTimeZone(TZ));
    final SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    SharedPreferences prefs;
    EditText keyInput;
    Spinner spinner;
    TextView dateText, status;
    LinearLayout list;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        df.setTimeZone(TimeZone.getTimeZone(TZ));
        prefs = getSharedPreferences("mv", MODE_PRIVATE);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = col();
        root.setPadding(dp(16), dp(40), dp(16), dp(24));
        sv.addView(root);

        root.addView(tv("MATCH VISION ⚽", 24, true));

        keyInput = new EditText(this);
        keyInput.setHint("API key (api-sports.io)");
        keyInput.setSingleLine(true);
        keyInput.setText(prefs.getString("api_key", ""));
        root.addView(keyInput);

        Button save = new Button(this);
        save.setText("حفظ الـ key وجيب المباريات");
        save.setOnClickListener(v -> {
            prefs.edit().putString("api_key", keyInput.getText().toString().trim()).apply();
            load();
        });
        root.addView(save);

        spinner = new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, LEAGUES));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { load(); }
            @Override
            public void onNothingSelected(AdapterView<?> p) { }
        });
        root.addView(spinner);

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        Button prev = new Button(this);
        prev.setText("أمس");
        prev.setOnClickListener(v -> { cal.add(Calendar.DAY_OF_MONTH, -1); load(); });
        Button next = new Button(this);
        next.setText("غدا");
        next.setOnClickListener(v -> { cal.add(Calendar.DAY_OF_MONTH, 1); load(); });
        dateText = tv("", 16, true);
        dateText.setGravity(android.view.Gravity.CENTER);
        nav.addView(prev, new LinearLayout.LayoutParams(0, -2, 1));
        nav.addView(dateText, new LinearLayout.LayoutParams(0, -2, 2));
        nav.addView(next, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(nav);

        status = tv("", 14, false);
        root.addView(status);
        list = col();
        root.addView(list);

        setContentView(sv);
    }

    String key() { return prefs.getString("api_key", ""); }

    void load() {
        final String date = df.format(cal.getTime());
        dateText.setText(date);
        list.removeAllViews();
        if (key().isEmpty()) { status.setText("دخل الـ API key ديالك أول"); return; }
        status.setText("كنجيب المباريات...");
        int id = LEAGUE_IDS[spinner.getSelectedItemPosition()];
        int y = cal.get(Calendar.YEAR), m = cal.get(Calendar.MONTH);
        final String path = "fixtures?date=" + date + "&timezone=Africa%2FCasablanca"
                + (id > 0 ? "&league=" + id + "&season=" + (m >= 6 ? y : y - 1) : "");
        ex.execute(() -> {
            try {
                final JSONObject o = new JSONObject(get(path));
                runOnUiThread(() -> show(o));
            } catch (Exception e) {
                final String msg = String.valueOf(e.getMessage());
                runOnUiThread(() -> status.setText("خطأ: " + msg));
            }
        });
    }

    void show(JSONObject o) {
        list.removeAllViews();
        try {
            Object err = o.opt("errors");
            if (err instanceof JSONObject && ((JSONObject) err).length() > 0) {
                status.setText("خطأ من API: " + err);
                return;
            }
            JSONArray arr = o.optJSONArray("response");
            if (arr == null || arr.length() == 0) {
                status.setText("ما كاين حتى ماتش فهاد النهار");
                return;
            }
            status.setText(arr.length() + " ماتش");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject m = arr.getJSONObject(i);
                JSONObject fx = m.getJSONObject("fixture");
                JSONObject teams = m.getJSONObject("teams");
                final String home = teams.getJSONObject("home").getString("name");
                final String away = teams.getJSONObject("away").getString("name");
                final int fid = fx.getInt("id");
                String time = fx.getString("date").substring(11, 16);
                JSONObject g = m.getJSONObject("goals");
                String mid = g.isNull("home") ? time
                        : g.optInt("home") + " - " + g.optInt("away")
                        + " (" + fx.getJSONObject("status").optString("short") + ")";

                LinearLayout card = col();
                card.setBackgroundColor(0xFFF1F3EF);
                card.setPadding(dp(12), dp(10), dp(12), dp(10));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = dp(10);
                card.setLayoutParams(lp);

                card.addView(tv(m.getJSONObject("league").optString("name"), 12, false));
                card.addView(tv(home + "  vs  " + away, 16, true));
                card.addView(tv(mid, 14, false));
                final TextView res = tv("", 14, false);
                Button btn = new Button(this);
                btn.setText("شوف التوقع");
                btn.setOnClickListener(v -> predict(fid, home, away, res));
                card.addView(btn);
                card.addView(res);
                list.addView(card);
            }
        } catch (Exception e) {
            status.setText("خطأ: " + e.getMessage());
        }
    }

    void predict(final int fid, final String home, final String away, final TextView out) {
        out.setText("كنحسب...");
        ex.execute(() -> {
            String t;
            try {
                JSONObject o = new JSONObject(get("predictions?fixture=" + fid));
                JSONArray r = o.optJSONArray("response");
                if (r == null || r.length() == 0) {
                    t = "ما كاينش توقع لهاد الماتش";
                } else {
                    JSONObject p = r.getJSONObject(0).getJSONObject("predictions");
                    JSONObject pc = p.getJSONObject("percent");
                    t = home + " " + pc.getString("home") + " · تعادل " + pc.getString("draw")
                            + " · " + away + " " + pc.getString("away")
                            + "\nالنصيحة: " + p.optString("advice");
                }
            } catch (Exception e) {
                t = "خطأ: " + e.getMessage();
            }
            final String fin = t;
            runOnUiThread(() -> out.setText(fin));
        });
    }

    String get(String path) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setRequestProperty("x-apisports-key", key());
        c.setConnectTimeout(15000);
        c.setReadTimeout(15000);
        InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) sb.append(line);
        r.close();
        return sb.toString();
    }

    LinearLayout col() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    TextView tv(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(0xFF1B1F1C);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
