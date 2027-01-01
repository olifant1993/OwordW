package vn.hoptuvung;
import java.io.*;
import java.util.zip.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;

/** Chuyển Word (.docx) và file chữ thành trang HTML đơn giản, bôi đen được. */
final class Docx {
  static byte[] bytes(InputStream in) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[8192];
    for (int n; (n = in.read(buf)) > 0; ) {
      out.write(buf, 0, n);
      if (out.size() > 20_000_000) throw new IOException("file > 20 MB");
    }
    return out.toByteArray();
  }

  static String page(String body) {
    return "<!DOCTYPE html><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\">"
      + "<meta http-equiv=Content-Security-Policy content=\"default-src 'none'; img-src data:; style-src 'unsafe-inline'\">"
      + "<style>body{font:18px/1.7 serif;margin:16px;background:#fbf7ee;color:#222;overflow-wrap:anywhere}"
      + "table{border-collapse:collapse;max-width:100%}td{border:1px solid #bbb;padding:2px 6px;vertical-align:top}"
      + "p{margin:0 0 .6em;white-space:pre-wrap}h1,h2,h3,.t{line-height:1.3}.t{font-size:1.3em;font-weight:bold;margin:.8em 0}img{max-width:100%;height:auto}</style>" + body;
  }

  static String text(InputStream in) throws IOException {
    byte[] d = bytes(in);
    String charset = "UTF-8";
    if (d.length > 1 && ((d[0] == -1 && d[1] == -2) || (d[0] == -2 && d[1] == -1))) charset = "UTF-16";
    StringBuilder body = new StringBuilder();
    for (String line : new String(d, charset).replace("\uFEFF", "").split("\r?\n"))
      body.append("<p>").append(line.trim().isEmpty() ? "&nbsp;" : escape(line)).append("</p>");
    return page(body.toString());
  }

  static String docx(InputStream in) throws Exception {
    try (ZipInputStream zip = new ZipInputStream(in)) {
      for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
        if (!e.getName().equals("word/document.xml")) continue;
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setExpandEntityReferences(false);
        Document doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes(zip)));
        StringBuilder body = new StringBuilder();
        walk(doc.getDocumentElement(), body);
        return page(body.toString());
      }
    }
    throw new IOException("not a .docx file");
  }

  private static void walk(Node node, StringBuilder out) {
    for (Node n = node.getFirstChild(); n != null; n = n.getNextSibling()) {
      if (!(n instanceof Element)) continue;
      Element e = (Element) n;
      switch (e.getTagName()) {
        case "w:p": {
          String style = attribute(e, "w:pStyle");
          String tag = style.startsWith("Heading") || style.equals("Title") ? "h2" : "p";
          out.append('<').append(tag).append('>');
          if (style.startsWith("List") || e.getElementsByTagName("w:numPr").getLength() > 0) out.append("• ");
          int before = out.length();
          walk(e, out);
          if (out.length() == before) out.append("&nbsp;");
          out.append("</").append(tag).append('>');
          break;
        }
        case "w:r": {
          boolean bold = on(e, "w:b"), italic = on(e, "w:i");
          if (bold) out.append("<b>");
          if (italic) out.append("<i>");
          walk(e, out);
          if (italic) out.append("</i>");
          if (bold) out.append("</b>");
          break;
        }
        case "w:t": out.append(escape(e.getTextContent())); break;
        case "w:tab": out.append('\t'); break;
        case "w:br": out.append("<br>"); break;
        case "w:tbl": out.append("<table>"); walk(e, out); out.append("</table>"); break;
        case "w:tr": out.append("<tr>"); walk(e, out); out.append("</tr>"); break;
        case "w:tc": out.append("<td>"); walk(e, out); out.append("</td>"); break;
        case "w:pPr": case "w:rPr": case "w:del": case "w:instrText": case "mc:Fallback": break;
        default: walk(e, out);
      }
    }
  }

  private static String attribute(Element e, String tag) {
    NodeList list = e.getElementsByTagName(tag);
    return list.getLength() == 0 ? "" : ((Element) list.item(0)).getAttribute("w:val");
  }

  private static boolean on(Element run, String tag) {
    NodeList list = run.getElementsByTagName(tag);
    if (list.getLength() == 0) return false;
    String v = ((Element) list.item(0)).getAttribute("w:val");
    return !v.equals("0") && !v.equals("false");
  }

  private static String escape(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
