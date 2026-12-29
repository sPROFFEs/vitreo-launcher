package dev.vitreo.launcher.core

const val ID_BUILTIN_CLOCK = -100
const val ID_BUILTIN_CALENDAR = -101

fun isBuiltinWidget(id: Int): Boolean = id == ID_BUILTIN_CLOCK || id == ID_BUILTIN_CALENDAR

/** Widget IDs are installation-local. Never put these in portable LauncherState backups. */
data class HomeWidgetPlacement(val id: Int, val page: Int = 0, val column: Int = 0, val row: Int = 0,
    val columns: Int = 2, val rows: Int = 2) {
    fun sanitized() = copy(page = page.coerceIn(0, 63), column = column.coerceIn(0, 3), row = row.coerceIn(0, 5),
        columns = if (columns <= 2) 2 else 4, rows = if (rows <= 2) 2 else 4)
}

data class HomeAppCell(val entry: HomeEntry, val column: Int, val row: Int)
data class HomeGridPage(
    val apps: List<HomeAppCell>,
    val widgets: List<HomeWidgetPlacement>,
    val builtins: Boolean,
    val builtinClock: Boolean = builtins,
    val builtinCalendar: Boolean = builtins,
    val clockPlacement: HomeWidgetPlacement? = null,
    val calendarPlacement: HomeWidgetPlacement? = null,
)

/** Reserve widget rectangles first, then flow apps through free cells in their saved order.
 * Repacking after a rotation/font/icon-size change never removes an app or a widget. */
fun planHomeGrid(entries: List<HomeEntry>, widgets: List<HomeWidgetPlacement>, rows: Int, builtins: Boolean,
    builtinClock: Boolean = builtins, builtinCalendar: Boolean = builtins): List<HomeGridPage> {
    require(rows in 1..6)
    val hasClock = builtins && builtinClock && rows >= 4
    val hasCalendar = builtins && builtinCalendar && rows >= 4
    class Page {
        val occupied = BooleanArray(rows * GRID_COLUMNS)
        val apps = mutableListOf<HomeAppCell>()
        val widgets = mutableListOf<HomeWidgetPlacement>()
        var clockPlacement: HomeWidgetPlacement? = null
        var calendarPlacement: HomeWidgetPlacement? = null

        fun fits(column: Int, row: Int, width: Int, height: Int): Boolean =
            column + width <= GRID_COLUMNS && row + height <= rows &&
                (row until row + height).all { y -> (column until column + width).all { x -> !occupied[y * GRID_COLUMNS + x] } }
        fun reserve(column: Int, row: Int, width: Int, height: Int) {
            repeat(height) { y -> repeat(width) { x -> occupied[(row + y) * GRID_COLUMNS + column + x] = true } }
        }
    }
    val pages = mutableListOf(Page())
    fun page(index: Int): Page { while (pages.size <= index) pages.add(Page()); return pages[index] }

    fun place(raw: HomeWidgetPlacement) {
        val widget = raw.sanitized()
        val height = minOf(widget.rows, rows)
        val maxColumn = GRID_COLUMNS - widget.columns
        val maxRow = rows - height
        val x = widget.column.coerceAtMost(maxColumn)
        val y = widget.row.coerceAtMost(maxRow)
        var index = widget.page
        while (true) {
            val p = page(index)
            var nearest = Int.MAX_VALUE
            var column = -1
            var row = -1
            // Keep the drop location whenever possible, otherwise minimize travel.
            // Row-major iteration is the tie breaker for equally close free cells.
            if (p.fits(x, y, widget.columns, height)) {
                column = x
                row = y
            } else {
                for (cy in 0..maxRow) for (cx in 0..maxColumn) {
                    val distance = (cx - x) * (cx - x) + (cy - y) * (cy - y)
                    if (distance < nearest && p.fits(cx, cy, widget.columns, height)) {
                        nearest = distance
                        column = cx
                        row = cy
                    }
                }
            }
            if (column >= 0) {
                p.reserve(column, row, widget.columns, height)
                val placed = widget.copy(page = index, column = column, row = row, rows = height)
                when (widget.id) {
                    ID_BUILTIN_CLOCK -> p.clockPlacement = placed
                    ID_BUILTIN_CALENDAR -> p.calendarPlacement = placed
                    else -> p.widgets.add(placed)
                }
                return
            }
            index++
        }
    }

    if (hasClock) place(widgets.firstOrNull { it.id == ID_BUILTIN_CLOCK } ?: HomeWidgetPlacement(ID_BUILTIN_CLOCK))
    if (hasCalendar) {
        val clock = pages.first().clockPlacement
        val defaultColumn = if (clock?.row == 0 && clock.column == 0) 2 else 0
        place(widgets.firstOrNull { it.id == ID_BUILTIN_CALENDAR } ?:
            HomeWidgetPlacement(ID_BUILTIN_CALENDAR, column = defaultColumn))
    }
    val seen = mutableSetOf<Int>()
    for (widget in widgets) if (widget.id >= 0 && seen.add(widget.id)) place(widget)
    var appPage = 0
    entries.forEach { entry ->
        while (true) {
            val p = page(appPage)
            val slot = p.occupied.indexOfFirst { !it }
            if (slot >= 0) {
                p.occupied[slot] = true
                p.apps.add(HomeAppCell(entry, slot % GRID_COLUMNS, slot / GRID_COLUMNS))
                break
            }
            appPage++
        }
    }
    return pages.map {
        HomeGridPage(
            apps = it.apps.toList(),
            widgets = it.widgets.toList(),
            builtins = it.clockPlacement != null || it.calendarPlacement != null,
            builtinClock = it.clockPlacement != null,
            builtinCalendar = it.calendarPlacement != null,
            clockPlacement = it.clockPlacement,
            calendarPlacement = it.calendarPlacement,
        )
    }
}
