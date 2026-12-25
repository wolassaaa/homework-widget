package app.homeworkwidget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class WidgetSpec(
    val kind: String,
    val sizeBadge: String,
    val title: String,
    val description: String,
)

@Composable
fun WidgetsGalleryScreen(ui: UiState, actions: ScreenActions) {
    val s = ui.text
    val specs = listOf(
        WidgetSpec("strip", "4×1", s.addStripWidget, s.widgetDescStrip),
        WidgetSpec("split", "4×2", s.addSplitWidget, s.widgetDescSplit),
        WidgetSpec("timeline", "4×2", s.addTimelineWidget, s.widgetDescTimeline),
        WidgetSpec("large", "4×4", s.addLargeWidget, s.widgetDescLarge),
        WidgetSpec("grade_trend", "4×2", s.addGradeTrendWidget, s.widgetDescGrade),
    )

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                s.widgetsPageTitle,
                Modifier.weight(1f),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Box(
                Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(99.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    s.widgetStatusTotal(ui.totalWidgetCount),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        Text(
            s.widgetHelp,
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        ui.widgetPinNote?.let { note ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(
                    note,
                    Modifier.padding(12.dp),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        for (spec in specs) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                spec.sizeBadge,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            spec.title,
                            Modifier.weight(1f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        spec.description,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(onClick = { actions.addWidget(spec.kind) }) {
                            Text(spec.title, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        TextButton(
            onClick = actions::openWidgetGuide,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Text(s.widgetGuideButton)
        }
        Spacer(Modifier.height(16.dp))
    }

    if (ui.showWidgetGuide) {
        AlertDialog(
            onDismissRequest = actions::dismissWidgetGuide,
            title = { Text(s.widgetGuideTitle) },
            text = {
                Text(
                    s.widgetGuideSteps,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { actions.dismissWidgetGuide(); actions.openAppSettings() }) {
                    Text(s.openSystemSettings)
                }
            },
            dismissButton = {
                TextButton(onClick = actions::dismissWidgetGuide) { Text(s.gotIt) }
            },
        )
    }
}
