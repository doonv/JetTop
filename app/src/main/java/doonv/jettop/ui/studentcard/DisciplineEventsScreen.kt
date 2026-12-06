package doonv.jettop.ui.studentcard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import doonv.jettop.R
import doonv.jettop.data.DisciplineEvent
import doonv.jettop.data.DisciplineEvents
import doonv.jettop.ui.components.ExpressivePullToRefreshBox
import doonv.jettop.ui.components.TitleContentCard
import doonv.jettop.ui.components.UiStateContent
import doonv.jettop.ui.rememberFullDateFormatter
import doonv.jettop.ui.theme.Symbols
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format
import kotlinx.datetime.format.char
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalDateTime

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DisciplineEventsScreen(
    modifier: Modifier = Modifier,
    vm: DisciplineEventsViewModel,
    onBack: () -> Unit,
    route: StudentCardRoute.DisciplineEvents,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.discipline_events)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Symbols.Outlined.ArrowBack24,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { /* TODO */ }) {
                        Icon(
                            Symbols.Outlined.Sort24,
                            contentDescription = stringResource(R.string.sort)
                        )
                    }
                    IconButton(onClick = { /* TODO */ }) {
                        Icon(
                            Symbols.Filled.Gavel24,
                            contentDescription = stringResource(R.string.justify_event)
                        )
                    }
                }
            )
        },
        floatingActionButton = { EventsScreenFab() }
    ) { innerPadding ->
        ExpressivePullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { vm.refresh() },
            modifier = Modifier.padding(innerPadding),
        ) {
            UiStateContent(state = state, onRetry = vm::refresh) { events ->
                DisciplineEventsSuccess(events, route)
            }
        }
    }
}

private val webTopDate = LocalDate.Format { day(); char('/'); monthNumber(); char('/'); year() }

@Composable
private fun DisciplineEventsSuccess(
    events: DisciplineEvents,
    route: StudentCardRoute.DisciplineEvents,
) {
    val grouped = remember(events) {
        events.disciplineEvents
            .sortedByDescending { it.eventDate }
            .groupBy { it.eventDate.date }
            .toList()
    }

    var highlightHandled by rememberSaveable { mutableStateOf(false) }
    val target = if (highlightHandled) {
        null
    } else {
        remember(
            events,
            route.highlightDate,
            route.highlightHour,
            route.highlightCode
        ) {
            // WebTop in their genius forgot to put the event id in the tap url...
            // At least they added enough metadata to match from
            events.disciplineEvents.firstOrNull {
                it.hourNum == route.highlightHour
                        && it.eventDate.date.format(webTopDate) == route.highlightDate
                        && it.eventCode == route.highlightCode
            }
        }
    }

    val listState = rememberLazyListState()
    if (target != null) {
        LaunchedEffect(target) {
            val targetGroup = grouped.indexOfFirst { (_, events) ->
                events.contains(target)
            }
            check(targetGroup != -1)

            listState.scrollToItem(targetGroup)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(grouped) { (date, events) ->
            DisciplineEventsCard(date, events, target, { highlightHandled = true })
        }

        item {
            Spacer(Modifier.size(1.dp, 800.dp))
        }
    }
}

@Composable
fun DisciplineEventsCard(
    date: LocalDate?,
    events: List<DisciplineEvent>,
    target: DisciplineEvent?,
    onHighlightFinished: () -> Unit,
) {
    val formatter = rememberFullDateFormatter()
    val defaultLayoutDirection = LocalLayoutDirection.current
    TitleContentCard(
        title = date?.toJavaLocalDate()?.format(formatter)
            ?: stringResource(R.string.discipline_events)
    ) {
        if (events.isEmpty()) {
            Text(
                stringResource(R.string.no_events),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                events.forEachIndexed { index, event ->
                    if (index != 0)
                        HorizontalDivider()
                    val modifier = if (target != null && event.eventId == target.eventId) {
                        val alpha = remember { Animatable(0f) }
                        LaunchedEffect(Unit) {
                            repeat(3) {
                                alpha.animateTo(0.25f, tween(250))
                                alpha.animateTo(0f, tween(250))
                            }
                            onHighlightFinished()
                        }
                        val color = MaterialTheme.colorScheme.primary
                        Modifier.drawBehind {
                            val inset = 5.dp.toPx()
                            drawRoundRect(
                                color = color.copy(alpha = alpha.value),
                                topLeft = Offset(-inset, -inset),
                                size = Size(size.width + inset * 2, size.height + inset * 2),
                                cornerRadius = CornerRadius(12.dp.toPx()),
                            )
                        }
                    } else {
                        Modifier
                    }
                    Column(modifier) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                Row(Modifier.alignByBaseline(), Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        event.eventType,
                                        textDecoration = if (event.isJustified) TextDecoration.LineThrough else null,
                                        modifier = Modifier.alignByBaseline(),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.titleMediumEmphasized.copy(
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    if (event.isJustified) {
                                        Icon(
                                            Symbols.Filled.GavelOnly20,
                                            contentDescription = stringResource(R.string.event_justified),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier
                                                .size(with(LocalDensity.current) { MaterialTheme.typography.titleMediumEmphasized.fontSize.toDp() })
                                                .alignBy { (it.measuredHeight * 0.8f).toInt() }

                                        )
                                    }
                                }
                                Text(
                                    event.hourName,
                                    modifier = Modifier.alignByBaseline(),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                Text(
                                    event.subjectName,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    if (date == null)
                                        event.eventDate.toJavaLocalDateTime().format(formatter)
                                    else
                                        event.teacherName.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (!event.justifiedRemark.isNullOrEmpty()) {
                                CompositionLocalProvider(LocalLayoutDirection provides defaultLayoutDirection) {
                                    Text(
                                        stringResource(
                                            R.string.justification_notes,
                                            event.justifiedRemark
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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


@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun EventsScreenFab() {
    val label = stringResource(R.string.add_justification)
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
            TooltipAnchorPosition.Above
        ),
        tooltip = {
            PlainTooltip {
                Text(label)
            }
        },
        state = rememberTooltipState(),
    ) {
        FloatingActionButton(onClick = { /* TODO */ }) {
            Icon(Symbols.Filled.GavelPlus24, label)
        }
    }
}
