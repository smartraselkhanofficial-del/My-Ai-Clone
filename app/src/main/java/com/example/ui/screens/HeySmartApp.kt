package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.viewmodel.AiUiState
import com.example.viewmodel.ChatMessage
import com.example.viewmodel.HeySmartViewModel
import com.example.viewmodel.MessageSender
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeySmartApp(viewModel: HeySmartViewModel) {
    var selectedTab by remember { mutableStateOf(0) }
    val isOnline by viewModel.isOnlineMode.collectAsStateWithLifecycle()
    val aiState by viewModel.aiUiState.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val socialPreview by viewModel.socialPostPreview.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()

    val context = LocalContext.current

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.setListening(false)
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val results = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = results?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                viewModel.sendMessage(spokenText, isVoice = true)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SmartToy,
                                contentDescription = "Logo",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(text = "হেই স্মার্ট", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                text = if (isOnline) "🟢 Online (Gemini AI)" else "🔴 Offline Mode",
                                fontSize = 11.sp,
                                color = if (isOnline) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.toggleOnlineMode(!isOnline) },
                        modifier = Modifier.testTag("toggle_mode_button")
                    ) {
                        Icon(
                            imageVector = if (isOnline) Icons.Default.Cloud else Icons.Default.CloudOff,
                            contentDescription = "Toggle Online/Offline"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Dashboard") },
                    label = { Text("ড্যাশবোর্ড") },
                    modifier = Modifier.testTag("nav_dashboard")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Chat, contentDescription = "Chat") },
                    label = { Text("চ্যাট") },
                    modifier = Modifier.testTag("nav_chat")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.PhoneAndroid, contentDescription = "Phone") },
                    label = { Text("ফোন কন্ট্রোল") },
                    modifier = Modifier.testTag("nav_phone")
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Share, contentDescription = "Social") },
                    label = { Text("সোশ্যাল") },
                    modifier = Modifier.testTag("nav_social")
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Default.Memory, contentDescription = "Memory") },
                    label = { Text("মেমোরি") },
                    modifier = Modifier.testTag("nav_memory")
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> DashboardScreen(
                    messages = messages,
                    aiState = aiState,
                    isListening = isListening,
                    onSendMessage = { text -> viewModel.sendMessage(text) },
                    onStartVoice = {
                        viewModel.setListening(true)
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "হেই স্মার্ট-কে বলুন...")
                        }
                        try {
                            speechLauncher.launch(intent)
                        } catch (e: Exception) {
                            viewModel.setListening(false)
                        }
                    },
                    onNavigateTab = { selectedTab = it }
                )
                1 -> ChatScreen(
                    messages = messages,
                    aiState = aiState,
                    onSendMessage = { text -> viewModel.sendMessage(text) }
                )
                2 -> PhoneControlScreen(
                    onExecuteCommand = { cmd, target -> viewModel.executePhoneCommand(context, cmd, target) }
                )
                3 -> SocialMediaScreen(
                    socialPreview = socialPreview,
                    onGeneratePost = { platform, topic -> viewModel.generateSocialPost(platform, topic) },
                    onClearPreview = { viewModel.clearSocialPreview() }
                )
                4 -> MemoryScreen(
                    memories = memories,
                    onAddMemory = { title, content, cat -> viewModel.addMemory(title, content, cat) },
                    onDeleteMemory = { id -> viewModel.deleteMemory(id) }
                )
            }
        }
    }
}

