package com.skylark.tasks.feature.admin

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.skylark.tasks.core.common.time.OrgClock
import com.skylark.tasks.core.model.Task
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExcelExportResult(
    val fileName: String,
    val uri: Uri,
)

object XlsxExporter {
    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    private val HEADERS = listOf(
        "Title",
        "Description",
        "Status",
        "Priority",
        "Assignee",
        "Category",
        "Date",
        "Due At",
        "Completed At",
        "Updated At",
        "ID",
    )

    private val COLUMN_WIDTHS = listOf(30, 40, 14, 12, 20, 18, 14, 22, 22, 22, 36)

    fun saveTasksToDownloads(context: Context, tasks: List<Task>): Result<ExcelExportResult> = runCatching {
        val bytes = buildWorkbookBytes(tasks)
        val fileName = "skylark_tasks_${OrgClock.todayDateKey()}.xlsx"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, MIME_XLSX)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create file in Downloads")
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
            } ?: error("Could not write to Downloads file")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            ExcelExportResult(fileName = fileName, uri = uri)
        } else {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val fallbackFile = File(exportDir, fileName)
            fallbackFile.writeBytes(bytes)
            runCatching {
                @Suppress("DEPRECATION")
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (downloadsDir.exists() || downloadsDir.mkdirs()) {
                    File(downloadsDir, fileName).writeBytes(bytes)
                }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", fallbackFile)
            ExcelExportResult(fileName = fileName, uri = uri)
        }
    }

    fun buildWorkbookBytes(tasks: List<Task>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putTextEntry("[Content_Types].xml", contentTypesXml())
            zip.putTextEntry("_rels/.rels", rootRelsXml())
            zip.putTextEntry("xl/workbook.xml", workbookXml())
            zip.putTextEntry("xl/_rels/workbook.xml.rels", workbookRelsXml())
            zip.putTextEntry("xl/styles.xml", stylesXml())
            zip.putTextEntry("xl/worksheets/sheet1.xml", worksheetXml(tasks))
        }
        return baos.toByteArray()
    }

    private fun ZipOutputStream.putTextEntry(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun xmlEscape(value: String?): String = buildString {
        value.orEmpty().forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n', '\r', '\t' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }

    private fun colLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun contentTypesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
          <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
          <Default Extension="xml" ContentType="application/xml"/>
          <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
          <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
          <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
        </Types>
    """.trimIndent()

    private fun rootRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
        </Relationships>
    """.trimIndent()

    private fun workbookXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
          <sheets>
            <sheet name="Skylark Tasks" sheetId="1" r:id="rId1"/>
          </sheets>
        </workbook>
    """.trimIndent()

    private fun workbookRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
          <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
        </Relationships>
    """.trimIndent()

    // Style 0 = normal cell, Style 1 = bold white text on Skylark Navy (#0F2942)
    private fun stylesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
          <fonts count="2">
            <font><sz val="11"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
          </fonts>
          <fills count="3">
            <fill><patternFill patternType="none"/></fill>
            <fill><patternFill patternType="gray125"/></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FF0F2942"/><bgColor indexed="64"/></patternFill></fill>
          </fills>
          <borders count="2">
            <border><left/><right/><top/><bottom/><diagonal/></border>
            <border>
              <left style="thin"><color rgb="FFCBD5E1"/></left>
              <right style="thin"><color rgb="FFCBD5E1"/></right>
              <top style="thin"><color rgb="FFCBD5E1"/></top>
              <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
              <diagonal/>
            </border>
          </borders>
          <cellStyleXfs count="1">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
          </cellStyleXfs>
          <cellXfs count="2">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1">
              <alignment vertical="center" wrapText="1"/>
            </xf>
            <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
              <alignment horizontal="center" vertical="center"/>
            </xf>
          </cellXfs>
        </styleSheet>
    """.trimIndent()

    private fun worksheetXml(tasks: List<Task>): String {
        val colsXml = buildString {
            append("<cols>")
            COLUMN_WIDTHS.forEachIndexed { idx, width ->
                val c = idx + 1
                append("""<col min="$c" max="$c" width="$width" customWidth="1"/>""")
            }
            append("</cols>")
        }

        val lastCol = colLetter(HEADERS.lastIndex)
        val rowsXml = buildString {
            // Header row (row 1)
            append("""<row r="1" ht="24" customHeight="1">""")
            HEADERS.forEachIndexed { colIdx, text ->
                val ref = "${colLetter(colIdx)}1"
                append("""<c r="$ref" t="inlineStr" s="1"><is><t>${xmlEscape(text)}</t></is></c>""")
            }
            append("</row>")

            // Data rows
            tasks.forEachIndexed { rowIdx, t ->
                val r = rowIdx + 2
                val values = listOf(
                    t.title,
                    t.description,
                    t.status.defaultLabel,
                    t.priority.defaultLabel,
                    t.assigneeName,
                    t.categoryName.orEmpty(),
                    t.dateKey,
                    t.dueAtIso.orEmpty(),
                    t.completedAtIso.orEmpty(),
                    t.updatedAtIso.orEmpty(),
                    t.id,
                )
                append("""<row r="$r">""")
                values.forEachIndexed { colIdx, value ->
                    val ref = "${colLetter(colIdx)}$r"
                    append("""<c r="$ref" t="inlineStr" s="0"><is><t>${xmlEscape(value)}</t></is></c>""")
                }
                append("</row>")
            }
        }

        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              $colsXml
              <sheetData>
                $rowsXml
              </sheetData>
              <autoFilter ref="A1:${lastCol}1"/>
            </worksheet>
        """.trimIndent()
    }
}
