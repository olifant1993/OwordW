package vn.hoptuvung;
import java.io.*;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;

/** Đọc sách và tài liệu, chuyển thành một trang HTML sạch để bôi đen được. */
final class Books {
  static final List<String> TYPES = Arrays.asList("epub", "fb2", "fbz", "mobi", "azw", "azw3", "prc", "docx", "odt",
    "html", "htm", "xhtml", "txt", "md", "srt", "csv", "log");
  private static final int LIMIT = 60_000_000, IMAGE_LIMIT = 12_000_000;

  static String render(String type, InputStream in) throws Exception {
    switch (type) {
      case "epub": return epub(unzip(in));
      case "fb2": return fb2(read(in));
      case "fbz": return fb2(first(unzip(in), ".fb2"));
      case "mobi": case "azw": case "azw3": case "prc": return mobi(read(in));
      case "docx": return Docx.docx(in);
      case "odt": return odt(unzip(in));
      case "html": case "htm": case "xhtml": return Docx.page(clean(decode(read(in)), "", null, new int[1]));
      default: return Docx.text(in);
    }
  }

  // ----- EPUB -----
  private static String epub(Map<String, byte[]> zip) throws Exception {
    Element container = xml(need(zip, "META-INF/container.xml"));
    String opfPath = ((Element) container.getElementsByTagName("rootfile").item(0)).getAttribute("full-path");
    Element opf = xml(need(zip, opfPath));
    Map<String, String> items = new HashMap<>();
    NodeList all = opf.getElementsByTagName("*");
    StringBuilder body = new StringBuilder();
    int[] images = new int[1];
    for (int i = 0; i < all.getLength(); i++) {
      Element e = (Element) all.item(i);
      String tag = local(e);
      if (tag.equals("item")) items.put(e.getAttribute("id"), e.getAttribute("href"));
      if (tag.equals("itemref")) {
        String href = items.get(e.getAttribute("idref"));
        if (href == null) continue;
        String path = resolve(opfPath, href);
        byte[] chapter = zip.get(path);
        if (chapter != null) body.append("<div>").append(clean(decode(chapter), path, zip, images)).append("</div><hr>");
      }
    }
    if (body.length() == 0) throw new IOException("empty or protected EPUB");
    return Docx.page(body.toString());
  }

  // Chỉ giữ thẻ trình bày, bỏ mọi thuộc tính, script và liên kết
  private static final Pattern TOKEN = Pattern.compile("<!--.*?-->|<(/?)([a-zA-Z][\\w:.-]*)((?:\"[^\"]*\"|'[^']*'|[^'\">]++)*+)>|<", Pattern.DOTALL);
  private static final Set<String> KEEP = new HashSet<>(Arrays.asList("p", "div", "br", "hr", "h1", "h2", "h3", "h4", "h5", "h6", "b", "i", "em",
    "strong", "u", "ul", "ol", "li", "table", "tr", "td", "th", "blockquote", "pre", "sup", "sub"));
  private static final Pattern SOURCE = Pattern.compile("(?:src|xlink:href)\\s*=\\s*[\"']([^\"']+)[\"']");

  static String clean(String html, String path, Map<String, byte[]> zip, int[] images) {
    html = html.replaceAll("(?is)<(script|style|head)\\b[^>]*?(?<!/)>.*?</\\1\\s*>", "").replaceAll("(?s)<[?!](?!--)[^>]*>", "");
    Matcher m = TOKEN.matcher(html);
    StringBuilder out = new StringBuilder();
    int from = 0;
    while (m.find()) {
      out.append(html, from, m.start());
      from = m.end();
      if (m.group().equals("<")) { out.append("&lt;"); continue; }
      if (m.group(2) == null) continue;
      String tag = m.group(2).toLowerCase(Locale.ROOT);
      if (KEEP.contains(tag)) out.append('<').append(m.group(1)).append(tag).append('>');
      else if (zip != null && (tag.equals("img") || tag.equals("image"))) {
        Matcher s = SOURCE.matcher(m.group(3));
        if (s.find()) out.append(image(zip.get(resolve(path, s.group(1))), s.group(1), images));
      }
    }
    return out.append(html.substring(from)).toString();
  }

  private static String image(byte[] data, String name, int[] used) {
    if (data == null || used[0] + data.length > IMAGE_LIMIT) return "";
    used[0] += data.length;
    String n = name.toLowerCase(Locale.ROOT);
    String mime = n.endsWith(".png") ? "image/png" : n.endsWith(".gif") ? "image/gif" : n.endsWith(".svg") ? "image/svg+xml" : "image/jpeg";
    return "<img src=\"data:" + mime + ";base64," + Base64.getEncoder().encodeToString(data) + "\">";
  }

