package dev.ryuya.darkapps

import android.net.Uri
import android.webkit.WebView
import org.json.JSONObject

internal object SesameTabAppearance {
    private const val ORIGIN = "https://biz.candyhouse.co"
    private const val STYLE_ID = "dark-app-tools-sesame-tabs"
    private const val NAVIGATION = ".MuiBottomNavigation-root"
    private const val ACTION = "button.MuiBottomNavigationAction-root"
    private const val LABEL = ".MuiBottomNavigationAction-label"
    private const val INDICATOR = "[aria-hidden=true]"
    private const val BAR = ".MuiBox-root:has(> $INDICATOR + $NAVIGATION > $ACTION)"
    private const val TABS = "$BAR > $NAVIGATION > $ACTION"

    private val palette = """
        $BAR {
          color-scheme: only dark;
          background-color: #1c2429 !important;
          border-color: #657078 !important;
        }
        $BAR > $INDICATOR {
          background-color: #34535b !important;
          box-shadow: inset 0 0 0 1.5px #7ddcde !important;
        }
        $TABS {
          color: #d0dbe0 !important;
        }
        $TABS.Mui-selected {
          color: #a0fbf2 !important;
        }
        $TABS $LABEL {
          color: inherit !important;
        }
        $TABS.Mui-selected $LABEL {
          font-weight: 700 !important;
        }
    """.trimIndent()

    private val install = """
        (() => {
          if (location.origin !== '$ORIGIN' || !document.head) return;
          let style = document.getElementById('$STYLE_ID');
          if (!style) {
            style = document.createElement('style');
            style.id = '$STYLE_ID';
            document.head.appendChild(style);
          }
          style.textContent = ${JSONObject.quote(palette)};
        })();
    """.trimIndent()

    private const val REMOVE =
        "if (location.origin === '$ORIGIN') document.getElementById('$STYLE_ID')?.remove();"

    fun apply(view: WebView) = evaluate(view, install)

    fun remove(view: WebView) = evaluate(view, REMOVE)

    private fun evaluate(view: WebView, script: String) {
        val url = view.url?.let(Uri::parse) ?: return
        if (url.scheme == "https" && url.host == "biz.candyhouse.co" && url.port in listOf(-1, 443)) {
            view.evaluateJavascript(script, null)
        }
    }
}
