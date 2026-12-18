package com.example.spindletrack_android.ui.owner

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient

data class OwnerReportPrintSection(
    val title: String,
    val emptyMessage: String? = null,
    val headers: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val footer: List<String> = emptyList()
)

data class OwnerReportPrintModel(
    val shopName: String,
    val subtitle: String,
    val generated: String,
    val sections: List<OwnerReportPrintSection>
)

object OwnerReportPrintHtml {
    fun build(model: OwnerReportPrintModel): String = buildString {
        append("<!DOCTYPE html><html><head><meta charset=\"utf-8\">")
        append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        append("<title>").append(escape(model.shopName)).append("</title>")
        append("<style>")
        append("body{font-family:Arial,Helvetica,sans-serif;color:#0f172a;margin:24px;}")
        append("h1{font-size:22px;margin:0 0 4px;}")
        append("h2{font-size:16px;margin:22px 0 8px;}")
        append(".subtitle{margin:0 0 4px;font-size:14px;font-weight:600;}")
        append(".generated{margin:0 0 16px;font-size:12px;color:#475569;}")
        append("table{width:100%;border-collapse:collapse;font-size:12px;margin-bottom:8px;}")
        append("th,td{border:1px solid #cbd5e1;padding:6px 8px;text-align:left;vertical-align:top;}")
        append("th{background:#f1f5f9;font-weight:700;}")
        append("td.num,th.num{text-align:right;white-space:nowrap;}")
        append("tfoot td{font-weight:700;}")
        append(".empty{font-size:12px;color:#64748b;margin:4px 0 12px;}")
        append("tr{page-break-inside:avoid;}")
        append("</style></head><body>")
        append("<h1>").append(escape(model.shopName)).append("</h1>")
        append("<p class=\"subtitle\">").append(escape(model.subtitle)).append("</p>")
        append("<p class=\"generated\">").append(escape(model.generated)).append("</p>")
        model.sections.forEach { section ->
            if (section.title.isNotEmpty()) {
                append("<h2>").append(escape(section.title)).append("</h2>")
            }
            if (section.rows.isEmpty()) {
                if (!section.emptyMessage.isNullOrEmpty()) {
                    append("<p class=\"empty\">").append(escape(section.emptyMessage)).append("</p>")
                }
            } else {
                append("<table>")
                if (section.headers.isNotEmpty()) {
                    append("<thead><tr>")
                    section.headers.forEachIndexed { index, header ->
                        val numeric = isNumericColumn(index, section)
                        append("<th")
                        if (numeric) append(" class=\"num\"")
                        append(">").append(escape(header)).append("</th>")
                    }
                    append("</tr></thead>")
                }
                append("<tbody>")
                section.rows.forEach { row ->
                    append("<tr>")
                    row.forEachIndexed { index, cell ->
                        val numeric = isNumericColumn(index, section)
                        append("<td")
                        if (numeric) append(" class=\"num\"")
                        append(">").append(escape(cell)).append("</td>")
                    }
                    append("</tr>")
                }
                append("</tbody>")
                if (section.footer.isNotEmpty()) {
                    append("<tfoot><tr>")
                    section.footer.forEachIndexed { index, cell ->
                        val numeric = isNumericColumn(index, section)
                        append("<td")
                        if (numeric) append(" class=\"num\"")
                        append(">").append(escape(cell)).append("</td>")
                    }
                    append("</tr></tfoot>")
                }
                append("</table>")
            }
        }
        append("</body></html>")
    }

    private fun isNumericColumn(index: Int, section: OwnerReportPrintSection): Boolean {
        if (section.headers.size <= index) return false
        val header = section.headers[index].lowercase()
        return header == "amount" ||
            header == "paid income" ||
            header == "orders created" ||
            header == "paid orders"
    }

    fun escape(value: String?): String = buildString {
        (value ?: "").forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(char)
            }
        }
    }
}

fun printOwnerReport(context: Context, model: OwnerReportPrintModel, jobTitle: String) {
    val html = OwnerReportPrintHtml.build(model)
    val webView = WebView(context)
    webView.settings.javaScriptEnabled = false
    webView.webViewClient = object : WebViewClient() {
        private var printOpened = false

        override fun onPageFinished(view: WebView?, url: String?) {
            if (printOpened || view == null) return
            printOpened = true
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
            val adapter = view.createPrintDocumentAdapter(jobTitle)
            printManager.print(jobTitle, adapter, PrintAttributes.Builder().build())
        }
    }
    webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
}