  private static String resolve(String base, String href) {
    href = href.split("#")[0];
    try { href = URLDecoder.decode(href.replace("+", "%2B"), "UTF-8"); } catch (Exception e) {}
    Deque<String> parts = new ArrayDeque<>();
    String all = base.substring(0, base.lastIndexOf('/') + 1) + href;
    for (String part : all.split("/")) {
      if (part.equals("..")) parts.pollLast();
      else if (!part.isEmpty() && !part.equals(".")) parts.addLast(part);
    }
    return String.join("/", parts);
  }

  // ----- FB2 -----
  private static String fb2(byte[] data) throws Exception {
    Element root = xml(data);
    Map<String, String> pictures = new HashMap<>();
    NodeList binaries = root.getElementsByTagName("binary");
    for (int i = 0; i < binaries.getLength(); i++) {
      Element b = (Element) binaries.item(i);
      String type = b.getAttribute("content-type");
      if (type.equals("image/png") || type.equals("image/jpeg"))
        pictures.put("#" + b.getAttribute("id"), "data:" + type + ";base64," + b.getTextContent().replaceAll("[^A-Za-z0-9+/=]", ""));
    }
    StringBuilder out = new StringBuilder();
    NodeList bodies = root.getElementsByTagName("body");
    for (int i = 0; i < bodies.getLength(); i++) fb2Walk(bodies.item(i), out, pictures);
    return Docx.page(out.toString());
  }

  private static void fb2Walk(Node node, StringBuilder out, Map<String, String> pictures) {
    for (Node n = node.getFirstChild(); n != null; n = n.getNextSibling()) {
      if (n.getNodeType() == Node.TEXT_NODE) { out.append(escape(n.getTextContent())); continue; }
      if (!(n instanceof Element)) continue;
      String name = local((Element) n);
      if (name.equals("image")) {
        NamedNodeMap at = n.getAttributes();
        for (int i = 0; i < at.getLength(); i++) {
          String src = pictures.get(at.item(i).getNodeValue());
          if (src != null) out.append("<img src=\"").append(src).append("\">");
        }
        continue;
      }
      if (name.equals("empty-line")) { out.append("<br>"); continue; }
      String tag = name.equals("title") || name.equals("subtitle") ? "div" : name.equals("p") || name.equals("v") ? "p"
        : name.equals("emphasis") ? "i" : name.equals("strong") ? "b" : null;
      if (tag != null) out.append(name.equals("title") || name.equals("subtitle") ? "<div class=t>" : "<" + tag + ">");
      fb2Walk(n, out, pictures);
      if (tag != null) out.append("</").append(tag).append('>');
    }
  }

  // ----- OpenDocument (.odt) -----
  private static String odt(Map<String, byte[]> zip) throws Exception {
    StringBuilder out = new StringBuilder();
    odtWalk(xml(need(zip, "content.xml")).getElementsByTagName("office:text").item(0), out);
    return Docx.page(out.toString());
  }

  private static void odtWalk(Node node, StringBuilder out) {
    for (Node n = node.getFirstChild(); n != null; n = n.getNextSibling()) {
      if (n.getNodeType() == Node.TEXT_NODE) { out.append(escape(n.getTextContent())); continue; }
      if (!(n instanceof Element)) continue;
      String name = ((Element) n).getTagName();
      if (name.equals("text:s")) { out.append(' '); continue; }
      if (name.equals("text:tab")) { out.append('\t'); continue; }
      if (name.equals("text:line-break")) { out.append("<br>"); continue; }
      String tag = name.equals("text:h") ? "h2" : name.equals("text:p") ? "p" : name.equals("table:table") ? "table"
        : name.equals("table:table-row") ? "tr" : name.equals("table:table-cell") ? "td" : name.equals("text:list-item") ? "li" : null;
      if (tag != null) out.append('<').append(tag).append('>');
      odtWalk(n, out);
      if (tag != null) out.append("</").append(tag).append('>');
    }
  }

  // ----- MOBI / AZW3 không khóa bản quyền -----
  private static int u16(byte[] d, int at) { return ((d[at] & 255) << 8) | (d[at + 1] & 255); }
  private static int u32(byte[] d, int at) { return (u16(d, at) << 16) | u16(d, at + 2); }

