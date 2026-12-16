# راوي — Rawi

تطبيق أندرويد مجاني يقرأ لك أي كتاب أو مقال أو ملف عندك بصوت إنساني
معبّر — من غير مكتبة، من غير حساب. نموذج الدخل بقرار أحمد
2026-12-15: اشتراك Pro شهري/سنوي، وفري بحد يومي سخي وإعلانات خارج
القراءة فقط (التفاصيل في `docs/INCOME-MODEL.md`، لسه غير منفذ).
**الصوت الافتراضي: شاكر** (مصري طبيعي، `ar-EG-ShakirNeural`) — بيولّد كل
جملة أونلاين وبيخزن صوتها على جهازك، فاللي اتقرى يشتغل أوفلاين بعد كده.
ملفاتك وكتبك على جهازك؛ نص الجملة اللي بتتقرأ والجملتين اللي بعدها
(prefetch) بيتبعتوا لـ Microsoft لتوليد الصوت (مكتوب صراحة في الإعدادات)،
وفيه أصوات أوفلاين بالكامل لو اخترتها. الكاش حد أقصى 512 ميجا والأقدم
بيتمسح تلقائياً، وحذف كتاب بيمسح صوت جُمله المتخزن معاه.

> **الحالة: سورس كامل، من غير APK مبني هنا** (عطل Gradle daemon في بيئة
> البناء دي — شوف `build-logs/BUILD_REPORT.md`). اتبنى محلياً بالكامل،
> ومفيش أي كود اترفع على GitHub أو أي ريبو.

---

## الفكرة في سطر

إنت اللي بتحط الملف بتاعك (PDF / EPUB / TXT / Markdown / Word)، والتطبيق
يقراهولك بصوت يفهم الموقف: رومانسي بشجن، رعب بهمس، حماسي بحماس. عربي
فصحى ومصري وإنجليزي حسب لغة المكتوب — كل فقرة بتتكشف لوحدها.

## المتطلبات اللي اتنفذت

| # | المتطلب | الحالة |
|---|---------|--------|
| 1 | سرعات 0.5x و 0.75x و 1x و 1.25x و 1.5x و 2x، تتغير **أثناء القراءة من غير ما تعيد من الأول** | ✅ سلايدر/أزرار في شاشة القراءة؛ تغيير السرعة بيعيد نطق **الجملة الحالية بس** من آخر حرف وصلت له |
| 2 | 6 أصوات مميزة قبل وأثناء القراءة: راجل كبير، صوت هادي، راجل، شاب، طفل ولد، طفلة بنت | ✅ `VOICE_PROFILES` في `data/model/Models.kt` — كل صوت ليه pitch/rate مختلف، وأصوات Audar الاصطناعية الجاهزة + Piper. **ممنوع تقليد صوت شخص حقيقي** — أصوات Audar الستة اصطناعية (interpolated) ومش شبه أي إنسان، وأصوات الأطفال معدّلة النبرة مش تسجيلات لأطفال |
| 3 | عرض النص مع القراءة: الجملة الحالية متظللة بلون marker أصفر شفاف، واللي اتقرأ يفضل متعلم بلون أفتح، وauto-scroll | ✅ شاشة القراءة `ReaderScreen.kt` — الجملة الحالية أصفر شفاف، المقروء رمادي فاتح، والتمرير تلقائي، والضغط على أي جملة بينقل القراءة ليها |
| 4 | تمييز فصحى vs مصري vs إنجليزي لكل فقرة + وقفات صح + نطق صحيح بالتشكيل الصحيح | ✅ كشف تلقائي في `TextCleaner.detectDialect` (كلمات مصرية زي مش/ده/عشان/دلوقتي + بادئات بيـ/هـ/حـ)، وlocale مصري `ar-EG` لما يكون متاح. الوقفات بتتظبط في `normalizePauses` قبل التوليد. التشكيل: Audar **مش محتاج تشكيل أصلاً** (موثق من README بتاعه)، وPiper يُفضّل التشكيل، وSILMA/Nabra بيحتاجوه — واجهة `Diacritizer` جاهزة وNoOp في v1 مع شرح صريح في الإعدادات |
| 5 | الصوت مش robotic/مسطح أبداً من ورا المستخدم | ✅ **شاكر هو الافتراضي**. أوفلاين + جملة مش متخزنة = رسالة صريحة «صوت شاكر محتاج نت» والقراءة تقف — **مفيش تبديل صامت لصوت النظام المسطح أبداً**. التبديل قرار المستخدم في الإعدادات بس |
| 6 | مجاني: مفيش اشتراك ولا trial بيتحول لفلوس | ⚠️ شاكر بييجي من خدمة Microsoft Edge Read Aloud المجانية — دي **مش API عامة مرخصة**، ممكن تتغير أو ترفض العملاء. قبل إعلانات/نشر تجاري على Play لازم مسار مرخص (Azure Speech بمفتاح، أو أصواتنا الأوفلاين). Piper/Audar مفتوحة المصدر ومجانية |
| 7 | استيراد: PDF وEPUB وTXT وMarkdown وDOCX عن طريق SAF + Share intent + لصق لينك (Jsoup) | ✅ `FileImporter` + `ArticleExtractor` + intent-filters في الـ Manifest |
| 8 | استخراج نص نظيف + تقسيم جمل + تطبيع أرقام وتواريخ عربي | ✅ `TextCleaner` — حذف ترويسات/تذييلات مكررة وأرقام صفحات، وتحويل ٢٠٢٦ ← 2026 |
| 9 | مشغّل كامل: سرعة، مؤقت نوم، تظليل، استئناف دقيق من نفس الجملة والحرف (Room)، خلفية مع شاشة مقفولة + MediaSession + بلوتوث | ✅ `PlaybackController` + `ReaderService` (foreground + MediaSession + audio focus) |
| 10 | مكتبة محلية بس + واجهة عربي RTL + Material 3 + دارك/فاتح | ✅ Room + DataStore، لا حساب ولا تتبع، والحذف بيمسح كل بيانات الكتاب |
| 11 | معالجة أخطاء حقيقية برسائل واضحة، مش كراش ومش تبديل صامت | ✅ `ImportError` برسائل عربي + كارت خطأ في شاشة القراءة فيه «حاول تاني» و«إعدادات الصوت»، وكارت الأوفلاين فيه كمان «اقرأ بصوت الهاتف» بضغطة صريحة من المستخدم (مش تبديل تلقائي، ومش بيغيّر المحرك المفضّل المحفوظ). أي محرك يفشل = رسالة ووقوف، مش قراءة بصوت تاني من وراك |

