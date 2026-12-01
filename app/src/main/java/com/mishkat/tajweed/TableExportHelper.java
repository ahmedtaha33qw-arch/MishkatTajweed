package com.mishkat.tajweed;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class TableExportHelper {

    public static void writeCsv(OutputStream out,
                                String title,
                                String summary,
                                List<MushafDatabaseHelper.TajweedMatch> rows,
                                boolean includeAyahText) throws IOException {
        // UTF-8 BOM so Microsoft Excel displays Arabic & Uthmanic diacritics accurately
        out.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});

        StringBuilder sb = new StringBuilder();
        sb.append(csvCell(title)).append("\r\n");
        sb.append(csvCell(summary)).append("\r\n");

        if (includeAyahText) {
            sb.append("م,السورة,رقم الآية,الصفحة,الكلمة الدالة,الحكم,الحالة أو النوع,بيان الحكم أو السبب,نص الآية\r\n");
        } else {
            sb.append("م,السورة,رقم الآية,الكلمة الدالة,الحكم,الحالة أو النوع,بيان الحكم أو السبب\r\n");
        }

        int idx = 1;
        for (MushafDatabaseHelper.TajweedMatch m : rows) {
            sb.append(idx++).append(',');
            sb.append(csvCell(m.surahName)).append(',');
            sb.append(m.ayahNumber).append(',');
            if (includeAyahText) {
                sb.append(m.page).append(',');
            }
            sb.append(csvCell(m.matchedText)).append(',');
            sb.append(csvCell(m.ruleName)).append(',');
            sb.append(csvCell(m.subLabel != null && !m.subLabel.isEmpty() ? m.subLabel : "—")).append(',');
            sb.append(csvCell(m.explanation));
            if (includeAyahText) {
                sb.append(',').append(csvCell(m.ayahText != null ? m.ayahText : ""));
            }
            sb.append("\r\n");
        }

        sb.append("\r\n").append(csvCell("تطبيق مِشكاة التجويد — تصميم وبرمجة: طه الحبيشي (777887799)")).append("\r\n");
        out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    public static void writeXlsx(OutputStream out,
                                 String title,
                                 String summary,
                                 List<MushafDatabaseHelper.TajweedMatch> rows,
                                 boolean includeAyahText) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            putZipEntry(zos, "[Content_Types].xml", CONTENT_TYPES_XML);
            putZipEntry(zos, "_rels/.rels", ROOT_RELS_XML);
            putZipEntry(zos, "xl/workbook.xml", WORKBOOK_XML);
            putZipEntry(zos, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML);
            putZipEntry(zos, "xl/styles.xml", STYLES_XML);
            putZipEntry(zos, "xl/worksheets/sheet1.xml", buildSheetXml(title, summary, rows, includeAyahText));
        }
    }

    public static String buildShareableText(String title,
                                            String summary,
                                            List<MushafDatabaseHelper.TajweedMatch> rows,
                                            boolean includeAyahText) {
        StringBuilder sb = new StringBuilder();
        sb.append("📘 ").append(title).append("\n");
        sb.append(summary).append("\n");
        sb.append("──────────────────────────\n");
        int limit = Math.min(rows.size(), 150);
        for (int i = 0; i < limit; i++) {
            MushafDatabaseHelper.TajweedMatch m = rows.get(i);
            sb.append(i + 1).append(") ")
              .append(m.surahName).append(" (آية ").append(m.ayahNumber).append(") — ")
              .append("﴿").append(m.matchedText).append("﴾\n")
              .append("   • الحكم: ").append(m.ruleName);
            String cleanSub = MushafDatabaseHelper.formatSubLabelForDisplay(m.ruleName, m.subLabel);
            if (!cleanSub.isEmpty()) {
                sb.append(" [").append(cleanSub).append("]");
            }
            sb.append("\n   • البيان: ").append(m.explanation).append("\n");
            if (includeAyahText && m.ayahText != null && !m.ayahText.isEmpty()) {
                sb.append("   • الآية: ").append(m.ayahText).append("\n");
            }
        }
        if (rows.size() > limit) {
            sb.append("... (تم نسخ أول ").append(limit).append(" من ").append(rows.size()).append(" موضعاً؛ صدّر Excel/CSV للجدول كاملاً)\n");
        }
        sb.append("──────────────────────────\n");
        sb.append("تطبيق مِشكاة التجويد — طه الحبيشي (777887799)");
        return sb.toString();
    }

    public static String buildPrintableHtml(String title,
                                            String summary,
                                            List<MushafDatabaseHelper.TajweedMatch> rows,
                                            boolean includeAyahText,
                                            boolean hasQuranFont,
                                            boolean hasUiFont,
                                            boolean darkMode) {
        String fontCss = hasQuranFont
                ? "@font-face { font-family: 'Uthmanic'; src: url('file:///android_asset/fonts/uthmanic.ttf'); }"
                : "";
        String uiCss = hasUiFont
                ? "@font-face { font-family: 'ArabicUI'; src: url('file:///android_asset/fonts/ui_arabic.ttf'); }"
                : "";

        String bg = darkMode ? "#0E1513" : "#F7F9F8";
        String surface = darkMode ? "#17221E" : "#FFFFFF";
        String zebra = darkMode ? "#1C2924" : "#F3F7F5";
        String border = darkMode ? "#283A34" : "#D6E2DD";
        String fg = darkMode ? "#E6F1ED" : "#162621";
        String muted = darkMode ? "#9DB4AC" : "#526660";

        StringBuilder h = new StringBuilder();
        h.append("<!DOCTYPE html><html dir='rtl' lang='ar'><head><meta charset='utf-8'>")
         .append("<meta name='viewport' content='width=device-width, initial-scale=1.0'>")
         .append("<style>")
         .append(fontCss).append(uiCss)
         .append("body{font-family:'ArabicUI',sans-serif;background:").append(bg).append(";color:").append(fg).append(";margin:0;padding:8px;}")
         .append(".wrap{overflow-x:auto;border-radius:12px;border:1px solid ").append(border).append(";background:").append(surface).append(";}")
         .append("table{width:100%;border-collapse:collapse;font-size:12.5px;}")
         .append("th{background:#0F5C4A;color:#FFFFFF;padding:9px 7px;text-align:right;font-weight:bold;border-bottom:2px solid #0A4134;white-space:nowrap;}")
         .append("td{padding:8px 7px;border-bottom:1px solid ").append(border).append(";vertical-align:middle;line-height:1.55;}")
         .append("tr:nth-child(even) td{background:").append(zebra).append(";}")
         .append("tr.row-click{cursor:pointer;}")
         .append(".num{text-align:center;color:").append(muted).append(";font-weight:bold;width:28px;}")
         .append(".ayah-col{white-space:nowrap;font-weight:bold;color:#0F5C4A;}")
         .append(".word{font-family:'Uthmanic',serif;font-size:20px;font-weight:bold;white-space:nowrap;}")
         .append(".rule-badge{display:inline-block;padding:2px 8px;border-radius:8px;color:#fff;font-size:11px;font-weight:bold;margin-bottom:3px;}")
         .append(".sub-tag{display:inline-block;padding:1px 7px;border-radius:6px;background:rgba(15,92,74,0.14);color:").append(fg).append(";font-size:10.5px;font-weight:bold;margin-top:2px;}")
         .append(".reason{color:").append(muted).append(";font-size:12px;}")
         .append(".ayah-txt{font-family:'Uthmanic',serif;font-size:17px;color:").append(fg).append(";margin-top:4px;}")
         .append(".empty{text-align:center;padding:38px 16px;color:").append(muted).append(";font-size:14px;}")
         .append(".print-head{display:none;}")
         .append("@media print{body{background:#fff;color:#111;}.print-head{display:block;text-align:center;margin-bottom:12px;border-bottom:2px solid #0F5C4A;padding-bottom:8px;}th{background:#0F5C4A !important;color:#fff !important;-webkit-print-color-adjust:exact;print-color-adjust:exact;}}")
         .append("</style></head><body>")
         .append("<div class='print-head'><h2 style='margin:0;color:#0F5C4A;'>").append(escapeXml(title))
         .append("</h2><p style='margin:4px 0 0 0;font-size:12px;color:#555;'>").append(escapeXml(summary))
         .append("</p><p style='margin:3px 0 0 0;font-size:11px;color:#777;'>تطبيق مِشكاة التجويد — تصميم وبرمجة: طه الحبيشي (777887799)</p></div>");

        if (rows == null || rows.isEmpty()) {
            h.append("<div class='empty'>لا توجد مواضع مطابقة للمرشحات المختارة؛ جرّب توسيع نطاق الآيات أو تغيير الحالة.</div>");
        } else {
            h.append("<div class='wrap'><table><thead><tr>")
             .append("<th style='text-align:center;'>م</th>")
             .append("<th>رقم الآية</th>")
             .append("<th>الكلمة الدالة</th>")
             .append("<th>الحكم والنوع</th>")
             .append("<th>بيان الحكم أو السبب</th>");
            if (includeAyahText) {
                h.append("<th>نص الآية</th>");
            }
            h.append("</tr></thead><tbody>");

            int idx = 1;
            for (MushafDatabaseHelper.TajweedMatch m : rows) {
                String c = (m.colorHex != null && !m.colorHex.isEmpty()) ? m.colorHex : "#0F5C4A";
                h.append("<tr class='row-click' onclick='AdvBridge.onRowClick(").append(m.id).append(")'>")
                 .append("<td class='num'>").append(idx++).append("</td>")
                 .append("<td class='ayah-col'>").append(escapeXml(shortSurahName(m.surahName)))
                 .append(": ").append(m.ayahNumber).append("</td>")
                 .append("<td class='word' style='color:").append(c).append(";'>").append(escapeXml(m.matchedText)).append("</td>")
                 .append("<td><span class='rule-badge' style='background:").append(c).append(";'>")
                 .append(escapeXml(m.ruleName)).append("</span>");
                String cleanSub = MushafDatabaseHelper.formatSubLabelForDisplay(m.ruleName, m.subLabel);
                if (!cleanSub.isEmpty()) {
                    h.append("<br><span class='sub-tag'>").append(escapeXml(cleanSub)).append("</span>");
                }
                h.append("</td>")
                 .append("<td class='reason'>").append(escapeXml(m.explanation)).append("</td>");
                if (includeAyahText) {
                    h.append("<td class='ayah-txt'>").append(escapeXml(m.ayahText != null ? m.ayahText : "")).append("</td>");
                }
                h.append("</tr>");
            }
            h.append("</tbody></table></div>");
        }
        h.append("</body></html>");
        return h.toString();
    }

    private static String shortSurahName(String s) {
        if (s == null) return "";
        return s.replace("سورة ", "").replace("سُورَةُ ", "").trim();
    }

    private static String buildSheetXml(String title,
                                        String summary,
                                        List<MushafDatabaseHelper.TajweedMatch> rows,
                                        boolean includeAyahText) {
        String lastCol = includeAyahText ? "I" : "G";
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
           .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
           .append("<sheetViews><sheetView rightToLeft=\"1\" tabSelected=\"1\" workbookViewId=\"0\">")
           .append("<pane ySplit=\"3\" topLeftCell=\"A4\" activePane=\"bottomLeft\" state=\"frozen\"/>")
           .append("</sheetView></sheetViews>")
           .append("<sheetFormatPr defaultRowHeight=\"22\"/>")
           .append("<cols>");
        if (includeAyahText) {
            xml.append("<col min=\"1\" max=\"1\" width=\"7\" customWidth=\"1\"/>")
               .append("<col min=\"2\" max=\"2\" width=\"16\" customWidth=\"1\"/>")
               .append("<col min=\"3\" max=\"3\" width=\"11\" customWidth=\"1\"/>")
               .append("<col min=\"4\" max=\"4\" width=\"10\" customWidth=\"1\"/>")
               .append("<col min=\"5\" max=\"5\" width=\"22\" customWidth=\"1\"/>")
               .append("<col min=\"6\" max=\"6\" width=\"24\" customWidth=\"1\"/>")
               .append("<col min=\"7\" max=\"7\" width=\"22\" customWidth=\"1\"/>")
               .append("<col min=\"8\" max=\"8\" width=\"46\" customWidth=\"1\"/>")
               .append("<col min=\"9\" max=\"9\" width=\"58\" customWidth=\"1\"/>");
        } else {
            xml.append("<col min=\"1\" max=\"1\" width=\"7\" customWidth=\"1\"/>")
               .append("<col min=\"2\" max=\"2\" width=\"16\" customWidth=\"1\"/>")
               .append("<col min=\"3\" max=\"3\" width=\"11\" customWidth=\"1\"/>")
               .append("<col min=\"4\" max=\"4\" width=\"22\" customWidth=\"1\"/>")
               .append("<col min=\"5\" max=\"5\" width=\"24\" customWidth=\"1\"/>")
               .append("<col min=\"6\" max=\"6\" width=\"22\" customWidth=\"1\"/>")
               .append("<col min=\"7\" max=\"7\" width=\"50\" customWidth=\"1\"/>");
        }
        xml.append("</cols><sheetData>");

        // Row 1: Title Banner (style 1)
        xml.append("<row r=\"1\" ht=\"30\" customHeight=\"1\">")
           .append(inlineStrCell("A1", 1, title))
           .append("</row>");

        // Row 2: Summary Banner (style 2)
        xml.append("<row r=\"2\" ht=\"22\" customHeight=\"1\">")
           .append(inlineStrCell("A2", 2, summary))
           .append("</row>");

        // Row 3: Table Headers (style 3)
        xml.append("<row r=\"3\" ht=\"26\" customHeight=\"1\">");
        String[] headers = includeAyahText
                ? new String[]{"م", "السورة", "رقم الآية", "الصفحة", "الكلمة الدالة", "الحكم", "الحالة أو النوع", "بيان الحكم أو السبب", "نص الآية"}
                : new String[]{"م", "السورة", "رقم الآية", "الكلمة الدالة", "الحكم", "الحالة أو النوع", "بيان الحكم أو السبب"};
        for (int c = 0; c < headers.length; c++) {
            xml.append(inlineStrCell(colLetter(c) + "3", 3, headers[c]));
        }
        xml.append("</row>");

        // Data Rows starting at Row 4 (styles 4/5 normal & zebra, styles 6/7 centered number)
        int rNum = 4;
        int seq = 1;
        for (MushafDatabaseHelper.TajweedMatch m : rows) {
            boolean alt = (seq % 2 == 0);
            int txtStyle = alt ? 5 : 4;
            int ctrStyle = alt ? 7 : 6;
            xml.append("<row r=\"").append(rNum).append("\">");
            int col = 0;
            xml.append(numCell(colLetter(col++) + rNum, ctrStyle, seq));
            xml.append(inlineStrCell(colLetter(col++) + rNum, txtStyle, m.surahName));
            xml.append(numCell(colLetter(col++) + rNum, ctrStyle, m.ayahNumber));
            if (includeAyahText) {
                xml.append(numCell(colLetter(col++) + rNum, ctrStyle, m.page));
            }
            xml.append(inlineStrCell(colLetter(col++) + rNum, txtStyle, m.matchedText));
            xml.append(inlineStrCell(colLetter(col++) + rNum, txtStyle, m.ruleName));
            xml.append(inlineStrCell(colLetter(col++) + rNum, txtStyle, (m.subLabel != null && !m.subLabel.isEmpty()) ? m.subLabel : "—"));
            xml.append(inlineStrCell(colLetter(col++) + rNum, txtStyle, m.explanation));
            if (includeAyahText) {
                xml.append(inlineStrCell(colLetter(col++) + rNum, txtStyle, m.ayahText != null ? m.ayahText : ""));
            }
            xml.append("</row>");
            rNum++;
            seq++;
        }

        // Footer Credit Row
        int footerRow = rNum + 1;
        xml.append("<row r=\"").append(footerRow).append("\" ht=\"22\" customHeight=\"1\">")
           .append(inlineStrCell("A" + footerRow, 2, "تطبيق مِشكاة التجويد — تصميم وبرمجة: طه الحبيشي (777887799)"))
           .append("</row>");

        xml.append("</sheetData>");
        xml.append("<autoFilter ref=\"A3:").append(lastCol).append(Math.max(3, rNum - 1)).append("\"/>");
        xml.append("<mergeCells count=\"3\">")
           .append("<mergeCell ref=\"A1:").append(lastCol).append("1\"/>")
           .append("<mergeCell ref=\"A2:").append(lastCol).append("2\"/>")
           .append("<mergeCell ref=\"A").append(footerRow).append(":").append(lastCol).append(footerRow).append("\"/>")
           .append("</mergeCells>");
        xml.append("</worksheet>");
        return xml.toString();
    }

    private static String colLetter(int idx) {
        return String.valueOf((char) ('A' + idx));
    }

    private static String inlineStrCell(String ref, int styleIdx, String val) {
        return "<c r=\"" + ref + "\" s=\"" + styleIdx + "\" t=\"inlineStr\"><is><t>"
                + escapeXml(val) + "</t></is></c>";
    }

    private static String numCell(String ref, int styleIdx, int val) {
        return "<c r=\"" + ref + "\" s=\"" + styleIdx + "\"><v>" + val + "</v></c>";
    }

    private static String csvCell(String val) {
        if (val == null) return "\"\"";
        String clean = val.replace("\r", " ").replace("\n", " ").replace("\"", "\"\"");
        return "\"" + clean + "\"";
    }

    private static String escapeXml(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&') sb.append("&amp;");
            else if (c == '<') sb.append("&lt;");
            else if (c == '>') sb.append("&gt;");
            else if (c == '"') sb.append("&quot;");
            else if (c == '\'') sb.append("&apos;");
            else if (c >= 0x20 || c == '\t' || c == '\n' || c == '\r') sb.append(c);
        }
        return sb.toString();
    }

    private static void putZipEntry(ZipOutputStream zos, String name, String content) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        zos.putNextEntry(entry);
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static final String CONTENT_TYPES_XML =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
            + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
            + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
            + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
            + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
            + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
            + "</Types>";

    private static final String ROOT_RELS_XML =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
            + "</Relationships>";

    private static final String WORKBOOK_XML =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
            + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
            + "<sheets><sheet name=\"استخراج التجويد\" sheetId=\"1\" r:id=\"rId1\"/></sheets>"
            + "</workbook>";

    private static final String WORKBOOK_RELS_XML =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
            + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
            + "</Relationships>";

    private static final String STYLES_XML =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
            + "<fonts count=\"4\">"
            + "  <font><sz val=\"11\"/><color rgb=\"FF162621\"/><name val=\"Calibri\"/></font>"
            + "  <font><b/><sz val=\"14\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
            + "  <font><b/><sz val=\"11\"/><color rgb=\"FF0A4134\"/><name val=\"Calibri\"/></font>"
            + "  <font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
            + "</fonts>"
            + "<fills count=\"6\">"
            + "  <fill><patternFill patternType=\"none\"/></fill>"
            + "  <fill><patternFill patternType=\"gray125\"/></fill>"
            + "  <fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF0F5C4A\"/></patternFill></fill>"
            + "  <fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFE6F4F0\"/></patternFill></fill>"
            + "  <fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF0A4134\"/></patternFill></fill>"
            + "  <fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFF3F7F5\"/></patternFill></fill>"
            + "</fills>"
            + "<borders count=\"2\">"
            + "  <border><left/><right/><top/><bottom/><diagonal/></border>"
            + "  <border>"
            + "    <left style=\"thin\"><color rgb=\"FFD6E2DD\"/></left>"
            + "    <right style=\"thin\"><color rgb=\"FFD6E2DD\"/></right>"
            + "    <top style=\"thin\"><color rgb=\"FFD6E2DD\"/></top>"
            + "    <bottom style=\"thin\"><color rgb=\"FFD6E2DD\"/></bottom>"
            + "    <diagonal/>"
            + "  </border>"
            + "</borders>"
            + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
            + "<cellXfs count=\"8\">"
            + "  <xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
            + "  <xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>"
            + "  <xf numFmtId=\"0\" fontId=\"2\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>"
            + "  <xf numFmtId=\"0\" fontId=\"3\" fillId=\"4\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>"
            + "  <xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\" vertical=\"center\" wrapText=\"1\"/></xf>"
            + "  <xf numFmtId=\"0\" fontId=\"0\" fillId=\"5\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\" vertical=\"center\" wrapText=\"1\"/></xf>"
            + "  <xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>"
            + "  <xf numFmtId=\"0\" fontId=\"0\" fillId=\"5\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>"
            + "</cellXfs>"
            + "</styleSheet>";
}
