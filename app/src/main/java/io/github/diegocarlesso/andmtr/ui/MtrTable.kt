package io.github.diegocarlesso.andmtr.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.diegocarlesso.andmtr.core.HopStat

private data class TableColumn(val title: String, val width: Dp, val alignEnd: Boolean)

private val Columns = listOf(
    TableColumn("Hostname", 186.dp, false),
    TableColumn("Nr", 34.dp, true),
    TableColumn("Loss %", 54.dp, true),
    TableColumn("Sent", 46.dp, true),
    TableColumn("Recv", 46.dp, true),
    TableColumn("Best", 46.dp, true),
    TableColumn("Avrg", 46.dp, true),
    TableColumn("Worst", 50.dp, true),
    TableColumn("Last", 46.dp, true),
)

/**
 * The report list: a fixed header over a white list view, both scrolling horizontally together,
 * with the same nine columns WinMTR shows.
 */
@Composable
fun MtrTable(
    hops: List<HopStat>,
    noResponseLabel: String,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onLongPress: (HopStat) -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    Column(modifier.background(WinColors.ListBackground)) {
        TableHeader(scrollState)
        LazyColumn(Modifier.fillMaxSize()) {
            items(hops, key = { it.index }) { hop ->
                HopRow(
                    hop = hop,
                    noResponseLabel = noResponseLabel,
                    selected = hop.index == selectedIndex,
                    onSelect = { onSelect(hop.index) },
                    onLongPress = { onLongPress(hop) },
                    scrollState = scrollState,
                )
            }
        }
    }
}

@Composable
private fun TableHeader(scrollState: ScrollState) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(WinColors.HeaderBackground)
            .drawBehind {
                drawLine(
                    color = WinColors.HeaderUnderline,
                    start = Offset(0f, size.height - 1f),
                    end = Offset(size.width, size.height - 1f),
                    strokeWidth = 1f,
                )
            }
            .horizontalScroll(scrollState),
    ) {
        Columns.forEachIndexed { index, column ->
            Box(
                Modifier
                    .width(column.width)
                    .height(30.dp)
                    .drawBehind {
                        if (index < Columns.lastIndex) {
                            drawLine(
                                color = WinColors.HeaderSeparator,
                                start = Offset(size.width - 1f, 5f),
                                end = Offset(size.width - 1f, size.height - 6f),
                                strokeWidth = 1f,
                            )
                        }
                    }
                    .padding(horizontal = 6.dp),
                contentAlignment = if (column.alignEnd) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                BasicText(
                    text = column.title,
                    style = WinType.header,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HopRow(
    hop: HopStat,
    noResponseLabel: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onLongPress: () -> Unit,
    scrollState: ScrollState,
) {
    val name = buildString {
        append(hop.displayName(noResponseLabel))
        hop.note?.let { append(" ").append(it) }
    }
    val lossColor = if (hop.lossPercent >= 20 && hop.sent > 2) WinColors.Loss else WinColors.Text

    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) WinColors.Selection else Color.Transparent)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onSelect,
                onLongClick = { onSelect(); onLongPress() },
            )
            .drawBehind {
                drawLine(
                    color = WinColors.Grid,
                    start = Offset(0f, size.height - 1f),
                    end = Offset(size.width, size.height - 1f),
                    strokeWidth = 1f,
                )
            }
            .horizontalScroll(scrollState),
    ) {
        Cell(Columns[0], name, alignEnd = false)
        Cell(Columns[1], hop.index.toString())
        Cell(Columns[2], hop.lossPercent.toString(), color = lossColor)
        Cell(Columns[3], hop.sent.toString())
        Cell(Columns[4], hop.received.toString())
        Cell(Columns[5], hop.best.toString())
        Cell(Columns[6], hop.average.toString())
        Cell(Columns[7], hop.worst.toString())
        Cell(Columns[8], hop.last.toString())
    }
}

@Composable
private fun Cell(
    column: TableColumn,
    text: String,
    alignEnd: Boolean = true,
    color: Color = WinColors.Text,
) {
    Box(
        Modifier
            .width(column.width)
            .height(28.dp)
            .padding(horizontal = 6.dp),
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        BasicText(
            text = text,
            style = WinType.cell.copy(
                color = color,
                textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
