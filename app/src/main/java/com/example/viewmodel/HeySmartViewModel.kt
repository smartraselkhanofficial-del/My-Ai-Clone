package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "HeySmartViewModel"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val timestamp: String = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date()),
    val isVoice: Boolean = false
)

enum class MessageSender {
    USER, AI, SYSTEM
}

data class MemoryItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val category: String = "General"
)

data class SocialPostPreview(
    val platform: String,
    val prompt: String,
    val generatedCaption: String,
    val hashtags: List<String>
)

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

class HeySmartViewModel(application: Application) : AndroidViewModel(application) {

    private val _aiUiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiUiState: StateFlow<AiUiState> = _aiUiState.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(
        listOf(
            ChatMessage(
                sender = MessageSender.AI,
                text = "নমস্কার! আমি হেই স্মার্ট (Hey Smart), আপনার ব্যক্তিগত AI Assistant। আজ আপনাকে কীভাবে সাহায্য করতে পারি?"
            )
        )
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isOnlineMode = MutableStateFlow(true)
    val isOnlineMode: StateFlow<Boolean> = _isOnlineMode.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _memories = MutableStateFlow<List<MemoryItem>>(
        mutableListOf(
            MemoryItem(title = "ব্যবহারকারী", content = "নাম: ব্যবহারকারী, ভাষা: বাংলা ও ইংরেজি", category = "Profile"),
            MemoryItem(title = "পছন্দ", content = "আধুনিক প্রযুক্তি, কোডিং ও মোবাইল অটোমেশন", category = "Preference")
        )
    )
    val memories: StateFlow<List<MemoryItem>> = _memories.asStateFlow()

    private val _socialPostPreview = MutableStateFlow<SocialPostPreview?>(null)
    val socialPostPreview: StateFlow<SocialPostPreview?> = _socialPostPreview.asStateFlow()

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) || TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun toggleOnlineMode(online: Boolean) {
        _isOnlineMode.value = online
        val statusMsg = if (online) "অনলাইন মোড চালু করা হয়েছে।" else "অফলাইন মোড চালু করা হয়েছে।"
        addSystemMessage(statusMsg)
    }

    private fun addSystemMessage(text: String) {
        val list = _messages.value.toMutableList()
        list.add(ChatMessage(sender = MessageSender.SYSTEM, text = text))
        _messages.value = list
    }

