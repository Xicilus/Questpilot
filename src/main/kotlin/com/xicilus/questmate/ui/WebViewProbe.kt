package com.xicilus.questmate.ui

/**
 * Headless probe for the sign-in webview: opens DiscordWebView without the Compose UI and polls
 * the page title/URL so we can verify discord.com loads, the XSP override fires, and the JS hooks
 * park values — all without needing real credentials.
 */
fun main() {
    com.xicilus.questmate.core.ClientConfig.init(com.xicilus.questmate.data.Store())
    println("probe: obtaining webview…")
    val w = DiscordWebView.obtain()
    // Show the browser in a real window once the component exists — CEF throttles hidden browsers.
    val frame = java.awt.Frame("QP probe")
    frame.setSize(1000, 700)
    var added = false
    var probed = false
    var lastUrl = ""
    repeat(90) {
        Thread.sleep(1000)
        val t = w.readToken() // also surfaces QM_XSP titles into webview.log
        if (!added && w.component != null) {
            added = true
            java.awt.EventQueue.invokeLater {
                frame.add(java.awt.BorderLayout.CENTER, w.component)
                frame.isVisible = true
            }
        }
        if (w.url != lastUrl) { println("[${it}s] url -> ${w.url}"); lastUrl = w.url }
        if (w.failed != null) { println("[${it}s] FAILED: ${w.failed}"); return }
        if (w.ready && it % 5 == 0) println("[${it}s] ready progress=${w.progress} url=${w.url.take(80)} title=${w.debugTitle().take(60)}")
        // Once loaded, grab what the page actually rendered — title/body/scripts — via title parking.
        if (!probed && w.progress >= 100) {
            probed = true
            Thread.sleep(3000) // let the SPA finish booting
            w.evalJs(PROBE_JS)
        }
        val dt = w.debugTitle()
        if (dt.startsWith("QM_PROBE:")) {
            val payload = dt.removePrefix("QM_PROBE:")
            val decoded = runCatching {
                String(java.util.Base64.getDecoder().decode(payload))
            }.getOrDefault(payload)
            println("PAGE STATE: $decoded")
            return
        }
        if (t.isNotEmpty()) { println("[${it}s] TOKEN CAPTURED len=${t.length}"); return }
    }
    println("probe: done (no token — expected without credentials)")
}

private const val PROBE_JS = """
(function () {
  try {
    var body = (document.body && document.body.innerText || '').replace(/\\s+/g, ' ').slice(0, 300);
    var info = JSON.stringify({
      title: document.title,
      readyState: document.readyState,
      bodyLen: document.body ? document.body.innerText.length : -1,
      scripts: document.scripts ? document.scripts.length : -1,
      hasRoot: !!document.getElementById('app-mount') || !!document.getElementById('app') || !!document.querySelector('#app-mount, .app'),
      body: body
    });
    var n = 0;
    var t = setInterval(function () {
      try { document.title = 'QM_PROBE:' + btoa(unescape(encodeURIComponent(info))); } catch (e) {}
      if (++n > 40) clearInterval(t);
    }, 250);
  } catch (e) { document.title = 'QM_PROBE:ERR ' + e; }
})()
"""
