package dev.vitreo.launcher.keyboard

import android.content.Context
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.*
import kotlin.math.roundToInt

internal data class EmojiGroup(val title: String, val entries: List<List<String>>)

internal fun parseEmojiGroups(text: String) = text.lineSequence().filter { it.isNotBlank() }.map { line ->
    val cells = line.split('\t')
    EmojiGroup(cells.first(), cells.drop(1).map { it.split(' ') })
}.toList()

/** Recycle only visible cells. Variants use a separate strip so a long press
 * cannot accidentally insert the default glyph, even while the grid scrolls. */
internal class EmojiPanel(
    context: Context, private val groups: List<EmojiGroup>, private val options: KeyboardOptions,
    private val inkColor: Int, private val selection: Int, private val sound: Boolean,
    private val insert: (String) -> Unit
) : LinearLayout(context) {
    private val labels = listOf("😀", "👋", "🐻", "🍎", "🚗", "⚽", "💡", "❤️", "🏁")
    private val glyphs = Paint()
    private val tabs = LinearLayout(context)
    private val header = FrameLayout(context)
    private val grid = GridView(context)
    private val adapter = Cells()
    private var entries = emptyList<List<String>>()
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        addView(header, LayoutParams.MATCH_PARENT, dp(36))
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        groups.forEachIndexed { index, group ->
            val tab = button(labels[index], 18f).apply {
                contentDescription = group.title
                setOnClickListener { select(index) }
            }
            tabs.addView(tab, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        grid.columnWidth = dp(42)
        grid.numColumns = GridView.AUTO_FIT
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.adapter = adapter
        grid.isSoundEffectsEnabled = sound
        grid.setOnItemClickListener { _, _, position, _ ->
            showTabs()
            commit(entries[position].first())
        }
        grid.setOnItemLongClickListener { _, _, position, _ ->
            val choices = entries[position]
            if (choices.size == 1) return@setOnItemLongClickListener false
            showVariants(choices)
            true
        }
        grid.isHapticFeedbackEnabled = options.haptic
        showTabs()
        select(0)
    }

    private fun button(label: String, size: Float) = TextView(context).apply {
        text = label
        textSize = size
        gravity = Gravity.CENTER
        maxLines = 1
        setTextColor(inkColor)
        isSoundEffectsEnabled = sound
    }

    private fun select(index: Int) {
        for (i in groups.indices) {
            tabs.getChildAt(i).apply {
                isSelected = index == i
                background = if (isSelected) GradientDrawable().apply {
                    setColor(selection)
                    cornerRadius = dp(9).toFloat()
                } else null
            }
        }
        entries = groups[index].entries.mapNotNull { family ->
            family.filter { glyphs.hasGlyph(it) }.takeIf { it.isNotEmpty() }
        }
        adapter.notifyDataSetChanged()
        grid.setSelection(0)
    }

    private fun commit(emoji: String) {
        if (options.haptic) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        insert(emoji)
    }

    private fun showTabs() {
        if (tabs.parent === header) return
        header.removeAllViews()
        header.addView(tabs)
    }

    private fun showVariants(choices: List<String>) {
        val strip = LinearLayout(context)
        strip.addView(button("×", 24f).apply {
            contentDescription = "Close variants"
            setOnClickListener { showTabs() }
        }, dp(38), LayoutParams.MATCH_PARENT)
        for (choice in choices) strip.addView(button(choice, 23f).apply {
            setOnClickListener {
                showTabs()
                commit(choice)
            }
        }, dp(42), LayoutParams.MATCH_PARENT)
        header.removeAllViews()
        header.addView(HorizontalScrollView(context).apply { addView(strip) })
    }

    private inner class Cells : BaseAdapter() {
        override fun getCount() = entries.size
        override fun getItem(position: Int) = entries[position].first()
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, recycled: View?, parent: ViewGroup): View {
            val tile = recycled as? TextView ?: button("", 25f).apply {
                layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, dp(43))
            }
            val emoji = getItem(position)
            tile.text = emoji
            tile.contentDescription = if (entries[position].size > 1) "$emoji, hold for variants" else emoji
            return tile
        }
    }
}
