package vn.hoptuvung;
import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Tabs {
  static LinearLayout create(Activity a, int current, java.util.function.IntConsumer go) {
    boolean night = (a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    float density = a.getResources().getDisplayMetrics().density;
    LinearLayout bar = new LinearLayout(a);
    bar.setBackgroundColor(night ? 0xff182e35 : 0xffffffff);
    int gap = Math.round(5 * density);
    bar.setPadding(gap, gap, gap, gap);
    // Tab đang chọn dùng đúng màu xanh của nút "Ôn", tab còn lại xanh nhạt
    int selected = night ? 0xff5cc3cc : 0xff0f6e78, other = night ? 0xff274a54 : 0xffcde5e8;
    int selectedText = night ? 0xff08222a : 0xffffffff, otherText = night ? 0xffe4f0f2 : 0xff0b525a;
    String[] labels = {"📚\nWord", "🌐\nWeb", "📄\nPDF/Word", "▶️\nYouTube", "🤖\nAI"};
    int[] order = {0, 1, 3, 2, 4};
    for (int i : order) {
      final int index = i;
      boolean on = i == current;
      TextView tab = new TextView(a);
      tab.setText(labels[i]);
      tab.setTextSize(12);
      tab.setGravity(Gravity.CENTER);
      tab.setTypeface(null, android.graphics.Typeface.BOLD);
      tab.setTextColor(on ? selectedText : otherText);
      GradientDrawable shape = new GradientDrawable();
      shape.setColor(on ? selected : other);
      shape.setCornerRadius(16 * density);
      tab.setBackground(shape);
      if (!on) tab.setOnClickListener(v -> go.accept(index));
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Math.round(66 * density), 1);
      p.setMargins(gap / 2, 0, gap / 2, 0);
      bar.addView(tab, p);
    }
    return bar;
  }
}
