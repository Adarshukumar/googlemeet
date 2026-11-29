package com.meetagent.bot

import android.app.Activity
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.content.Intent
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

/**
 * Meet Agent's embedded browser — a hardened WebView scoped to Google.
 *
 * Design notes:
 *  - The User-Agent is real Chrome Android (no "; wv)" token) because Google
 *    rejects sign-in pages inside vanilla WebViews ("disallowed_useragent").
 *  - Cookies live in the app's private storage — the session persists across
 *    launches, so the user signs into Google once.
 *  - Only Google hosts are allowed to load; anything else is refused.
 *  - Automation (mute / join / leave) is done via injected JS for *reading*
 *    state, and via real MotionEvents for *clicking* — injected-click JS events
 *    carry isTrusted=false, but WebView touches are genuine input and Meet
 *    (like every modern page) can tell the difference.
 */
object MeetBrowser {

    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro Build/UQ1A.240205.004) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"

    const val SIGN_IN_URL =
        "https://accounts.google.com/ServiceLogin?passive=false" +
            "&continue=https%3A%2F%2Fmyaccount.google.com%2F" +
            "&followup=https%3A%2F%2Fmyaccount.google.com%2F"

    /** Escape hatch: open [url] in the phone's own browser (full Google session, always works). */
    fun openExternal(activity: Activity, url: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(activity, "No browser available on this phone", Toast.LENGTH_SHORT).show()
        }
    }

    /** Returns the visible page text, trimmed — used to spot Google's "browser not supported" block pages. */
    const val BLOCK_CHECK_JS =
        "(function(){try{return (document.title||'')+' || '+(document.body?document.body.innerText.slice(0,600):'')}catch(e){return ''}})()"

    /** Sign-in page pre-filled with [hint] — one-tap when the account has a passkey. */
    fun signInUrl(hint: String): String =
        SIGN_IN_URL + "&login_hint=" + java.net.URLEncoder.encode(hint, "UTF-8")

    /** Handles intent:// URLs from Google pages — only to Google packages. Returns true (stay in WebView). */
    private fun handleGoogleIntent(activity: Activity, view: WebView, uri: Uri): Boolean {
        return try {
            val intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
            val pkg = intent.getPackage()
            val isGoogleTarget =
                pkg == null || pkg == "com.google.android.gms" || pkg.startsWith("com.google.android.")
            if (isGoogleTarget && intent.resolveActivity(activity.packageManager) != null) {
                try {
                    activity.startActivity(intent)
                    Toast.makeText(activity, "Completing sign-in with Google…", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(activity, "Couldn’t open Google’s sign-in service", Toast.LENGTH_SHORT).show()
                }
                return true
            }
            val fallback = intent.getStringExtra("S.browser_fallback_url")
                ?: intent.getStringExtra("browser_fallback_url")
            if (!fallback.isNullOrBlank() && fallback.startsWith("https://")) {
                if (isAllowedHost(Uri.parse(fallback))) {
                    view.loadUrl(fallback)
                    return true
                }
            }
            Toast.makeText(activity, "Blocked that link — sign in with email + password instead", Toast.LENGTH_LONG).show()
            true
        } catch (e: Exception) {
            Toast.makeText(activity, "That sign-in link couldn’t be handled — sign in with email + password instead", Toast.LENGTH_LONG).show()
            true
        }
    }

    /** Hosts the agent is allowed to navigate — Google-operated domains only. */
    private val ALLOWED_HOST_SUFFIXES = listOf(
        "google.com",
        "googleapis.com",
        "gstatic.com",
        "googleusercontent.com",
    )

    fun isAllowedHost(uri: Uri): Boolean {
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        return ALLOWED_HOST_SUFFIXES.any { host == it || host.endsWith(".$it") }
    }

    fun createWebView(
        activity: Activity,
        enableWideViewport: Boolean = true,
        onProgress: ((Int) -> Unit)? = null,
    ): WebView {
        val webView = WebView(activity)
        val webSettings = webView.settings
        webSettings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            loadWithOverviewMode = enableWideViewport
            useWideViewPort = enableWideViewport
            setUserAgentString(USER_AGENT)
            setSupportMultipleWindows(false)
            setGeolocationEnabled(false)
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        // Passkeys: let Google sign-in offer a biometric tap inside the embedded
        // browser when the account has one set up. Guarded — older WebViews just
        // fall back to password/autofill.
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) {
                WebSettingsCompat.setWebAuthenticationSupport(
                    webSettings,
                    WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_APP
                )
            }
        } catch (e: Throwable) {
            // Passkeys unavailable on this WebView build — password flow still works.
        }
        // Client hints: report ourselves as Chrome, not "Android WebView". Google's
        // sign-in page checks navigator.userAgentData / sec-ch-ua, and refuses
        // obvious WebView brands — this is the WebView equivalent of the UA string.
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
                fun brand(name: String, major: String, full: String) =
                    UserAgentMetadata.BrandVersion.Builder()
                        .setBrand(name)
                        .setMajorVersion(major)
                        .setFullVersion(full)
                        .build()
                val brands = listOf(
                    brand("Not_A Brand", "24", "24.0.0.0"),
                    brand("Chromium", "131", "131.0.6778.200"),
                    brand("Google Chrome", "131", "131.0.6778.200"),
                )
                val metadata = UserAgentMetadata.Builder()
                    .setBrandVersionList(brands)
                    .setMobile(true)
                    .setPlatform("Android")
                    .setPlatformVersion("14")
                    .setModel(android.os.Build.MODEL ?: "Android")
                    .build()
                WebSettingsCompat.setUserAgentMetadata(webSettings, metadata)
            }
        } catch (e: Throwable) {
            // Older WebView — page still gets the real Chrome UA string.
        }
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url ?: return true
                val scheme = uri.scheme?.lowercase()
                // Inert pages Google's own page spawns (blank helpers, in-page scripts,
                // object/blob URLs) — load them, they're Google's content, they can never
                // navigate anywhere on their own.
                if (scheme == "about" || scheme == "javascript" || scheme == "blob" || scheme == "data") {
                    return false
                }
                // Google-operated domains — always fine inside our scope.
                if (scheme == "https" && isAllowedHost(uri)) return false
                // Google's sign-in page hands the *completion* to Google's own service
                // via intent:// (that's how the account-tap on the chooser page works).
                // Allow only hand-offs whose target package is Google's — never arbitrary apps.
                if (scheme == "intent") {
                    return handleGoogleIntent(activity, view, uri)
                }
                // Real web page outside the Google scope? Refuse it and say so — once.
                if (scheme == "https" || scheme == "http") {
                    Toast.makeText(
                        activity,
                        "Google opened a link the agent won’t follow (${uri.host ?: scheme}) — your sign-in isn’t affected",
                        Toast.LENGTH_LONG
                    ).show()
                    return true
                }
                // Anything else (mailto:, market:, content:, …) — silently refuse;
                // it's never something you can act on.
                return true
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    Toast.makeText(activity, "Network error — check your connection", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                CookieManager.getInstance().flush()
                (activity as? BrowserHost)?.onPageFinished(url)
            }
        }
        webView.webChromeClient = MeetWebChromeClient(activity, onProgress)
        return webView
    }

    /** Implemented by activities that host the browser. */
    interface BrowserHost {
        fun onPageFinished(url: String?)
    }

    /** True when a Google session cookie set is present (best-effort, offline). */
    fun hasGoogleSession(): Boolean {
        val accounts = CookieManager.getInstance().getCookie("https://accounts.google.com").orEmpty()
        val meet = CookieManager.getInstance().getCookie("https://meet.google.com").orEmpty()
        val myaccount = CookieManager.getInstance().getCookie("https://myaccount.google.com").orEmpty()
        return accounts.contains("SID=") || meet.contains("SID=") || myaccount.contains("SID=")
    }

    fun flushCookies() = CookieManager.getInstance().flush()

    fun signOut() {
        CookieManager.getInstance().apply {
            removeAllCookies(null)
            flush()
        }
    }

    // ────────────────────────────────────────────────────────────────
    // Meet automation — JS for reading, real MotionEvents for clicking
    // ────────────────────────────────────────────────────────────────

    /** Counts of every signal we care about, as JSON. */
    const val STATE_JS = """(function(){
        var norm=function(s){return (s||'').toLowerCase();};
        var textOf=function(el){return norm((el.getAttribute('aria-label')||'')+' '+(el.innerText||''));};
        var buttons=function(){return Array.prototype.slice.call(document.querySelectorAll('button,[role="button"]'));};
        var count=function(re){var n=0;var bs=buttons();for(var i=0;i<bs.length;i++){var e=bs[i];if(e.offsetParent!==null&&re.test(textOf(e)))n++;}return n;};
        var url='';try{url=location.href;}catch(e){}
        return JSON.stringify({
            micOff:count(/turn off microphone|mute microphone/),
            micOn:count(/turn on microphone|unmute microphone/),
            camOff:count(/turn off camera|stop video/),
            camOn:count(/turn on camera|start video/),
            contNo:count(/continue without (microphone|mic)/),
            joinNow:count(/join now/),
            askJoin:count(/ask to join/),
            switchHere:count(/switch here/),
            leave:count(/leave call/),
            gotIt:count(/got it|dismiss/),
            signIn:count(/^sign in|sign in to continue|open it in chrome/),
            onAuth:url.indexOf('accounts.google.com')!==-1?1:0,
            url:url
        });
    })()"""

    /** Bounds of the first visible match for [action], or {"ok":false}. */
    fun boundsJs(action: String): String = """(function(action){
        var norm=function(s){return (s||'').toLowerCase();};
        var textOf=function(el){return norm((el.getAttribute('aria-label')||'')+' '+(el.innerText||''));};
        var map={
            micOff:/turn off microphone|mute microphone/,
            camOff:/turn off camera|stop video/,
            contNo:/continue without (microphone|mic)/,
            joinNow:/join now/,
            askJoin:/ask to join/,
            switchHere:/switch here/,
            leave:/leave call/,
            gotIt:/got it|dismiss/
        };
        var re=map[action]; if(!re) return '{"ok":false}';
        var els=document.querySelectorAll('button,[role="button"]');
        for(var i=0;i<els.length;i++){
            var e=els[i]; if(e.offsetParent===null) continue;
            if(!re.test(textOf(e))) continue;
            var r=e.getBoundingClientRect(); if(r.width<4||r.height<4) continue;
            return JSON.stringify({ok:true,x:r.left+r.width/2,y:r.top+r.height/2,vw:window.innerWidth,vh:window.innerHeight});
        }
        return '{"ok":false}';
    })('$action')"""

    /** Synthetic fallback click (used if bounds can't be resolved). */
    fun clickJs(action: String): String = """(function(action){
        var norm=function(s){return (s||'').toLowerCase();};
        var textOf=function(el){return norm((el.getAttribute('aria-label')||'')+' '+(el.innerText||''));};
        var map={
            micOff:/turn off microphone|mute microphone/,
            camOff:/turn off camera|stop video/,
            contNo:/continue without (microphone|mic)/,
            joinNow:/join now/,
            askJoin:/ask to join/,
            switchHere:/switch here/,
            leave:/leave call/,
            gotIt:/got it|dismiss/
        };
        var re=map[action]; if(!re) return 'unknown';
        var els=document.querySelectorAll('button,[role="button"]');
        for(var i=0;i<els.length;i++){
            var e=els[i]; if(e.offsetParent===null) continue;
            if(!re.test(textOf(e))) continue;
            try { e.click(); return 'ok'; } catch (err) { return 'err'; }
        }
        return 'miss';
    })('$action')"""

    /** Best-effort email scrape from the Google Account page (display only). */
    const val EMAIL_SCRAPE_JS =
        "(function(){try{var m=document.querySelector('[data-email]');if(m)return m.getAttribute('data-email')||'';var a=document.title||'';return a.replace('Google Account','').trim();}catch(e){return '';}})()"
}

/**
 * Grants mic/cam to Meet origins only — Meet's getUserMedia requests surface
 * here. Also forwards page progress to [onProgress] (used by the sign-in screen).
 * Everything else (notifications, geo, yet-unsupported) is denied.
 */
class MeetWebChromeClient(
    private val activity: Activity,
    private val onProgress: ((Int) -> Unit)? = null,
) : WebChromeClient() {
    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        onProgress?.invoke(newProgress)
    }

    override fun onPermissionRequest(request: android.webkit.PermissionRequest) {
        val origin = request.origin?.toString().orEmpty()
        val isMeet = origin.startsWith("https://meet.google.com")
        val requested = request.resources.toSet()
        val wantsMedia = requested.contains(android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE) ||
            requested.contains(android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        if (isMeet && wantsMedia) {
            val media = requested.filter {
                it == android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                    it == android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE
            }.toTypedArray()
            activity.runOnUiThread { request.grant(media) }
        } else {
            activity.runOnUiThread { request.deny() }
        }
    }
}