## الأصوات

| الصوت | شاكر/Edge (الافتراضي) | Audar (اصطناعي) | Piper | النبرة |
|---|---|---|---|---|---|
| **شاكر (الافتراضي)** | ar-EG-ShakirNeural | demo_male_3 | ar_JO-kareem-medium | pitch 1.0 |
| راجل كبير | شاكر معدّل | demo_male_1 (warm, confident) | ar_JO-kareem-medium | pitch 0.75 |
| صوت هادي | شاكر معدّل | demo_male_2 (soft, intimate) | ar_JO-kareem-medium | pitch 0.95 |
| راجل | شاكر معدّل | demo_male_3 (bright, curious) | ar_JO-kareem-medium | pitch 0.9 |
| سلمة (ست بالغة) | ar-EG-SalmaNeural | demo_female_2 | — | pitch 1.0 |
| شاب | شاكر معدّل | demo_male_3 (معدّل) | ar_JO-SA_miro_V2-high | pitch 1.15 |
| طفل ولد | شاكر معدّل النبرة | demo_male_2 (معدّل) | — | pitch 1.5 |
| طفلة بنت | ar-EG-SalmaNeural معدّلة | demo_female_1 (vibrant, joyful) | — | pitch 1.6 |

أصوات Audar الستة من `voices/registry.json` الرسمي (تم التحقق منها
2026-12-02): `demo_male_1/2/3` و `demo_female_1/2/3`.

## معمارية المحركات (طبقات الصوت)

```
PlaybackController ──► VoiceManager (شاكر الافتراضي — مفيش تبديل صامت أبداً)
  ├── ShakirEngine   — شاكر ar-EG-ShakirNeural عبر Edge Read Aloud (أونلاين + كاش على الجهاز) ← الافتراضي
  ├── AudarEngine    — Audar-TTS-V1-Flash GGUF عبر llama.cpp (تجريبي)
  ├── PiperEngine    — Piper عربي عبر sherpa-onnx 2.0.3 (أوفلاين، AAR في app/libs)
  └── SystemTtsEngine— Android TextToSpeech (أوفلاين، مسطح — باختيار المستخدم بس)
```

- **شاكر (الافتراضي):** كل جملة بتتولد أونلاين (WebSocket + SSML، حدود
  كلمات للماركر) وبتتخزن MP3 على الجهاز (`filesDir/shakir-cache/`)،
  والجملتين اللي جايين بيتجهزوا مسبقاً أثناء القراءة. أوفلاين: المتخزن
  يشتغل، وغير المتخزن يقول «محتاج نت» ويقف — عمره ما يبدّل لصوت مسطح.
  **لسه محتاج إثبات على موبايل حقيقي بنت حقيقي** إن خدمة Microsoft
  بتقبل العميل ده (توكن Sec-MS-GEC بصيغة v1) — من بيئة البناء دي
  الـ WebSocket ما عدّاش من البروكسي، فمفيش ادعاء إنه اتسمع أو اشتغل.
