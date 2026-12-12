package dev.eybad.arbitraje.data.io

import android.app.Activity
import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

class PdfPrintExporter(
    private val activity: Activity,
) {
    // Keep a strong reference until PrintManager starts the print job.
    private var activeWebView: WebView? = null

    fun printHtml(
        jobName: String,
        html: String,
        onError: (String) -> Unit = {},
    ) {
        val webView = WebView(activity)
        webView.settings.apply {
            javaScriptEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
            cacheMode = WebSettings.LOAD_NO_CACHE
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean = true

            override fun onPageFinished(view: WebView, url: String?) {
                val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                if (printManager == null) {
                    activeWebView = null
                    onError("El servicio de impresión no está disponible en este dispositivo")
                    return
                }
                val adapter = view.createPrintDocumentAdapter(jobName)
                printManager.print(jobName, adapter, PrintAttributes.Builder().build())
                activeWebView = null
            }
        }

        activeWebView = webView
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
}
