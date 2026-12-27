package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.EvVehicle
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StationListCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestDeep

private enum class SortOption(val label: String) {
    DISTANCE("Nearest"),
    PRICE("Cheapest"),
    POWER("Fastest"),
}

@Composable
fun DiscoveryScreen(
    stations: List<ChargingStation>,
    isLoadingStations: Boolean,
    activeVehicle: EvVehicle,
    favouriteIds: Set<String>,
    onStationClick: (String) -> Unit,
    onFavouriteToggle: (ChargingStation) -> Unit,
    onRefreshStations: () -> Unit,
    contentPadding: PaddingValues,
) {
    var query by remember { mutableStateOf("") }
    var selectedLocality by remember { mutableStateOf("All") }
    var dcFastOnly by remember { mutableStateOf(false) }
    var availableOnly by remember { mutableStateOf(false) }
    var selectedConnector by remember { mutableStateOf<ConnectorType?>(null) }
    var sortOption by remember { mutableStateOf(SortOption.DISTANCE) }

    val localities = remember(stations) {
        listOf("All") + stations.map { it.locality }.filter { it.isNotBlank() }.distinct().take(12)
    }
    val hasRealStations = remember(stations) { stations.any { !it.demoData } }

    val filtered by remember(stations, query, selectedLocality, dcFastOnly, availableOnly, selectedConnector, sortOption) {
        derivedStateOf {
            stations.filter { stn ->
                val matchesQuery = query.isBlank() ||
                    stn.name.contains(query, ignoreCase = true) ||
                    stn.operator.contains(query, ignoreCase = true) ||
                    stn.locality.contains(query, ignoreCase = true)
                val matchesLocality = selectedLocality == "All" || stn.locality.equals(selectedLocality, ignoreCase = true)
                val matchesDc = !dcFastOnly || stn.hasDcFast
                val matchesAvail = !availableOnly || stn.availableChargers > 0
                val matchesConn = selectedConnector == null || stn.supports(selectedConnector!!)
                matchesQuery && matchesLocality && matchesDc && matchesAvail && matchesConn
            }.let { list ->
                when (sortOption) {
                    SortOption.DISTANCE -> list.sortedBy { it.distanceKm }
                    SortOption.PRICE -> list.sortedBy { it.minPricePerKwh }
                    SortOption.POWER -> list.sortedByDescending { it.maxPowerKw }
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
            start = 16.dp,
            end = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Stations", style = MaterialTheme.typography.headlineLarge)
                    if (hasRealStations) {
                        StatusPill(
                            text = "Live OSM",
                            containerColor = ElectricGreenSoft,
                            contentColor = ForestDeep,
                        )
                    } else if (stations.isNotEmpty()) {
                        StatusPill(
                            text = "Pune",
                            containerColor = ElectricGreenSoft,
                            contentColor = ForestDeep,
                        )
                    }
                }
                IconButton(
                    onClick = onRefreshStations,
                    enabled = !isLoadingStations,
                    modifier = Modifier.testTag("discovery_refresh_button"),
                ) {
                    if (isLoadingStations) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = DeepEmerald,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, "Refresh live EV stations", tint = DeepEmerald)
                    }
                }
            }
        }

        // Search input
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search area or charger…") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("discovery_search_input"),
            )
        }

        // Quick filter chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = dcFastOnly,
                        onClick = { dcFastOnly = !dcFastOnly },
                        label = { Text("DC Fast") },
                        leadingIcon = { Icon(Icons.Rounded.Bolt, null) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricGreenSoft,
                            selectedLabelColor = ForestDeep,
                        ),
                        modifier = Modifier.testTag("filter_dc_fast"),
                    )
                }
                item {
                    FilterChip(
                        selected = availableOnly,
                        onClick = { availableOnly = !availableOnly },
                        label = { Text("Available now") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricGreenSoft,
                            selectedLabelColor = ForestDeep,
                        ),
                    )
                }
                items(ConnectorType.entries) { conn ->
                    FilterChip(
                        selected = selectedConnector == conn,
                        onClick = { selectedConnector = if (selectedConnector == conn) null else conn },
                        label = { Text(conn.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricGreenSoft,
                            selectedLabelColor = ForestDeep,
                        ),
                    )
                }
                items(SortOption.entries) { opt ->
                    FilterChip(
                        selected = sortOption == opt,
                        onClick = { sortOption = opt },
                        label = { Text("Sort: ${opt.label}") },
                        leadingIcon = if (sortOption == opt) {
                            { Icon(Icons.Rounded.FilterList, null) }
                        } else null,
                    )
                }
            }
        }

        // Locality filter row
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(localities) { loc ->
                    FilterChip(
                        selected = selectedLocality == loc,
                        onClick = { selectedLocality = loc },
                        label = { Text(loc) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ForestDeep,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
        }

        item {
            Text(
                text = "${filtered.size} nearby",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (filtered.isEmpty()) {
            item {
                val noStationsAtAll = stations.isEmpty()
                EmptyStatePanel(
                    icon = Icons.Rounded.EvStation,
                    title = if (isLoadingStations) "Loading EV chargers…" else if (noStationsAtAll) "No chargers loaded" else "No matching chargers",
                    subtitle = if (noStationsAtAll) {
                        "Enable GPS or refresh to fetch live EV stations around you."
                    } else {
                        "Try clearing a filter or choosing another locality."
                    },
                    actionLabel = if (noStationsAtAll) "Refresh" else "Reset Filters",
                    onAction = {
                        if (noStationsAtAll) {
                            onRefreshStations()
                        } else {
                            query = ""
                            selectedLocality = "All"
                            dcFastOnly = false
                            availableOnly = false
                            selectedConnector = null
                        }
                    },
                )
            }
        } else {
            items(filtered, key = { it.id }) { stn ->
                StationListCard(
                    station = stn,
                    vehicleConnector = activeVehicle.connectorEnum(),
                    isFavourite = stn.id in favouriteIds,
                    onCardClick = { onStationClick(stn.id) },
                    onFavouriteToggle = { onFavouriteToggle(stn) },
                )
            }
        }
    }
}
