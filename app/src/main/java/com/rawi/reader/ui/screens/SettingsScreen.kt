package com.rawi.reader.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rawi.reader.data.model.DEFAULT_VOICE_PROFILE_ID
import com.rawi.reader.data.model.EngineStatus
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.READING_SPEEDS
import com.rawi.reader.data.model.VOICE_PROFILES
import com.rawi.reader.data.model.VoiceProfile
import com.rawi.reader.di.AppContainer
import com.rawi.reader.ui.components.Hairline
import com.rawi.reader.ui.components.RawiChip
import com.rawi.reader.tts.AudarEngine
import com.rawi.reader.tts.PiperEngine
import com.rawi.reader.tts.ShakirEngine
import com.rawi.reader.tts.VoiceManager
import kotlinx.coroutines.launch

/**
 * Settings: engine choice + status (Shakir default), voice profiles,
 * default speed/mood, theme, diacritics status, Shakir cache, and an
 * honest privacy note: Shakir sends the sentence text to Microsoft to
 * generate audio and caches it on-device; offline engines never do.
 */
/** Everything the settings page draws, with no database and no engines behind it. */
data class SettingsUiState(
    val darkTheme: Boolean = true,
    val preferredEngine: EngineType = EngineType.SHAKIR,
    val voiceProfileId: String = DEFAULT_VOICE_PROFILE_ID,
    val rate: Float = 1f,
    val mood: Mood = Mood.CALM,
    val statuses: Map<EngineType, EngineStatus> = emptyMap(),
    val statusError: String? = null,
    val statusInfo: String? = null,
    val piperProgress: Pair<Long, Long>? = null,
    val piperBusy: Boolean = false,
    val audarProgress: Pair<Long, Long>? = null,
    val audarBusy: Boolean = false,
    val benchmarkText: String? = null,
    val diacritizerName: String = "",
    val diacritizerDetail: String = ""
)

/** What the settings page can ask for. */
data class SettingsActions(
    val onBack: () -> Unit = {},
    val onSetEngine: (EngineType) -> Unit = {},
    val onSetVoice: (VoiceProfile) -> Unit = {},
    val onSetRate: (Float) -> Unit = {},
    val onSetMood: (Mood) -> Unit = {},
    val onSetDarkTheme: (Boolean) -> Unit = {},
    val onClearShakirCache: () -> Unit = {},
    val onDownloadPiper: () -> Unit = {},
    val onDownloadAudar: () -> Unit = {},
    val onBenchmarkAudar: () -> Unit = {}
)

@Composable
fun SettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val darkTheme by container.settings.darkTheme.collectAsState(initial = true)
    val preferredEngine by container.settings.preferredEngine.collectAsState(initial = EngineType.SHAKIR)
    val voiceProfileId by container.settings.voiceProfileId.collectAsState(initial = DEFAULT_VOICE_PROFILE_ID)
    val rate by container.settings.rate.collectAsState(initial = 1f)
    val mood by container.settings.mood.collectAsState(initial = Mood.CALM)

    var statuses by remember { mutableStateOf<Map<EngineType, EngineStatus>>(emptyMap()) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var statusInfo by remember { mutableStateOf<String?>(null) }
    var piperProgress by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var piperBusy by remember { mutableStateOf(false) }
    var audarProgress by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var audarBusy by remember { mutableStateOf(false) }
    var benchmarkText by remember { mutableStateOf<String?>(null) }

    fun refreshStatuses() {
        scope.launch {
            val map = mutableMapOf<EngineType, EngineStatus>()
            for ((type, engine) in container.engines) {
                runCatching { engine.status(context) }.onSuccess { map[type] = it }
            }
            statuses = map
        }
    }

    LaunchedEffect(Unit) {
        container.settings.ensureShakirDefault()
        refreshStatuses()
    }

    SettingsContent(
        state = SettingsUiState(
            darkTheme = darkTheme,
            preferredEngine = preferredEngine,
            voiceProfileId = voiceProfileId,
            rate = rate,
            mood = mood,
            statuses = statuses,
            statusError = statusError,
            statusInfo = statusInfo,
            piperProgress = piperProgress,
            piperBusy = piperBusy,
            audarProgress = audarProgress,
            audarBusy = audarBusy,
            benchmarkText = benchmarkText,
            diacritizerName = container.diacritizer.name,
            diacritizerDetail = container.diacritizer.detail
        ),
        actions = SettingsActions(
            onBack = onBack,
            onSetEngine = { type ->
                scope.launch {
                    container.settings.setPreferredEngine(type)
                    container.playbackController.setPreferredEngine(type)
                }
            },
            onSetVoice = { voice ->
                scope.launch {
                    container.settings.setVoiceProfileId(voice.id)
                    container.playbackController.setVoiceProfile(voice)
                }
            },
            onSetRate = { speed -> scope.launch { container.settings.setRate(speed) } },
            onSetMood = { m -> scope.launch { container.settings.setMood(m) } },
            onSetDarkTheme = { on -> scope.launch { container.settings.setDarkTheme(on) } },
            onClearShakirCache = {
                scope.launch {
                    val freed = ShakirEngine.clearCache(context)
                    statusInfo = "اتمسح كاش صوت شاكر (${freed / 1024 / 1024} ميجا). الجمل هتتولد من جديد عند القراءة."
                    refreshStatuses()
                }
            },
            onDownloadPiper = {
                piperBusy = true
                scope.launch {
                    val engine = container.engines[EngineType.PIPER] as PiperEngine
                    val voiceId = VOICE_PROFILES.firstOrNull { it.id == voiceProfileId }
                        ?.piperVoiceId ?: "ar_JO-kareem-medium"
                    engine.downloadModel(context, voiceId) { d, t ->
                        piperProgress = d to t
                    }.onFailure { e ->
                        statusError = e.message
                    }.onSuccess { refreshStatuses() }
                    piperBusy = false
                    piperProgress = null
                }
            },
            onDownloadAudar = {
                audarBusy = true
                scope.launch {
                    val engine = container.engines[EngineType.AUDAR] as AudarEngine
                    engine.downloadModel(context) { d, t ->
                        audarProgress = d to t
                    }.onFailure { e ->
                        statusError = e.message
                    }.onSuccess { refreshStatuses() }
                    audarBusy = false
                    audarProgress = null
                }
            },
            onBenchmarkAudar = {
                scope.launch {
                    val engine = container.engines[EngineType.AUDAR] as AudarEngine
                    benchmarkText = engine.benchmark(context).detail
                }
            }
        )
    )
}

