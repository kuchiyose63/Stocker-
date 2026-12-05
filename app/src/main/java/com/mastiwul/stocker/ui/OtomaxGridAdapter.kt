package com.mastiwul.stocker.ui

import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

data class GridColumn(
    val title: String,
    val widthDp: Int = 0, // 0 means use weight
    val weight: Float = 1f,
    val gravity: Int = Gravity.START or Gravity.CENTER_VERTICAL
)

data class GridRow(
    val id: String,
    val cells: List<String>,
    val cellColors: List<Int?> = emptyList(),
    val cellBold: List<Boolean> = emptyList(),
    val isWarning: Boolean = false
)

class OtomaxGridAdapter(
    private var columns: List<GridColumn>,
    private val onCellClick: (rowIndex: Int, colIndex: Int, row: GridRow) -> Unit,
    private val onRowLongClick: (rowIndex: Int, row: GridRow) -> Unit
) : RecyclerView.Adapter<OtomaxGridAdapter.GridViewHolder>() {

    private var rows: List<GridRow> = emptyList()
    var selectedRowIndex: Int = -1
        private set
    var selectedColIndex: Int = -1
        private set

    fun submitData(newColumns: List<GridColumn>, newRows: List<GridRow>, keepSelection: Boolean = false) {
        this.columns = newColumns
        this.rows = newRows
        if (!keepSelection) {
            selectedRowIndex = -1
            selectedColIndex = -1
        } else if (selectedRowIndex >= newRows.size || selectedColIndex >= newColumns.size) {
            selectedRowIndex = -1
            selectedColIndex = -1
        }
        notifyDataSetChanged()
    }

    fun selectCell(rowIndex: Int, colIndex: Int) {
        val prevRow = selectedRowIndex
        selectedRowIndex = rowIndex
        selectedColIndex = colIndex
        if (prevRow in rows.indices) notifyItemChanged(prevRow)
        if (rowIndex in rows.indices && rowIndex != prevRow) notifyItemChanged(rowIndex)
    }

    fun clearSelection() {
        val prevRow = selectedRowIndex
        selectedRowIndex = -1
        selectedColIndex = -1
        if (prevRow in rows.indices) notifyItemChanged(prevRow)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GridViewHolder {
        val context = parent.context
        val density = context.resources.displayMetrics.density
        val padH = (6 * density).toInt()
        val padV = (8 * density).toInt()

        val rowLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            minimumHeight = (38 * density).toInt()
        }

        val cellViews = mutableListOf<TextView>()
        columns.forEach { col ->
            val tv = TextView(context).apply {
                layoutParams = if (col.widthDp > 0) {
                    LinearLayout.LayoutParams((col.widthDp * density).toInt(), ViewGroup.LayoutParams.MATCH_PARENT)
                } else {
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, col.weight)
                }
                gravity = col.gravity
                setPadding(padH, padV, padH, padV)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            rowLayout.addView(tv)
            cellViews.add(tv)
        }

        return GridViewHolder(rowLayout, cellViews)
    }

    override fun onBindViewHolder(holder: GridViewHolder, position: Int) {
        val row = rows[position]
        val isRowHasSelectedCell = position == selectedRowIndex

        val baseRowBg = when {
            row.isWarning -> Color.parseColor("#FFEBEE")
            position % 2 == 0 -> Color.parseColor("#FFFFFF")
            else -> Color.parseColor("#F5F8FC")
        }

        // Background container baris tetap warna zebra/normal
        holder.rowLayout.setBackgroundColor(baseRowBg)

        holder.cellViews.forEachIndexed { index, tv ->
            val text = row.cells.getOrElse(index) { "" }
            tv.text = text

            val isThisCellSelected = isRowHasSelectedCell && (index == selectedColIndex)

            if (isThisCellSelected) {
                // Highlight eksklusif hanya pada satu sel yang diklik (gaya OtoMax)
                tv.setBackgroundColor(Color.parseColor("#0A3D91"))
                tv.setTextColor(Color.WHITE)
                tv.setTypeface(null, Typeface.BOLD)
            } else {
                // Garis pemisah antar sel halus & background transparan mengikuti baris
                tv.setBackgroundColor(Color.TRANSPARENT)
                val customColor = row.cellColors.getOrNull(index)
                tv.setTextColor(customColor ?: Color.parseColor("#111111"))
                val isBold = row.cellBold.getOrNull(index) == true
                tv.setTypeface(null, if (isBold) Typeface.BOLD else Typeface.NORMAL)
            }

            // Klik spesifik pada tiap sel
            tv.setOnClickListener {
                val adapterPos = holder.bindingAdapterPosition
                if (adapterPos != RecyclerView.NO_POSITION) {
                    selectCell(adapterPos, index)
                    onCellClick(adapterPos, index, rows[adapterPos])
                }
            }

            // Long-press pada sel manapun akan memicu menu long-press baris tersebut
            tv.setOnLongClickListener {
                val adapterPos = holder.bindingAdapterPosition
                if (adapterPos != RecyclerView.NO_POSITION) {
                    selectCell(adapterPos, index)
                    onRowLongClick(adapterPos, rows[adapterPos])
                    true
                } else {
                    false
                }
            }
        }
    }

    override fun getItemCount(): Int = rows.size

    class GridViewHolder(
        val rowLayout: LinearLayout,
        val cellViews: List<TextView>
    ) : RecyclerView.ViewHolder(rowLayout)

    companion object {
        fun buildHeaderView(
            container: LinearLayout,
            columns: List<GridColumn>,
            sortColIndex: Int = -1,
            sortAscending: Boolean = true,
            onHeaderClick: ((colIndex: Int) -> Unit)? = null
        ) {
            container.removeAllViews()
            val context = container.context
            val density = context.resources.displayMetrics.density
            val padH = (6 * density).toInt()
            val padV = (8 * density).toInt()

            columns.forEachIndexed { index, col ->
                val arrow = when {
                    index != sortColIndex -> ""
                    sortAscending -> " ▲"
                    else -> " ▼"
                }

                val tv = TextView(context).apply {
                    layoutParams = if (col.widthDp > 0) {
                        LinearLayout.LayoutParams((col.widthDp * density).toInt(), ViewGroup.LayoutParams.MATCH_PARENT)
                    } else {
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, col.weight)
                    }
                    text = col.title + arrow
                    gravity = col.gravity
                    setPadding(padH, padV, padH, padV)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(
                        if (index == sortColIndex) Color.parseColor("#0A3D91")
                        else Color.parseColor("#222222")
                    )
                    if (index == sortColIndex) {
                        setBackgroundColor(Color.parseColor("#D6E4F7"))
                    }
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END

                    if (onHeaderClick != null) {
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { onHeaderClick(index) }
                    }
                }
                container.addView(tv)
            }
        }
    }
}
