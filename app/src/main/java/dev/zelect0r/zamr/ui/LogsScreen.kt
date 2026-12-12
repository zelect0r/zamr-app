package dev.zelect0r.zamr.ui
import dev.zelect0r.zamr.R
import androidx.compose.ui.res.stringResource

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.zelect0r.zamr.data.LogLevel
import dev.zelect0r.zamr.data.LogSource
import dev.zelect0r.zamr.data.logLevelOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Viewer for Magisk/KernelSU/APatch and module logs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current

    var query by remember { mutableStateOf("") }
    var levelFilter by remember { mutableStateOf<LogLevel?>(null) }
    var wrap by remember { mutableStateOf(true) }

    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()

    val filteredLines = remember(state.logContent, query, levelFilter) {
        state.logContent.lines().filter { line ->
            (levelFilter == null || logLevelOf(line) == levelFilter) &&
                (query.isBlank() || line.contains(query, ignoreCase = true))
        }
    }
    val displayedText = remember(filteredLines) {
        filteredLines.joinToString("\n")
    }
    val scheme = MaterialTheme.colorScheme
    val annotatedLog = remember(filteredLines, scheme) {
        val default = scheme.onSurface
        buildAnnotatedString {
            filteredLines.forEachIndexed { i, line ->
                val level = logLevelOf(line)
                val (color, bold) = when (level) {
                    LogLevel.VERBOSE -> scheme.onSurfaceVariant.copy(alpha = 0.6f) to false
                    LogLevel.DEBUG -> scheme.onSurfaceVariant to false
                    LogLevel.INFO -> scheme.primary to false
                    LogLevel.WARN -> scheme.tertiary to false
                    LogLevel.ERROR -> scheme.error to false
                    LogLevel.FATAL -> scheme.error to true
                    else -> default to false
                }
                if (color != default || bold) {
                    withStyle(SpanStyle(color = color, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)) { append(line) }
                } else {
                    append(line)
                }
                if (i < filteredLines.lastIndex) append('\n')
            }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.openOutputStream(it)?.use { out ->
                    out.write(displayedText.toByteArray())
                }
            }.onSuccess {
                vm.toast(context.getString(R.string.logs_saved))
            }.onFailure { e -> vm.toast(context.getString(R.string.logs_save_failed, e.message)) }
        }
    }

    fun shareLog() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.logs_share_subject, state.selectedLog?.name ?: "module"))
            putExtra(Intent.EXTRA_TEXT, displayedText)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, context.getString(R.string.logs_share_chooser))) }
            .onFailure { vm.toast(context.getString(R.string.logs_share_no_app)) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.logs_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    IconButton(onClick = ::shareLog, enabled = filteredLines.isNotEmpty()) {
                        Icon(Icons.Default.Share, contentDescription = stringResource(R.string.logs_share_cd))
                    }
                    IconButton(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault()).format(Date())
                            saveLauncher.launch("zamr-log-$stamp-${state.selectedLog?.name ?: "module"}.txt")
                        },
                        enabled = filteredLines.isNotEmpty(),
                    ) {
                        Icon(Icons.Default.Save, contentDescription = stringResource(R.string.logs_save_cd))
                    }
                    IconButton(onClick = { vm.refreshLogList() }) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.logs_reload_cd))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp),
        ) {
            if (state.logSources.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.logSources.forEach { source ->
                        FilterChip(
                            selected = state.selectedLog?.path == source.path,
                            onClick = { vm.selectLog(source) },
                            label = { Text(source.name) },
                        )
                    }
                }
            }

            if (state.selectedLog != null) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.logs_search_placeholder)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = levelFilter == null,
                        onClick = { levelFilter = null },
                        label = { Text(stringResource(R.string.logs_all)) },
                    )
                    LogLevel.entries.forEach { level ->
                        FilterChip(
                            selected = levelFilter == level,
                            onClick = { levelFilter = if (levelFilter == level) null else level },
                            label = { Text(level.label, fontWeight = FontWeight.Bold) },
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    FilterChip(
                        selected = wrap,
                        onClick = { wrap = !wrap },
                        label = { Text(stringResource(R.string.logs_wrap)) },
                    )
                }
            }

            when {
                state.loadingLogs && state.logContent.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.logSources.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.logs_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    state.selectedLog?.let { source: LogSource ->
                        Text(
                            source.path,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    if (state.loadingLogs && state.logContent.isEmpty()) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp))
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(1.dp),
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(vScroll)
                                .horizontalScroll(hScroll)
                                .padding(10.dp),
                        ) {
                            if (displayedText.isBlank()) {
                                Text(
                                    stringResource(R.string.logs_no_matching_lines),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Text(
                                    annotatedLog,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    softWrap = wrap,
                                    overflow = TextOverflow.Clip,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(0.dp))
                }
            }
        }
    }
}
