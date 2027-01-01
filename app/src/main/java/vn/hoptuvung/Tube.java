package vn.hoptuvung;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import org.json.*;

// Tab YouTube: video ở trên, phụ đề chọn được ở dưới
public class Tube extends Browser {
  WebView panel;
  LinearLayout subs, searchRow;
  Button ccButton;
  final Handler timer = new Handler(Looper.getMainLooper());
  Captions captions = new Captions();
  String video = "", trackUrl = "";
  boolean full, panelReady, changed, running;
  int videoHeight, ticks;
  View fullView;
  WebChromeClient.CustomViewCallback fullDone;

  // Bỏ quảng cáo khỏi dữ liệu trả về, ẩn khung quảng cáo, và tua hết quảng cáo còn lọt
  static final String BLOCK = "(function(){if(window.__ow)return;window.__ow=1;"
    + "function cut(o){if(o&&typeof o=='object'){delete o.adPlacements;delete o.adSlots;delete o.playerAds;if(o.playerResponse)cut(o.playerResponse)}return o}"
    + "var p=JSON.parse;JSON.parse=function(){return cut(p.apply(this,arguments))};"
    + "var j=Response.prototype.json;Response.prototype.json=function(){return j.call(this).then(cut)};"
    + "cut(window.ytInitialPlayerResponse);"
    + "var muted=false,rate=1,was=false;"
    + "setInterval(function(){var m=document.getElementById('movie_player'),v=document.querySelector('video');if(!m||!v)return;"
    + "var ad=m.classList.contains('ad-showing');"
    + "if(ad){if(!was){muted=v.muted;rate=v.playbackRate;was=true}v.muted=true;v.playbackRate=16;"
    + "if(isFinite(v.duration))v.currentTime=v.duration;"
    + "document.querySelectorAll('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button').forEach(function(b){b.click()})}"
    + "else if(was){was=false;v.muted=muted;v.playbackRate=rate}},300)})()";

  static final String STYLE = "(function(){var s=document.getElementById('ow-css');if(!s){s=document.createElement('style');s.id='ow-css';"
    + "(document.head||document.documentElement).appendChild(s)}"
    + "var c='ytm-promoted-sparkles-web-renderer,ytm-promoted-video-renderer,ytm-companion-ad-renderer,ytm-companion-slot,ad-slot-renderer,"
    + "ytm-ad-slot-renderer,ytm-rich-item-renderer:has(ad-slot-renderer),ytm-statement-banner-renderer,ytm-mealbar-promo-renderer{display:none!important}';"
    + "if(location.pathname=='/watch')c+='ytm-mobile-topbar-renderer,header.mobile-topbar-header,ytm-pivot-bar-renderer,"
    + "ytm-slim-video-metadata-section-renderer,ytm-item-section-renderer,ytm-comments-entry-point-header-renderer,"
    + "ytm-engagement-panel,ytm-single-column-watch-next-results-renderer{display:none!important}"
    + "#player-container-id,.player-container{top:0!important}.watch-below-the-player{display:none!important}';"
    + "if(s.textContent!=c)s.textContent=c})()";

  // Đọc thời gian, chiều cao khung video và phụ đề đang hiện
  static final String STATE = "(function(){var v=document.querySelector('video'),m=document.getElementById('movie_player');"
    + "if(!v||!m)return null;var l=[];if(!m.classList.contains('ad-showing'))"
    + "document.querySelectorAll('.caption-visual-line').forEach(function(x){l.push(x.textContent)});"
    + "return {t:v.currentTime,h:Math.round(m.getBoundingClientRect().bottom),ad:m.classList.contains('ad-showing'),l:l}})()";