/** The settings page itself: pure state in, callbacks out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(state: SettingsUiState, actions: SettingsActions) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الإعدادات") },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("محركات الصوت — شاكر هو الافتراضي، ومفيش تبديل لصوت مسطح من وراك", style = MaterialTheme.typography.titleMedium)
            for (type in VoiceManager.ENGINE_PRIORITY) {
                val status = state.statuses[type]
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(VoiceManager.engineLabel(type), style = MaterialTheme.typography.titleSmall)
                            RawiChip(
                                selected = state.preferredEngine == type,
                                enabled = status?.available != false,
                                onClick = {
                                    actions.onSetEngine(type)
                                },
                                label = {
                                    Text(
                                        when {
                                            state.preferredEngine == type -> "المفضّل"
                                            status?.available == false -> "غير جاهز"
                                            else -> "اختيار"
                                        }
                                    )
                                }
                            )
                        }
                        Text(
                            status?.detail ?: "جارٍ الفحص…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (type == EngineType.SHAKIR) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "شاكر بيبعت نص الجملة اللي بتتقرأ والجملتين اللي بعدها لـ Microsoft " +
                                    "عشان يولّد الصوت مسبقاً من غير تقطيع، وبيخزن الصوت على جهازك " +
                                    "(حد أقصى 512 ميجا، والأقدم بيتمسح تلقائياً) فاللي اتقرى يشتغل أوفلاين. " +
                                    "حذف كتاب بيمسح صوت جُمله المتخزن معاه. " +
                                    "لو مش عايز أي نص يطلع بره الجهاز، اختار Piper أو صوت النظام.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(onClick = {
                                actions.onClearShakirCache()
                            }) { Text("مسح كاش صوت شاكر") }
                        }
                        if (type == EngineType.PIPER && status?.needsDownload == true) {
                            Spacer(Modifier.height(8.dp))
                            if (state.piperBusy) {
                                state.piperProgress?.let { (done, total) ->
                                    LinearProgressIndicator(
                                        progress = { (done.toFloat() / total.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text("تم تحميل ${done / 1024 / 1024} من ${total / 1024 / 1024} ميجا…")
                                }
                            } else {
                                OutlinedButton(onClick = {
                                    actions.onDownloadPiper()
                                }) { Text("تحميل صوت Piper العربي (~64 ميجا)") }
                            }
                        }
                        if (type == EngineType.AUDAR) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    enabled = !state.audarBusy,
                                    onClick = {
                                        actions.onDownloadAudar()
                                    }
                                ) { Text("تحميل موديل Audar Q4") }
                                OutlinedButton(onClick = {
                                    actions.onBenchmarkAudar()
                                }) { Text("اختبار الأداء") }
                            }
                            state.audarProgress?.let { (done, total) ->
                                LinearProgressIndicator(
                                    progress = { (done.toFloat() / total.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("تم تحميل ${done / 1024 / 1024} من ${total / 1024 / 1024} ميجا…")
                            }
                            state.benchmarkText?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            Text(
                                "Audar تجريبي في v1: بعد تحميل الموديل لازم مكتبة llama.cpp المبنية للأندرويد. التفاصيل في README.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            Hairline()
            }
            if (state.statusError != null) {
                Text(state.statusError ?: "", color = MaterialTheme.colorScheme.error)
            }
            if (state.statusInfo != null) {
                Text(state.statusInfo ?: "", color = MaterialTheme.colorScheme.primary)
            }

            Text("الأصوات — شاكر الافتراضي، وباقي الأصوات حسب موضوع الكتاب", style = MaterialTheme.typography.titleMedium)
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (voice in VOICE_PROFILES) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(voice.arabicName, style = MaterialTheme.typography.titleSmall)
                                Text(voice.description, style = MaterialTheme.typography.bodySmall)
                            }
                            RawiChip(
                                selected = state.voiceProfileId == voice.id,
                                onClick = {
                                    actions.onSetVoice(voice)
                                },
                                label = { Text(if (state.voiceProfileId == voice.id) "مختار" else "اختيار") }
                            )
                        }
                    }
                    Text(
                        "شاكر وسلمة أصوات عصبية من Microsoft. باقي الأصوات تعديلات نبرة وسرعة عليها أو على الأصوات الأوفلاين، ومش بتقلّد أي شخص حقيقي. أصوات الأطفال معدّلة النبرة، مش تسجيلات لأطفال.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Hairline()

            Text("القراءة الافتراضية", style = MaterialTheme.typography.titleMedium)
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("السرعة الافتراضية: ${state.rate}x")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (speed in READING_SPEEDS) {
                            RawiChip(
                                selected = state.rate == speed,
                                onClick = { actions.onSetRate(speed) },
                                label = { Text("${speed}x") }
                            )
                        }
                    }
                }
            }
            Hairline()

            Text("المظهر", style = MaterialTheme.typography.titleMedium)
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("المظهر الداكن")
                    Switch(
                        checked = state.darkTheme,
                        onCheckedChange = { actions.onSetDarkTheme(it) }
                    )
                }
            }
            Hairline()

            Text("التشكيل والنطق", style = MaterialTheme.typography.titleMedium)
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 10.dp)) {
                    Text(state.diacritizerName, style = MaterialTheme.typography.titleSmall)
                    Text(state.diacritizerDetail, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "اللهجة بتتكشف تلقائياً لكل فقرة: فصحى أو مصري أو إنجليزي، وكل واحدة بتتقرأ بصوت ونطق مناسب. الوقفات (، . ! ؟) بتتظبط قبل التوليد الصوتي.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Hairline()

            Text("عن راوي", style = MaterialTheme.typography.titleMedium)
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 10.dp)) {
                    Text(
                        "مجاني — من غير حساب ومن غير اشتراك. الصوت الافتراضي شاكر (مصري طبيعي) بيشتغل أونلاين: " +
                            "نص الجملة والجملتين اللي بعدها بيتبعتوا لـ Microsoft لتوليد الصوت، والصوت بيتخزن على جهازك للقراءة الأوفلاين بعد كده.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "كتبك وملفاتك نفسها على جهازك. لو عايز قراءة أوفلاين بالكامل من غير أي اتصال، " +
                            "اختار Piper أو صوت النظام من فوق — بس خليك عارف إن صوت النظام مسطح.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Hairline()

            Text("مكتبات مفتوحة المصدر", style = MaterialTheme.typography.titleMedium)
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "راوي مبني على مكتبات مفتوحة المصدر، وشكراً لأصحابها:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    for (line in OSS_NOTICES) {
                        Text(line, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Hairline()
        }
    }
}

/** Open-source components shipped in the app, with their licences. */
private val OSS_NOTICES: List<String> = listOf(
    "Kotlin وKotlinx Coroutines — Apache License 2.0",
    "AndroidX (Compose, Room, DataStore, Navigation, Media, Lifecycle) — Apache License 2.0",
    "OkHttp — Apache License 2.0",
    "Jsoup — MIT License",
    "PDFBox-Android — Apache License 2.0",
    "Apache Commons Compress — Apache License 2.0",
    "sherpa-onnx وPiper — Apache License 2.0",
    "espeak-ng (داخل حزمة صوت Piper) — GNU GPL 3.0",
    "Audar-TTS — AudarAI Open License v1.0",
    "llama.cpp — MIT License"
)

