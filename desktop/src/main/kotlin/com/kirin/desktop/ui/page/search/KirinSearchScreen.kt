package com.kirin.desktop.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.download.DownloadManager
import com.kirin.desktop.engine.YtDlpEngine
import com.kirin.desktop.search.KirinSearchEngine
import com.kirin.desktop.search.KirinSearchStore
import com.kirin.desktop.search.SearchFilter
import com.kirin.desktop.search.SearchRecord
import com.kirin.desktop.search.SearchResult
import com.kirin.desktop.search.SearchSort
import com.kirin.desktop.search.SearchSource
import com.kirin.desktop.search.SearchUiState
import com.kirin.desktop.search.YoutubeContent
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KirinSearchScreen(
    downloads: DownloadManager,
    onOpenInHome: (String) -> Unit,
) {
    val store = remember { KirinSearchStore() }
    val engine = remember { KirinSearchEngine(YtDlpEngine(DesktopStore())) }
    val scope = rememberCoroutineScope()
    val initialState = remember { store.loadUiState() }

    var query by remember { mutableStateOf(initialState.query) }
    var source by remember { mutableStateOf(initialState.source) }
    var filter by remember { mutableStateOf(initialState.contentFilter) }
    var sort by remember { mutableStateOf(initialState.sort) }
    var selectedKind by remember { mutableStateOf(MediaKind.VIDEO) }
    var results by remember { mutableStateOf(emptyList<SearchResult>()) }
    var history by remember { mutableStateOf(store.loadSearches()) }
    var loading by remember { mutableStateOf(false) }
    var searchCompleted by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var actionMessage by remember { mutableStateOf<String?>(null) }
    var requestSerial by remember { mutableIntStateOf(0) }
    var currentPage by remember { mutableIntStateOf(0) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    val selectedUrls = remember { mutableStateListOf<String>() }

    val displayResults = remember(results, source, filter, sort) {
        val filtered = if (source == SearchSource.YOUTUBE) {
            when (filter) {
                SearchFilter.ALL -> results
                SearchFilter.VIDEO -> results.filterNot { KirinSearchEngine.isMusicResult(it) }
                SearchFilter.ORIGINAL_AUDIO -> results.filter { KirinSearchEngine.isOriginalAudioResult(it) }
            }
        } else {
            results
        }
        when (sort) {
            SearchSort.RELEVANCE -> filtered
            SearchSort.LATEST -> filtered.sortedByDescending {
                it.uploadTimestamp ?: Long.MIN_VALUE
            }
            SearchSort.VIEWS -> filtered.sortedByDescending {
                it.viewCount ?: Long.MIN_VALUE
            }
        }
    }
    val pageSize = 20
    val pageCount = maxOf(1, (displayResults.size + pageSize - 1) / pageSize)
    val pageResults = displayResults.drop(currentPage * pageSize).take(pageSize)

    LaunchedEffect(query, source, filter, sort) {
        delay(350)
        store.saveUiState(
            SearchUiState(
                query = query,
                source = source,
                contentFilter = filter,
                sort = sort,
            ),
        )
    }

    LaunchedEffect(displayResults.size, pageCount) {
        currentPage = currentPage.coerceIn(0, pageCount - 1)
    }

    DisposableEffect(Unit) {
        onDispose {
            requestSerial += 1
            activeJob?.cancel()
        }
    }

    fun queueItems(items: List<SearchResult>) {
        val distinctItems = items.distinctBy(SearchResult::url)
        if (distinctItems.isEmpty()) return

        var queued = 0
        var failed = 0
        distinctItems.forEach { result ->
            val metadata = MediaMetadata(
                id = result.id,
                title = result.title,
                uploader = result.creator.ifBlank { null },
                extractor = result.extractor.ifBlank { null },
                thumbnail = result.thumbnail,
                originalUrl = result.url,
                durationSeconds = result.durationSeconds?.toDouble(),
            )
            val added = runCatching {
                downloads.enqueue(result.url, metadata, selectedKind, null)
            }.isSuccess
            if (added) queued++ else failed++
        }
        selectedUrls.clear()
        actionMessage = if (failed == 0) {
            "Added " + queued + " item(s) to the download queue."
        } else {
            "Added " + queued + " item(s); " + failed + " could not be queued."
        }
        errorText = null
    }

    fun runSearch(
        sourceOverride: SearchSource = source,
        filterOverride: SearchFilter = filter,
    ) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            errorText = "Enter a search query."
            return
        }
        if (cleanQuery.length > 300) {
            errorText = "Search query is too long (maximum 300 characters)."
            return
        }
        if (KirinSearchEngine.looksLikeDirectVideoUrl(cleanQuery)) {
            onOpenInHome(cleanQuery)
            actionMessage = "Direct video URL sent to Home for format inspection."
            return
        }

        activeJob?.cancel()
        requestSerial += 1
        val thisRequest = requestSerial
        val activeFilter = if (sourceOverride == SearchSource.YOUTUBE) {
            filterOverride
        } else {
            SearchFilter.ALL
        }
        val youtubeContent = when (activeFilter) {
            SearchFilter.ALL -> YoutubeContent.ALL
            SearchFilter.VIDEO -> YoutubeContent.VIDEO
            SearchFilter.ORIGINAL_AUDIO -> YoutubeContent.ORIGINAL_AUDIO
        }

        loading = true
        searchCompleted = false
        errorText = null
        actionMessage = null
        selectedUrls.clear()
        activeJob = scope.launch {
            try {
                val found = engine.search(
                    query = cleanQuery,
                    source = sourceOverride,
                    youtubeContent = youtubeContent,
                )
                if (thisRequest != requestSerial) return@launch
                results = found
                store.addSearch(cleanQuery, sourceOverride)
                history = store.loadSearches()
                searchCompleted = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (thisRequest == requestSerial) {
                    searchCompleted = true
                    errorText = if (sourceOverride == SearchSource.BILIBILI) {
                        "Bilibili search failed. Retry in a moment."
                    } else {
                        error.message?.takeIf(String::isNotBlank) ?: "Search failed."
                    }
                }
            } finally {
                if (thisRequest == requestSerial) loading = false
            }
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 1120.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text("Kirin Search", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Discover videos on YouTube and Bilibili. Search results do not start a download.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it.take(400)
                        actionMessage = null
                    },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Search or paste a media URL") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                )
                Button(
                    onClick = { runSearch() },
                    enabled = !loading && query.isNotBlank(),
                ) {
                    Text("Search")
                }
                if (loading) {
                    TextButton(
                        onClick = {
                            requestSerial += 1
                            activeJob?.cancel()
                            activeJob = null
                            loading = false
                            errorText = "Search cancelled."
                        },
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Source", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SearchSource.entries.forEach { option ->
                        FilterChip(
                            selected = source == option,
                            onClick = {
                                if (source != option) {
                                    source = option
                                    if (option != SearchSource.YOUTUBE) filter = SearchFilter.ALL
                                    results = emptyList()
                                    searchCompleted = false
                                    selectedUrls.clear()
                                    if (query.isNotBlank()) {
                                        runSearch(
                                            sourceOverride = option,
                                            filterOverride = if (option == SearchSource.YOUTUBE) {
                                                filter
                                            } else {
                                                SearchFilter.ALL
                                            },
                                        )
                                    }
                                }
                            },
                            label = { Text(option.label) },
                        )
                    }
                }
            }
        }

        if (source == SearchSource.YOUTUBE) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Content type", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SearchFilter.entries.forEach { option ->
                            FilterChip(
                                selected = filter == option,
                                onClick = {
                                    if (filter != option) {
                                        filter = option
                                        results = emptyList()
                                        selectedUrls.clear()
                                        if (query.isNotBlank()) {
                                            runSearch(SearchSource.YOUTUBE, option)
                                        }
                                    }
                                },
                                label = { Text(option.label) },
                            )
                        }
                    }
                    Text(
                        "Original audio prioritizes audio-only uploads and excludes obvious video, live, cover and tutorial results.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Sort", style = MaterialTheme.typography.labelLarge)
                    SearchSort.entries.forEach { option ->
                        FilterChip(
                            selected = sort == option,
                            onClick = { sort = option },
                            label = { Text(option.label) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text("Queue as", style = MaterialTheme.typography.labelLarge)
                    FilterChip(
                        selected = selectedKind == MediaKind.VIDEO,
                        onClick = { selectedKind = MediaKind.VIDEO },
                        label = { Text("Video") },
                    )
                    FilterChip(
                        selected = selectedKind == MediaKind.AUDIO,
                        onClick = { selectedKind = MediaKind.AUDIO },
                        label = { Text("Audio") },
                    )
                }
            }
        }

        if (loading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator()
                Text("Searching " + source.label + "…")
            }
        }
        errorText?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { runSearch() }, enabled = !loading) {
                Text("Retry")
            }
        }
        actionMessage?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.primary)
        }

        if (KirinSearchEngine.looksLikeDirectVideoUrl(query.trim())) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Direct media URL detected", fontWeight = FontWeight.SemiBold)
                        Text(
                            query.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(onClick = { onOpenInHome(query.trim()) }) {
                        Text("Open in Home")
                    }
                }
            }
        }

        if (results.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    displayResults.size.toString() + " result(s)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Page " + (currentPage + 1) + " / " + pageCount,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                if (selectedUrls.isNotEmpty()) {
                    Text(
                        selectedUrls.size.toString() + " selected",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = {
                        queueItems(displayResults.filter { it.url in selectedUrls })
                    }) {
                        Text("Queue selected")
                    }
                    TextButton(onClick = { selectedUrls.clear() }) {
                        Text("Clear")
                    }
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(pageResults, key = { item -> item.source.name + ":" + item.url }) { item ->
                    SearchResultCard(
                        item = item,
                        selected = item.url in selectedUrls,
                        onSelectedChange = { checked ->
                            if (checked && item.url !in selectedUrls) {
                                selectedUrls.add(item.url)
                            } else if (!checked) {
                                selectedUrls.remove(item.url)
                            }
                        },
                        onQueue = { queueItems(listOf(item)) },
                        onOpen = { openExternalUrl(item.url, onFailure = { errorText = it }) },
                        onCopy = {
                            runCatching {
                                Toolkit.getDefaultToolkit().systemClipboard.setContents(
                                    StringSelection(item.url),
                                    null,
                                )
                            }.onSuccess {
                                actionMessage = "Link copied to clipboard."
                                errorText = null
                            }.onFailure {
                                errorText = "Could not access the system clipboard."
                            }
                        },
                    )
                }
                if (pageCount > 1) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = { currentPage = (currentPage - 1).coerceAtLeast(0) },
                                enabled = currentPage > 0,
                            ) {
                                Text("Previous")
                            }
                            Text("Page " + (currentPage + 1) + " of " + pageCount)
                            TextButton(
                                onClick = {
                                    currentPage = (currentPage + 1).coerceAtMost(pageCount - 1)
                                },
                                enabled = currentPage < pageCount - 1,
                            ) {
                                Text("Next")
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (searchCompleted && !loading && errorText == null) {
                    item {
                        Text(
                            "No results found. Try another query or source.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!loading && !searchCompleted && history.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Recent searches",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                store.clearRecentSearches()
                                history = store.loadSearches()
                            }) {
                                Text("Clear recent")
                            }
                        }
                    }
                    items(history, key = SearchRecord::id) { record ->
                        SearchHistoryRow(
                            record = record,
                            onSearch = {
                                query = record.query
                                source = record.source
                                if (record.source != SearchSource.YOUTUBE) {
                                    filter = SearchFilter.ALL
                                }
                                runSearch(
                                    sourceOverride = record.source,
                                    filterOverride = if (record.source == SearchSource.YOUTUBE) {
                                        filter
                                    } else {
                                        SearchFilter.ALL
                                    },
                                )
                            },
                            onFavorite = {
                                store.toggleFavorite(record.id)
                                history = store.loadSearches()
                            },
                            onDelete = {
                                store.deleteSearch(record.id)
                                history = store.loadSearches()
                            },
                        )
                    }
                }
                if (!loading && !searchCompleted && query.isBlank() && history.isEmpty()) {
                    item {
                        Text(
                            "Enter a query to search YouTube or Bilibili. You can also paste a supported video URL and open it in Home.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SearchResultCard(
    item: SearchResult,
    selected: Boolean,
    onSelectedChange: (Boolean) -> Unit,
    onQueue: () -> Unit,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = selected, onCheckedChange = onSelectedChange)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        item.creator.ifBlank { item.source.label },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                resultMetadata(item),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                item.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onQueue) { Text("Queue") }
                TextButton(onClick = onOpen) { Text("Open") }
                TextButton(onClick = onCopy) { Text("Copy link") }
            }
        }
    }
}