  private static String mobi(byte[] d) throws Exception {
    int count = u16(d, 76), head = u32(d, 78);
    int compression = u16(d, head), records = u16(d, head + 8), locked = u16(d, head + 12);
    if (locked != 0) throw new IOException("DRM");
    if (compression != 1 && compression != 2) throw new IOException("HUFF/CDIC");
    boolean mobi = d[head + 16] == 'M' && d[head + 17] == 'O';
    int length = mobi ? u32(d, head + 20) : 0;
    boolean utf8 = mobi && u32(d, head + 28) == 65001;
    int flags = length >= 228 ? u16(d, head + 242) : 0;
    ByteArrayOutputStream text = new ByteArrayOutputStream();
    for (int r = 1; r <= records && r < count; r++) {
      int start = u32(d, 78 + r * 8), end = r + 1 < count ? u32(d, 78 + (r + 1) * 8) : d.length;
      // bỏ phần dữ liệu phụ ở cuối mỗi khối
      for (int bit = 15; bit > 0; bit--) {
        if ((flags & (1 << bit)) == 0) continue;
        int size = 0;
        for (int i = Math.max(start, end - 4); i < end; i++) {
          if ((d[i] & 0x80) != 0) size = 0;
          size = (size << 7) | (d[i] & 0x7f);
        }
        end -= size;
      }
      if ((flags & 1) != 0) end -= (d[end - 1] & 3) + 1;
      byte[] block = Arrays.copyOfRange(d, start, Math.max(start, end));
      text.write(compression == 2 ? palm(block) : block);
      if (text.size() > LIMIT) break;
    }
    String html = new String(text.toByteArray(), utf8 ? "UTF-8" : "windows-1252");
    return Docx.page(clean(html.replaceAll("(?i)<mbp:pagebreak[^>]*>", "<hr>"), "", null, new int[1]));
  }

  private static byte[] palm(byte[] in) {
    byte[] out = new byte[65536];
    int n = 0;
    for (int i = 0; i < in.length && n < out.length - 12; ) {
      int c = in[i++] & 255;
      if (c >= 1 && c <= 8) while (c-- > 0 && i < in.length) out[n++] = in[i++];
      else if (c < 128) out[n++] = (byte) c;
      else if (c >= 192) { out[n++] = ' '; out[n++] = (byte) (c ^ 128); }
      else if (i < in.length) {
        int pair = (c << 8) | (in[i++] & 255), distance = (pair >> 3) & 0x7ff, size = (pair & 7) + 3;
        if (distance > 0 && distance <= n) while (size-- > 0) { out[n] = out[n - distance]; n++; }
      }
    }
    return Arrays.copyOf(out, n);
  }

  // ----- tiện ích -----
  private static byte[] read(InputStream in) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[16384];
    for (int n; (n = in.read(buf)) > 0; ) {
      out.write(buf, 0, n);
      if (out.size() > LIMIT) throw new IOException("file > 60 MB");
    }
    return out.toByteArray();
  }

  private static Map<String, byte[]> unzip(InputStream in) throws IOException {
    Map<String, byte[]> files = new LinkedHashMap<>();
    long total = 0;
    try (ZipInputStream zip = new ZipInputStream(in)) {
      for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
        String n = e.getName().toLowerCase(Locale.ROOT);
        if (e.isDirectory() || n.endsWith(".ttf") || n.endsWith(".otf") || n.endsWith(".mp3") || n.endsWith(".mp4")) continue;
        byte[] data = read(zip);
        total += data.length;
        if (total > LIMIT) throw new IOException("file > 60 MB");
        files.put(e.getName(), data);
      }
    }
    return files;
  }

  private static byte[] need(Map<String, byte[]> zip, String name) throws IOException {
    byte[] data = zip.get(name);
    if (data == null) throw new IOException("missing " + name);
    return data;
  }

  private static byte[] first(Map<String, byte[]> zip, String ending) throws IOException {
    for (String name : zip.keySet()) if (name.toLowerCase(Locale.ROOT).endsWith(ending)) return zip.get(name);
    throw new IOException("missing " + ending);
  }

  private static String decode(byte[] d) {
    if (d.length > 1 && ((d[0] == -1 && d[1] == -2) || (d[0] == -2 && d[1] == -1))) return new String(d, Charset.forName("UTF-16"));
    Matcher m = Pattern.compile("(?i)(?:charset|encoding)=[\"']?([\\w-]+)").matcher(new String(d, 0, Math.min(d.length, 1000)));
    Charset set = Charset.forName("UTF-8");
    try { if (m.find()) set = Charset.forName(m.group(1)); } catch (Exception e) {}
    return new String(d, set).replace("\uFEFF", "");
  }

  private static Element xml(byte[] data) throws Exception {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setExpandEntityReferences(false);
    return factory.newDocumentBuilder().parse(new ByteArrayInputStream(data)).getDocumentElement();
  }

  private static String local(Element e) { return e.getTagName().substring(e.getTagName().indexOf(':') + 1); }
  private static String escape(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}