- **Audar: الواجهة جاهزة، التشغيل لسه مش مدمج.** اللي ناقص خطوتين،
  وموثقين تحت. التطبيق بيقول كده صراحة في الإعدادات وبيقف برسالة
  واضحة — مفيش أي ادعاء كاذب ومفيش قراءة بصوت تاني من وراك.
- **Piper:** حمّل الصوت مرة واحدة من الإعدادات (~64 ميجا، Wi-Fi مستحسن).
  الموديلات من `huggingface.co/4-alokk/piper-voices`.
- **صوت النظام:** أوفلاين ومسطح، موجود للي يختاره بنفسه. لو مفيش صوت
  عربي مثبّت، التطبيق بيقولك تنزّله من إعدادات النطق بدل ما يسكت.

## حالة Audar — إيه اللي ناقص عشان يشتغل؟

1. **تحميل الموديل:** من الإعدادات ← Audar ← «تحميل موديل Audar Q4»
   (أقل من 0.5 جيجا، تحميل قابل للاستئناف لو انقطع).
2. **بناء `libllama.so` للأندرويد** من llama.cpp بالـ NDK:
   ```bash
   # من llama.cpp
   cmake -B build-android -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake \
     -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26
   cmake --build build-android --config Release
   # حط libllama.so الناتج في app/src/main/jniLibs/arm64-v8a/
   ```
   `LlamaCppBridge.isNativeLibAvailable()` بيفحص وجودها بأمان من غير كراش.
3. **المراجع الصوتية:** كل صوت اصطناعي محتاج ملف المرجع + نصه
   (zero-shot conditioning). الملفات من `voices/registry.json`
   (`.../samples/demo_male_1_source.wav` إلخ)، والنصوص من الـ Voice Gallery
   على صفحة الموديل في Hugging Face. الكود بيحمّل الملفات تلقائياً
   (`AudarEngine.downloadVoiceReference`)، والنصوص بتتملا في `AudarEngine`.

## البناء محلياً (من غير GitHub)

```bash
# 1. المتطلبات: JDK 17 + Android SDK (platform 34 + build-tools 34.0.0)
#    لو معندكش SDK: ثبّت command-line tools وشغّل
#    sdkmanager "platform-tools" "platforms;android-34" "build-tools;34.0.0"
#    أو استخدم سكربت tools/install-sdk-curl2.sh اللي بيحمّل بالـ curl.

# 2. عرّف مكان الـ SDK
cp local.properties.example local.properties   # وعدّل sdk.dir لمكان الـ SDK عندك

# 3. ابنِ الـ APK
./gradlew assembleDebug

# 4. الـ APK هنا:
#    app/build/outputs/apk/debug/app-debug.apk
#    ثبّته بـ: adb install app/build/outputs/apk/debug/app-debug.apk
```

> ملحوظة: المشروع ده اتبنى في بيئة مفيهاش JDK ولا SDK أصلاً، فالـ
> `tools/` فيها سكربتات التثبيت اللي استُخدمت (`install-toolchain.sh`،
> `install-sdk-curl2.sh`) وسجلات البناء في `build-logs/`. شوف
> `build-logs/BUILD_REPORT.md` لآخر حالة بناء.

## الاختبارات

```bash
./gradlew testDebugUnitTest
```

الاختبارات في `app/src/test/.../TextCleanerTest.kt` و`ShakirTest.kt`
(35 اختباراً، ناجحة على JVM بـ kotlinc — سجلها
`build-logs/jvm-test-shakir.log`) على **نصوص حقيقية** وقرارات شاكر:
الافتراضي شاكر، الأوفلاين يقول «محتاج نت»، مفيش fallback مسطح،
SSML/هروب XML، مفاتيح الكاش، حدود الكلمات والماركر:

- **فصحى:** «في صباحٍ هادئ، خرج الكاتبُ من بيته ومشى في شوارع المدينة
  القديمة. كان الهواءُ باردًا…» → 3 جمل، فصحى.
- **مصري:** «أنا صحيت بدري النهاردة، ونزلت أتمشى في الشارع. الجو كان
  حلو أوي، والشمس طالعة. قابلت صاحبي محمد، قالّي: تعالى نشرب قهوة!
  قلت له: ماشي، بس بسرعة عشان عندي شغل.» → 4 جمل، مصري.