  static final String PAGE = "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><style>"
    + "body{font:18px/1.55 sans-serif;margin:0;padding:6px 10px 40vh;color:#1d2b2e;background:#fff}"
    + "div.l{display:flex;gap:10px;padding:7px 6px;border-radius:10px}div.on{background:#d9eff1}"
    + "a{user-select:none;-webkit-user-select:none;text-decoration:none;color:#0f6e78;font-size:13px;font-weight:bold;min-width:48px;padding-top:3px}"
    + "p{margin:0;flex:1}#hint{color:#667;font-size:15px;padding:8px}"
    + "@media(prefers-color-scheme:dark){body{background:#101c20;color:#e4f0f2}div.on{background:#274a54}a{color:#5cc3cc}#hint{color:#9ab}}</style>"
    + "<div id=hint></div><div id=box></div><script>var box=document.getElementById('box'),cur=-1,touched=0,times=[];"
    + "function set(a,hint){if(String(getSelection()))return false;document.getElementById('hint').textContent=a.length?'':hint;"
    + "box.textContent='';times=[];a.forEach(function(x){var d=document.createElement('div');d.className='l';"
    + "var k=document.createElement('a'),s=Math.floor(x[0]);k.textContent='▶ '+Math.floor(s/60)+':'+('0'+s%60).slice(-2);k.href='ow://seek/'+x[0];"
    + "var p=document.createElement('p');p.textContent=x[1];d.appendChild(k);d.appendChild(p);box.appendChild(d);times.push(x[0])});cur=-1;return true}"
    + "function now(t){var i=-1;while(i+1<times.length&&times[i+1]<=t+0.3)i++;if(i==cur)return;"
    + "if(box.children[cur])box.children[cur].className='l';cur=i;var d=box.children[i];if(!d)return;d.className='l on';"
    + "if(!String(getSelection())&&Date.now()-touched>4000)d.scrollIntoView({block:'center',behavior:'smooth'})}"
    + "addEventListener('touchmove',function(){touched=Date.now()});var had=false;"
    + "document.addEventListener('selectionchange',function(){var h=!!String(getSelection());if(h&&!had)location.href='ow://pause';had=h})</script>";

  @Override int tabIndex() { return 3; }