@Composable
fun DashboardScreen(
    messages: List<ChatMessage>,
    aiState: AiUiState,
    isListening: Boolean,
    onSendMessage: (String) -> Unit,
    onStartVoice: () -> Unit,
    onNavigateTab: (Int) -> Unit
) {
    var textInput by remember { mutableStateOf("") }
    val lastAiMessage = messages.lastOrNull { it.sender == MessageSender.AI }?.text ?: "কীভাবে সাহায্য করতে পারি?"

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.2f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "হেই স্মার্ট — MY AI CLONE",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = lastAiMessage,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (isListening) "শুনছি... বলুন..." else "ভয়েস কমান্ড দিতে ট্যাপ করুন",
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { onStartVoice() }
                            .testTag("big_mic_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Microphone",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    placeholder = { Text("এখানে কিছু লিখুন বা প্রশ্ন করুন...") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_text_input"),
                    shape = RoundedCornerShape(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (textInput.isNotBlank()) {
                            onSendMessage(textInput)
                            textInput = ""
                        }
                    },
                    modifier = Modifier
                        .size(56.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .testTag("dashboard_send_button")
                ) {
                    Icon(imageVector = Icons.Default.Send, contentDescription = "Send", tint = Color.White)
                }
            }
        }

        item {
            Text(text = "দ্রুত এক্সেস মডিউল", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickModuleCard(
                    title = "ফোন কন্ট্রোল",
                    icon = Icons.Default.PhoneAndroid,
                    modifier = Modifier.weight(1f)
                ) { onNavigateTab(2) }
                QuickModuleCard(
                    title = "সোশ্যাল মিডিয়া",
                    icon = Icons.Default.Share,
                    modifier = Modifier.weight(1f)
                ) { onNavigateTab(3) }
                QuickModuleCard(
                    title = "মেমোরি ও নোটস",
                    icon = Icons.Default.Memory,
                    modifier = Modifier.weight(1f)
                ) { onNavigateTab(4) }
            }
        }
    }
}

@Composable
fun QuickModuleCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .height(100.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    aiState: AiUiState,
    onSendMessage: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messages) { msg ->
                val isUser = msg.sender == MessageSender.USER
                val isSystem = msg.sender == MessageSender.SYSTEM
                val alignment = if (isUser) Alignment.End else Alignment.Start
                val bg = when {
                    isUser -> MaterialTheme.colorScheme.primary
                    isSystem -> MaterialTheme.colorScheme.surfaceVariant
                    else -> MaterialTheme.colorScheme.secondaryContainer
                }
                val fg = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface

                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = alignment) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(bg)
                            .padding(12.dp)
                            .widthIn(max = 280.dp)
                    ) {
                        Text(text = msg.text, color = fg, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = msg.timestamp, fontSize = 10.sp, color = Color.Gray)
                }
            }
        }

        if (aiState is AiUiState.Loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("বার্তা লিখুন...") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input_field"),
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (input.isNotBlank()) {
                        onSendMessage(input)
                        input = ""
                    }
                },
                modifier = Modifier
                    .size(56.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .testTag("chat_send_button")
            ) {
                Icon(imageVector = Icons.Default.Send, contentDescription = "Send", tint = Color.White)
            }
        }
    }
}