- **إنجليزي:** «On a quiet morning, the writer left his house and walked
  through the old city streets…» → 3 جمل، إنجليزي.
- نص مختلط (فصحى + مصري + إنجليزي) → كل فقرة بتتكشف لوحدها.
- الوقفات: `أهلا ، بكم . كيف حالك ؟` ← `أهلا، بكم. كيف حالك؟`
- الأرقام: `سنة ٢٠٢٦` ← `سنة 2026`.
- السرعات: `[0.5, 0.75, 1, 1.25, 1.5, 2]` بالظبط.
- الأصوات: شاكر الافتراضي + 6 فئات، IDs مميزة، وكل `audarVoiceId` من الـ registry الرسمي.

**اللي لسه محتاج موبايل حقيقي:** سماع شاكر فعلياً من التطبيق (قبول
خدمة Microsoft للعميل + جودة النطق بالأذن)، زمن أول صوت، البطارية
والسخونة بعد 30 دقيقة، مزامنة الماركر، الاستئناف بعد قتل التطبيق،
ولقطات شاشة حقيقية. مفيش جهاز/محاكي في بيئة البناء دي.

## الخصوصية

- مفيش حساب ومفيش تتبع من التطبيق (الاشتراك المخطط في
  `docs/INCOME-MODEL.md` لسه غير منفذ).
- **شاكر الافتراضي أونلاين:** نص الجملة اللي بتتقرأ والجملتين اللي بعدها
  (prefetch عشان مفيش تقطيع) بيتبعتوا لـ Microsoft (Edge Read Aloud)
  لتوليد الصوت، والصوت بيتخزن على جهازك بحد أقصى 512 ميجا (الأقدم
  بيتمسح تلقائياً). ده مكتوب في الإعدادات وفي شاشة القراءة، مش مدفون.
- كتبك وملفاتك نفسها على جهازك. Piper وصوت النظام أوفلاين بالكامل:
  ولا حرف بيطلع بره الجهاز معاهم.
- حذف كتاب بيمسح صفه + نصه + تقدّم قراءته + صوت جُمله المتخزن في كاش
  شاكر (كل تركيبات صوت/مزاج/سرعة). `allowBackup=false` فلا نصوص الكتب
  ولا الكاش بيطلعوا نسخ احتياطي سحابي — ومفيش استعادة تلقائية عند
  تغيير الموبايل.

## التراخيص

- **شاكر/Edge Read Aloud: خدمة Microsoft غير العامة** — مش API مرخصة
  للاستخدام التجاري/الإعلانات. مناسبة كافتراضي للتجربة الشخصية،
  وقبل إعلانات أو نشر Play تجاري لازم بديل مرخص (Azure Speech أو
  أصوات أوفلاين خاصة بينا). الكود نفسه (OkHttp) Apache 2.0.
- Audar-TTS-V1-Flash: AudarAI Open License v1.0 (تجاري مسموح).
- Piper + sherpa-onnx: Apache 2.0 (الـ AAR في `app/libs/sherpa-onnx-2.0.3.aar`).
- SILMA / Nabra / VoiceTut (محركات مستقبلية): Apache 2.0.
- llama.cpp: MIT.
- التطبيق نفسه: كود أحمد، يُستخدم حسب ما يقرر.

## هيكل المشروع

```
rawi-app/
├── README.md                  ← الملف ده
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── local.properties.example   ← انسخه لـ local.properties وعدّل sdk.dir
├── app/
│   ├── build.gradle.kts
│   ├── libs/sherpa-onnx-2.0.3.aar
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/rawi/reader/
│       │   ├── MainActivity.kt            (Nav + Share intent)
│       │   ├── RawiApplication.kt / di/AppContainer.kt
│       │   ├── data/ (Room + DataStore + BookRepository + models)
│       │   ├── importer/ (FileImporter PDF/EPUB/DOCX/TXT + ArticleExtractor + TextCleaner)
│       │   ├── tts/ (TtsEngine + System/Piper/Audar + VoiceManager + MoodMapper + Diacritizer)
│       │   ├── playback/ (PlaybackController + ReaderService)
│       │   └── ui/ (theme + Library/Reader/Settings screens)
│       └── res/ (strings عربي + أيقونة)
├── app/src/test/.../TextCleanerTest.kt + ShakirTest.kt
├── tools/ (سكربتات تثبيت JDK/SDK/Gradle + الـ SDK نفسه لو اتثبّت هنا)
└── build-logs/ (سجلات البناء + BUILD_REPORT.md)
```
