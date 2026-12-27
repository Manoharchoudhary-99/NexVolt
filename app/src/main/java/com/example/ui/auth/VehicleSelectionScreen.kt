package com.example.ui.auth

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.seed.StarterEvsSeed
import com.example.domain.model.ConnectorType
import com.example.domain.model.EvVehicle
import com.example.domain.model.VehicleType
import com.example.ui.components.SmoothCardEntrance
import com.example.ui.components.smoothPressScale
import com.example.ui.components.vehicleImageRes
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ForestCanopy
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ForestElevated
import com.example.ui.theme.NexVoltTheme
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnElectric
import kotlin.math.roundToInt

@Composable
fun VehicleSelectionScreen(
    userName: String?,
    garageVehicles: List<EvVehicle>,
    onConfirmVehicle: (EvVehicle, Int, onDone: () -> Unit, onError: (String) -> Unit) -> Unit,
) {
    val firstName = remember(userName) {
        userName?.trim()?.substringBefore(" ")?.takeIf { it.isNotBlank() } ?: "Driver"
    }

    val carOptions = remember(garageVehicles) {
        val garageCars = garageVehicles.filter { !it.isTwoWheeler }
        val starters = StarterEvsSeed.starterVehicles("local").map { (id, v) -> v.copy(id = id) }
        val merged = LinkedHashMap<String, EvVehicle>()
        garageCars.forEach { merged[it.name.lowercase()] = it }
        starters.forEach { s -> merged.putIfAbsent(s.name.lowercase(), s) }
        merged.values.toList()
    }

    val twoWheelerOptions = remember(garageVehicles) {
        val garageTwoWheelers = garageVehicles.filter { it.isTwoWheeler }
        val presets = StarterEvsSeed.twoWheelerPresets.mapIndexed { idx, p ->
            EvVehicle(
                id = "preset_2w_$idx",
                name = p.name,
                make = p.make,
                batteryCapacityKwh = p.batteryKwh,
                efficiencyKmPerKwh = p.efficiencyKmPerKwh,
                maxDcPowerKw = p.maxPowerKw,
                connectorType = p.connector.name,
                currentSocPercent = 80,
                active = false,
                starterPreset = true,
                vehicleType = VehicleType.TWO_WHEELER.name,
            )
        }
        val merged = LinkedHashMap<String, EvVehicle>()
        garageTwoWheelers.forEach { merged[it.name.lowercase()] = it }
        presets.forEach { p -> merged.putIfAbsent(p.name.lowercase(), p) }
        merged.values.toList()
    }

    val savedGarageNames = remember(garageVehicles) {
        garageVehicles.filter { !it.starterPreset }.map { it.name.lowercase() }.toSet()
    }

    var selectedTab by remember { mutableStateOf(VehicleType.CAR) }
    var selectedVehicle by remember(carOptions, twoWheelerOptions) {
        val initialActive = garageVehicles.firstOrNull { it.active }
        mutableStateOf(initialActive ?: carOptions.first())
    }
    var batterySoc by remember(selectedVehicle.id) {
        mutableIntStateOf(selectedVehicle.currentSocPercent.coerceIn(15, 100))
    }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showCustomDialog by remember { mutableStateOf(false) }

    val displayedOptions = if (selectedTab == VehicleType.CAR) carOptions else twoWheelerOptions
    val estRangeKm = (selectedVehicle.batteryCapacityKwh * selectedVehicle.efficiencyKmPerKwh * (batterySoc / 100.0)).roundToInt()
    val shortVehicleName = selectedVehicle.name.substringBefore("(").trim()

    NexVoltTheme(darkCockpit = true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(ForestCanopy, ForestDeep, ForestDeep)
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                // Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(color = ElectricGreen, shape = RoundedCornerShape(10.dp)) {
                                Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Bolt, "NexVolt logo", tint = OnElectric, modifier = Modifier.size(19.dp))
                                }
                            }
                            Surface(
                                color = ForestElevated,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, ElectricGreen.copy(alpha = 0.35f)),
                            ) {
                                Text(
                                    text = "Step 2 of 2",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricGreen,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Surface(
                            color = ForestElevated,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, OnDarkMuted.copy(alpha = 0.3f)),
                            onClick = { showCustomDialog = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("onboarding_add_custom_ev_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = ElectricGreen, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Custom",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = OnDarkPrimary,
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Select your EV",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = OnDarkPrimary,
                        )
                        Text(
                            text = "Welcome, $firstName. Choose your ride for tailored routes, chargers, and bills.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnDarkMuted,
                        )
                    }

                    // 4W / 2W Segmented Toggle
                    Surface(
                        color = ForestElevated,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, OnDarkMuted.copy(alpha = 0.2f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            VehicleTypeTab(
                                label = "EV Cars",
                                icon = Icons.Rounded.DirectionsCar,
                                selected = selectedTab == VehicleType.CAR,
                                onClick = {
                                    selectedTab = VehicleType.CAR
                                    if (selectedVehicle.isTwoWheeler && carOptions.isNotEmpty()) {
                                        selectedVehicle = carOptions.first()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("onboarding_tab_cars"),
                            )
                            VehicleTypeTab(
                                label = "2-Wheelers",
                                icon = Icons.Rounded.TwoWheeler,
                                selected = selectedTab == VehicleType.TWO_WHEELER,
                                onClick = {
                                    selectedTab = VehicleType.TWO_WHEELER
                                    if (!selectedVehicle.isTwoWheeler && twoWheelerOptions.isNotEmpty()) {
                                        selectedVehicle = twoWheelerOptions.first()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("onboarding_tab_2w"),
                            )
                        }
                    }
                }

                // Vehicle Cards List
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(displayedOptions, key = { _, v -> "${selectedTab.name}_${v.id}_${v.name}" }) { index, ev ->
                        val isSelected = selectedVehicle.name.equals(ev.name, ignoreCase = true)
                        val isSavedCustom = ev.name.lowercase() in savedGarageNames
                        SmoothCardEntrance(index = index) {
                            OnboardingVehicleCard(
                                vehicle = ev,
                                selected = isSelected,
                                isCustomSaved = isSavedCustom,
                                onClick = {
                                    selectedVehicle = ev
                                    batterySoc = ev.currentSocPercent.coerceIn(15, 100)
                                    errorMsg = null
                                },
                            )
                        }
                    }
                    item { Spacer(Modifier.height(10.dp)) }
                }

                // Pinned Bottom Controls
                Surface(
                    color = ForestCanopy,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    border = BorderStroke(1.dp, OnDarkMuted.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.BatteryChargingFull,
                                    contentDescription = null,
                                    tint = ElectricGreen,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Current charge",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = OnDarkPrimary,
                                )
                            }
                            Text(
                                text = "$batterySoc% · ~$estRangeKm km",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = ElectricGreen,
                            )
                        }

                        Slider(
                            value = batterySoc.toFloat(),
                            onValueChange = { batterySoc = it.roundToInt() },
                            valueRange = 15f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricGreen,
                                activeTrackColor = ElectricGreen,
                                inactiveTrackColor = ForestElevated,
                            ),
                            modifier = Modifier.testTag("onboarding_soc_slider"),
                        )

                        if (!errorMsg.isNullOrBlank()) {
                            Text(
                                text = errorMsg ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        Button(
                            onClick = {
                                if (!isSaving) {
                                    isSaving = true
                                    errorMsg = null
                                    onConfirmVehicle(
                                        selectedVehicle,
                                        batterySoc,
                                        { isSaving = false },
                                        { msg ->
                                            isSaving = false
                                            errorMsg = msg
                                        },
                                    )
                                }
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricGreen,
                                contentColor = OnElectric,
                                disabledContainerColor = ForestElevated,
                                disabledContentColor = OnDarkMuted,
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("continue_with_vehicle_button"),
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = OnElectric,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Setting up…", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            } else {
                                Text(
                                    text = "Continue with $shortVehicleName",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (showCustomDialog) {
                CustomOnboardingVehicleDialog(
                    initialType = selectedTab,
                    onDismiss = { showCustomDialog = false },
                    onSave = { customVehicle ->
                        showCustomDialog = false
                        selectedTab = customVehicle.vehicleTypeEnum()
                        selectedVehicle = customVehicle
                        batterySoc = customVehicle.currentSocPercent.coerceIn(15, 100)
                        isSaving = true
                        errorMsg = null
                        onConfirmVehicle(
                            customVehicle,
                            batterySoc,
                            { isSaving = false },
                            { msg ->
                                isSaving = false
                                errorMsg = msg
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun VehicleTypeTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) ElectricGreen else Color.Transparent,
        animationSpec = tween(220),
        label = "tab_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) OnElectric else OnDarkMuted,
        animationSpec = tween(220),
        label = "tab_fg",
    )
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        onClick = onClick,
        modifier = modifier.height(48.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
            )
        }
    }
}

@Composable
private fun OnboardingVehicleCard(
    vehicle: EvVehicle,
    selected: Boolean,
    isCustomSaved: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val borderColor by animateColorAsState(
        targetValue = if (selected) ElectricGreen else OnDarkMuted.copy(alpha = 0.22f),
        animationSpec = tween(200),
        label = "card_border",
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) ElectricGreen.copy(alpha = 0.12f) else ForestElevated,
        animationSpec = tween(200),
        label = "card_bg",
    )
    val imgRes = vehicleImageRes(vehicle)
    val previewPainter = if (LocalInspectionMode.current) painterResource(imgRes) else null
    val fullRangeKm = (vehicle.batteryCapacityKwh * vehicle.efficiencyKmPerKwh).roundToInt()

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(if (selected) 1.8.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .smoothPressScale(interactionSource)
            .clip(RoundedCornerShape(20.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .testTag("onboarding_ev_card_${vehicle.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(68.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ForestDeep),
            ) {
                AsyncImage(
                    model = imgRes,
                    contentDescription = vehicle.name,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = vehicle.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = OnDarkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isCustomSaved) {
                        Surface(
                            color = ElectricGreen.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Text(
                                text = "Saved",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricGreen,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = "${vehicle.make} · ${"%.1f".format(vehicle.batteryCapacityKwh)} kWh · ~$fullRangeKm km",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDarkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = ForestDeep,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = vehicle.connectorEnum().shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    Surface(
                        color = ForestDeep,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = if (vehicle.isTwoWheeler) "${"%.1f".format(vehicle.maxDcPowerKw)} kW" else "${vehicle.maxDcPowerKw.toInt()} kW DC",
                            style = MaterialTheme.typography.labelSmall,
                            color = OnDarkMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (selected) ElectricGreen else ForestDeep)
                    .padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = OnElectric, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun CustomOnboardingVehicleDialog(
    initialType: VehicleType,
    onDismiss: () -> Unit,
    onSave: (EvVehicle) -> Unit,
) {
    var vType by remember { mutableStateOf(initialType) }
    var name by remember { mutableStateOf("") }
    var make by remember { mutableStateOf("") }
    var battery by remember { mutableStateOf(if (initialType == VehicleType.TWO_WHEELER) "3.7" else "45") }
    var efficiency by remember { mutableStateOf(if (initialType == VehicleType.TWO_WHEELER) "33.0" else "7.2") }
    var maxPower by remember { mutableStateOf(if (initialType == VehicleType.TWO_WHEELER) "3.0" else "60") }
    var connector by remember {
        mutableStateOf(if (initialType == VehicleType.TWO_WHEELER) ConnectorType.TYPE2 else ConnectorType.CCS2)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ElectricGreen,
        unfocusedBorderColor = OnDarkMuted.copy(alpha = 0.4f),
        focusedTextColor = OnDarkPrimary,
        unfocusedTextColor = OnDarkPrimary,
        focusedLabelColor = ElectricGreen,
        unfocusedLabelColor = OnDarkMuted,
        cursorColor = ElectricGreen,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForestElevated,
        titleContentColor = OnDarkPrimary,
        textContentColor = OnDarkMuted,
        title = { Text("Add your EV", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = vType == VehicleType.CAR,
                        onClick = {
                            vType = VehicleType.CAR
                            battery = "45"
                            efficiency = "7.2"
                            maxPower = "60"
                            connector = ConnectorType.CCS2
                        },
                        label = { Text("EV Car") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricGreen,
                            selectedLabelColor = OnElectric,
                            labelColor = OnDarkMuted,
                        ),
                    )
                    FilterChip(
                        selected = vType == VehicleType.TWO_WHEELER,
                        onClick = {
                            vType = VehicleType.TWO_WHEELER
                            battery = "3.7"
                            efficiency = "33.0"
                            maxPower = "3.0"
                            connector = ConnectorType.TYPE2
                        },
                        label = { Text("2-Wheeler") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricGreen,
                            selectedLabelColor = OnElectric,
                            labelColor = OnDarkMuted,
                        ),
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (vType == VehicleType.TWO_WHEELER) "Model (e.g. Ather Rizta)" else "Model (e.g. Curvv.ev)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = make,
                    onValueChange = { make = it },
                    label = { Text("Brand (e.g. Tata, Ather)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = battery,
                        onValueChange = { battery = it },
                        label = { Text("Battery kWh") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = efficiency,
                        onValueChange = { efficiency = it },
                        label = { Text("km / kWh") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = maxPower,
                    onValueChange = { maxPower = it },
                    label = { Text("Max charge power (kW)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeName = name.trim().ifBlank { if (vType == VehicleType.TWO_WHEELER) "My EV Scooter" else "My EV Car" }
                    val safeMake = make.trim().ifBlank { "Custom" }
                    val cap = battery.toDoubleOrNull()?.coerceIn(0.5, 200.0) ?: if (vType == VehicleType.TWO_WHEELER) 3.7 else 45.0
                    val eff = efficiency.toDoubleOrNull()?.coerceIn(1.0, 80.0) ?: if (vType == VehicleType.TWO_WHEELER) 33.0 else 7.2
                    val pwr = maxPower.toDoubleOrNull()?.coerceIn(0.5, 500.0) ?: if (vType == VehicleType.TWO_WHEELER) 3.0 else 60.0
                    onSave(
                        EvVehicle(
                            id = "custom_onboarding_${System.currentTimeMillis()}",
                            name = safeName,
                            make = safeMake,
                            batteryCapacityKwh = cap,
                            efficiencyKmPerKwh = eff,
                            maxDcPowerKw = pwr,
                            connectorType = connector.name,
                            currentSocPercent = 80,
                            active = true,
                            starterPreset = false,
                            vehicleType = vType.name,
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricGreen, contentColor = OnElectric),
            ) {
                Text("Use this EV", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = OnDarkMuted)
            }
        },
    )
}
