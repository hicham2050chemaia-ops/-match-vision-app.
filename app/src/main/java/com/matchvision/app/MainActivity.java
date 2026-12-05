package com.matchvision.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    static final String BASE = "https://v3.football.api-sports.io/";
    static final String TZ = "Africa/Casablanca";

    // الأولوية: الأبطال، الأوروبي، الـ5 الكبار، المنتخبات الأوروبية، كأس العالم
    static final int[] ORDER = {2, 3, 848, 39, 140, 135, 78, 61, 4, 5, 32, 960, 1};
    static final String[] CHIPS = {"⭐ الأهم", "الإنجليزي", "الإسباني", "الإيطالي", "الألماني",
            "الفرنسي", "دوري الأبطال", "الأوروبي", "المنتخبات", "دوريات أخرى"};
    static final int[][] SETS = {null, {39}, {140}, {135}, {78}, {61}, {2}, {3, 848},
            {4, 5, 32, 960, 1}, null};

    static final int BG = 0xFF0F1512, CARD = 0xFF1A211D, FIELD = 0xFF24302A,
            TX = 0xFFECEEEA, MU = 0xFF98A29A, GR = 0xFF3FB27A, OR = 0xFFE0834A,
            DR = 0xFF7A847C, RD = 0xFFE5484D;

    final ExecutorService ex = Executors.newSingleThreadExecutor();
    final ExecutorService imgEx = Executors.newFixedThreadPool(4);
    final HashMap<String, Bitmap> logos = new HashMap<>();
    final Calendar cal = Calendar.getInstance(TimeZone.getTimeZone(TZ));
    final SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    SharedPreferences prefs;
    EditText keyInput;
    LinearLayout keyCard, list;
    TextView dateText, status;
    TextView[] chips = new TextView[CHIPS.length];
    int sel = 0;
    JSONArray all = null;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        df.setTimeZone(TimeZone.getTimeZone(TZ));
        prefs = getSharedPreferences("mv", MODE_PRIVATE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = col();
        root.setPadding(dp(16), dp(44), dp(16), dp(28));
        sv.addView(root);

        root.addView(tv("MATCH VISION ⚽", 26, true, GR));
        root.addView(tv("توقعات وتحليل الماتشات", 13, false, MU));

        TextView gear = tv("⚙ الـ API key", 13, false, MU);
        gear.setPadding(0, dp(12), 0, dp(6));
        gear.setOnClickListener(v -> keyCard.setVisibility(
                keyCard.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        root.addView(gear);

        keyCard = col();
        keyCard.setBackground(rounded(CARD, 14));
        keyCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        keyInput = new EditText(this);
        keyInput.setHint("API key (api-sports.io)");
        keyInput.setSingleLine(true);
        keyInput.setTextColor(TX);
        keyInput.setHintTextColor(MU);
        keyInput.setBackground(rounded(FIELD, 10));
        keyInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        keyInput.setText(prefs.getString("api_key", ""));
        keyCard.addView(keyInput);
        TextView save = btn("حفظ وجيب المباريات", GR, BG);
        save.setOnClickListener(v -> {
            prefs.edit().putString("api_key", keyInput.getText().toString().trim()).apply();
            keyCard.setVisibility(View.GONE);
            load();
        });
        keyCard.addView(save, lp(-1, -2, dp(10)));
        keyCard.setVisibility(key().isEmpty() ? View.VISIBLE : View.GONE);
        root.addView(keyCard);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < CHIPS.length; i++) {
            final int idx = i;
            chips[i] = btn(CHIPS[i], CARD, TX);
            chips[i].setOnClickListener(v -> { sel = idx; styleChips(); renderList(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMarginEnd(dp(8));
            row.addView(chips[i], p);
        }
        hs.addView(row);
        root.addView(hs, lp(-1, -2, dp(10)));
        styleChips();

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = btn("‹", CARD, TX);
        prev.setOnClickListener(v -> { cal.add(Calendar.DAY_OF_MONTH, -1); load(); });
        TextView next = btn("›", CARD, TX);
        next.setOnClickListener(v -> { cal.add(Calendar.DAY_OF_MONTH, 1); load(); });
        dateText = tv("", 17, true, TX);
        dateText.setGravity(Gravity.CENTER);
        nav.addView(prev, new LinearLayout.LayoutParams(dp(56), -2));
        nav.addView(dateText, new LinearLayout.LayoutParams(0, -2, 1));
        nav.addView(next, new LinearLayout.LayoutParams(dp(56), -2));
        root.addView(nav, lp(-1, -2, dp(14)));

        status = tv("", 13, false, MU);
        status.setPadding(0, dp(10), 0, 0);
        root.addView(status);
        list = col();
        root.addView(list);

        setContentView(sv);
        load();
    }

    void styleChips() {
        for (int i = 0; i < chips.length; i++) {
            boolean on = i == sel;
            chips[i].setBackground(rounded(on ? GR : CARD, 20));
            chips[i].setTextColor(on ? BG : TX);
        }
    }

    String key() { return prefs.getString("api_key", ""); }

    // طلب واحد فالنهار، والتصفية كتوقع فالتلفون (كيوفر الطلبات)
    void load() {
        final String date = df.format(cal.getTime());
        dateText.setText(date);
        list.removeAllViews();
        all = null;
        if (key().isEmpty()) { status.setText("دخل الـ API key ديالك أول"); return; }
        status.setText("كنجيب المباريات...");
        final String path = "fixtures?date=" + date + "&timezone=Africa%2FCasablanca";
        ex.execute(() -> {
            try {
                final JSONObject o = new JSONObject(get(path));
                runOnUiThread(() -> {
                    Object err = o.opt("errors");
                    if (err instanceof JSONObject && ((JSONObject) err).length() > 0) {
                        status.setText("خطأ من API: " + err);
                        return;
                    }
                    all = o.optJSONArray("response");
                    if (all == null) all = new JSONArray();
                    renderList();
                });
            } catch (Exception e) {
                final String msg = String.valueOf(e.getMessage());
                runOnUiThread(() -> status.setText("خطأ: " + msg));
            }
        });
    }

    int rank(int id) {
        for (int i = 0; i < ORDER.length; i++) if (ORDER[i] == id) return i;
        return -1;
    }

    int leagueId(JSONObject m) {
        JSONObject l = m.optJSONObject("league");
        return l == null ? 0 : l.optInt("id");
    }

    String dateOf(JSONObject m) {
        JSONObject f = m.optJSONObject("fixture");
        return f == null ? "" : f.optString("date");
    }

    ArrayList<JSONObject> pick() {
        ArrayList<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject m = all.optJSONObject(i);
            if (m == null) continue;
            int id = leagueId(m);
            boolean top = rank(id) >= 0;
            boolean ok;
            if (sel == 0) ok = top;
            else if (sel == CHIPS.length - 1) ok = !top;
            else {
                ok = false;
                for (int x : SETS[sel]) if (x == id) ok = true;
            }
            if (ok) out.add(m);
        }
        final boolean others = sel == CHIPS.length - 1;
        Collections.sort(out, (a, b) -> {
            int ka = others ? leagueId(a) : rank(leagueId(a));
            int kb = others ? leagueId(b) : rank(leagueId(b));
            if (ka != kb) return Integer.compare(ka, kb);
            return dateOf(a).compareTo(dateOf(b));
        });
        return out;
    }

    void renderList() {
        list.removeAllViews();
        if (all == null) return;
        ArrayList<JSONObject> ms = pick();
        if (ms.isEmpty()) {
            status.setText(all.length() == 0 ? "ما كاين حتى ماتش فهاد النهار"
                    : "ما كاين حتى ماتش فهاد الفئة اليوم (" + all.length() + " ماتش فدوريات أخرى)");
            return;
        }
        status.setText(ms.size() + " ماتش");
        int lastLeague = -1;
        for (JSONObject m : ms) {
            try {
                JSONObject lg = m.getJSONObject("league");
                if (lg.optInt("id") != lastLeague) {
                    lastLeague = lg.optInt("id");
                    TextView hd = tv(lg.optString("name") + " · " + lg.optString("country"), 13, true, GR);
                    list.addView(hd, lp(-1, -2, dp(18)));
                }
                JSONObject fx = m.getJSONObject("fixture");
                JSONObject teams = m.getJSONObject("teams");
                JSONObject th = teams.getJSONObject("home");
                JSONObject ta = teams.getJSONObject("away");
                final String home = th.getString("name");
                final String away = ta.getString("name");
                final int fid = fx.getInt("id");
                String time = fx.getString("date").substring(11, 16);
                String st = fx.getJSONObject("status").optString("short");
                JSONObject g = m.getJSONObject("goals");
                boolean live = st.equals("1H") || st.equals("2H") || st.equals("HT")
                        || st.equals("ET") || st.equals("BT") || st.equals("P") || st.equals("LIVE");
                String mid = g.isNull("home") ? time : g.optInt("home") + " - " + g.optInt("away");

                LinearLayout card = col();
                card.setBackground(rounded(CARD, 16));
                card.setPadding(dp(14), dp(12), dp(14), dp(12));

                String badge = live ? "● مباشر" : st.equals("FT") ? "سالا" : "";
                if (!badge.isEmpty()) {
                    TextView bd = tv(badge, 12, true, live ? RD : MU);
                    card.addView(bd);
                }

                LinearLayout teamsRow = new LinearLayout(this);
                teamsRow.setOrientation(LinearLayout.HORIZONTAL);
                teamsRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
                teamsRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView md = tv(mid, 20, true, GR);
                md.setGravity(Gravity.CENTER);
                md.setPadding(dp(6), 0, dp(6), 0);
                teamsRow.addView(teamCol(home, th.optString("logo")), new LinearLayout.LayoutParams(0, -2, 1));
                teamsRow.addView(md, new LinearLayout.LayoutParams(-2, -2));
                teamsRow.addView(teamCol(away, ta.optString("logo")), new LinearLayout.LayoutParams(0, -2, 1));
                card.addView(teamsRow, lp(-1, -2, dp(6)));

                final LinearLayout res = col();
                TextView pb = btn("تحليل وتوقع", FIELD, GR);
                pb.setOnClickListener(v -> predict(fid, home, away, res));
                card.addView(pb, lp(-1, -2, dp(12)));
                card.addView(res);
                list.addView(card, lp(-1, -2, dp(8)));
            } catch (Exception e) {
                // ماتش ببيانات ناقصة: كنتجاوزوه
            }
        }
    }

    LinearLayout teamCol(String name, String logoUrl) {
        LinearLayout c = col();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        c.addView(iv, new LinearLayout.LayoutParams(dp(46), dp(46)));
        logo(iv, logoUrl);
        TextView t = tv(name, 13, true, TX);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        c.addView(t, lp(-1, -2, dp(6)));
        return c;
    }

    void logo(final ImageView iv, final String url) {
        if (url == null || url.isEmpty()) return;
        Bitmap cached;
        synchronized (logos) { cached = logos.get(url); }
        if (cached != null) { iv.setImageBitmap(cached); return; }
        imgEx.execute(() -> {
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
                h.setConnectTimeout(10000);
                h.setReadTimeout(10000);
                InputStream in = h.getInputStream();
                final Bitmap bm = BitmapFactory.decodeStream(in);
                in.close();
                if (bm != null) {
                    synchronized (logos) { logos.put(url, bm); }
                    runOnUiThread(() -> iv.setImageBitmap(bm));
                }
            } catch (Exception e) {
                // الشعار ما تحملش، عادي
            }
        });
    }

    void predict(final int fid, final String home, final String away, final LinearLayout out) {
        out.removeAllViews();
        out.addView(tv("كنحلل...", 13, false, MU), lp(-2, -2, dp(8)));
        ex.execute(() -> {
            JSONObject resp = null;
            String error = null;
            try {
                JSONObject o = new JSONObject(get("predictions?fixture=" + fid));
                JSONArray arr = o.optJSONArray("response");
                if (arr == null || arr.length() == 0) error = "ما كاينش تحليل لهاد الماتش";
                else resp = arr.getJSONObject(0);
            } catch (Exception e) {
                error = "خطأ: " + e.getMessage();
            }
            final JSONObject fr = resp;
            final String fe = error;
            runOnUiThread(() -> render(out, home, away, fr, fe));
        });
    }

    void render(LinearLayout out, String home, String away, JSONObject r, String error) {
        out.removeAllViews();
        if (error != null) { out.addView(tv(error, 13, false, MU), lp(-2, -2, dp(8))); return; }
        JSONObject pr = r.optJSONObject("predictions");
        JSONObject pc = pr == null ? null : pr.optJSONObject("percent");
        if (pc == null) { out.addView(tv("ما كاينش تحليل لهاد الماتش", 13, false, MU), lp(-2, -2, dp(8))); return; }
        String sh = pc.optString("home"), sd = pc.optString("draw"), sa = pc.optString("away");

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setBackground(rounded(DR, 4));
        bar.setClipToOutline(true);
        bar.addView(seg(GR, pct(sh)));
        bar.addView(seg(DR, pct(sd)));
        bar.addView(seg(OR, pct(sa)));
        out.addView(bar, lp(-1, dp(8), dp(12)));

        LinearLayout lab = new LinearLayout(this);
        lab.setOrientation(LinearLayout.HORIZONTAL);
        lab.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        TextView l1 = tv(sh, 13, true, GR);
        l1.setGravity(Gravity.START);
        TextView l2 = tv("تعادل " + sd, 13, false, MU);
        l2.setGravity(Gravity.CENTER);
        TextView l3 = tv(sa, 13, true, OR);
        l3.setGravity(Gravity.END);
        lab.addView(l1, new LinearLayout.LayoutParams(0, -2, 1));
        lab.addView(l2, new LinearLayout.LayoutParams(0, -2, 1));
        lab.addView(l3, new LinearLayout.LayoutParams(0, -2, 1));
        out.addView(lab, lp(-1, -2, dp(6)));

        for (String line : analyse(r, home, away)) {
            out.addView(tv(line, 13, false, TX), lp(-1, -2, dp(8)));
        }
    }

    // تحليل مبني على بيانات API: الفورمة، الهجوم، الدفاع، المواجهات المباشرة
    ArrayList<String> analyse(JSONObject r, String home, String away) {
        ArrayList<String> L = new ArrayList<>();
        JSONObject pr = r.optJSONObject("predictions");
        JSONObject teams = r.optJSONObject("teams");
        JSONObject cmp = r.optJSONObject("comparison");
        JSONObject pc = pr == null ? null : pr.optJSONObject("percent");
        float ph = pc == null ? 0 : pct(pc.optString("home"));
        float pd = pc == null ? 0 : pct(pc.optString("draw"));
        float pa = pc == null ? 0 : pct(pc.optString("away"));
        JSONObject th = teams == null ? null : teams.optJSONObject("home");
        JSONObject ta = teams == null ? null : teams.optJSONObject("away");

        String fh = form(th), fa = form(ta);
        if (!fh.isEmpty() || !fa.isEmpty()) {
            L.add("📈 الفورمة: " + home + " " + icons(fh) + "  |  " + away + " " + icons(fa));
        }
        String gh = goalsLine(th), ga = goalsLine(ta);
        if (gh != null && ga != null) {
            L.add("⚽ آخر 5 ماتشات: " + home + " " + gh + "  |  " + away + " " + ga);
        }

        String[][] keys = {{"form", "💪 القوة الحالية"}, {"att", "🎯 الهجوم"},
                {"def", "🛡️ الدفاع"}, {"h2h", "⚔️ المواجهات المباشرة"}, {"total", "📊 المجموع"}};
        int ps = ph >= pa ? 1 : -1;
        int n = 0, agree = 0;
        for (String[] k : keys) {
            JSONObject o = cmp == null ? null : cmp.optJSONObject(k[0]);
            if (o == null) continue;
            float h = pct(o.optString("home")), a = pct(o.optString("away"));
            if (h == 0 && a == 0) continue;
            int side = Math.abs(h - a) < 10 ? 0 : (h > a ? 1 : -1);
            n++;
            if (side == ps) agree++;
            String t = side == 0 ? "متقارب" : "الأفضلية لـ " + (side > 0 ? home : away);
            L.add(k[1] + ": " + t + " (" + Math.round(h) + "% مقابل " + Math.round(a) + "%)");
        }

        String name = ph >= pa ? home : away;
        float top = Math.max(ph, pa);
        String v;
        if (pd >= 28 && Math.abs(ph - pa) < 12) {
            v = "ماتش متقارب والتعادل وارد بزاف";
        } else {
            v = (top >= 60 ? "أفضلية واضحة لـ " : "أفضلية خفيفة لـ ") + name;
            if (n > 0) v += " (" + agree + " من " + n + " مؤشرات كتصب فصالحو)";
        }
        L.add("🧠 الخلاصة: " + v);

        String uo = pr == null ? "" : pr.optString("under_over");
        if (!uo.isEmpty() && !uo.equals("null")) {
            L.add("🥅 الأهداف: متوقع " + (uo.startsWith("-") ? "أقل من " : "أكثر من ")
                    + uo.replace("-", "").replace("+", ""));
        }
        String adv = pr == null ? "" : pr.optString("advice");
        if (!adv.isEmpty() && !adv.equals("null")) L.add("💡 " + adv);
        L.add("هادشي احتمالات مبنية على الإحصائيات، ماشي ضمان.");
        return L;
    }

    String form(JSONObject t) {
        if (t == null) return "";
        JSONObject lg = t.optJSONObject("league");
        if (lg == null) return "";
        String f = lg.optString("form");
        if (f == null || f.equals("null")) return "";
        return f.length() > 5 ? f.substring(f.length() - 5) : f;
    }

    String icons(String f) {
        if (f.isEmpty()) return "—";
        StringBuilder sb = new StringBuilder();
        for (char c : f.toCharArray()) sb.append(c == 'W' ? "✅" : c == 'D' ? "➖" : c == 'L' ? "❌" : "");
        return sb.toString();
    }

    String goalsLine(JSONObject t) {
        try {
            JSONObject g = t.getJSONObject("last_5").getJSONObject("goals");
            String f = g.getJSONObject("for").optString("average");
            String a = g.getJSONObject("against").optString("average");
            return "سجل " + f + " وتدخل " + a;
        } catch (Exception e) {
            return null;
        }
    }

    View seg(int color, float w) {
        View v = new View(this);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, -1, w));
        return v;
    }

    float pct(String s) {
        try { return Float.parseFloat(s.replace("%", "").trim()); } catch (Exception e) { return 0f; }
    }

    String get(String path) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setRequestProperty("x-apisports-key", key());
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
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

    TextView tv(String s, int sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    TextView btn(String s, int bg, int fg) {
        TextView t = tv(s, 14, true, fg);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), dp(10), dp(14), dp(10));
        t.setBackground(rounded(bg, 12));
        return t;
    }

    GradientDrawable rounded(int color, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    LinearLayout.LayoutParams lp(int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = top;
        return p;
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
