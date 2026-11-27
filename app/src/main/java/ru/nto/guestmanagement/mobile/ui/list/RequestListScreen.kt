package ru.nto.guestmanagement.mobile.ui.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestSummary
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate
import ru.nto.guestmanagement.mobile.ui.refresh.ResumeEffect
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestListScreen(
    container: AppContainer,
    onOpenDetails: (Long) -> Unit,
    onAddRequest: () -> Unit,
    onLogout: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val requestsApi = remember(container) { RequestsApi(container.httpClient) }
    val refreshGate = remember { RefreshGate() }

    var selectedFilter by rememberSaveable { mutableStateOf<RequestStatus?>(null) }
    var requests by remember { mutableStateOf<List<RequestSummary>?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var initialError by remember { mutableStateOf<String?>(null) }
    var refreshError by remember { mutableStateOf<String?>(null) }

    fun loadList(cancelPrevious: Boolean = false) {
        if (cancelPrevious) {
            refreshGate.cancel()
        }
        refreshGate.launch(scope) {
            isRefreshing = true
            if (requests == null) {
                initialError = null
            }
            val currentCode = container.session.current() ?: ""
            when (val result = requestsApi.list(currentCode, selectedFilter)) {
                is ApiResult.Success -> {
                    requests = result.value
                    initialError = null
                    refreshError = null
                }

                else -> {
                    val isUnauthorized = result.toString().contains("401") || result.toString()
                        .contains("Unauthorized", ignoreCase = true)
                    if (isUnauthorized) {
                        container.session.clear()
                        onSessionExpired()
                        return@launch
                    }

                    val errorText = if (result.toString().contains("Network", ignoreCase = true)) {
                        "Нет связи"
                    } else {
                        "Ошибка загрузки"
                    }

                    if (requests == null) {
                        initialError = errorText
                    } else {
                        refreshError = "Нет связи"
                    }
                }
            }
            isRefreshing = false
        }
    }

    LaunchedEffect(selectedFilter) {
        requests = null
        loadList(cancelPrevious = true)
    }

    ResumeEffect {
        loadList(cancelPrevious = false)
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Заявки") }, actions = {
            IconButton(onClick = { loadList(cancelPrevious = false) }) {
                Icon(
                    imageVector = Icons.Default.Refresh, contentDescription = "Обновить"
                )
            }
            IconButton(onClick = {
                refreshGate.cancel()
                scope.launch {
                    container.session.clear()
                    onLogout()
                }
            }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Выйти"
                )
            }
        })
    }, floatingActionButton = {
        FloatingActionButton(onClick = onAddRequest) {
            Icon(
                imageVector = Icons.Default.Add, contentDescription = "Новая заявка"
            )
        }
    }) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { selectedFilter = null },
                    label = { Text("Все") })
                RequestStatus.entries.forEach { status ->
                    FilterChip(
                        selected = selectedFilter == status,
                        onClick = { selectedFilter = status },
                        label = { Text(stringResource(status.label)) })
                }
            }

            if (isRefreshing && requests != null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (refreshError != null && requests != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = refreshError!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f), contentAlignment = Alignment.Center
            ) {
                when {
                    requests == null && isRefreshing -> {
                        CircularProgressIndicator()
                    }

                    requests == null && initialError != null -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = initialError!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Button(onClick = { loadList(cancelPrevious = false) }) {
                                Text("Повторить загрузку")
                            }
                        }
                    }

                    requests != null -> {
                        val list = requests!!
                        if (list.isEmpty()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Нет заявок")
                                Button(onClick = onAddRequest) {
                                    Text("Создать заявку")
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(
                                    start = 16.dp, end = 16.dp, top = 8.dp, bottom = 80.dp
                                ), verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(list, key = { it.id }) { request ->
                                    RequestCard(
                                        request = request, onClick = { onOpenDetails(request.id) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val dateFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT)
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

private fun parseIso(s: String): LocalDateTime = LocalDateTime.parse(s.removeSuffix("Z").substringBefore('.'))

@Composable
fun RequestCard(
    request: RequestSummary, onClick: (RequestSummary) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = { onClick(request) }),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = request.fullName, style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(request.status.label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorResource(request.status.color)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = parseIso(request.validFrom).format(dateFormatter),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${parseIso(request.validFrom).format(timeFormatter)} - ${
                        parseIso(request.validTo).format(
                            timeFormatter
                        )
                    }", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
