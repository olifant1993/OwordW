package vn.hoptuvung;
import android.app.Activity;
import android.content.res.Configuration;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Tabs {
  static LinearLayout create(Activity a, int current, java.util.function.IntConsumer go) {
    boolean night = (a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    float density = a.getResources().getDisplayMetrics().density;
    LinearLayout bar = new LinearLayout(a);
    bar.setBackgroundColor(night ? 0xff182e35 : 0xffffffff);
    String[] labels = {"📚\nWord", "🌐\nWeb", "📄\nPDF/Word"};
    for (int i = 0; i < 3; i++) {
      final int index = i;
      boolean on = i == current;
      TextView tab = new TextView(a);
      tab.setText(labels[i]);
      tab.setTextSize(13);
      tab.setGravity(Gravity.CENTER);
      tab.setTextColor(on ? (night ? 0xff5cc3cc : 0xff0f6e78) : (night ? 0xff9bb5bd : 0xff56707a));
      if (on) {
        tab.setTypeface(null, android.graphics.Typeface.BOLD);
        tab.setBackgroundColor(night ? 0xff21424b : 0xffe0f0f2);
      } else tab.setOnClickListener(v -> go.accept(index));
      bar.addView(tab, new LinearLayout.LayoutParams(0, Math.round(58 * density), 1));
    }
    return bar;
  }
}
