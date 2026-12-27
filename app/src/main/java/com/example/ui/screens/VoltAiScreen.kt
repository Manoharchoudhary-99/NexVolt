package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.VoltAiContextSnapshot
import com.example.ui.components.SmoothCardEntrance
import com.example.ui.components.smoothPressScale
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AlertCoralSoft
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestCanopy
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ForestElevated
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnElectric
import com.example.viewmodel.AiPickUiState
import com.example.viewmodel.VoltAiChatStatus
import com.example.viewmodel.VoltAiMessage

private val quickPrompts = listOf(
    "Fast charger nearby",
    "Plan trip to Lonavala",
    "Cheapest DC charger",
    "Battery care tips",
)

@Composable
fun VoltAiScreen(
    snapshot: VoltAiContextSnapshot,
    messages: List<VoltAiMessage>,
    chatStatus: VoltAiChatStatus,
    pickState: AiPickUiState,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onRequestSmartPick: () -> Unit,
    onClearChat: () -> Unit,
    onDismissError: () -> Unit,
    onOpenStation: (String) -> Unit,
    onNavigateStation: (String) -> Unit,
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val isBusy = chatStatus is VoltAiChatStatus.Loading || chatStatus is VoltAiChatStatus.Streaming

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(listState.layoutInfo.totalItemsCount - 1)
        }
    }

    fun submit(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || isBusy) return
        inputText = ""
        onSendMessage(clean)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding(),
    ) {
        // Minimal Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("volt_ai_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ForestDeep),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = ElectricGreen,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "VoltAI",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "${snapshot.vehicle.name.substringBefore("(").trim()} · ${snapshot.socPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = DeepEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (messages.isNotEmpty()) {
                IconButton(
                    onClick = onClearChat,
                    modifier = Modifier.testTag("volt_ai_clear_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Clear chat",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Main Feed: Smart Charger Pick + Quick Chips + Streaming Conversation
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Structured AI Smart Charger Pick Card
            item {
                SmoothCardEntrance(index = 0) {
                    SmartPickCard(
                        pickState = pickState,
                        stationIds = snapshot.nearbyStations.map { it.id }.toSet(),
                        onFindBest = onRequestSmartPick,
                        onOpenStation = onOpenStation,
                        onNavigateStation = onNavigateStation,
                    )
                }
            }

            // One-Tap Quick Ask Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Ask VoltAI",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(quickPrompts, key = { it }) { prompt ->
                            val chipInteraction = remember { MutableInteractionSource() }
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, DeepEmerald.copy(alpha = 0.28f)),
                                onClick = { submit(prompt) },
                                enabled = !isBusy,
                                interactionSource = chipInteraction,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .smoothPressScale(chipInteraction, pressedScale = 0.96f),
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DeepEmerald,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Empty Welcome Hint (compact & minimal)
            if (messages.isEmpty() && chatStatus is VoltAiChatStatus.Idle) {
                item {
                    Surface(
                        color = ElectricGreenSoft.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, DeepEmerald.copy(alpha = 0.16f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = DeepEmerald,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "Ask about Pune chargers, trip range, charging costs, or battery care.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ForestDeep,
                            )
                        }
                    }
                }
            }

            // Chat Bubbles
            items(messages, key = { it.id }) { msg ->
                ChatBubbleRow(message = msg)
            }

            // Loading indicator before first streamed token
            if (chatStatus is VoltAiChatStatus.Loading) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = DeepEmerald,
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "Thinking…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Transparent Error Banner
            if (chatStatus is VoltAiChatStatus.Error) {
                item {
                    Surface(
                        color = AlertCoralSoft,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, null, tint = AlertCoral, modifier = Modifier.size(20.dp))
                            Text(
                                text = chatStatus.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = AlertCoral,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(50),
                                onClick = onDismissError,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text(
                                    text = "OK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AlertCoral,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Prompt Composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = "Ask about chargers or routes…",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit(inputText) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = DeepEmerald,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("volt_ai_input"),
                )

                Surface(
                    color = if (inputText.isNotBlank() && !isBusy) ForestDeep else MaterialTheme.colorScheme.surfaceVariant,
                    shape = CircleShape,
                    onClick = { submit(inputText) },
                    enabled = inputText.isNotBlank() && !isBusy,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("volt_ai_send_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                            tint = if (inputText.isNotBlank() && !isBusy) ElectricGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartPickCard(
    pickState: AiPickUiState,
    stationIds: Set<String>,
    onFindBest: () -> Unit,
    onOpenStation: (String) -> Unit,
    onNavigateStation: (String) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = ForestDeep),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(ForestDeep, ForestCanopy)))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = ElectricGreen,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "AI Smart Pick",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = OnDarkPrimary,
                        )
                    }

                    if (pickState is AiPickUiState.Success) {
                        Surface(
                            color = ForestElevated,
                            shape = RoundedCornerShape(50),
                            onClick = onFindBest,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("volt_ai_refresh_pick_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Refresh, "Refresh recommendation", tint = ElectricGreen, modifier = Modifier.size(14.dp))
                                Text("Refresh", style = MaterialTheme.typography.labelSmall, color = ElectricGreen)
                            }
                        }
                    }
                }

                when (pickState) {
                    is AiPickUiState.Idle -> {
                        Text(
                            text = "Let VoltAI match the best nearby Pune charger to your car and battery level.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnDarkMuted,
                        )
                        Button(
                            onClick = onFindBest,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricGreen,
                                contentColor = OnElectric,
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("volt_ai_find_best_button"),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Find Best Charger", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }

                    is AiPickUiState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 8.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = ElectricGreen,
                                strokeWidth = 2.5.dp,
                            )
                            Text(
                                text = "Matching speed, price & distance…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = OnDarkPrimary,
                            )
                        }
                    }

                    is AiPickUiState.Error -> {
                        Text(
                            text = pickState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB4AB),
                        )
                        OutlinedButton(
                            onClick = onFindBest,
                            border = BorderStroke(1.dp, ElectricGreen.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("volt_ai_retry_pick_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, null, tint = ElectricGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry", color = ElectricGreen, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    is AiPickUiState.Success -> {
                        val rec = pickState.recommendation
                        val matchedId = rec.stationId.takeIf { it in stationIds }

                        Text(
                            text = rec.headline,
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricGreen,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = rec.stationName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = OnDarkPrimary,
                        )
                        Text(
                            text = rec.reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnDarkMuted,
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Schedule, null, tint = ElectricGreen, modifier = Modifier.size(15.dp))
                                Text(
                                    text = "~${rec.estimatedMinutes} min to 80%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OnDarkPrimary,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.BatteryChargingFull, null, tint = ElectricGreen, modifier = Modifier.size(15.dp))
                                Text(
                                    text = rec.batteryTip,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnDarkMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (matchedId != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = { onNavigateStation(matchedId) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricGreen,
                                        contentColor = OnElectric,
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("volt_ai_navigate_pick_button"),
                                ) {
                                    Icon(Icons.Rounded.Navigation, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Navigate", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onOpenStation(matchedId) },
                                    border = BorderStroke(1.dp, ElectricGreen.copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("volt_ai_details_pick_button"),
                                ) {
                                    Text("Details", color = OnDarkPrimary, style = MaterialTheme.typography.labelLarge)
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
private fun ChatBubbleRow(message: VoltAiMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = if (message.isUser) ForestDeep else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isUser) 18.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 18.dp,
            ),
            border = if (message.isUser) null else BorderStroke(1.dp, DeepEmerald.copy(alpha = 0.22f)),
            shadowElevation = if (message.isUser) 1.dp else 2.dp,
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isUser) OnDarkPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}