    fun sendMessage(userText: String, isVoice: Boolean = false) {
        if (userText.isBlank()) return

        val userMsg = ChatMessage(sender = MessageSender.USER, text = userText, isVoice = isVoice)
        val list = _messages.value.toMutableList()
        list.add(userMsg)
        _messages.value = list

        if (!_isOnlineMode.value) {
            handleOfflineCommand(userText)
            return
        }

        viewModelScope.launch {
            _aiUiState.value = AiUiState.Loading
            try {
                val systemPrompt = "You are 'হেই স্মার্ট' (Hey Smart), a personal AI assistant in Bengali and English. Answer naturally, helpfully, and politely in Bengali unless English is requested."
                val fullPrompt = "$systemPrompt\nUser: $userText"

                val replyText = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(fullPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _aiUiState.value = AiUiState.Streaming(buffer.toString())
                        }
                    }
                    buffer.toString()
                }

                if (replyText.isNotBlank()) {
                    _aiUiState.value = AiUiState.Success(replyText)
                    val aiMsg = ChatMessage(sender = MessageSender.AI, text = replyText)
                    val updatedList = _messages.value.toMutableList()
                    updatedList.add(aiMsg)
                    _messages.value = updatedList
                } else {
                    _aiUiState.value = AiUiState.Error("AI থেকে কোনো উত্তর পাওয়া যায়নি।")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timeout", e)
                _aiUiState.value = AiUiState.Error("সময়সীমা শেষ হয়ে গেছে। আবার চেষ্টা করুন।")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _aiUiState.value = AiUiState.Error(e.localizedMessage ?: "AI সংযোগে সমস্যা হয়েছে।")
            }
        }
    }

    private fun handleOfflineCommand(query: String) {
        val lower = query.lowercase()
        val response = when {
            "তারিখ" in lower || "date" in lower -> {
                val dateFormat = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("bn", "BD"))
                "আজকের তারিখ: ${dateFormat.format(Date())}"
            }
            "সময়" in lower || "time" in lower -> {
                val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
                "এখন সময়: ${timeFormat.format(Date())}"
            }
            "নোট" in lower || "note" in lower -> {
                "অফলাইন মোডে আপনার ${_memories.value.size}টি সংরক্ষিত মেমোরি বা নোট রয়েছে।"
            }
            else -> "অফলাইন মোডে আছি। ইন্টারনেটে সংযুক্ত হলে সম্পূর্ণ AI সুবিধা পাবেন। আপনার প্রশ্ন বা কমান্ড: $query"
        }
        val aiMsg = ChatMessage(sender = MessageSender.AI, text = response)
        val list = _messages.value.toMutableList()
        list.add(aiMsg)
        _messages.value = list
        _aiUiState.value = AiUiState.Success(response)
    }

    // Phone Control Actions
    fun executePhoneCommand(context: Context, commandType: String, target: String = "") {
        try {
            when (commandType) {
                "YOUTUBE" -> {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    addSystemMessage("YouTube খোলা হচ্ছে...")
                }
                "FACEBOOK" -> {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.facebook.com")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    addSystemMessage("Facebook খোলা হচ্ছে...")
                }
                "CALCULATOR" -> {
                    var opened = false
                    try {
                        val intent = Intent().apply {
                            action = Intent.ACTION_MAIN
                            addCategory(Intent.CATEGORY_LAUNCHER)
                            setPackage("com.android.calculator2")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                        opened = true
                    } catch (e: Exception) {
                        try {
                            val intent2 = Intent(Intent.ACTION_MAIN).apply {
                                addCategory(Intent.CATEGORY_APP_CALCULATOR)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent2)
                            opened = true
                        } catch (e2: Exception) {
                            // ignore
                        }
                    }
                    if (opened) {
                        addSystemMessage("ক্যালকুলেটর খোলা হচ্ছে...")
                    } else {
                        addSystemMessage("এই ডিভাইসে কোনো ডিফল্ট ক্যালকুলেটর অ্যাপ পাওয়া যায়নি।")
                    }
                }
                "CAMERA" -> {
                    val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    addSystemMessage("ক্যামেরা খোলা হচ্ছে...")
                }
                "CALL" -> {
                    if (target.isNotBlank()) {
                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$target")).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                        addSystemMessage("কল করা হচ্ছে: $target")
                    } else {
                        addSystemMessage("দয়া করে একটি ফোন নম্বর দিন।")
                    }
                }
                "SMS" -> {
                    if (target.isNotBlank()) {
                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$target")).apply {
                            putExtra("sms_body", "হ্যালো, হেই স্মার্ট অ্যাপ থেকে পাঠানো বার্তা।")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                        addSystemMessage("SMS তৈরি করা হচ্ছে...")
                    } else {
                        addSystemMessage("দয়া করে প্রাপকের নম্বর দিন।")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Phone command failed", e)
            addSystemMessage("এই কাজটি সরাসরি সম্পন্ন করা সম্ভব হয়নি: ${e.localizedMessage}")
        }
    }

    // Social Media Post Generator
    fun generateSocialPost(platform: String, topic: String) {
        viewModelScope.launch {
            _aiUiState.value = AiUiState.Loading
            try {
                val prompt = "Create an engaging social media post for $platform about: '$topic'. Provide a catchy caption in Bengali/English and 4-5 relevant hashtags."
                val response = runWithFallback { model ->
                    model.generateContent(prompt)
                }
                val text = response.text ?: "No content generated."
                val hashtags = listOf("#HeySmart", "#AI", "#$platform", "#Bangladesh", "#Trending")
                _socialPostPreview.value = SocialPostPreview(
                    platform = platform,
                    prompt = topic,
                    generatedCaption = text,
                    hashtags = hashtags
                )
                _aiUiState.value = AiUiState.Success("সোশ্যাল মিডিয়া পোস্ট প্রিভিউ তৈরি হয়েছে।")
            } catch (e: Exception) {
                Log.e(TAG, "Social post generation failed", e)
                _aiUiState.value = AiUiState.Error("পোস্ট তৈরি করতে ব্যর্থ হয়েছে।")
            }
        }
    }

    fun clearSocialPreview() {
        _socialPostPreview.value = null
    }

    // Memory Management
    fun addMemory(title: String, content: String, category: String = "Note") {
        val list = _memories.value.toMutableList()
        list.add(MemoryItem(title = title, content = content, category = category))
        _memories.value = list
        addSystemMessage("নতুন মেমোরি সংরক্ষিত হয়েছে: $title")
    }

    fun deleteMemory(id: String) {
        val list = _memories.value.filter { it.id != id }
        _memories.value = list
        addSystemMessage("মেমোরি মুছে ফেলা হয়েছে।")
    }

    fun setListening(listening: Boolean) {
        _isListening.value = listening
    }

    fun setSpeaking(speaking: Boolean) {
        _isSpeaking.value = speaking
    }
}
