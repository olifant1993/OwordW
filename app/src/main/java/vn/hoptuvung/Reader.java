package vn.hoptuvung;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.View;
import android.webkit.WebResourceResponse;
import android.widget.*;
import java.io.*;
import org.json.*;

/** Tab đọc sách và tài liệu, dùng chung công cụ đọc và dịch của tab Web. */
public class Reader extends Browser {
  private static final String BASE = "https://appassets.androidplatform.net/";
  private static final int PICK = 7;
  private volatile Uri file;
  private volatile String kind = "";
  private ScrollView home;
  private LinearLayout recent;
  private TextView title;

  @Override int tabIndex() { return 2; }

  @Override void arrange(LinearLayout root, LinearLayout top, LinearLayout bottom) {
    top.removeAllViews();
    top.addView(button("‹", () -> showList()), new LinearLayout.LayoutParams(dp(48), -2));
    title = tap("PDF / Word", 16, null);
    top.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
    top.addView(button("⚙", () -> settings()), new LinearLayout.LayoutParams(dp(48), -2));
    bottom.removeViewAt(0); // không cần chế độ đọc sạch
    recent = column();
    recent.setPadding(dp(14), dp(8), dp(14), dp(8));
    home = new ScrollView(this);
    home.addView(recent);
    root.addView(home, root.indexOfChild(web), new LinearLayout.LayoutParams(-1, 0, 1));
    web.getSettings().setBuiltInZoomControls(true);
  }

  @Override void start() { showList(); }
  @Override void languageChanged() {}

  private JSONArray history() {
    try { return new JSONArray(prefs.getString("docs", "[]")); } catch (JSONException e) { return new JSONArray(); }
  }

  private static String extension(String name) {
    return name.substring(name.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT);
  }

  private static String icon(String ext) {
    if (ext.equals("pdf")) return "📕 ";
    if (ext.equals("docx") || ext.equals("odt")) return "📘 ";
    return ext.equals("epub") || ext.startsWith("fb") || ext.startsWith("mobi") || ext.startsWith("azw") || ext.equals("prc") ? "📗 " : "📄 ";
  }

  // Nhớ vị trí đang đọc của từng file
  private void keepPlace() {
    if (file != null && web.getVisibility() == View.VISIBLE && web.getScrollY() > 0)
      prefs.edit().putLong("pos_" + file, web.getScrollY()).apply();
  }

  @Override void pageDone() {
    final Uri opened = file;
    final int y = (int) prefs.getLong("pos_" + opened, 0);
    if (y > 0) web.postDelayed(() -> { if (opened == file && web.getScrollY() == 0) web.scrollTo(0, y); }, 800);
  }

  @Override protected void onPause() { keepPlace(); super.onPause(); }

