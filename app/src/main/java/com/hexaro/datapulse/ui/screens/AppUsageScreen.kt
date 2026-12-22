package com.hexaro.datapulse.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hexaro.datapulse.data.AppUsageItem
import com.hexaro.datapulse.data.Formatting
import com.hexaro.datapulse.data.RecentWindow
import com.hexaro.datapulse.data.Timeframe
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.hexaro.datapulse.ui.theme.PulseBlue
import com.hexaro.datapulse.ui.theme.PulseBorder
import com.hexaro.datapulse.ui.theme.PulseCard
import com.hexaro.datapulse.ui.theme.PulseGreen
import com.hexaro.datapulse.ui.theme.PulseMuted
import com.hexaro.datapulse.ui.theme.PulseText

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AppUsageScreen(
    selectedTimeframe: Timeframe,
    selectedRecentWindow: RecentWindow?,
    trackingSinceMs: Long,
    onSelectTimeframe: (Timeframe) -> Unit,
    onSelectRecentWindow: (RecentWindow) -> Unit,
    items: List<AppUsageItem>,
    isLoading: Boolean
) {
    var recentMenuExpanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    var filtersVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var filterMobile by remember { mutableStateOf(true) }
    var filterWifi by remember { mutableStateOf(true) }
    var filterDownload by remember { mutableStateOf(true) }
    var filterUpload by remember { mutableStateOf(true) }
    var filterRoaming by remember { mutableStateOf(true) }
    var filterExRoaming by remember { mutableStateOf(true) }

    val listState = rememberLazyListState()
    var overscrollPull by remember { mutableFloatStateOf(0f) }

    val nestedScrollConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (atTop && available.y > 0f) {
                    overscrollPull += available.y
                    if (overscrollPull > 65f) {
                        filtersVisible = true
                        overscrollPull = 0f
                    }
                } else {
                    overscrollPull = 0f
                }
                return Offset.Zero
            }
        }
    }

    val filtered = remember(
        items,
        searchQuery,
        filterMobile,
        filterWifi,
        filterDownload,
        filterUpload,
        filterRoaming,
        filterExRoaming
    ) {
        items.mapNotNull { item ->
            if (searchQuery.isNotBlank() &&
                !item.appName.contains(searchQuery, ignoreCase = true) &&
                !item.packageName.contains(searchQuery, ignoreCase = true)
            ) {
                return@mapNotNull null
            }
            val (rx, tx) = item.filteredBytes(
                includeMobile = filterMobile,
                includeWifi = filterWifi,
                includeDownload = filterDownload,
                includeUpload = filterUpload,
                includeRoaming = filterRoaming,
                includeExRoaming = filterExRoaming
            )
            val total = rx + tx
            if (total <= 0L) null else Triple(item, rx, tx)
        }.sortedByDescending { it.second + it.third }
    }

    val grandTotal = remember(filtered) { filtered.sumOf { it.second + it.third } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection)
    ) {
        ScrollableTabRow(
            selectedTabIndex = Timeframe.entries.indexOf(selectedTimeframe),
            edgePadding = 12.dp
        ) {
            Timeframe.entries.forEach { tf ->
                if (tf == Timeframe.TODAY) {
                    val isSelected = tf == selectedTimeframe
                    val label = if (selectedRecentWindow != null) {
                        "Today · ${selectedRecentWindow.shortLabel}"
                    } else {
                        tf.label
                    }
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .combinedClickable(
                                onClick = { onSelectTimeframe(tf) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    recentMenuExpanded = true
                                }
                            )
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            maxLines = 1,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        DropdownMenu(
                            expanded = recentMenuExpanded,
                            onDismissRequest = { recentMenuExpanded = false }
                        ) {
                            RecentWindow.entries.forEach { window ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            window.label,
                                            fontWeight = if (selectedRecentWindow == window) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        recentMenuExpanded = false
                                        onSelectRecentWindow(window)
                                    }
                                )
                            }
                            if (selectedRecentWindow != null) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Today (Full day)") },
                                    onClick = {
                                        recentMenuExpanded = false
                                        onSelectTimeframe(Timeframe.TODAY)
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Tab(
                        selected = tf == selectedTimeframe,
                        onClick = { onSelectTimeframe(tf) },
                        text = { Text(tf.label, maxLines = 1) }
                    )
                }
            }
        }

        if (selectedRecentWindow != null) {
            val sinceText = remember(trackingSinceMs) {
                if (trackingSinceMs > 0L) {
                    " • tracking since ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(trackingSinceMs))}"
                } else {
                    ""
                }
            }
            Text(
                text = "Live window: ${selectedRecentWindow.label}$sinceText",
                color = PulseMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        AnimatedVisibility(
            visible = filtersVisible,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Filter on app names") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = {
                            searchQuery = ""
                            filtersVisible = false
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Hide filters")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    FilterChip(selected = filterMobile, onClick = { filterMobile = !filterMobile }, label = { Text("Mobile") })
                    FilterChip(selected = filterWifi, onClick = { filterWifi = !filterWifi }, label = { Text("Wi-Fi") })
                    FilterChip(selected = filterDownload, onClick = { filterDownload = !filterDownload }, label = { Text("Download") })
                    FilterChip(selected = filterUpload, onClick = { filterUpload = !filterUpload }, label = { Text("Upload") })
                    FilterChip(selected = filterRoaming, onClick = { filterRoaming = !filterRoaming }, label = { Text("Roaming") })
                    FilterChip(selected = filterExRoaming, onClick = { filterExRoaming = !filterExRoaming }, label = { Text("Ex. roaming") })
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Spacer(Modifier.height(2.dp)) }
            items(filtered, key = { it.first.packageName }) { (item, rx, tx) ->
                val total = rx + tx
                val rxFraction = if (total > 0L) (rx.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 1f
                val txFraction = (1f - rxFraction).coerceAtLeast(0f)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PulseCard)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIconView(drawable = item.icon)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                item.appName,
                                color = PulseText,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                Formatting.formatBytes(total),
                                color = PulseText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(PulseBorder)
                            ) {
                                if (rxFraction > 0.001f) {
                                    Box(
                                        modifier = Modifier
                                            .weight(rxFraction)
                                            .fillMaxHeight()
                                            .background(PulseBlue)
                                    )
                                }
                                if (txFraction > 0.001f) {
                                    Box(
                                        modifier = Modifier
                                            .weight(txFraction)
                                            .fillMaxHeight()
                                            .background(PulseGreen)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                Formatting.formatPercent(total, grandTotal),
                                color = PulseMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun AppIconView(drawable: Drawable?) {
    val bmp = remember(drawable) {
        drawable?.let {
            val w = it.intrinsicWidth.coerceAtLeast(48)
            val h = it.intrinsicHeight.coerceAtLeast(48)
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
                val canvas = Canvas(b)
                it.setBounds(0, 0, canvas.width, canvas.height)
                it.draw(canvas)
            }.asImageBitmap()
        }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(PulseBorder),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Android, contentDescription = null, tint = PulseGreen)
        }
    }
}
