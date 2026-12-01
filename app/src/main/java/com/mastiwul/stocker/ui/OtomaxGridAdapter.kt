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
    private val onRowClick: (GridRow) -> Unit,
    private val onRowLongClick: (View, GridRow) -> Unit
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
    private var selectedPos: Int = 0

    fun submitTable(newCols: List<ColumnSpec>, newRows: List<GridRow>) {
        columns = newCols
        rows = newRows
        selectedPos = if (newRows.isNotEmpty()) 0 else -1
        notifyDataSetChanged()
    }

    fun dpToPx(dp: Int): Int = (dp * context.resources.displayMetrics.density).toInt()

    fun buildHeaderInto(container: LinearLayout, cols: List<ColumnSpec>) {
        container.removeAllViews()
        for (i in cols.indices) {
            val col = cols[i]
            val tv = TextView(context).apply {
                text = col.title
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                gravity = col.gravity
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dpToPx(8), dpToPx(6), dpToPx(8), dpToPx(6))
                layoutParams = LinearLayout.LayoutParams(dpToPx(col.widthDp), ViewGroup.LayoutParams.MATCH_PARENT)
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

        val isSelected = position == selectedPos
        val bgColor = when {
            isSelected -> Color.parseColor("#1D4ED8")
            position % 2 == 1 -> Color.parseColor("#F8FAFC")
            else -> Color.parseColor("#FFFFFF")
        }
        rowLine.setBackgroundColor(bgColor)

        for (i in columns.indices) {
            val col = columns[i]
            val rawVal = rowData.cells.getOrElse(i) { "" }
            val cellText = if (i == 0 && isSelected && rawVal.isNotBlank()) "▶ $rawVal" else rawVal
            val customColor = rowData.textColors.getOrNull(i)
            val txtColor = when {
                isSelected -> Color.WHITE
                customColor != null -> customColor
                else -> Color.parseColor("#0F172A")
            }

            val tv = TextView(context).apply {
                text = cellText
                textSize = 12f
                if (isSelected || customColor != null) {
                    setTypeface(null, Typeface.BOLD)
                }
                setTextColor(txtColor)
                gravity = col.gravity
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dpToPx(8), dpToPx(7), dpToPx(8), dpToPx(7))
                layoutParams = LinearLayout.LayoutParams(
                    dpToPx(col.widthDp),
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            rowLine.addView(tv)
            if (i < columns.lastIndex) {
                rowLine.addView(verticalDivider(if (isSelected) "#60A5FA" else "#CBD5E1"))
            }
        }

        holder.rowLayout.setOnClickListener {
            val prev = selectedPos
            selectedPos = holder.bindingAdapterPosition
            if (prev >= 0) notifyItemChanged(prev)
            if (selectedPos >= 0) notifyItemChanged(selectedPos)
            onRowClick(rowData)
        }

        holder.rowLayout.setOnLongClickListener { v ->
            val prev = selectedPos
            selectedPos = holder.bindingAdapterPosition
            if (prev >= 0) notifyItemChanged(prev)
            if (selectedPos >= 0) notifyItemChanged(selectedPos)
            if (rowData.onLongClick != null) {
                onRowLongClick(v, rowData)
                true
            } else {
                false
            }
        }
    }
}
