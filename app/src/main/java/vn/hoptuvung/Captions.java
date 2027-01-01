package vn.hoptuvung;
import java.util.*;

// Danh sách câu phụ đề xếp theo thời gian
final class Captions {
  static final class Line {
    final double t; String s;
    Line(double t, String s) { this.t = t; this.s = s; }
  }
  final List<Line> lines = new ArrayList<>();

  static String clean(String s) { return s.replaceAll("[\\s\\u200b]+", " ").trim(); }

  // Gộp các mẩu ngắn thành câu, dùng khi tải được cả bản phụ đề
  void join(double t, String text) {
    String s = clean(text);
    if (s.isEmpty()) return;
    Line last = lines.isEmpty() ? null : lines.get(lines.size() - 1);
    if (last != null && t - last.t < 10 && last.s.length() + s.length() < 110 && !last.s.matches(".*[.!?。！？…][\"'”’)]*$")) {
      boolean cjk = last.s.charAt(last.s.length() - 1) >= 0x3000 && s.charAt(0) >= 0x3000;
      last.s += (cjk ? "" : " ") + s;
    } else lines.add(new Line(t, s));
  }

  // Thêm dòng đang hiện trên video (phụ đề tự động dài dần theo từng chữ); trả về true nếu có thay đổi
  boolean see(double t, String text) {
    String s = clean(text);
    if (s.isEmpty()) return false;
    for (Line l : lines) {
      if (Math.abs(l.t - t) > 8) continue;
      if (l.s.startsWith(s)) return false;
      if (s.startsWith(l.s)) { l.s = s; return true; }
    }
    int i = lines.size();
    while (i > 0 && lines.get(i - 1).t > t) i--;
    lines.add(i, new Line(t, s));
    return true;
  }
}