@Composable
private fun SearchHistoryRow(
    record: SearchRecord,
    onSearch: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(record.query, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(
                    record.source.label + if (record.favorite) " · Favourite" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onSearch) { Text("Search") }
            TextButton(onClick = onFavorite) {
                Text(if (record.favorite) "Unstar" else "Star")
            }
            TextButton(onClick = onDelete) { Text("Delete") }
        }
    }
}

private fun resultMetadata(item: SearchResult): String {
    val fields = buildList {
        add(item.source.label)
        if (item.extractor.isNotBlank()) add(item.extractor)
        item.durationSeconds?.let { add(formatSearchDuration(it)) }
        item.viewCount?.let { add(formatSearchCount(it) + " views") }
        item.uploadTimestamp?.let { add(formatSearchDate(it)) }
        if (item.topicChannelHint) add("Topic channel")
    }
    return fields.joinToString(" · ")
}

private fun formatSearchDuration(seconds: Int): String {
    val safeSeconds = seconds.coerceAtLeast(0)
    val hours = safeSeconds / 3600
    val minutes = (safeSeconds % 3600) / 60
    val remaining = safeSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(Locale.ROOT, hours, minutes, remaining)
    } else {
        "%d:%02d".format(Locale.ROOT, minutes, remaining)
    }
}

private fun formatSearchCount(value: Long): String = when {
    value >= 1_000_000_000L -> "%.1fB".format(Locale.ROOT, value / 1_000_000_000.0)
    value >= 1_000_000L -> "%.1fM".format(Locale.ROOT, value / 1_000_000.0)
    value >= 1_000L -> "%.1fK".format(Locale.ROOT, value / 1_000.0)
    else -> value.toString()
}

private fun formatSearchDate(timestamp: Long): String = runCatching {
    DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
        .withZone(ZoneOffset.UTC)
        .format(Instant.ofEpochSecond(timestamp))
}.getOrDefault("Unknown date")

private fun openExternalUrl(url: String, onFailure: (String) -> Unit) {
    runCatching {
        require(KirinSearchEngine.looksLikeDirectVideoUrl(url)) {
            "Only supported YouTube and Bilibili video links can be opened."
        }
        if (!Desktop.isDesktopSupported()) {
            throw IllegalStateException("Desktop link opening is not available.")
        }
        Desktop.getDesktop().browse(URI(url))
    }.onFailure { error ->
        onFailure(error.message ?: "Could not open this link.")
    }
}
