package com.pumpsquad.app

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 最小可用的 .xlsx 產生器。
 * 不使用 Apache POI(在 Android 上常有相容性/方法數問題),
 * 而是直接依 OOXML 規格組出 zip 內的 XML 檔案。
 * 支援:內嵌文字(inlineStr)、放大字型的儲存格樣式、加寬欄位、嵌入圖片(地圖截圖/照片)。
 */
object MinimalXlsxWriter {

    data class XlsxImage(
        val bytes: ByteArray,
        val extension: String, // "png" 或 "jpeg"
        val colFrom: Int,      // 圖片左上角所在欄(0-based)
        val rowFrom: Int,      // 圖片左上角所在列(0-based)
        val widthPx: Int,
        val heightPx: Int
    )

    private const val EMU_PER_PX = 9525L

    fun write(
        outputFile: File,
        headers: List<String>,
        rows: List<List<String>>,
        images: List<XlsxImage> = emptyList()
    ) {
        FileOutputStream(outputFile).use { fos ->
            ZipOutputStream(fos).use { zip ->
                writeEntry(zip, "[Content_Types].xml", contentTypesXml(images))
                writeEntry(zip, "_rels/.rels", relsXml())
                writeEntry(zip, "xl/workbook.xml", workbookXml())
                writeEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml())
                writeEntry(zip, "xl/styles.xml", stylesXml())
                writeEntry(zip, "xl/worksheets/sheet1.xml", sheetXml(headers, rows, images))

                if (images.isNotEmpty()) {
                    writeEntry(zip, "xl/worksheets/_rels/sheet1.xml.rels", sheetRelsXml())
                    writeEntry(zip, "xl/drawings/drawing1.xml", drawingXml(images))
                    writeEntry(zip, "xl/drawings/_rels/drawing1.xml.rels", drawingRelsXml(images))
                    images.forEachIndexed { idx, img ->
                        writeBinaryEntry(zip, "xl/media/image${idx + 1}.${img.extension}", img.bytes)
                    }
                }
            }
        }
    }

    private fun writeEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun writeBinaryEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }

    private fun esc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun colLetter(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i >= 0) {
            sb.insert(0, ('A' + (i % 26)))
            i = i / 26 - 1
        }
        return sb.toString()
    }

    private fun contentTypesXml(images: List<XlsxImage>): String {
        val extraDefaults = StringBuilder()
        val extensions = images.map { it.extension }.toSet()
        if ("png" in extensions) extraDefaults.append("<Default Extension=\"png\" ContentType=\"image/png\"/>")
        if ("jpeg" in extensions) extraDefaults.append("<Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/>")
        val drawingOverride = if (images.isNotEmpty())
            "<Override PartName=\"/xl/drawings/drawing1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.drawing+xml\"/>"
        else ""
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
$extraDefaults
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
$drawingOverride
</Types>"""
    }

    private fun relsXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
<sheets><sheet name="紀錄" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

    private fun workbookRelsXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    // 字型放大:標題(表頭)16pt 粗體、資料 14pt(預設 Excel 通常是 11pt,明顯放大)
    private fun stylesXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<fonts count="3">
<font><sz val="11"/><name val="Calibri"/></font>
<font><b/><sz val="16"/><name val="Calibri"/><color rgb="FF0B5394"/></font>
<font><sz val="14"/><name val="Calibri"/></font>
</fonts>
<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="3">
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
</cellXfs>
</styleSheet>"""

    private fun sheetXml(headers: List<String>, rows: List<List<String>>, images: List<XlsxImage>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        val rNamespace = if (images.isNotEmpty())
            " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
        else ""
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"$rNamespace>""")

        // 加寬欄位,搭配放大的字型才不會被截斷
        sb.append("<cols>")
        for (i in headers.indices) {
            sb.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"22\" customWidth=\"1\"/>")
        }
        sb.append("</cols>")

        sb.append("<sheetData>")

        sb.append("<row r=\"1\" ht=\"24\" customHeight=\"1\">")
        headers.forEachIndexed { idx, h ->
            val ref = "${colLetter(idx)}1"
            sb.append("<c r=\"$ref\" t=\"inlineStr\" s=\"1\"><is><t>${esc(h)}</t></is></c>")
        }
        sb.append("</row>")

        rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 2
            sb.append("<row r=\"$rowNum\" ht=\"20\" customHeight=\"1\">")
            row.forEachIndexed { cIdx, cell ->
                val ref = "${colLetter(cIdx)}$rowNum"
                sb.append("<c r=\"$ref\" t=\"inlineStr\" s=\"2\"><is><t>${esc(cell)}</t></is></c>")
            }
            sb.append("</row>")
        }

        sb.append("</sheetData>")

        if (images.isNotEmpty()) {
            sb.append("<drawing r:id=\"rId1\"/>")
        }

        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun sheetRelsXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing" Target="../drawings/drawing1.xml"/>
</Relationships>"""

    private fun drawingXml(images: List<XlsxImage>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append(
            "<xdr:wsDr xmlns:xdr=\"http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing\" " +
                "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" " +
                "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
        )
        images.forEachIndexed { idx, img ->
            val rId = "rId${idx + 1}"
            val cx = img.widthPx.toLong() * EMU_PER_PX
            val cy = img.heightPx.toLong() * EMU_PER_PX
            sb.append("<xdr:oneCellAnchor>")
            sb.append("<xdr:from><xdr:col>${img.colFrom}</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>${img.rowFrom}</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from>")
            sb.append("<xdr:ext cx=\"$cx\" cy=\"$cy\"/>")
            sb.append("<xdr:pic>")
            sb.append("<xdr:nvPicPr><xdr:cNvPr id=\"${idx + 2}\" name=\"Picture ${idx + 1}\"/><xdr:cNvPicPr/></xdr:nvPicPr>")
            sb.append("<xdr:blipFill><a:blip r:embed=\"$rId\"/><a:stretch><a:fillRect/></a:stretch></xdr:blipFill>")
            sb.append(
                "<xdr:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$cx\" cy=\"$cy\"/></a:xfrm>" +
                    "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></xdr:spPr>"
            )
            sb.append("</xdr:pic>")
            sb.append("<xdr:clientData/>")
            sb.append("</xdr:oneCellAnchor>")
        }
        sb.append("</xdr:wsDr>")
        return sb.toString()
    }

    private fun drawingRelsXml(images: List<XlsxImage>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        images.forEachIndexed { idx, img ->
            sb.append(
                "<Relationship Id=\"rId${idx + 1}\" " +
                    "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" " +
                    "Target=\"../media/image${idx + 1}.${img.extension}\"/>"
            )
        }
        sb.append("</Relationships>")
        return sb.toString()
    }
}