  @Override void arrange(LinearLayout root, LinearLayout top, LinearLayout bottom) {
    searchRow = top;
    address.setHint(T("Tìm video hoặc dán link YouTube"));
    bottom.getChildAt(0).setVisibility(View.GONE);
    folderBar.setMaxLines(1);
    folderBar.setText("📁 " + folderName() + "  ▾");
    ViewGroup.LayoutParams chip = folderBar.getLayoutParams();
    chip.height = dp(42);
    folderBar.setLayoutParams(chip);

    subs = column();
    ccButton = button(T("Bật phụ đề (CC)"), () -> captionsOn());
    ccButton.setAllCaps(false);
    subs.addView(ccButton, new LinearLayout.LayoutParams(-1, dp(44)));
    panel = new WebView(this);
    panel.getSettings().setJavaScriptEnabled(true);
    panel.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        Uri u = r.getUrl();
        if ("pause".equals(u.getHost())) play("v.pause()");
        else if ("seek".equals(u.getHost())) {
          try { play("v.currentTime=" + Double.parseDouble(u.getLastPathSegment()) + ";v.play()"); } catch (Exception e) {}
        }
        return true;
      }
      @Override public void onPageFinished(WebView v, String url) { panelReady = true; draw(); }
    });
    panel.loadDataWithBaseURL(null, PAGE, "text/html", "UTF-8", null);
    subs.addView(panel, new LinearLayout.LayoutParams(-1, 0, 1));
    subs.setVisibility(View.GONE);
    root.addView(subs, root.indexOfChild(bottom), new LinearLayout.LayoutParams(-1, 0, 1));
  }

  @Override void showFolder() {
    super.showFolder();
    if (subs != null) folderBar.setText("📁 " + folderName() + "  ▾");
  }

  @Override void start() {
    android.webkit.WebChromeClient chrome = new WebChromeClient() {
      @Override public void onShowCustomView(View view, CustomViewCallback done) {
        fullView = view;
        fullDone = done;
        view.setBackgroundColor(0xff000000);
        ((ViewGroup) getWindow().getDecorView()).addView(view, new ViewGroup.LayoutParams(-1, -1));
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
      }
      @Override public void onHideCustomView() {
        if (fullView == null) return;
        ((ViewGroup) getWindow().getDecorView()).removeView(fullView);
        fullView = null;
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        fullDone.onCustomViewHidden();
      }
    };
    web.setWebChromeClient(chrome);
    web.loadUrl(prefs.getString("yt_last", "https://m.youtube.com/"));
  }

  @Override void go() {
    String s = address.getText().toString().trim();
    if (s.isEmpty()) return;
    Uri u = Uri.parse(s.startsWith("http") ? s.replaceFirst("^http:", "https:") : "https://" + s);
    String url = youtube(u) ? u.toString() : "https://m.youtube.com/results?search_query=" + Uri.encode(s);
    address.setText("");
    address.clearFocus();
    ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(), 0);
    web.loadUrl(url);
  }

  static boolean youtube(Uri u) {
    String h = String.valueOf(u.getHost());
    return h.equals("youtu.be") || h.equals("youtube.com") || h.endsWith(".youtube.com");
  }

  // Tab này chỉ đi trong YouTube và trang đồng ý cookie của Google
  @Override boolean allow(Uri u) { return youtube(u) || String.valueOf(u.getHost()).endsWith(".google.com"); }

  // Chạy trên luồng nền cho mọi yêu cầu mạng của trang
  @Override WebResourceResponse local(Uri u) {
    String host = String.valueOf(u.getHost()), path = String.valueOf(u.getPath());
    if (path.equals("/api/timedtext")) {
      String url = u.toString();
      timer.post(() -> fetchTrack(url));
    }
    if (path.startsWith("/pagead/") || path.equals("/api/stats/ads") || path.equals("/ptracking")
        || host.endsWith("doubleclick.net") || host.endsWith("googlesyndication.com") || host.endsWith("googleadservices.com"))
      return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
    return null;
  }

  @Override void pageStarted() { web.evaluateJavascript(BLOCK, null); }
  @Override void pageDone() { web.evaluateJavascript(BLOCK, null); web.evaluateJavascript(STYLE, null); }

  // YouTube đổi video mà không tải lại trang nên theo dõi địa chỉ
  @Override void visited(String url) {
    Uri u = Uri.parse(url);
    String next = "/watch".equals(u.getPath()) ? String.valueOf(u.getQueryParameter("v")) : "";
    if (youtube(u)) prefs.edit().putString("yt_last", url).apply();
    if (!next.equals(video)) {
      video = next;
      trackUrl = "";
      reset();
    }
    boolean watch = !video.isEmpty();
    searchRow.setVisibility(watch ? View.GONE : View.VISIBLE);
    subs.setVisibility(watch ? View.VISIBLE : View.GONE);
    if (watch) height(videoHeight > 0 ? videoHeight : getResources().getDisplayMetrics().widthPixels * 9 / 16);
    else height(0);
    web.evaluateJavascript(STYLE, null);
  }

  // 0 nghĩa là trang YouTube chiếm hết phần còn lại
  void height(int px) {
    LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) web.getLayoutParams();
    int h = px;
    float weight = px == 0 ? 1 : 0;
    if (p.height == h && p.weight == weight) return;
    p.height = h;
    p.weight = weight;
    web.setLayoutParams(p);
  }

  void reset() {
    captions = new Captions();
    full = false;
    changed = true;
    ticks = 0;
    draw();
  }

  void draw() {
    if (!panelReady) return;
    JSONArray a = new JSONArray();
    try { for (Captions.Line l : captions.lines) a.put(new JSONArray().put(l.t).put(l.s)); } catch (JSONException e) {}
    String hint = T("Bấm nút CC để hiện phụ đề. Video không có CC thì không có chữ để chọn.");
    changed = true;
    panel.evaluateJavascript("set(" + a + "," + JSONObject.quote(hint) + ")", r -> changed = !"true".equals(r));
    ccButton.setVisibility(captions.lines.isEmpty() ? View.VISIBLE : View.GONE);
  }

  // Tải trọn bản phụ đề mà trình phát vừa yêu cầu, để xem được cả câu trước và sau
  void fetchTrack(String url) {
    if (video.isEmpty() || url.equals(trackUrl)) return;
    trackUrl = url;
    String id = video;
    String target = url.replaceAll("&fmt=[^&]*", "") + "&fmt=json3";
    String agent = web.getSettings().getUserAgentString();
    new Thread(() -> {
      try {
        HttpURLConnection c = (HttpURLConnection) new URL(target).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", agent);
        String cookie = android.webkit.CookieManager.getInstance().getCookie(target);
        if (cookie != null) c.setRequestProperty("Cookie", cookie);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) {
          byte[] b = new byte[8192];
          for (int n; (n = in.read(b)) > 0 && out.size() < 4_000_000; ) out.write(b, 0, n);
        }
        JSONArray events = new JSONObject(out.toString("UTF-8")).getJSONArray("events");
        Captions all = new Captions();
        for (int i = 0; i < events.length(); i++) {
          JSONObject e = events.getJSONObject(i);
          JSONArray segs = e.optJSONArray("segs");
          if (segs == null) continue;
          StringBuilder s = new StringBuilder();
          for (int k = 0; k < segs.length(); k++) s.append(segs.getJSONObject(k).optString("utf8"));
          all.join(e.optLong("tStartMs") / 1000.0, s.toString());
        }
        if (!all.lines.isEmpty()) timer.post(() -> {
          if (!id.equals(video)) return;
          captions = all;
          full = true;
          draw();
        });
      } catch (Exception e) {} // không tải được thì vẫn chép từng dòng đang hiện
    }).start();
  }

  void captionsOn() {
    String js = "(function(){var m=document.getElementById('movie_player');if(!m)return 0;"
      + "try{m.loadModule('captions');var a=m.getOption('captions','tracklist')||[];"
      + "var t=a.find(function(x){return String(x.languageCode).indexOf(" + JSONObject.quote(lg) + ")==0})||a[0];"
      + "if(t){m.setOption('captions','track',t);return 1}}catch(e){}"
      + "var b=document.querySelector('.ytp-subtitles-button,button[aria-label*=\"aption\"],button[aria-label*=\"ubtitle\"]');"
      + "if(b){if(b.getAttribute('aria-pressed')!='true')b.click();return 1}return 2})()";
    web.evaluateJavascript(js, r -> {
      if (!"1".equals(r)) toast(T("Hãy chạm vào video rồi bấm nút CC"));
      else play("v.play()");
    });
  }

  void play(String action) { web.evaluateJavascript("(function(){var v=document.querySelector('video');if(v){" + action + "}})()", null); }

  void tick() {
    if (!running) return;
    timer.postDelayed(() -> tick(), 300);
    if (video.isEmpty()) return;
    web.evaluateJavascript(STATE, r -> {
      try {
        if (r == null || r.equals("null")) return;
        JSONObject o = new JSONObject(r);
        int h = Math.round(o.optInt("h") * getResources().getDisplayMetrics().density);
        int width = getResources().getDisplayMetrics().widthPixels;
        if (h > width / 3 && h <= width) { videoHeight = h; height(h); }
        if (o.optBoolean("ad") || video.isEmpty()) return;
        double t = o.optDouble("t");
        JSONArray l = o.getJSONArray("l");
        boolean more = false;
        if (!full) for (int i = 0; i < l.length(); i++) more |= captions.see(t, l.getString(i));
        if (more || changed) draw();
        panel.evaluateJavascript("now(" + t + ")", null);
        // Tự bật phụ đề một lần khi mở video
        if (++ticks == 8 && captions.lines.isEmpty()) captionsOn();
        if (ticks % 10 == 0) web.evaluateJavascript(STYLE, null);
      } catch (JSONException e) {}
    });
  }

  @Override WebView source() { return panel; }
  @Override void beforeUse() { play("v.pause()"); }

  @Override void langPicked() {
    trackUrl = "";
    reset();
    if (!video.isEmpty()) captionsOn();
  }
  @Override void languageChanged() { langPicked(); }

  @Override protected void onResume() {
    super.onResume();
    web.onResume();
    if (!running) { running = true; tick(); }
  }

  @Override protected void onPause() {
    play("v.pause()");
    running = false;
    timer.removeCallbacksAndMessages(null);
    super.onPause();
  }

  @Override public void onBackPressed() {
    if (fullView != null) web.evaluateJavascript("document.exitFullscreen()", null);
    else super.onBackPressed();
  }

  @Override protected void onDestroy() {
    if (panel != null) panel.destroy();
    super.onDestroy();
  }
}
