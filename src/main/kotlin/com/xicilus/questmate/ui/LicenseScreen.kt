package com.xicilus.questmate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.AppInfo

/** Shows the GPL text and third-party notices bundled in the jar (resources/). */
@Composable
fun LicenseScreen(onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    var tab by remember { mutableIntStateOf(0) }

    val texts = remember {
        fun read(name: String) = Thread.currentThread().contextClassLoader
            ?.getResourceAsStream(name)?.bufferedReader()?.use { it.readText() } ?: ""
        listOf(read("license_gpl3.txt"), read("notices.txt"))
    }
    val paragraphs = remember(tab) { texts[tab].split("\n\n").map { it.trim() }.filter { it.isNotEmpty() } }

    Box(Modifier.fillMaxSize().background(cs.background)) {
        QuestBackdrop(modifier = Modifier.matchParentSize())
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val hPad = if (maxWidth < 760.dp) 20.dp else 32.dp
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = hPad)
                    .padding(top = 24.dp, bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconBadge(AppIcons.Code, BrandPurple, size = 44.dp, shapeRadius = 14.dp, iconSize = 21.dp)
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "License",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface
                            )
                            Spacer(Modifier.width(10.dp))
                            Pill("Open source", extra.success, icon = AppIcons.Shield)
                        }
                        Text(
                            "${AppInfo.LICENSE_NAME} · QuestPilot ${AppInfo.VERSION}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    SoftButton(
                        text = "Close",
                        onClick = onClose,
                        icon = Icons.Default.Close,
                        height = 40.dp,
                        shape = RoundedCornerShape(12.dp),
                        tint = cs.onSurface,
                        containerColor = cs.surfaceContainerHigh,
                        borderColor = cs.outlineVariant
                    )
                }
                Spacer(Modifier.height(20.dp))

                Column(
                    Modifier
                        .widthIn(max = 960.dp)
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    SegmentedControl(
                        options = listOf(0 to "GNU GPL v3", 1 to "Third-party notices"),
                        selected = tab,
                        onSelect = { tab = it },
                        modifier = Modifier.width(360.dp),
                        icons = mapOf(0 to AppIcons.Code, 1 to AppIcons.Info)
                    )
                    Spacer(Modifier.height(14.dp))

                    val shape = RoundedCornerShape(14.dp)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(shape)
                            .background(cs.surface)
                            .border(1.dp, cs.outlineVariant, shape)
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(24.dp)
                        ) {
                            item(key = "header-$tab") {
                                Row(
                                    Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        AppIcons.Shield,
                                        contentDescription = null,
                                        tint = BrandPurple,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        if (tab == 0) {
                                            "Bundled license text — ${paragraphs.size} sections"
                                        } else {
                                            "Third-party components — ${paragraphs.size} notices"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                            itemsIndexed(paragraphs) { index, p ->
                                if (index == 0) {
                                    Text(
                                        p,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onSurface
                                    )
                                } else {
                                    Text(
                                        p,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 12.5.sp,
                                        lineHeight = 20.sp,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
