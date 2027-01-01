package vn.hoptuvung;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.*;
import android.widget.*;
import org.json.*;

// Tab AI: trò chuyện với Gemini hoặc ChatGPT bằng tài khoản của người dùng
public class Ai extends Browser {
  static final String[] NAMES = {"Gemini", "ChatGPT"};
  static final String[] HOMES = {"https://gemini.google.com/app", "https://chatgpt.com/"};
  final Button[] tabs = new Button[2];
  final Handler timer = new Handler(Looper.getMainLooper());
  String pending;
  int tries;

  // Điền câu hỏi vào ô chat; chỉ chạy đúng trên hai trang này
  static final String FILL = "(function(t){if(!/^(gemini\\.google\\.com|chatgpt\\.com)$/.test(location.hostname))return 0;"
    + "var e=document.querySelector('rich-textarea .ql-editor,#prompt-textarea,div[contenteditable=true][role=textbox],textarea');"
    + "if(!e)return 0;e.focus();"
    + "if(e.tagName=='TEXTAREA'){Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype,'value').set.call(e,t);"
    + "e.dispatchEvent(new Event('input',{bubbles:true}))}"
    + "else{document.execCommand('selectAll');document.execCommand('insertText',false,t)}"
    + "return (e.value||e.innerText||'').trim()?1:0})";

  static final String SEND = "(function(){if(!/^(gemini\\.google\\.com|chatgpt\\.com)$/.test(location.hostname))return 0;"
    + "var b=document.querySelector('button[data-testid=send-button],#composer-submit-button:not([data-testid=stop-button]),"
    + "button.send-button:not(.stop),button[aria-label*=\"Send\"],button[aria-label*=\"Gửi\"]');"
    + "if(!b||b.disabled||b.getAttribute('aria-disabled')=='true')return 0;b.click();return 1})()";

  int service() { return prefs.getInt("ai", 0); }

  @Override int tabIndex() { return 4; }

  @Override void arrange(LinearLayout root, LinearLayout top, LinearLayout bottom) {
    address.setVisibility(View.GONE);
    folderBar.setVisibility(View.GONE);
    bottom.getChildAt(0).setVisibility(View.GONE);
    for (int i = 0; i < 2; i++) {
      final int n = i;
      tabs[i] = button(NAMES[i], () -> choose(n));
      tabs[i].setAllCaps(false);
      top.addView(tabs[i], i, new LinearLayout.LayoutParams(0, dp(42), 1));
    }
    mark();
  }

  void mark() {
    for (int i = 0; i < 2; i++) {
      boolean on = i == service();
      tabs[i].setBackground(shape(on ? 0xff0f6e78 : 0xffcde5e8, 0xff0f6e78, 12));
      tabs[i].setTextColor(on ? 0xffffffff : 0xff0b525a);
    }
  }

  void choose(int n) {
    prefs.edit().putInt("ai", n).apply();
    mark();
    web.loadUrl(HOMES[n]);
  }

  @Override void start() {
    CookieManager.getInstance().setAcceptThirdPartyCookies(web, true); // cần cho đăng nhập
    web.loadUrl(HOMES[service()]);
    take();
  }

  @Override void languageChanged() {}

  @Override protected void onNewIntent(android.content.Intent i) {
    super.onNewIntent(i);
    take();
  }

  // Nhận câu hỏi do tab Web gửi sang
  void take() {
    String ask = getIntent().getStringExtra("ask");
    if (ask == null) return;
    getIntent().removeExtra("ask");
    pending = ask;
    tries = 0;
    // Để sẵn trong bộ nhớ tạm, phòng khi không tự điền được
    ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
      .setPrimaryClip(android.content.ClipData.newPlainText("AI", ask));
    timer.removeCallbacksAndMessages(null);
    timer.postDelayed(() -> fill(), 500);
  }

  void fill() {
    if (pending == null) return;
    if (++tries > 40) {
      pending = null;
      toast(T("Không tự điền được. Câu hỏi đã được sao chép, hãy dán vào ô chat."));
      return;
    }
    web.requestFocus();
    web.evaluateJavascript(FILL + "(" + JSONObject.quote(pending) + ")", r -> {
      if (pending == null) return;
      if ("1".equals(r)) { pending = null; tries = 0; timer.postDelayed(() -> send(), 700); }
      else timer.postDelayed(() -> fill(), 700);
    });
  }

  // Nút gửi có thể bật chậm một chút sau khi điền
  void send() {
    web.evaluateJavascript(SEND, r -> { if (!"1".equals(r) && ++tries <= 8) timer.postDelayed(() -> send(), 600); });
  }

  @Override protected void onPause() {
    CookieManager.getInstance().flush();
    super.onPause();
  }

  @Override protected void onDestroy() {
    timer.removeCallbacksAndMessages(null);
    super.onDestroy();
  }
}