@Composable
fun PhoneControlScreen(
    onExecuteCommand: (String, String) -> Unit
) {
    var phoneNumber by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(text = "ফোন ও অ্যাপ কন্ট্রোল", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(text = "ভয়েস বা ট্যাপের মাধ্যমে আপনার ফোনের অ্যাপস ও কাজ পরিচালনা করুন।", fontSize = 13.sp, color = Color.Gray)
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { onExecuteCommand("YOUTUBE", "") },
                    modifier = Modifier.weight(1f).testTag("btn_open_youtube")
                ) {
                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("YouTube")
                }
                Button(
                    onClick = { onExecuteCommand("FACEBOOK", "") },
                    modifier = Modifier.weight(1f).testTag("btn_open_facebook")
                ) {
                    Icon(imageVector = Icons.Default.Public, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Facebook")
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { onExecuteCommand("CALCULATOR", "") },
                    modifier = Modifier.weight(1f).testTag("btn_open_calculator")
                ) {
                    Icon(imageVector = Icons.Default.Calculate, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ক্যালকুলেটর")
                }
                Button(
                    onClick = { onExecuteCommand("CAMERA", "") },
                    modifier = Modifier.weight(1f).testTag("btn_open_camera")
                ) {
                    Icon(imageVector = Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ক্যামেরা")
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = "কল করুন বা SMS পাঠান", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = phoneNumber,
                        onValueChange = { phoneNumber = it },
                        placeholder = { Text("ফোন নম্বর দিন (যেমন: 017...)") },
                        modifier = Modifier.fillMaxWidth().testTag("phone_number_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { onExecuteCommand("CALL", phoneNumber) },
                            modifier = Modifier.weight(1f).testTag("btn_make_call")
                        ) {
                            Icon(imageVector = Icons.Default.Call, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("কল করুন")
                        }
                        Button(
                            onClick = { onExecuteCommand("SMS", phoneNumber) },
                            modifier = Modifier.weight(1f).testTag("btn_send_sms")
                        ) {
                            Icon(imageVector = Icons.Default.Message, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("SMS পাঠান")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SocialMediaScreen(
    socialPreview: com.example.viewmodel.SocialPostPreview?,
    onGeneratePost: (String, String) -> Unit,
    onClearPreview: () -> Unit
) {
    var platform by remember { mutableStateOf("Facebook") }
    var topic by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(text = "সোশ্যাল মিডিয়া অ্যাসিস্ট্যান্ট", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(text = "পোস্ট ক্যাপশন, হ্যাশট্যাগ ও এআই প্রিভিউ তৈরি করুন।", fontSize = 13.sp, color = Color.Gray)
        }

        item {
            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it },
                placeholder = { Text("কী নিয়ে পোস্ট করতে চান তা লিখুন...") },
                modifier = Modifier.fillMaxWidth().testTag("social_topic_input"),
                shape = RoundedCornerShape(12.dp)
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Facebook", "Instagram", "YouTube", "TikTok").forEach { p ->
                    FilterChip(
                        selected = platform == p,
                        onClick = { platform = p },
                        label = { Text(p) }
                    )
                }
            }
        }

        item {
            Button(
                onClick = {
                    if (topic.isNotBlank()) {
                        onGeneratePost(platform, topic)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_generate_social_post")
            ) {
                Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("পোস্ট ও ক্যাপশন তৈরি করুন")
            }
        }

        if (socialPreview != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "প্ল্যাটফর্ম: ${socialPreview.platform}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(text = socialPreview.generatedCaption, fontSize = 14.sp)
                        Text(text = socialPreview.hashtags.joinToString(" "), fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = { onClearPreview() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("বাতিল")
                            }
                            Button(
                                onClick = {
                                    onClearPreview()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("কনফার্ম ও প্রকাশ")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MemoryScreen(
    memories: List<com.example.viewmodel.MemoryItem>,
    onAddMemory: (String, String, String) -> Unit,
    onDeleteMemory: (String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(text = "মেমোরি সিস্টেম ও নোটস", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(text = "আপনার ব্যক্তিগত তথ্য ও নোট সংরক্ষণ করুন।", fontSize = 13.sp, color = Color.Gray)
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = "নতুন মেমোরি যোগ করুন", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = { Text("শিরোনাম (যেমন: ওয়াইফাই পাসওয়ার্ড)") },
                        modifier = Modifier.fillMaxWidth().testTag("memory_title_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        placeholder = { Text("বিস্তারিত তথ্য...") },
                        modifier = Modifier.fillMaxWidth().testTag("memory_content_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Button(
                        onClick = {
                            if (title.isNotBlank() && content.isNotBlank()) {
                                onAddMemory(title, content, "Note")
                                title = ""
                                content = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("btn_save_memory")
                    ) {
                        Text("সংরক্ষণ করুন")
                    }
                }
            }
        }

        item {
            Text(text = "সংরক্ষিত মেমোরি সমূহ", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }

        items(memories) { mem ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = mem.title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = mem.content, fontSize = 13.sp)
                    }
                    IconButton(
                        onClick = { onDeleteMemory(mem.id) },
                        modifier = Modifier.testTag("delete_memory_${mem.id}")
                    ) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red)
                    }
                }
            }
        }
    }
}
