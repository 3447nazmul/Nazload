package com.nazneurallabs.nazload.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nazneurallabs.nazload.data.Urls

/**
 * Built-in browser: open a site, play the video right here, then
 * press Download to get the quality popup for the current page.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    startUrl: String,
    visible: Boolean,
    onClose: () -> Unit,
    onDownloadUrl: (String) -> Unit
) {
    val context = LocalContext.current
    var currentUrl by remember { mutableStateOf(startUrl) }
    var sniffedMediaUrl by remember { mutableStateOf<String?>(null) }
    // Prefetch video info in the background so the quality panel
    // opens instantly when Download is tapped.
    androidx.compose.runtime.LaunchedEffect(currentUrl) {
        if (Urls.isLikelyVideoPage(currentUrl)) {
            kotlinx.coroutines.delay(0)
            com.nazneurallabs.nazload.engine.InfoStore
                .prefetch(context, currentUrl)
        }
    }
    var addressText by remember { mutableStateOf(displayUrl(startUrl)) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var customView by remember { mutableStateOf<android.view.View?>(null) }
    var customViewCallback by remember {
        mutableStateOf<WebChromeClient.CustomViewCallback?>(null)
    }

    var clearHistoryOnFinish by remember { mutableStateOf(false) }
    val webView = remember {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            // Explicit hardening (defaults vary by API level).
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false
            settings.mixedContentMode =
                android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                settings.safeBrowsingEnabled = true
            }
            // A normal mobile Chrome UA: the default WebView UA gets
            // sign-in blocked and degraded pages on major sites.
            settings.userAgentString = MOBILE_UA
            android.webkit.CookieManager.getInstance()
                .setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    val url = request.url.toString()
                    // Keep http(s) inside; hand other schemes (intent://,
                    // market://, tel:) back to the system by ignoring them
                    // here so the page does not break.
                    // App-redirect hosts (TikTok's snssdk etc.) would
                    // strand the user on a blank page; block them.
                    if (url.contains("snssdk") || url.contains("musical.ly") ||
                        url.contains("/applink") || url.contains("app-link")
                    ) return true
                    return !(url.startsWith("http://") || url.startsWith("https://"))
                }

                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): android.webkit.WebResourceResponse? {
                    val reqUrl = request.url.toString()
                    if (reqUrl.contains(".m3u8") ||
                        reqUrl.contains(".mp4") ||
                        reqUrl.contains("mime=video")
                    ) {
                        sniffedMediaUrl = reqUrl
                    }
                    val host = request.url.host?.lowercase() ?: return null
                    val adHosts = listOf(
                        "doubleclick.net", "googlesyndication.com",
                        "googleadservices.com", "adservice.google",
                        "amazon-adsystem.com", "ads.yahoo.com",
                        "popads.net", "popcash.net", "propellerads",
                        "adsterra", "exoclick", "juicyads",
                        "trafficjunky", "hilltopads", "clickadu",
                        "mgid.com", "taboola.com", "outbrain.com",
                        "revcontent.com", "adnxs.com", "criteo",
                        "smartadserver", "adform.net", "rubiconproject",
                        "pubmatic.com", "openx.net", "indexww.com",
                        "casalemedia", "contextweb", "sharethrough",
                        "teads.tv", "spotxchange", "springserve",
                        "yieldmo", "33across", "sovrn.com"
                    )
                    if (adHosts.any { host.contains(it) }) {
                        return android.webkit.WebResourceResponse(
                            "text/plain", "utf-8",
                            java.io.ByteArrayInputStream(ByteArray(0))
                        )
                    }
                    return null
                }

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    currentUrl = url
                    addressText = displayUrl(url)
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (clearHistoryOnFinish && url != "about:blank") {
                        clearHistoryOnFinish = false
                        view.clearHistory()
                    }
                    currentUrl = url
                    addressText = displayUrl(url)
                    canGoBack = view.canGoBack()
                    canGoForward = view.canGoForward()
                    // Hide anti-adblock walls and sticky ad overlays
                    // so the real page is visible.
                    view.evaluateJavascript(
                        "(function(){var s=document.createElement('style');" +
                        "s.textContent='[class*=adblock],[id*=adblock]," +
                        "[class*=ad-block],[id*=ad-block]," +
                        "ins.adsbygoogle{display:none!important}';" +
                        "document.head.appendChild(s);" +
                        "document.querySelectorAll('div').forEach(function(e){" +
                        "var t=(e.textContent||'').toLowerCase();" +
                        "if(t.indexOf('turn off your ad blocker')>-1||" +
                        "t.indexOf('disable your ad blocker')>-1||" +
                        "t.indexOf('ad blocker detected')>-1){" +
                        "e.style.display='none';}});" +
                        "document.body.style.overflow='auto';})()",
                        null
                    )
                }

                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                    currentUrl = url
                    addressText = displayUrl(url)
                    canGoBack = view.canGoBack()
                    canGoForward = view.canGoForward()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    progress = newProgress
                }

                override fun onShowCustomView(
                    view: android.view.View,
                    callback: CustomViewCallback
                ) {
                    customView = view
                    customViewCallback = callback
                }

                override fun onHideCustomView() {
                    customView = null
                    customViewCallback = null
                }
            }
            if (startUrl == MORE_SITES_URL) {
                loadDataWithBaseURL(null, moreSitesHtml(), "text/html", "UTF-8", null)
            } else {
                loadUrl(startUrl)
            }
        }
    }

    // The browser stays alive under other tabs so the page the user
    // was watching is still there when they come back. Only pause
    // playback while hidden; never destroy the WebView here.
    LaunchedEffect(visible) {
        if (visible) webView.onResume() else webView.onPause()
    }

    // Opening a different site loads it; reopening the same site
    // keeps the current page exactly as it was.
    var loadedStartUrl by remember { mutableStateOf(startUrl) }
    LaunchedEffect(startUrl) {
        if (startUrl != loadedStartUrl) {
            loadedStartUrl = startUrl
            // TikTok serves a stripped teaser + app redirects to
            // mobile UAs; desktop UA gets the full web feed.
            webView.settings.userAgentString =
                if (startUrl.contains("tiktok")) DESKTOP_UA else MOBILE_UA
            clearHistoryOnFinish = true
            // Blank first so the previous site never flashes.
            webView.loadUrl("about:blank")
            if (startUrl == MORE_SITES_URL) {
                webView.loadDataWithBaseURL(null, moreSitesHtml(), "text/html", "UTF-8", null)
            } else {
                webView.loadUrl(startUrl)
            }
        }
    }

    BackHandler(enabled = visible) {
        when {
            customView != null -> customViewCallback?.onCustomViewHidden()
            webView.canGoBack() -> webView.goBack()
            else -> onClose()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close browser")
                }
                IconButton(
                    onClick = { if (webView.canGoBack()) webView.goBack() },
                    enabled = canGoBack
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                IconButton(
                    onClick = { if (webView.canGoForward()) webView.goForward() },
                    enabled = canGoForward
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                }
                OutlinedTextField(
                    value = addressText,
                    onValueChange = { addressText = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 13.sp),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedBorderColor = NazOrange
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = { webView.loadUrl(Urls.toBrowsableUrl(addressText)) }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                )
                IconButton(onClick = { webView.reload() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Reload")
                }
            }
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    color = NazOrange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                )
            }
            AndroidView(
                factory = { webView },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }

        // Download button for the page being watched. Compact, raised
        // so it never covers the site's own bottom navigation, and
        // only shown on pages that look like a single video.
        if (currentUrl.startsWith("http")) {
            Button(
                onClick = {
                        if (currentUrl.contains("tiktok") &&
                            !currentUrl.contains("/video/")
                        ) {
                            // Feed page: find the playing video's URL.
                            webView.evaluateJavascript(
                                "(function(){" +
                                    "var vs=document.querySelectorAll('video');" +
                                    "var best=null,bestScore=-1;" +
                                    "for(var i=0;i<vs.length;i++){var v=vs[i];" +
                                    "var r=v.getBoundingClientRect();" +
                                    "var vis=Math.max(0,Math.min(r.bottom,innerHeight)-Math.max(r.top,0));" +
                                    "var score=vis+((!v.paused&&v.readyState>2)?100000:0);" +
                                    "if(score>bestScore){bestScore=score;best=v;}}" +
                                    "if(best){var el=best;" +
                                    "for(var d=0;d<8&&el;d++){el=el.parentElement;if(!el)break;" +
                                    "var a=el.querySelector('a[href*=\"/video/\"]');" +
                                    "if(a)return a.href;" +
                                    "var ids=el.querySelectorAll('[id*=xgwrapper]');" +
                                    "for(var j=0;j<ids.length;j++){" +
                                    "var m=ids[j].id.match(/([0-9]{15,})/);" +
                                    "if(m)return 'https://www.tiktok.com/video/'+m[1];}}}" +
                                    "var h=document.documentElement.innerHTML;" +
                                    "var m2=h.match(/aweme_id[^0-9]*([0-9]{15,})/)||" +
                                    "h.match(/video[^0-9]*([0-9]{15,})/);" +
                                    "if(m2)return 'https://www.tiktok.com/video/'+m2[1];" +
                                    "var c=document.querySelector('link[rel=canonical]');" +
                                    "if(c&&c.href.indexOf('/video/')>-1)return c.href;" +
                                    "var es=performance.getEntriesByType" +
                                "('resource');" +
                                "for(var j=es.length-1;j>=0;j--){" +
                                "var n=es[j].name;" +
                                "if(n.indexOf('.m3u8')>-1||" +
                                "n.indexOf('.mp4')>-1)return n;}" +
                                "return '';})()"
                            ) { result ->
                                val found = result?.trim('"').orEmpty()
                                onDownloadUrl(
                                    if (found.contains("/video/")) found
                                    else currentUrl
                                )
                            }
                        } else {
                            // Any site: find the playing video's
                            // direct source, else use the page URL.
                            webView.evaluateJavascript(
                                "(function(){var vs=document" +
                                ".querySelectorAll('video');" +
                                "for(var i=0;i<vs.length;i++){var v=vs[i];" +
                                "var src=v.currentSrc||v.src||'';" +
                                "if(src&&src.indexOf('http')==0)" +
                                "return src;" +
                                "var so=v.querySelector('source');" +
                                "if(so&&so.src)return so.src;}" +
                                "var es=performance.getEntriesByType" +
                                "('resource');" +
                                "for(var j=es.length-1;j>=0;j--){" +
                                "var n=es[j].name;" +
                                "if(n.indexOf('.m3u8')>-1||" +
                                "n.indexOf('.mp4')>-1)return n;}" +
                                "return '';})()"
                            ) { result ->
                                val found = result?.trim('"').orEmpty()
                                    .replace("\\/", "/")
                                onDownloadUrl(
                                    if (sniffedMediaUrl != null)
                                        sniffedMediaUrl!!
                                    else if (found.startsWith("http") &&
                                        (found.contains(".mp4") ||
                                            found.contains(".m3u8") ||
                                            found.contains(".webm"))
                                    ) found else currentUrl
                                )
                            }
                        }
                    },
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NazOrange),
                contentPadding = PaddingValues(horizontal = 18.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = 86.dp)
                    .height(48.dp)
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Download", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }

        // Fullscreen video overlay.
        customView?.let { view ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { view },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private fun displayUrl(url: String): String =
    if (url == MORE_SITES_URL || url.startsWith("data:")) "" else url

private fun moreSitesHtml(): String {
    val sites = listOf(
        "Dailymotion" to "https://www.dailymotion.com",
        "Reddit" to "https://www.reddit.com",
        "Twitch" to "https://www.twitch.tv",
        "Pinterest" to "https://www.pinterest.com",
        "Bilibili" to "https://www.bilibili.com",
        "Rumble" to "https://rumble.com",
        "VK Video" to "https://vk.com/video",
        "Tumblr" to "https://www.tumblr.com"
    )
    val links = sites.joinToString("") { (name, url) ->
        """<a href="$url">$name</a>"""
    }
    return """
        <html><head><meta name="viewport" content="width=device-width, initial-scale=1">
        <style>
          body{font-family:sans-serif;margin:24px;color:#16181d}
          h2{font-size:20px}
          a{display:block;padding:16px;margin:10px 0;border:1.5px solid #e5e7eb;
            border-radius:14px;color:#16181d;text-decoration:none;font-weight:700;font-size:16px}
        </style></head><body>
        <h2>More sites</h2>
        <p>Open a site, play a video, then press the Download button.</p>
        $links
        </body></html>
    """.trimIndent()
}
