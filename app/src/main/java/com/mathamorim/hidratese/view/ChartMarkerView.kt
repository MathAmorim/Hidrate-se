package com.mathamorim.hidratese.view

import android.content.Context
import android.widget.TextView
import com.github.mikephil.charting.components.MarkerView
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.highlight.Highlight
import com.github.mikephil.charting.utils.MPPointF
import com.mathamorim.hidratese.R
import kotlin.math.roundToInt

class ChartMarkerView(
    context: Context,
    private val labels: List<String>
) : MarkerView(context, R.layout.marker_chart_tooltip) {

    private val tvLabel: TextView = findViewById(R.id.tv_marker_label)
    private val tvValue: TextView = findViewById(R.id.tv_marker_value)

    override fun refreshContent(e: Entry?, highlight: Highlight?) {
        if (e != null) {
            val idx = e.x.roundToInt()
            tvLabel.text = labels.getOrNull(idx) ?: ""
            tvValue.text = "${e.y.roundToInt()}ml"
        }
        super.refreshContent(e, highlight)
    }

    override fun getOffset(): MPPointF {
        return MPPointF(-(width / 2f), -height.toFloat() - 12f)
    }
}