  private void showList() {
    keepPlace();
    tts.stop();
    web.setVisibility(View.GONE);
    home.setVisibility(View.VISIBLE);
    title.setText("PDF / Word");
    recent.removeAllViews();
    TextView open = tap(T("＋ Mở file từ máy"), 17, () -> pick());
    open.setGravity(android.view.Gravity.CENTER);
    open.setTextColor(0xffffffff);
    open.setBackground(shape(0xff0f6e78, 0xff0f6e78, 24));
    recent.addView(open, new LinearLayout.LayoutParams(-1, dp(52)));
    JSONArray list = history();
    recent.addView(label(list.length() == 0 ? T("Chưa mở file nào. Hỗ trợ PDF, EPUB, Word và nhiều định dạng khác.")
      : T("File đã mở gần đây (giữ để bỏ khỏi danh sách)")));
    for (int i = 0; i < list.length(); i++) {
      final JSONObject o = list.optJSONObject(i);
      String name = o.optString("n");
      TextView row = tap(icon(extension(name)) + name,
        16, () -> show(Uri.parse(o.optString("u")), o.optString("n")));
      row.setBackground(shape(0xffffffff, 0xffc3d2d7, 12));
      row.setTextColor(0xff14323a);
      row.setOnLongClickListener(v -> { forget(o.optString("u")); return true; });
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(56));
      p.setMargins(0, dp(8), 0, 0);
      recent.addView(row, p);
    }
  }

  private void forget(String uri) {
    new AlertDialog.Builder(this).setMessage(T("Bỏ file này khỏi danh sách? File trong máy không bị xóa."))
      .setPositiveButton(T("Bỏ"), (d, i) -> { remember(uri, null); showList(); })
      .setNegativeButton(T("Hủy"), null).show();
  }

  // Đưa file lên đầu danh sách; name == null nghĩa là bỏ khỏi danh sách
  private void remember(String uri, String name) {
    try {
      JSONArray old = history(), next = new JSONArray();
      if (name != null) next.put(new JSONObject().put("u", uri).put("n", name));
      for (int i = 0; i < old.length() && next.length() < 20; i++)
        if (!old.optJSONObject(i).optString("u").equals(uri)) next.put(old.optJSONObject(i));
      prefs.edit().putString("docs", next.toString()).apply();
    } catch (JSONException e) { toast(T("Không lưu được")); }
  }

  private void pick() {
    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
    startActivityForResult(i, PICK);
  }

  @Override protected void onActivityResult(int code, int result, Intent data) {
    if (code != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
    Uri u = data.getData();
    try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception e) {}
    show(u, nameOf(u));
  }

  private String nameOf(Uri u) {
    try (Cursor c = getContentResolver().query(u, null, null, null, null)) {
      if (c != null && c.moveToFirst()) {
        int at = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
        if (at >= 0) return c.getString(at);
      }
    } catch (Exception e) {}
    return String.valueOf(u.getLastPathSegment());
  }

  private void show(Uri u, String name) {
    try (InputStream in = getContentResolver().openInputStream(u)) {
      if (in == null) throw new IOException();
    } catch (Exception e) { toast(T("Không mở được file này")); remember(u.toString(), null); showList(); return; }
    String type = String.valueOf(getContentResolver().getType(u)), ext = extension(name);
    if (ext.equals("pdf") || type.equals("application/pdf")) kind = "pdf";
    else if (Books.TYPES.contains(ext)) kind = ext;
    else if (type.equals("application/epub+zip")) kind = "epub";
    else if (type.startsWith("text/")) kind = "txt";
    else { toast(T("Định dạng này chưa được hỗ trợ")); return; }
    keepPlace();
    file = u;
    remember(u.toString(), name);
    title.setText(name);
    home.setVisibility(View.GONE);
    web.setVisibility(View.VISIBLE);
    dropHistory = true;
    String stamp = "?v=" + System.currentTimeMillis();
    web.loadUrl(BASE + (kind.equals("pdf") ? "viewer.html" + stamp + "&err=" + Uri.encode(T("Không mở được file này")) : "page" + stamp));
  }

  // Trang xem và nội dung file được phục vụ ngay trong app, không đi ra mạng
  @Override WebResourceResponse local(Uri url) {
    if (!"appassets.androidplatform.net".equals(url.getHost())) return null;
    String path = String.valueOf(url.getPath()).substring(1);
    try {
      if (path.equals("doc")) return new WebResourceResponse("application/pdf", null, getContentResolver().openInputStream(file));
      if (path.equals("page")) {
        String html;
        try (InputStream in = getContentResolver().openInputStream(file)) {
          html = Books.render(kind, in);
        } catch (Exception | OutOfMemoryError | StackOverflowError e) {
          html = Docx.page("<p>" + T("Không mở được file này") + " (" + String.valueOf(e.getMessage()).replace("<", "") + ")</p>");
        }
        return new WebResourceResponse("text/html", "UTF-8", new ByteArrayInputStream(html.getBytes("UTF-8")));
      }
      String mime = path.endsWith(".mjs") || path.endsWith(".js") ? "text/javascript" : path.endsWith(".html") ? "text/html"
        : path.endsWith(".wasm") ? "application/wasm" : "application/octet-stream";
      InputStream data = path.indexOf('/') < 0 ? getAssets().open("pdfjs/" + path) : packed(path);
      return new WebResourceResponse(mime, null, data);
    } catch (Exception e) { return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0])); }
  }

  // Font và bảng mã được gói chung một file để dự án không có quá nhiều file
  private InputStream packed(String path) throws IOException {
    java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(getAssets().open("pdfjs/data.zip"));
    for (java.util.zip.ZipEntry e; (e = zip.getNextEntry()) != null; )
      if (e.getName().equals(path)) return zip;
    zip.close();
    throw new FileNotFoundException(path);
  }

  @Override public void onBackPressed() {
    if (home.getVisibility() != View.VISIBLE) showList(); else openWords();
  }
}
