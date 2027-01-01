package vn.hoptuvung;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;

public class Xlsx {
  static final String X = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>", R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships",
    M = "http://schemas.openxmlformats.org/spreadsheetml/2006/main", P = "http://schemas.openxmlformats.org/package/2006/relationships",
    T = "application/vnd.openxmlformats-officedocument.spreadsheetml.";
  static String esc(String s) {
    return s.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
  }
  static void put(ZipOutputStream z, String n, String s) throws IOException {
    z.putNextEntry(new ZipEntry(n)); z.write((X + s).getBytes("UTF-8")); z.closeEntry();
  }
  public static byte[] write(List<String> names, List<List<List<String>>> sheets) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream z = new ZipOutputStream(out)) {
      StringBuilder types = new StringBuilder(), list = new StringBuilder(), rels = new StringBuilder();
      for (int i = 0; i < names.size(); i++) {
        int n = i + 1;
        types.append("<Override PartName=\"/xl/worksheets/sheet" + n + ".xml\" ContentType=\"" + T + "worksheet+xml\"/>");
        list.append("<sheet name=\"" + esc(names.get(i)) + "\" sheetId=\"" + n + "\" r:id=\"rId" + n + "\"/>");
        rels.append("<Relationship Id=\"rId" + n + "\" Type=\"" + R + "/worksheet\" Target=\"worksheets/sheet" + n + ".xml\"/>");
        StringBuilder s = new StringBuilder("<worksheet xmlns=\"" + M + "\"><cols><col min=\"1\" max=\"4\" width=\"32\" customWidth=\"1\"/><col min=\"5\" max=\"8\" width=\"14\" customWidth=\"1\"/></cols><sheetData>");
        for (List<String> row : sheets.get(i)) {
          s.append("<row>");
          for (String c : row) s.append("<c t=\"inlineStr\"><is><t xml:space=\"preserve\">" + esc(c) + "</t></is></c>");
          s.append("</row>");
        }
        put(z, "xl/worksheets/sheet" + n + ".xml", s + "</sheetData></worksheet>");
      }
      put(z, "[Content_Types].xml", "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"" + T + "sheet.main+xml\"/>" + types + "</Types>");
      put(z, "_rels/.rels", "<Relationships xmlns=\"" + P + "\"><Relationship Id=\"rId1\" Type=\"" + R + "/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
      put(z, "xl/workbook.xml", "<workbook xmlns=\"" + M + "\" xmlns:r=\"" + R + "\"><sheets>" + list + "</sheets></workbook>");
      put(z, "xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"" + P + "\">" + rels + "</Relationships>");
    }
    return out.toByteArray();
  }
  static List<Element> all(Node d, String tag) {
    NodeList l = d instanceof Document ? ((Document) d).getElementsByTagName("*") : ((Element) d).getElementsByTagName("*");
    List<Element> r = new ArrayList<>();
    for (int i = 0; i < l.getLength(); i++) {
      Element e = (Element) l.item(i);
      if (e.getTagName().equals(tag) || e.getTagName().endsWith(":" + tag)) r.add(e);
    }
    return r;
  }
  static Document xml(byte[] b) throws Exception {
    return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new ByteArrayInputStream(b));
  }
  static String text(Element e) {
    StringBuilder s = new StringBuilder();
    for (Element t : all(e, "t")) if (!((Element) t.getParentNode()).getTagName().endsWith("rPh")) s.append(t.getTextContent());
    return s.toString();
  }
  public static void read(byte[] data, List<String> names, List<List<List<String>>> sheets) throws Exception {
    Map<String, byte[]> files = new HashMap<>();
    try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data))) {
      byte[] buf = new byte[8192];
      for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int n; (n = z.read(buf)) > 0; ) o.write(buf, 0, n);
        files.put(e.getName(), o.toByteArray());
      }
    }
    List<String> shared = new ArrayList<>();
    if (files.containsKey("xl/sharedStrings.xml"))
      for (Element si : all(xml(files.get("xl/sharedStrings.xml")), "si")) shared.add(text(si));
    Map<String, String> targets = new HashMap<>();
    for (Element r : all(xml(files.get("xl/_rels/workbook.xml.rels")), "Relationship")) targets.put(r.getAttribute("Id"), r.getAttribute("Target"));
    for (Element s : all(xml(files.get("xl/workbook.xml")), "sheet")) {
      String t = targets.get(s.getAttribute("r:id"));
      t = t.startsWith("/") ? t.substring(1) : "xl/" + t;
      List<List<String>> rows = new ArrayList<>();
      for (Element row : all(xml(files.get(t)), "row")) {
        List<String> cells = new ArrayList<>();
        for (Element c : all(row, "c")) {
          String ref = c.getAttribute("r"), type = c.getAttribute("t");
          if (!ref.isEmpty()) {
            int col = 0;
            for (int i = 0; i < ref.length() && Character.isLetter(ref.charAt(i)); i++) col = col * 26 + ref.charAt(i) - 'A' + 1;
            while (cells.size() < col - 1) cells.add("");
          }
          List<Element> v = all(c, "v");
          String val = type.equals("inlineStr") ? text(c) : v.isEmpty() ? "" : v.get(0).getTextContent();
          if (type.equals("s") && !val.isEmpty()) val = shared.get(Integer.parseInt(val));
          cells.add(val);
        }
        rows.add(cells);
      }
      names.add(s.getAttribute("name")); sheets.add(rows);
    }
  }
}
