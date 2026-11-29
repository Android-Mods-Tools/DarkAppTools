package dev.ryuya.darkapps

import android.net.Uri
import android.webkit.WebView
import org.json.JSONObject

internal object SesameWebAppearance {
    private const val ORIGIN = "https://biz.candyhouse.co"
    private const val STYLE_ID = "dark-app-tools-sesame-tabs"
    private const val NAVIGATION = ".MuiBottomNavigation-root"
    private const val ACTION = "button.MuiBottomNavigationAction-root"
    private const val LABEL = ".MuiBottomNavigationAction-label"
    private const val INDICATOR = "[aria-hidden=true]"
    private const val BAR = ".MuiBox-root:has(> $INDICATOR + $NAVIGATION > $ACTION)"
    private const val TABS = "$BAR > $NAVIGATION > $ACTION"
    // The reviewed pages use these 96px SVGs as their decorative empty-state glyphs.
    private const val EMPTY_ICON = "#root .MuiBox-root > svg[width='96'][height='96']"
    private const val VISION_EMPTY = "$EMPTY_ICON:has(> path[d^='M12,20.2c-0.1,0-0.3-0.1'])"
    private const val CONTACTS_EMPTY = "$EMPTY_ICON:has(> path[d^='M18.8,19.8L18.8,19.3155'])"
    private const val BLE_POWER_SLIDER = ".MuiSlider-root input[type='range'][min='-4'][max='20'][step='1']"
    private const val BLE_POWER_CARD = ".MuiBox-root:empty:first-child + .MuiBox-root $BLE_POWER_SLIDER"
    private const val DEVICE_EXTRAS = "#root .MuiBox-root:has(> $BLE_POWER_CARD)"

    private val palette = """
        $BAR {
          color-scheme: only dark;
          background-color: #1c2429 !important;
          border-color: #657078 !important;
        }
        $BAR > $INDICATOR {
          background-color: #2a383c !important;
        }
        $TABS {
          color: #d0dbe0 !important;
        }
        $TABS.Mui-selected {
          color: #7ce0dc !important;
        }
        $TABS $LABEL {
          color: inherit !important;
        }
        $VISION_EMPTY,
        $CONTACTS_EMPTY {
          color-scheme: only dark;
          color: #a8b5bb !important;
        }
        $DEVICE_EXTRAS > .MuiBox-root:empty:first-child,
        $DEVICE_EXTRAS > .MuiBox-root:nth-child(2) + .MuiBox-root:empty {
          height: 16px !important;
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
        if (url.scheme == "https" && url.host == "biz.candyhouse.co" && (url.port == -1 || url.port == 443)) {
            view.evaluateJavascript(script, null)
        }
    }
}
