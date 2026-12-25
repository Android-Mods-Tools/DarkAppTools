package net.ryuya_dev.darkapps

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.util.LruCache
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.R as MaterialR
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.textfield.TextInputEditText
import java.io.IOException
import org.json.JSONArray
import org.json.JSONException

class LicensesActivity : AppCompatActivity() {
    private data class Document(
        val id: String,
        val title: String,
        val license: String,
        val asset: String,
        val version: String = "",
        val notice: String = "",
    ) {
        fun matches(query: String) =
            title.contains(query, ignoreCase = true) ||
                id.contains(query, ignoreCase = true) ||
                license.contains(query, ignoreCase = true) ||
                version.contains(query, ignoreCase = true)
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var catalog: View
    private lateinit var list: ListView
    private val worker = BackgroundExecutors.serial("LicenseReader")
    private val cache = LruCache<String, String>(4)
    private var request = 0
    private var catalogPosition = 0
    private var pendingState: Bundle? = null
    private lateinit var reader: NestedScrollView
    private lateinit var search: TextInputEditText
    private lateinit var body: TextView
    private var selected: Document? = null
    private var catalogOffset = 0
    private var showingNotice = false
    private var offsets = IntArray(2)
    private val detailBack =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = back()
        }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_licenses)
        configureWindow()
        toolbar = findViewById(R.id.license_toolbar)
        toolbar.setNavigationOnClickListener { back() }
        onBackPressedDispatcher.addCallback(this, detailBack)
        catalog = findViewById(R.id.license_catalog)
        reader = findViewById(R.id.license_reader)
        search = findViewById(R.id.license_search)
        body = findViewById(R.id.license_text)
        list = findViewById(R.id.license_list)
        pendingState = state
        search.setText(state?.getString("query").orEmpty())
        worker.execute {
            val documents = try {
                loadDocuments()
            } catch (_: IOException) {
                emptyList()
            } catch (_: JSONException) {
                emptyList()
            }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                pendingState = null
                showCatalog(documents, state)
            }
        }
    }

    override fun onDestroy() {
        request++
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun showCatalog(documents: List<Document>, state: Bundle?) {
        val summary = findViewById<TextView>(R.id.license_summary)
        if (documents.isEmpty()) {
            summary.setText(R.string.legal_load_error)
            findViewById<View>(R.id.license_field).isVisible = false
            return
        }
        summary.text = getString(R.string.catalog_summary, documents.size)
        findViewById<View>(R.id.license_field).isVisible = documents.size >= 4
        val adapter = CatalogAdapter(documents)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ -> adapter.getItem(position).document?.let { open(it) } }
        list.emptyView = findViewById(R.id.license_empty)
        adapter.filter(search.text.toString())
        search.doAfterTextChanged { adapter.filter(it.toString()) }
        catalogPosition = state?.getInt("catalogPosition") ?: 0
        catalogOffset = state?.getInt("catalogOffset") ?: 0
        list.setSelectionFromTop(catalogPosition, catalogOffset)
        val id = state?.getString("library") ?: intent.getStringExtra("library")
        documents.firstOrNull { it.id == id }?.let { open(it, state) }
    }

    private fun configureWindow() {
        val frame = findViewById<View>(R.id.license_frame)
        val column = findViewById<View>(R.id.license_column)
        val surface = MaterialColors.getColor(frame, MaterialR.attr.colorSurface)
        val light = ColorUtils.calculateLuminance(surface) > 0.5
        WindowCompat.getInsetsController(window, frame).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
        ViewCompat.setOnApplyWindowInsetsListener(frame) { view, insets ->
            val types =
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            val safe = insets.getInsets(types)
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        frame.addOnLayoutChangeListener { view, left, _, right, _, _, _, _, _ ->
            val available = right - left - view.paddingLeft - view.paddingRight
            val width = if (available > dp(704)) dp(704) else -1
            if (column.layoutParams.width != width) {
                column.layoutParams = column.layoutParams.apply { this.width = width }
            }
        }
        ViewCompat.requestApplyInsets(frame)
    }

    private fun loadDocuments(): List<Document> {
        val catalog = JSONArray(read("legal/libraries.json"))
        return List(catalog.length()) { index ->
            val row = catalog.getJSONObject(index)
            val id = row.getString("id")
            Document(
                id = id,
                title =
                    when (id) {
                        "project" -> getString(R.string.app_name)
                        else -> row.getString("title")
                    },
                license = row.getString("license"),
                asset = row.getString("asset"),
                version =
                    if (id == "project") BuildConfig.VERSION_NAME else row.optString("version"),
                notice = row.optString("notice"),
            )
        }
    }

    private fun read(path: String): String = cache.get(path) ?: assets.open(path).bufferedReader()
        .use { it.readText() }.also { cache.put(path, it) }

    private data class Row(val heading: Int, val document: Document? = null)

    private class Holder(view: View) {
        val title = view.findViewById<TextView>(R.id.entry_name)
        val badge = view.findViewById<TextView>(R.id.entry_badge)
        val version = view.findViewById<TextView>(R.id.entry_version)
    }

    private inner class CatalogAdapter(documents: List<Document>) : BaseAdapter() {
        private val sections = documents.partition { it.id == "project" }
        private val rows = mutableListOf<Row>()

        fun filter(text: String) {
            rows.clear()
            val query = text.trim()
            fun section(heading: Int, entries: List<Document>) {
                val matches = entries.filter { it.matches(query) }
                if (matches.isEmpty()) return
                rows.add(Row(heading))
                matches.forEach { rows.add(Row(heading, it)) }
            }
            section(R.string.license_app_section, sections.first)
            section(R.string.license_libraries_section, sections.second)
            notifyDataSetChanged()
        }

        override fun getCount() = rows.size
        override fun getItem(position: Int) = rows[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getViewTypeCount() = 2
        override fun getItemViewType(position: Int) = if (isEnabled(position)) 1 else 0
        override fun areAllItemsEnabled() = false
        override fun isEnabled(position: Int) = rows[position].document != null

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = rows[position]
            val item = row.document
            if (item == null) {
                val heading = convertView ?: layoutInflater.inflate(R.layout.license_section, parent, false)
                (heading as TextView).setText(row.heading)
                return heading
            }
            val view = convertView ?: layoutInflater.inflate(R.layout.license_row, parent, false).also {
                val holder = Holder(it)
                it.tag = holder
                badge(holder.badge, "", MaterialR.attr.colorSecondaryContainer)
            }
            val holder = view.tag as Holder
            holder.title.text = item.title
            holder.badge.text = item.license
            holder.version.text = item.version
            holder.version.isVisible = item.version.isNotBlank()
            return view
        }
    }

    private fun rememberPosition() {
        catalogPosition = list.firstVisiblePosition
        catalogOffset = list.getChildAt(0)?.top ?: 0
    }

    private fun badge(label: TextView, value: String, color: Int) {
        label.text = value
        label.background =
            GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(MaterialColors.getColor(label, color))
            }
    }

    private fun open(item: Document, state: Bundle? = null) {
        if (state == null) rememberPosition()
        selected = item
        detailBack.isEnabled = !intent.hasExtra("library")
        search.clearFocus()
        WindowCompat.getInsetsController(window, search).hide(WindowInsetsCompat.Type.ime())
        catalog.isVisible = false
        reader.isVisible = true
        toolbar.title = item.title
        val copy = toolbar.menu.add(R.string.license_copy_action)
        copy.setIcon(R.drawable.ic_license_copy)
        copy.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        copy.setOnMenuItemClickListener {
            getSystemService(ClipboardManager::class.java)?.let { clipboard ->
                clipboard.setPrimaryClip(ClipData.newPlainText(item.title, body.text.toString()))
                Toast.makeText(this, R.string.license_copied, Toast.LENGTH_SHORT).show()
            }
            true
        }
        findViewById<TextView>(R.id.reader_title).text = item.title
        badge(findViewById(R.id.reader_badge), item.license, MaterialR.attr.colorPrimaryContainer)
        findViewById<TextView>(R.id.reader_meta).apply {
            text =
                listOf(
                        item.version,
                        if (item.id == "project") packageName else item.id,
                    )
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
        }
        offsets = state?.getIntArray("offsets") ?: IntArray(2)
        showingNotice = item.notice.isNotBlank() && state?.getBoolean("notice") == true
        val tabs = findViewById<MaterialButtonToggleGroup>(R.id.reader_tabs)
        tabs.clearOnButtonCheckedListeners()
        tabs.isVisible = item.notice.isNotBlank()
        tabs.check(if (showingNotice) R.id.reader_notice else R.id.reader_license)
        fun display() {
            val current = ++request
            val notice = showingNotice
            body.text = ""
            copy.isEnabled = false
            worker.execute {
                val text = try {
                    when {
                        !notice -> read(item.asset)
                        item.notice.startsWith("legal/") -> read(item.notice)
                        else -> item.notice
                    }
                } catch (_: IOException) {
                    null
                }
                runOnUiThread {
                    if (request != current || isDestroyed || isFinishing) return@runOnUiThread
                    body.text = text ?: getString(R.string.legal_load_error)
                    copy.isEnabled = text != null
                    reader.doOnNextLayout {
                        if (request == current) reader.scrollTo(0, offsets[tabIndex()])
                    }
                    reader.requestLayout()
                }
            }
        }
        tabs.addOnButtonCheckedListener { _, id, checked ->
            if (checked) {
                offsets[tabIndex()] = reader.scrollY
                showingNotice = id == R.id.reader_notice
                display()
            }
        }
        display()
    }

    private fun tabIndex() = if (showingNotice) 1 else 0

    private fun back() {
        if (!detailBack.isEnabled) {
            finish()
            return
        }
        request++
        selected = null
        detailBack.isEnabled = false
        toolbar.menu.clear()
        toolbar.setTitle(R.string.legal_title)
        reader.isVisible = false
        catalog.isVisible = true
        list.setSelectionFromTop(catalogPosition, catalogOffset)
    }

    override fun onSaveInstanceState(out: Bundle) {
        out.putString("query", search.text.toString())
        pendingState?.let {
            out.putAll(it)
            super.onSaveInstanceState(out)
            return
        }
        if (selected == null) rememberPosition()
        out.putInt("catalogPosition", catalogPosition)
        out.putInt("catalogOffset", catalogOffset)
        out.putString("library", selected?.id)
        if (selected != null) {
            offsets[tabIndex()] = reader.scrollY
            out.putIntArray("offsets", offsets)
            out.putBoolean("notice", showingNotice)
        }
        super.onSaveInstanceState(out)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}
