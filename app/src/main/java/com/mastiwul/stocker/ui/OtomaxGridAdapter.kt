package com.mastiwul.stocker.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class OtomaxGridAdapter(
    private val context: Context,
    private val onCellClick: (row: GridRow, colIndex: Int) -> Unit,
    private val onRowLongClick: (view: View, row: GridRow) -> Unit
) : RecyclerView.Adapter<OtomaxGridAdapter.GridVH>() {

    data class ColumnSpec(
        val title: String,
        val widthDp: Int,
        val gravity: Int = Gravity.START or Gravity.CENTER_VERTICAL
    )

    data class GridRow(
        val cells: List<String>,
        val textColors: List<Int> = emptyList(),
        val onClick: (() -> Unit)? = null,
        val onLongClick: ((View) -> Unit)? = null
    )

    private var columns: List<ColumnSpec> = emptyList()
    private var rows: List<GridRow> = emptyList()
    private var selectedRowPos: Int = -1
    private var selectedColPos: Int = -1

    fun submitTable(newCols: List<ColumnSpec>, newRows: List<GridRow>, keepSelection: Boolean = false) {
        columns = newCols
        rows = newRows
        if (!keepSelection || selectedRowPos >= newRows.size || selectedColPos >= newCols.size) {
            selectedRowPos = -1
            selectedColPos = -1
        }
        notifyDataSetChanged()
    }

    fun clearSelection() {
        val prev = selectedRowPos
        selectedRowPos = -1
        selectedColPos = -1
        if (prev in rows.indices) notifyItemChanged(prev)
    }

    fun dpToPx(dp: Int): Int = (dp * context.resources.displayMetrics.density).toInt()

    fun buildHeaderInto(
        container: LinearLayout,
        cols: List<ColumnSpec>,
        sortColIndex: Int = -1,
        sortAscending: Boolean = true,
        onHeaderClick: ((Int) -> Unit)? = null
    ) {
        container.removeAllViews()
        for (i in cols.indices) {
            val col = cols[i]
            val arrow = when {
                i != sortColIndex -> ""
                sortAscending -> " ▲"
                else -> " ▼"
            }
            val isSorted = i == sortColIndex
            val tv = TextView(context).apply {
                text = col.title + arrow
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isSorted) Color.parseColor("#1D4ED8") else Color.parseColor("#0F172A"))
                if (isSorted) setBackgroundColor(Color.parseColor("#DBEAFE"))
                gravity = col.gravity
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dpToPx(8), dpToPx(6), dpToPx(8), dpToPx(6))
                layoutParams = LinearLayout.LayoutParams(dpToPx(col.widthDp), ViewGroup.LayoutParams.MATCH_PARENT)
                if (onHeaderClick != null) {
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { onHeaderClick(i) }
                }
            }
            container.addView(tv)
            if (i < cols.lastIndex) {
                container.addView(verticalDivider("#94A3B8"))
            }
        }
    }

    private fun verticalDivider(colorHex: String): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(dpToPx(1), ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(Color.parseColor(colorHex))
    }

    class GridVH(val rowLayout: LinearLayout) : RecyclerView.ViewHolder(rowLayout)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GridVH {
        val wrapper = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val rowLine = LinearLayout(parent.context).apply {
            orientation = LinearLayout.HORIZONTAL
            minimumHeight = dpToPx(38)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val bottomBorder = View(parent.context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpToPx(1)
            )
            setBackgroundColor(Color.parseColor("#CBD5E1"))
        }
        wrapper.addView(rowLine)
        wrapper.addView(bottomBorder)
        return GridVH(wrapper)
    }

    override fun getItemCount(): Int = rows.size

    override fun onBindViewHolder(holder: GridVH, position: Int) {
        val rowData = rows[position]
        val rowLine = holder.rowLayout.getChildAt(0) as LinearLayout
        rowLine.removeAllViews()

        val baseBgColor = if (position % 2 == 1) Color.parseColor("#F8FAFC") else Color.parseColor("#FFFFFF")
        rowLine.setBackgroundColor(baseBgColor)

        for (i in columns.indices) {
            val col = columns[i]
            val cellText = rowData.cells.getOrElse(i) { "" }
            val isCellSelected = (position == selectedRowPos) && (i == selectedColPos)
            val customColor = rowData.textColors.getOrNull(i)

            val txtColor = when {
                isCellSelected -> Color.WHITE
                customColor != null -> customColor
                else -> Color.parseColor("#0F172A")
            }

            val tv = TextView(context).apply {
                text = cellText
                textSize = 12f
                if (isCellSelected || customColor != null) {
                    setTypeface(null, Typeface.BOLD)
                }
                setTextColor(txtColor)
                if (isCellSelected) {
                    setBackgroundColor(Color.parseColor("#1D4ED8"))
                }
                gravity = col.gravity
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dpToPx(8), dpToPx(7), dpToPx(8), dpToPx(7))
                layoutParams = LinearLayout.LayoutParams(
                    dpToPx(col.widthDp),
                    ViewGroup.LayoutParams.MATCH_PARENT
                )

                // Klik sel: highlight sel spesifik gaya OtoMax tanpa auto-copy
                setOnClickListener {
                    val prevRow = selectedRowPos
                    val curPos = holder.bindingAdapterPosition
                    if (curPos != RecyclerView.NO_POSITION) {
                        selectedRowPos = curPos
                        selectedColPos = i
                        if (prevRow >= 0) notifyItemChanged(prevRow)
                        if (selectedRowPos >= 0 && selectedRowPos != prevRow) notifyItemChanged(selectedRowPos)
                        onCellClick(rows[curPos], i)
                    }
                }

                // Long-press pada sel mana pun memicu menu konteks baris
                setOnLongClickListener { v ->
                    val prevRow = selectedRowPos
                    val curPos = holder.bindingAdapterPosition
                    if (curPos != RecyclerView.NO_POSITION) {
                        selectedRowPos = curPos
                        selectedColPos = i
                        if (prevRow >= 0) notifyItemChanged(prevRow)
                        if (selectedRowPos >= 0 && selectedRowPos != prevRow) notifyItemChanged(selectedRowPos)
                        if (rows[curPos].onLongClick != null) {
                            onRowLongClick(v, rows[curPos])
                            true
                        } else {
                            false
                        }
                    } else {
                        false
                    }
                }
            }
            rowLine.addView(tv)
            if (i < columns.lastIndex) {
                rowLine.addView(verticalDivider("#CBD5E1"))
            }
        }
    }
}
