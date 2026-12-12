package com.electrokit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.electrokit.app.R
import com.electrokit.app.data.ComponentAsset
import com.electrokit.app.domain.Calculation
import com.electrokit.app.ui.components.ElectroPanel

/** Illustrated home hero. The instrument is decorative and the tool launcher works offline.
 * @param asset Bundled multimeter artwork, if available.
 * @param explore Opens the offline Electro tools tab.
 * @return Unit; the hero is usable before its artwork loads.
 */
@Composable
fun WorkbenchHero(asset: ComponentAsset?, explore: () -> Unit) {
    val phase = rememberHomeMotion()
    val shape = RoundedCornerShape(20.dp)
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF090F46), Color(0xFF0A247F), Color(0xFF1551CA))))
            .border(1.dp, Color(0xFF315BB1), shape),
    ) {
        val fontScale = LocalDensity.current.fontScale
        val showArt = maxWidth >= 300.dp && fontScale <= 1.3f
        val showInlineActions = maxWidth >= 285.dp && fontScale <= 1.3f
        HomeCircuitBackdrop(phase, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.home_pocket_lab), color = Color.White,
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.semantics { heading() })
                    Text(stringResource(R.string.app_subtitle), color = Color(0xFFE9EEFF),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.home_tagline), color = Color(0xFFDDE8FF),
                        style = MaterialTheme.typography.bodySmall)
                }
                if (showArt && asset != null) Box(
                    Modifier.width(124.dp).height(145.dp).clearAndSetSemantics {},
                    contentAlignment = Alignment.Center,
                ) {
                    ComponentImage(asset, Modifier.size(124.dp).graphicsLayer {
                        scaleX = 1.46f; scaleY = 1.46f
                    }, framed = false)
                }
            }
            if (showInlineActions) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WorkbenchHeroButton(explore)
                    ReferenceStatus("Offline ready", online = false, onHero = true)
                }
            } else {
                WorkbenchHeroButton(explore)
                ReferenceStatus("Offline ready", online = false, onHero = true)
            }
        }
    }
}

@Composable
private fun WorkbenchHeroButton(explore: () -> Unit) {
    Button(explore, shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1248DA), contentColor = Color.White)) {
        Text(stringResource(R.string.workbench_explore), fontWeight = FontWeight.Bold)
    }
}

/** Consistent result surface distinguishes valid values, guidance and validation feedback.
 * @param result Null before calculation, otherwise a typed result or validation error.
 * @param hint Guidance displayed before a value is available.
 * @return Unit; failed input is announced politely and cannot appear as a successful value.
 */
@Composable
fun WorkbenchResult(result: Calculation?, hint: String) {
    val error = result is Calculation.Error
    ElectroPanel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(if (error) R.string.workbench_check_input else R.string.workbench_result_heading),
                style = MaterialTheme.typography.labelLarge,
                color = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer)
            Text(result?.text ?: hint,
                style = if (result is Calculation.Value) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyMedium,
                fontWeight = if (result is Calculation.Value) FontWeight.SemiBold else FontWeight.Normal,
                color = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

/** Readable, themed empty state shared by searchable collections.
 * @param title Short explanation of the missing content.
 * @param description Suggested next step without changing the current query.
 * @return Unit after rendering an informational panel.
 */
@Composable
fun WorkbenchEmpty(title: String, description: String) {
    ElectroPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Adaptive launcher rows retain all six destinations at large text sizes.
 * @param onOpen Receives the selected existing category label.
 * @return Unit; tiles wrap to two columns on compact displays or with enlarged text.
 */
@Composable
fun WorkbenchQuickAccess(onOpen: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 330.dp || LocalDensity.current.fontScale > 1.3f) 2 else 3
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Calculators", "Components", "Pin-outs", "Converters", "Resources", "Learning")
                .chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { title ->
                            ElevatedCard(onClick = { onOpen(title) }, modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = RoundedCornerShape(13.dp)) {
                                Column(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                                    Icon(painterResource(when (title) {
                                        "Calculators" -> R.drawable.ic_home_calculator
                                        "Components" -> R.drawable.ic_home_chip
                                        "Pin-outs" -> R.drawable.ic_home_diagram
                                        "Converters" -> R.drawable.ic_home_convert
                                        else -> R.drawable.ic_home_book
                                    }), null, Modifier.size(25.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
        }
    }
}
