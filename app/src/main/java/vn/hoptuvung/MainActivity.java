package vn.hoptuvung;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import java.io.*;
import java.util.*;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.webkit.*;
import java.util.Locale;

public class MainActivity extends Activity {
  private TextToSpeech tts;
  private WebView web;
  private android.view.View tabs;
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    tts = new TextToSpeech(this, status -> runOnUiThread(() -> { if (web != null) web.evaluateJavascript("if(S.v==='home')render()", null); }));
    WebView w = new WebView(this);
    web = w;
    w.getSettings().setJavaScriptEnabled(true);
    w.getSettings().setDomStorageEnabled(true);
    w.addJavascriptInterface(this, "Android");
    android.widget.LinearLayout root = new android.widget.LinearLayout(this);
    root.setOrientation(android.widget.LinearLayout.VERTICAL);
    root.addView(w, new android.widget.LinearLayout.LayoutParams(-1, 0, 1));
    tabs = Tabs.create(this, 0, n -> web.evaluateJavascript("openTab(" + n + ")", null));
    root.addView(tabs);
    setContentView(root);
    w.loadUrl("file:///android_asset/index.html");
  }
  @JavascriptInterface public void speak(String text, String lang, float rate, float pitch, String voice) {
    tts.setLanguage(Locale.forLanguageTag(lang));
    tts.setSpeechRate(rate);
    tts.setPitch(pitch);
    try {
      for (Voice v : tts.getVoices()) if (v.getName().equals(voice)) tts.setVoice(v);
    } catch (Exception e) {}
    tts.speak(text, TextToSpeech.QUEUE_ADD, null, text);
  }
  @JavascriptInterface public String voices(String lang) {
    org.json.JSONArray a = new org.json.JSONArray();
    try {
      for (Voice v : tts.getVoices())
        if (v.getLocale().toLanguageTag().equals(lang) && !v.isNetworkConnectionRequired()) a.put(v.getName());
    } catch (Exception e) {}
    return a.toString();
  }
  // Thứ tự quyết định mã yêu cầu chọn file, chỉ được thêm vào cuối
  private static final String[] CODES = {"en", "nl", "fr", "de", "es", "it", "pt", "ru", "zh", "ja", "ko", "th", "vi"};
  private static final String[] FILES = {"anh", "ha-lan", "phap", "duc", "tay-ban-nha", "y", "bo-dao-nha", "nga", "trung", "nhat", "han", "thai", "viet"};
  private final Map<String, String> pending = new HashMap<>();
  private Uri saved(String lg) { String s = getPreferences(0).getString("xlsx_" + lg, null); return s == null ? null : Uri.parse(s); }
  private void js(String fn, String arg) {
    runOnUiThread(() -> web.evaluateJavascript(fn + "(" + org.json.JSONObject.quote(arg) + ")", null));
  }
  private void pick(String action, int code) {
    Intent i = new Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType(code % 10 == 1 ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" : "*/*");
    if (code % 10 == 1) i.putExtra(Intent.EXTRA_TITLE, "owordw-tieng-" + FILES[code / 10] + ".xlsx");
    runOnUiThread(() -> startActivityForResult(i, code));
  }
  private static int base(String lg) { return Math.max(0, Arrays.asList(CODES).indexOf(lg)) * 10; }
  @JavascriptInterface public void driveBackup(String json, String lg) {
    pending.put(lg, json);
    Uri u = saved(lg);
    if (u == null) pick(Intent.ACTION_CREATE_DOCUMENT, base(lg) + 1); else write(u, lg);
  }
  @JavascriptInterface public void driveRestore(String lg) {
    Uri u = saved(lg);
    if (u == null) pick(Intent.ACTION_OPEN_DOCUMENT, base(lg) + 2); else read(u, "load", lg);
  }
  @JavascriptInterface public void importFile() { pick(Intent.ACTION_OPEN_DOCUMENT, 3); }
  @JavascriptInterface public boolean driveReady(String lg) { return saved(lg) != null; }
  @Override protected void onResume() { super.onResume(); if (web != null) web.evaluateJavascript("window.importInbox&&importInbox();window.autoBackup&&autoBackup()", null); }
  @JavascriptInterface public void driveForget(String lg) { getPreferences(0).edit().remove("xlsx_" + lg).apply(); }
  private void write(Uri u, String lg) {
    final String json = pending.get(lg);
    if (json == null) return;
    new Thread(() -> {
      synchronized (MainActivity.this) {
        try (OutputStream o = getContentResolver().openOutputStream(u, "wt")) {
          o.write(toXlsx(json));
          o.close();
          js("driveDone", lg);
        } catch (Exception e) {
          js("driveMsg", "Không ghi được file. Hãy thử lại hoặc bấm Đổi file Drive.");
        }
      }
    }).start();
  }
  private void read(Uri u, String fn, String lg) {
    new Thread(() -> {
      try (InputStream in = getContentResolver().openInputStream(u)) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
        byte[] d = b.toByteArray();
        js(fn, d.length > 1 && d[0] == 'P' && d[1] == 'K' ? fromXlsx(d) : b.toString("UTF-8"));
      } catch (Exception e) {
        if (fn.equals("load")) driveForget(lg);
        js("driveMsg", "Không đọc được file. Hãy bấm lại để chọn file.");
      }
    }).start();
  }
  @Override protected void onActivityResult(int code, int result, Intent data) {
    if (result != RESULT_OK || data == null) return;
    Uri u = data.getData();
    if (code == 3) { read(u, "merge", ""); return; }
    String lg = CODES[code / 10];
    try {
      getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
      getPreferences(0).edit().putString("xlsx_" + lg, u.toString()).apply();
    } catch (Exception e) {}
    if (code % 10 == 1) write(u, lg);
    if (code % 10 == 2) read(u, "load", lg);
  }
  private byte[] toXlsx(String json) throws Exception {
    org.json.JSONArray a = new org.json.JSONObject(json).getJSONArray("sheets");
    List<String> names = new ArrayList<>();
    List<List<List<String>>> sheets = new ArrayList<>();
    for (int i = 0; i < a.length(); i++) {
      names.add(a.getJSONObject(i).getString("name"));
      org.json.JSONArray rows = a.getJSONObject(i).getJSONArray("rows");
      List<List<String>> out = new ArrayList<>();
      for (int r = 0; r < rows.length(); r++) {
        List<String> cells = new ArrayList<>();
        for (int c = 0; c < rows.getJSONArray(r).length(); c++) cells.add(rows.getJSONArray(r).getString(c));
        out.add(cells);
      }
      sheets.add(out);
    }
    return Xlsx.write(names, sheets);
  }
  private String fromXlsx(byte[] data) throws Exception {
    List<String> names = new ArrayList<>();
    List<List<List<String>>> sheets = new ArrayList<>();
    Xlsx.read(data, names, sheets);
    org.json.JSONArray a = new org.json.JSONArray();
    for (int i = 0; i < names.size(); i++) {
      org.json.JSONArray rows = new org.json.JSONArray();
      for (List<String> r : sheets.get(i)) rows.put(new org.json.JSONArray(r));
      a.put(new org.json.JSONObject().put("name", names.get(i)).put("rows", rows));
    }
    return new org.json.JSONObject().put("sheets", a).toString();
  }
  @Override public void onBackPressed() {
    web.evaluateJavascript("window.goBack ? goBack() : false", r -> { if (!"true".equals(r)) finishAffinity(); });
  }
  @JavascriptInterface public void showTabs(boolean show) {
    runOnUiThread(() -> tabs.setVisibility(show ? android.view.View.VISIBLE : android.view.View.GONE));
  }
  @JavascriptInterface public void openWeb(int tab, String lg, String langs) { runOnUiThread(() -> {
    startActivity(new Intent(this, tab == 2 ? Reader.class : tab == 3 ? Tube.class : tab == 4 ? Ai.class : Browser.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION)
      .putExtra("lg", lg).putExtra("langs", langs));
    overridePendingTransition(0, 0);
  }); }
  @JavascriptInterface public String takeInbox() {
    android.content.SharedPreferences p = getSharedPreferences("reader", 0);
    String s = p.getString("inbox", "[]");
    p.edit().remove("inbox").apply();
    return s;
  }
  @JavascriptInterface public void stop() { tts.stop(); }
  @Override protected void onDestroy() { tts.shutdown(); super.onDestroy(); }
}
