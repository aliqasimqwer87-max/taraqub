# تقرير التدقيق الهندسي الشامل والمستقل لتطبيق «ترقب»

- **نوع المهمة:** فحص وتحليل فقط (`READ-ONLY AUDIT`) — لم يُعدَّل أي ملف من ملفات المشروع، ولم يُحذف أو يُضَف أي كود أو إعداد.
- **تاريخ الفحص:** 2026-12-24
- **نطاق التحقق:** فحص الكود الفعلي داخل المستودع، ملفات الإعدادات والقواعد، تشغيل اختبارات الوحدة/Robolectric دون تعديل الكود، والتحقق من بناء `Debug`.
- **حماية الأسرار:** لم تُعرض أي مفاتيح أو رموز أو كلمات مرور فعلية في هذا التقرير؛ ذُكرت مواضعها وآليات التعامل معها فقط.

---

## الملخص التنفيذي السريع

تطبيق **«ترقب»** مشروع أندرويد حديث (Kotlin + Jetpack Compose + Material 3 + Firebase Firestore/Auth) يتميّز بهوية تصميمية متماسكة، وطبقة نطاق (`domain`) نقية وقابلة للاختبار، وأساس أمني جيد في الصلاحيات والتشفير وعزل المستخدمين.

في المقابل، كشف التدقيق الفعلي عن **عدد من المشكلات الهندسية الحقيقية** التي لم تكن ظاهرة سطحياً، أبرزها:
- **مخاطرة عالية (High) — تسابق خيوط في `LiveMatchEngine`:** محرك المطابقة غير آمن للتزامن لكنه يُستدعى من الخيط الرئيسي ومن `Dispatchers.Default` معاً.
- **مخاطرة عالية (High) — تسريب مفتاح API الاختياري عبر رابط الاستعلام (`?apiKey=`) لجميع الخوادم:** بما فيها الخوادم المدمجة العامة رغم أن ترويسات HTTP تستثنيها.
- **مخاطر متوسطة مؤثرة وظيفياً:** مفتاح الإعداد **`autoAdvanceQueue` غير مفعّل فعلياً**، دالة **«استئناف السؤال» (`startOrResumeRound`) تمسح الفائزين** بعد الإيقاف المؤقت، **عدم تزامن `matchEngine` عند حذف أو تحريك السؤال النشط**، **ابتلاع حالات `UiState.Loading`/`Error`** وتحويلها إلى قوائم فارغة صامتة، و**عدم حذف حساب Firebase Auth** عند «حذف جميع بياناتي نهائياً».
- **نتائج التحقق الفعلي:** نجحت جميع اختبارات JVM/Robolectric الـ **20/20** (`0` فشل، `0` تخطي)، ونجح بناء `compile_applet` (حجم `app-debug.apk`: **27.7 MB**). في المقابل، **لم يُشغَّل** `firestore.test.js` ولا `ExampleInstrumentedTest` ولا بناء `release` ولا اتصال فعلي ببث تيك توك حي.

---

## 1. معلومات المشروع

| البند | القيمة الفعلية المتحقّق منها | المصدر |
|---|---|---|
| اسم التطبيق (`app_name`) | `ترقب` | `app/src/main/res/values/strings.xml:2` |
| اسم المشروع (`rootProject.name`) | `Taraqqub` | `settings.gradle.kts:25` |
| `namespace` | `com.example` | `app/build.gradle.kts:12` |
| `applicationId` | `com.aistudio.taraqqub.rkaqzv` | `app/build.gradle.kts:16` |
| الإصدار | `versionCode = 1` / `versionName = "1.0"` | `app/build.gradle.kts:19-20` |
| `minSdk` / `compileSdk` / `targetSdk` | `24` / `37` (minor `0`) / `37` | `app/build.gradle.kts:13,17-18` |
| لغة البرمجة وتوافق Java | Kotlin **`2.4.21`** / `JavaVersion.VERSION_11` | `gradle/libs.versions.toml:11`، `app/build.gradle.kts:59-60` |
| Gradle Wrapper | **`9.3.1`** (`gradle-9.3.1-bin.zip`) | `gradle/wrapper/gradle-wrapper.properties` |
| Android Gradle Plugin (AGP) | **`9.1.1`** | `gradle/libs.versions.toml:2` |
| KSP Plugin | **`2.3.14`** (معلَن في `plugins` بدون معالجات مفعّلة حالياً) | `gradle/libs.versions.toml:13`، `app/build.gradle.kts:6,138-139` |
| Secrets Gradle Plugin | **`2.0.1`** | `gradle/libs.versions.toml:39` |
| Google Services Plugin | **`4.5.0`** | `gradle/libs.versions.toml:40` |
| JDK المحلي (البيئة الفعلية) | **OpenJDK `21.0.13.1`** (Temurin LTS) | `java -version` |
| JDK في مسار CI | **Temurin `17`** (مختلف عن JDK المحلي) | `.github/workflows/android-debug.yml:17-20` |
| Git / الفرع / آخر commit | **تعذّر التحقق** — المجلد ليس مستودع Git (`fatal: not a git repository`) | `git status -sb` / `git log` |

### المكتبات الفعلية المفعّلة وإصداراتها (`app/build.gradle.kts` + `gradle/libs.versions.toml`)
- **Compose BOM:** `2026.06.01` (`ui`, `ui-graphics`, `ui-tooling-preview`, `material3`, `material-icons-core`, `material-icons-extended`)
- **AndroidX Core/Activity/Lifecycle:** `core-ktx:1.18.0`, `activity-compose:1.10.1`, `lifecycle-runtime-ktx:2.8.7`, `lifecycle-runtime-compose:2.8.7`, `lifecycle-viewmodel-compose:2.8.7`
- **تنقّل وتخزين (مفعّلة لكن غير مستخدمة فعلياً):** `navigation-compose:2.8.9`, `datastore-preferences:1.1.7`
- **Coroutines:** `kotlinx-coroutines-android:1.10.2`, `kotlinx-coroutines-core:1.10.2`
- **الشبكة والصور:** `okhttp:4.10.0`, `coil-compose:2.7.0`
- **Firebase BOM:** `35.1.0` (`firebase-firestore`, `firebase-auth`؛ بينما `firebase-ai`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug` معلّقة)
- **المصادقة:** `androidx.credentials:1.5.0`, `androidx.credentials:credentials-play-services-auth:1.5.0`, `googleid:1.1.1`
- **الاختبارات:** `junit:4.13.2`, `robolectric:4.16.1`, `kotlinx-coroutines-test:1.10.2`, `androidx.test:core:1.6.1`, `androidx.test:runner:1.6.2`, `androidx.test.ext:junit:1.3.0`, `espresso-core:3.7.0`, `ui-test-junit4`

### بنية المشروع والوحدات
- **وحدة Gradle واحدة فقط:** `:app` (`settings.gradle.kts:27`).
- **23 ملف Kotlin رئيسياً** بإجمالي **~8,406 سطراً** تحت `app/src/main/java/com/example/`:
  - `MainActivity.kt` (530)
  - `auth/GoogleAuthHelper.kt` (173)
  - `data/firestore/`: `TaraqqubRepository.kt` (492)، `FirestoreErrorHandler.kt` (51)
  - `data/live/TikTokLiveGateway.kt` (637)
  - `data/model/TaraqqubModels.kt` (159)
  - `data/security/SecurePrefs.kt` (152)
  - `domain/`: `ArabicNormalizer.kt` (179)، `BulkQueueParser.kt` (28)، `LiveMatchEngine.kt` (145)، `RoundAnalytics.kt` (118)
  - `ui/state/LiveSessionViewModel.kt` (763)
  - `ui/components/`: `TaraqqubComponents.kt` (1,140)، `WinnerDisplayModes.kt` (596)، `TaraqqubSplashOverlay.kt` (227)
  - `ui/screens/`: `HistoryAndSettingsScreen.kt` (989)، `LiveBoardScreen.kt` (759)، `QueueScreen.kt` (617)، `AuthScreen.kt` (357)
  - `ui/theme/`: `Type.kt` (106)، `TaraqqubShapes.kt` (99)، `Theme.kt` (52)، `Color.kt` (37)
- **ملفات الاختبار:** 6 ملفات تحت `app/src/test/java/com/example/`، وملف واحد تحت `app/src/androidTest/java/com/example/`، و`firestore.test.js` في الجذر.
- **ملفات الموارد والتهيئة:** `res/font/` (~1.4 MB لـ 5 ملفات خطوط نشطة كلها في `Type.kt`)، `res/drawable/` (~608 KB)، `res/xml/{network_security_config,backup_rules,data_extraction_rules}.xml`، `app/google-services.json` (موجود)، `firebase.json`، `firestore.rules`، `firebase-blueprint.json`، `.env.example`، `metadata.json`.
- **ملفات غير موجودة في المستودع:** `.env`، `my-upload-key.jks` (بينما `debug.keystore` و`debug.keystore.base64` موجودان في الجذر).

---

## 2. المعمارية وجودة الكود

### الخريطة المعمارية وتدفق البيانات الفعلي
```text
[AuthScreen] ──► GoogleAuthHelper (CredentialManager) ──► Firebase.auth
                                                              │
                                                        authStateListener
                                                              ▼
[MainActivity / TaraqqubAppRoot] ──► key(uid) ──► LiveSessionViewModel (God ViewModel)
   │                                                 │       │        │
   ├─ TaraqqubDestination (4 tabs, state switch)     │       │        ├─► SecurePrefs (Android Keystore AES-GCM)
   ├─ BoxWithConstraints (>=600dp Rail / Pill)       │       │        └─► LiveMatchEngine (in-memory matcher)
   ├─ FLAG_SECURE & FLAG_KEEP_SCREEN_ON              │       │
   │                                                 │       └─► TikTokLiveGateway (interface)
   ▼                                                 │             └─ DefaultTikTokLiveGateway
[LiveBoardScreen | QueueScreen |                     │                ├─ TikTokRelayPool (built-in + custom wss://)
 HistoryScreen | SettingsScreen]                     │                ├─ OkHttp WebSocket Race + ReconnectBackoff
   ▲                                                 │                ├─ TikTokLiveCommentParser
   └─ StateFlow.collectAsStateWithLifecycle() ◄──────┴─► TaraqqubRepository ──► FirebaseFirestore (named DB)
```

### مسؤولية كل طبقة وملاحظات الاعتماديات
- **`domain/` (نقية وممتازة معمارياً):** لا تستورد Compose أو Firebase أو Android UI. تحوي التطبيع والتحقق، تحليل الإدخال الجماعي، محرك المطابقة، وتجميع التحليلات.
- **`data/`:** معزولة بشكل جيد؛ `TikTokLiveGateway` عُرّفت كواجهة `interface` ما يسهّل الاستبدال في الاختبارات. `TaraqqubRepository` يقبل `FirebaseFirestore` في البنّاء الأساسي (مناسب للاختبار).
- **`ui/state/LiveSessionViewModel.kt`:** يعمل كـ **مدير حالة مركزي وحيد (God ViewModel)** يجمع اتصال البث، المطابقة، الطابور، السجل، الإعدادات، مفتاح API، شعار البث، وضع العرض، تسجيل الخروج، وحذف الحساب.
- **`MainActivity.kt`:** يقوم بـ حقن التبعيات مضمَّناً (`viewModelFactory`)، إدارة التنقّل اليدوي عبر `enum` و`AnimatedContent`، إدارة النوافذ، ووضع الواجهة الرئيسية.

### الملفات الكبيرة وتعدّد المسؤوليات (SOLID / SoC)

| الملف | الأسطر | المسؤوليات المتداخلة |
|---|---:|---|
| `ui/components/TaraqqubComponents.kt` | 1,140 | شارة الحالة + بطاقة إجابة ميتة (~270 سطراً) + منصة الفائزين + صور + بطاقة المطوّر + أزرار لمسية + دوال تنسيق |
| `ui/screens/HistoryAndSettingsScreen.kt` | 989 | شاشتان مستقلتان (`HistoryScreen` مع التحليلات + `SettingsScreen`) في ملف واحد |
| `ui/state/LiveSessionViewModel.kt` | 763 | جميع ميزات التطبيق في `ViewModel` واحد |
| `ui/screens/LiveBoardScreen.kt` | 759 | واجهة + منطق I/O لنسخ الصور (`copyImageUriToInternalStorage` على `Dispatchers.IO`) |
| `data/live/TikTokLiveGateway.kt` | 637 | `ReconnectBackoff` + `TikTokRelayPool` + `TikTokLiveCommentParser` + WebSocket Racing + المحاكي |
| `ui/screens/QueueScreen.kt` | 617 | قائمة + تحرير فردي + استيراد جماعي 40 سؤالاً |
| `ui/components/WinnerDisplayModes.kt` | 596 | محدد الأوضاع + 4 أوضاع عرض + شارات الترتيب والصور |
| `MainActivity.kt` | 530 | الجذر + المصادقة + التنقّل + النوافذ + شريط التنقّل + DI مضمّن |

### الكود الميت والتكرار والاعتماديات غير المستخدمة
- **كود ميت مؤكد (غير مستدعى في أي مكان):**
  - `BroadcastSafeAnswerCard` في `TaraqqubComponents.kt:183` (قرابة 270 سطراً).
  - `toggleRevealAnswer()` في `LiveSessionViewModel.kt:421` و`setPeeking()` في `LiveSessionViewModel.kt:436`.
  - إعداد **`autoAdvanceQueue`** موجود في `UserProfile` و`SettingsScreen` و`firestore.rules` لكن **لا يقرؤه أي منطق تنفيذي** (`HistoryAndSettingsScreen.kt:608-609`).
- **اعتماديات مفعّلة في `app/build.gradle.kts` دون استخدام فعلي:**
  - `androidx-navigation-compose` (`app/build.gradle.kts:105`) — التطبيق يستخدم `enum` + `AnimatedContent`.
  - `androidx-datastore-preferences` (`app/build.gradle.kts:101`) — التطبيق يستخدم `SecurePrefs` (`SharedPreferences`).
- **تسريبات حدود الطبقات (Layer Leaks):**
  1. `UiState<T>` موجود داخل `data/model/TaraqqubModels.kt:155` رغم أنه نوع خاص بطبقة `ui`.
  2. `LiveSessionViewModel.kt:23,757` يعتمد مباشرةً على `FirebaseFirestoreException`.
  3. `TaraqqubRepository.kt:40,42-44` يعتمد على `Firebase.auth` العالمي بدلاً من استقبال `uid` موحّد مثل `LiveSessionViewModel`.
  4. `LiveBoardScreen.kt:748-759` ينفذ عمليات نظام ملفات داخل ملف Compose.
  5. `MainActivity.kt:422` يستدعي `viewModel.loadBridgeApiKey()` (قراءة/فك تشفير Keystore متزامن) داخل `remember {}` أثناء التركيب.
- **ملاحظات إدارة الحالة ودورة الحياة:**
  - `LiveSessionViewModel.onCleared()` (`LiveSessionViewModel.kt:746-750`) يستدعي `liveGateway.disconnect()` لكنه **لا يُغلق `commentChannel`** (يُغلق فقط في `teardownBeforeSignOut()` سطر 743).
  - `DefaultTikTokLiveGateway.reconnectScope` (`TikTokLiveGateway.kt:245`) لا يُلغى نهائياً عند `onCleared()`.

---

## 3. الوظائف والمنطق الداخلي

### جرد الوظائف وحالة اكتمالها

| الوظيفة | الحالة الفعلية | الأدلة والملاحظات |
|---|---|---|
| تسجيل الدخول بـ Google وتقييد `@gmail.com` | **مكتملة (عميل فقط)** | `GoogleAuthHelper.kt:42-154`؛ التحقق من `@gmail.com` يتم في العميل فقط ولا يُفرض في `firestore.rules`. |
| إدارة طابور حتى 40 سؤالاً (إضافة/تعديل/ترتيب/حذف) | **مكتملة مع أخطاء حافة** | `TaraqqubRepository.kt:173-362`؛ تحريك/حذف السؤال النشط لا يزامن `matchEngine`. |
| الاستيراد الجماعي لـ 40 إجابة دفعةً واحدة (`|` للمرادفات) | **مكتملة** | `BulkQueueParser.kt:8-28`، `TaraqqubRepository.kt:213-277` (batch write ذرّي). |
| ربط تيك توك لايف وسباق أسرع خادم | **مكتملة بالكود (غير مُختبرة حياً)** | `TikTokLiveGateway.kt:287-425`؛ تعتمد على خوادم خارجية عامة لم تُختبر فعلياً في هذا التدقيق. |
| إعادة الربط التلقائي المتدرّج | **مكتملة بالكود** | `ReconnectBackoff` (`1s→2s→4s→8s→15s`، `15s` reset، `12s` on `404`). |
| المطابقة العربية الذكية (`O(1)` + حدود الكلمات) | **مكتملة ومُختبرة وحدةً** | `ArabicNormalizer.kt:17-68`، `LiveMatchEngine.kt:70-139`؛ **خطر تسابق خيوط** عند التشغيل الحي. |
| عرض الفائزين بـ 4 أوضاع مرقّمة | **مكتملة** | `WinnerDisplayModes.kt`؛ تحفظ في `SecurePrefs`. |
| حفظ السؤال المنتهي وحذف السجل بعد 30 دقيقة | **مكتملة (جزئية الحفظ)** | يحفظ **أول 10 فائزين فقط** من أصل 200 محتملين (`TaraqqubRepository.kt:377`)، ويمسح نص الإجابة والتعليق (`"—"`, `""`). |
| تحليلات «أكثر 5 إجابةً» و«أسرع 5» | **مكتملة** | `RoundAnalytics.kt:30-118`؛ تُحسب من أول 10 فائزين لكل سؤال خلال آخر 30 دقيقة (حد أقصى 50 سؤالاً). |
| تخصيص شعار البث واسم المبدع | **مكتملة مع هدر مساحة** | `LiveBoardScreen.kt:748-759`؛ بدون ضغط/تصغير وبدون حذف الملفات المؤقتة الملغاة. |
| أوضاع المحاكاة (هادئ / زخم) | **مكتملة** | معزولة في تبويب الإعدادات؛ تحاكي ~45 تعليق/ثانية في وضع الزخم. |
| إعداد «الانتقال التلقائي» (`autoAdvanceQueue`) | **غير عامل (مضلل)** | `HistoryAndSettingsScreen.kt:605-610` يحدّث الحقل في Firestore لكن لا يوجد أي كود يقرأه لتفعيل سلوك تلقائي! |
| حذف الحساب والبيانات | **جزئية** | `TaraqqubRepository.kt:459-480` يحذف مستندات Firestore فقط ولا يحذف مستخدم Firebase Auth (`currentUser?.delete()`). |

### الحالات الاستثنائية والتعارضات المكتشفة
1. **تسابق خيوط في `LiveMatchEngine`:** يُعدَّل `winners`/`seenUsers`/`exactTargetMap`/`activeNormalizedTargets` من **الخيط الرئيسي** (`startOrResumeRound`, `resetCurrentRound`, `completeRoundAndAdvance`, `selectQueueIndex`, `updateQueueAnswer`, `teardownBeforeSignOut`) بينما تُقرأ وتُعدَّل من **`Dispatchers.Default`** في `startCommentConsumer()` (`LiveSessionViewModel.kt:227-286`). لا يوجد قفل (`Mutex`/single-thread confinement).
2. **زر «بدء/استئناف» يمسح الفائزين بعد الإيقاف المؤقت:** `pauseRound()` (`LiveSessionViewModel.kt:400-402`) يوقف `roundRunning` فقط، لكن استدعاء `startOrResumeRound()` (`LiveSessionViewModel.kt:378-398`) يستدعي `matchEngine.startRound(...)` ويصفّر `winners = emptyList()` و`processedCommentsCount = 0`!
3. **عدم تزامن `activeQueueIndex` مع `matchEngine`:**
   - عند حذف سؤال قبل أو مكان السؤال النشط (`deleteQueueItem`, سطر 637)، `observeQueueClamp()` (أسطر 202-218) يضبط `activeQueueIndex` فقط إذا تجاوز `list.size - 1`، فيبقى المؤشر يشير لسؤال آخر بينما `matchEngine` يطابق إجابات السؤال المحذوف.
   - نفس الأمر عند `moveQueueItem()` (أسطر 621-635).
4. **تناقض معامل `revealedAnswer`:** `completeRoundAndAdvance()` (`LiveSessionViewModel.kt:462`) يمرّر `completedItem.answers.joinToString(" / ")` إلى `saveCompletedRound(...)`، لكن المستودع (`TaraqqubRepository.kt:388`) يتجاهل المعامل ويكتب `"—"` لحماية الخصوصية (سلوك خصوصية صحيح، عقد برمجي مضلّل).
5. **الإغلاق وإعادة الفتح وتبديل الحساب:**
   - `currentDest` و`showSplash` و`pendingTiktokHandle` محفوظة بـ `rememberSaveable`.
   - `key(uid)` في `MainActivity.kt:215-217` يعزل `LiveSessionViewModel` لكل حساب عند التبديل.
   - **لكن** الإجابات قيد البث والفائزون الحاليون في السؤال المفتوح يُحفظون في الذاكرة فقط؛ إغلاق التطبيق أو قتله من النظام يفقد الفائزين الذين لم يُحفَظ سؤالهم بعد.
   - `SecurePrefs` مشتركة باسم ملف واحد (`taraqqub_secure_prefs`) وتُمسح بالكامل عند تسجيل الخروج (`teardownBeforeSignOut()` → `securePrefs.clearAll()`).
6. **بيانات فارغة/مكررة/غير صالحة:**
   - يتم تجاهل الفارغ والمكرر (`distinct()`) وتحديد حد `10` صيغ و`40` سؤالاً.
   - **فجوة:** في `TaraqqubRepository.kt:213-236`، إذا وُجدت عدة عناصر بنفس `orderIndex` في Firestore (بسبب كتابتين متزامنتين من جهازين)، `addBulkQueueItems` في وضع الإضافة لا يمنع حدوث فجوات أو تصادم، و`swapQueueOrder` يستبدل `orderIndex` دون إعادة ترقيم شاملة.
   - في `LiveMatchEngine.kt:97-99`: عندما يبلغ `seenUsers.size` الحد `50,000` تتوقف إضافة أسماء جديدة إلى `seenUsers`؛ لكن `winners` مسقوف عند `200`، فلا يحدث فوز مكرر إذا امتلأت `winners` أصلاً، وإذا لم تمتلئ مع وصول 50,000 متسابق مختلف (حالة نادرة جداً) فقد يكرر مستخدم فوزه.

---

## 4. الأنظمة الخلفية والاتصالات

### Firebase / Firestore / Authentication
- **الإعدادات:**
  - `project_id`: `gen-lang-client-0732975117` (project number `443258284942`).
  - `package_name` في `app/google-services.json` متطابق مع `applicationId`: `com.aistudio.taraqqub.rkaqzv`.
  - قاعدة بيانات Firestore مُسمّاة: `ai-studio-android-8135115c-a172-4bcd-a9f0-3e92dd21f521` (`firebase.json:4`، `firebase_applet_config.xml:3`).
- **المصادقة:** Google Sign-In عبر `CredentialManager` (`GetGoogleIdOption` للدخول التلقائي و`GetSignInWithGoogleOption` للدخول الصريح). لا يوجد `signInAnonymously()`.

### التدقيق الفعلي لملف `firestore.rules` (175 سطراً)
**نقاط قوية مؤكدة:**
- إغلاق افتراضي شامل (`allow read, write: if false` سطر 7-9).
- منع `list` على `/users` (سطر 95).
- عزل كل مستخدم بـ `isOwner(userId)` + `isValidId(...)` (`^[a-zA-Z0-9_\-]+$`, `1..128`).
- قوائم حقول صارمة (`hasAll` / `hasOnly` / `diff().affectedKeys().hasOnly(...)`).
- `rounds` غير قابلة للتعديل بعد الإنشاء (`allow update: if false` سطر 169).
- التحقق من `createdAt`/`updatedAt <= request.time` و`orderIndex in 0..39` و`totalParticipants in 0..1000000`.

**ثغرات وفجوات فعلية في `firestore.rules`:**
1. **`firestore.rules:72-75`:** يتحقق أن `answers[0]` و`normalizedAnswers[0]` من نوع `string` فقط — **لا يتحقق من أنواع/أحجام العناصر `[1..9]`**.
2. **`firestore.rules:87`:** يتحقق من `topWinners is list && size() <= 10` فقط — **لا يتحقق من بنية العناصر الداخلية** (يمكن لعميل معدل تخزين كائنات كبيرة أو حقول عشوائية حتى حد حجم المستند 1MB).
3. **`firestore.rules:44-50,63`:** قاعدة `wssBridgeUrl` تفحص `^wss://.*$` على **النص بأكمله**؛ وبالتالي فإن `wss://a.example.com,http://evil.com` **يجتاز قاعدة Firestore** (رغم أن العميل يرفضه محلياً).
4. **`firestore.rules:60,116`:** لا يوجد تحقق من `request.auth.token.email` ولا فرض `@gmail.com` على مستوى الخادم؛ ويمكن للمالك تعديل حقل `email` في ملفه الشخصي لأي نص (حتى 120 حرفاً).

### خدمات TikTok Live والـ WebSocket والخوادم الوسيطة
- **الخوادم المدمجة الافتراضية (`TikTokLiveGateway.kt:88-89`):**
  - `wss://ws.eulerstream.com`
  - `wss://api.tik.tools/ws`
  - **اعتماد خارجي غير موثّق بعقد/SLA:** كلا الخادمين خدمتان عامّتان لجهة خارجية خارج تحكم التطبيق، وقد تتغير واجهة JSON أو تُفرض حدود معدّل (`429`) أو تنقطع دون إشعار.
  - **تعذّر التحقق:** لم يتم اختبار الاتصال الفعلي بأي منهما أثناء هذا التدقيق (لا يوجد بث حقيقي متاح للاختبار).
- **آلية السباق والتعارض (`TikTokLiveGateway.kt:336-423`):**
  - يطلق التطبيق اتصالات WebSocket متزامنة لجميع المرشّحين (`customValid.take(5) + DEFAULT_BUILT_IN_RELAYS`).
  - **خلل سباق بسيط:** `candidateSocket` يُضاف إلى `racingSockets` في السطر **423** *بعد* بدء الاتصال في السطر **336**. إذا نجح `onOpen` لخادم سريع جداً قبل اكتمال الحلقة، قد لا يجد الخادم الأبطأ في `racingSockets` لإلغائه فوراً (يُلغى لاحقاً عند أول callback بفحص `raceGeneration`).
- **المهل الزمنية وإعادة المحاولة:**
  - `connectTimeout(12s)`, `readTimeout(0)`, `pingInterval(30s)`, `retryOnConnectionFailure(true)`.
  - عند `(401 || 403)` **ومع وجود مفتاح API**، يتوقف عن إعادة المحاولة ويعرض خطأ. **بدون مفتاح API** يستمر بإعادة المحاولة بالتأخير المتدرج.
  - لا يوجد حد أقصى لعدد محاولات إعادة الاتصال (`attempt` يتصاعد ثم يُثبّت التأخير على `15ث`).
- **العمل دون إنترنت والمزامنة:**
  - يعتمد التطبيق على التخزين المؤقت الافتراضي لـ Firestore SDK (مفعّل افتراضياً على Android دون إعداد صريح).
  - **لا يوجد مراقب اتصال (`ConnectivityManager.NetworkCallback`)** لعرض حالة «لا يوجد إنترنت» قبل محاولة الاتصال أو لتسريع إعادة الربط فور عودة الشبكة.

---

## 5. الأمن والخصوصية

- **المفاتيح والأسرار:** لم يُرصد أي مفتاح hardcoded من أنماط `AIza`, `sk-`, `ghp_` داخل `app/src/main/java`. (`app/google-services.json` يحتوي على معرّفات عميل Firebase القياسية — لم تُعرض أي قيم حساسة).
- **Android Keystore والتشفير (`SecurePrefs.kt:19-140`):** يستخدم `AES/GCM/NoPadding` بمفتاح 256-bit مخزّن داخل `AndroidKeyStore` مع استعادة نظيفة عند إبطال المفتاح. **ملاحظة:** لا يفعّل `setIsStrongBoxBacked` (مقبول للتوافق مع `minSdk 24`) ولا يربط البيانات بمصادقة المستخدم (مقبول لأن التطبيق يحتاج قراءته في الخلفية).
- **تسريب مفتاح API الاختياري عبر رابط الاستعلام (`TikTokLiveGateway.kt:315-318` vs `330-333`):**
  - السطران `330-333` يحميان الخوادم المدمجة من استلام ترويستَي `Authorization` و`x-api-key` عبر الشرط `if (!isBuiltIn && cleanKey.isNotEmpty())`.
  - **لكن** السطور `315-318` تضيف `&apiKey=<key>` إلى **كل** الروابط المرشّحة — **بما فيها الخوادم المدمجة (`ws.eulerstream.com` و`api.tik.tools/ws`)**! ما يسرّب مفتاح خادم المستخدم المخصّص إلى جهات خارجية ويجعله عرضةً للظهور في سجلات الوصول (`access logs`).
- **تحقق الروابط (`ArabicNormalizer.kt:159-178`):**
  - يمنع `http://` و`ws://` والـ whitespace والـ `@` في `authority`.
  - **فجوات:** يرجع `true` للنص الفارغ (مضلل إن استُدعي دون فحص `isNotEmpty`)، لا يقتطع `?` و`#` قبل فحص `authority`، **ولا يحظر العناوين الخاصة/الداخلية (`127.0.0.1`, `localhost`, `10.x.x.x`, `169.254.169.254`, `192.168.x.x`)** للخوادم المخصّصة `wss://`.
- **TLS والشبكة:** `AndroidManifest.xml:16-17` + `network_security_config.xml:4-8` (`cleartextTrafficPermitted="false"`، شهادات النظام فقط)، `OkHttp` مضبوط على `ConnectionSpec.MODERN_TLS` مع `followRedirects(false)` و`followSslRedirects(false)`. لا يوجد `TrustManager` أو `HostnameVerifier` مخصّص.
- **الصلاحيات (`AndroidManifest.xml:5-6`):** `INTERNET` و`ACCESS_NETWORK_STATE` فقط. لا توجد أي صلاحيات خطرة، ويستخدم Photo Picker (`PickVisualMedia`).
- **النسخ الاحتياطي:** `allowBackup="false"` مع استبعاد `sharedpref`, `database`, `file` في `backup_rules.xml` و`data_extraction_rules.xml`.
- **السجلات (Logcat):**
  - لا توجد أي استدعاءات `println` أو `printStackTrace`.
  - `GoogleAuthHelper.kt:145,150,166` مقيّدة بـ `BuildConfig.DEBUG`.
  - `FirestoreErrorHandler.kt:46,48` يطبع التفاصيل الكاملة في Debug فقط، وفي Release يطبع اسم العملية والرمز فقط (`Log.w`).
- **حذف الحساب والبيانات:** `deleteAllUserData()` (`TaraqqubRepository.kt:459-480`) يحذف كل مستندات المستخدم في Firestore (`answer_queue`, `rounds`, `users/{uid}`) و`SecurePrefs.clearAll()` يمسح التفضيلات والملف المحلّي، **لكنه لا يحذف حساب المستخدم من Firebase Auth**.
- **`.gitignore` وأمان المستودع:** يتجاهل `debug.keystore` و`.env` لكنه **لا يتجاهل `*.jks` ولا `*.keystore` ولا `debug.keystore.base64`** (ملف `debug.keystore.base64` موجود فعلياً في الجذر).
- **مكتبات قديمة وثغرات معروفة:**
  - `okhttp:4.10.0` (صدر عام 2022؛ يُنصح بالتحديث إلى `4.12.x`).
  - **تعذّر التحقق:** لم يتم الاتصال بقاعدة بيانات CVE خارجية لفحص جميع الاعتماديات العابرة (`transitive dependencies`).
- **App Check:** مكتبتا `firebase-appcheck-recaptcha` و`firebase-appcheck-debug` معلّقتان في `app/build.gradle.kts:116-117` — لا يوجد App Check مفعّل حالياً.

---

## 6. الأداء والاستقرار

- **حماية الذاكرة والفيضانات:**
  - قناة محدودة `Channel(2048, BufferOverflow.DROP_OLDEST)` (`LiveSessionViewModel.kt:147-150`) و`MutableSharedFlow(extraBufferCapacity = 2048, DROP_OLDEST)` (`TikTokLiveGateway.kt:219-223`).
  - حدود قصوى: `MAX_FRAME_CHARS = 32_768`, `maxTrackedUsers = 50_000`, `maxWinnersPerRound = 200`, `rounds.limit(50)`.
  - معالجة التعليقات على `Dispatchers.Default` مع تهدئة تحديث العدادات لـ `100ms` (~10Hz) وإرسال الفائزين فوراً.
  - **ملاحظة:** استخدام `ArabicNormalizer.normalize` خالٍ من Regex ويعمل بدورة واحدة، جيد جداً للسرعة وتقليل الـ GC.
- **البطارية:** `FLAG_KEEP_SCREEN_ON` نشط طوال فترة الاتصال/السؤال/إعادة الربط (`MainActivity.kt:281-295`) + `pingInterval(30s)` + إعادة ربط غير محدودة العدد (`15s` عند استمرار الفشل أو `12s` على `404`) قد تستهلك بطارية إضافية إذا بقي التطبيق مفتوحاً على حساب غير مباشر لفترة طويلة.
- **إدارة الملفات والصور:**
  - `copyImageUriToInternalStorage` (`LiveBoardScreen.kt:748-759`) ينسخ كامل تدفّق الصورة المختارة بدون حد حجم وبدون تصغير أبعاد (Downsampling).
  - كل عملية اختيار صورة تكتب ملفاً جديداً باسم `stream_logo_<timestamp>.jpg`؛ عند إلغاء النافذة أو اختيار أكثر من صورة قبل الحفظ، **تبقى الملفات السابقة يتيمة داخل `filesDir` دون حذف**.
- **التسريبات وإدارة الموارد:**
  - `reconnectScope` في `DefaultTikTokLiveGateway` لا يُلغى في `onCleared()`.
  - `commentChannel` لا يُغلق في `onCleared()`.
  - كل جلسة مستخدم جديدة تنشئ `OkHttpClient` جديداً بدلاً من مشاركة عميل واحد.
- **مخاطر ANR / التوقف المفاجئ:**
  - **خطر مرتفع:** التعديل المتزامن لـ `LiveMatchEngine` بين الخيط الرئيسي و`Dispatchers.Default` قد يرمي `ConcurrentModificationException` أو `IndexOutOfBoundsException` أو يفسد ترتيب الفائزين.
  - **خطر منخفض:** قراءة/فك تشفير Keystore متزامناً داخل `remember {}` في `MainActivity.kt:422` على خيط الواجهة.
  - صفر نتائج لـ `runBlocking` أو `Thread.sleep` أو `GlobalScope`.
- **التوافق:** `minSdk 24`–`targetSdk 37`، دعم `BoxWithConstraints` عند `600.dp`. **تعذّر التحقق** من السلوك الفعلي على أجهزة حقيقية بإصدارات Android متعددة أو شاشات قابلة للطي.

---

## 7. التصميم وتجربة المستخدم

- **حالات التحميل والخطأ (`MainActivity.kt:263-265`):**
  - يتم تجاهل `UiState.Loading` و`UiState.Error` فعلياً وتحويلهما إلى `UserProfile()` و`emptyList()`.
  - **الأثر:** بطء الشبكة أو خطأ الصلاحيات/الاتصال يظهر للمستخدم كأن **الطابور أو السجل فارغ** دون مؤشر تحميل أو زر إعادة المحاولة.
- **التنقّل والاتساق:**
  - الشريط السفلي العائم (`FloatingPillBottomBar`) يعتمد على أيقونات فقط بدون تسميات ظاهرة (رغم وجود `contentDescription`).
  - عبارة **«سجل الجولات»** ما زالت متبقية في حوار تأكيد حذف البيانات (`HistoryAndSettingsScreen.kt:941`) ورسالة خطأ الحذف (`LiveSessionViewModel.kt:648`) بدلاً من «سجل الأسئلة».
- **الخطوط والألوان والوضع الليلي:**
  - خط **«عام الإبل»** (4 ملفات `.otf` = ~1.35 MB) + **`Readex Pro`** (32 KB) مستخدمة فعلاً في `Type.kt`.
  - الوضع الفاتح فقط (`lightColorScheme`) — لا يوجد **وضع ليلي** للبثوث المسائية.
  - `onSecondary = EspressoInk` (`#0C1B30`) فوق `CamelGold` (`#D25231`) في `Theme.kt:15-16` يعطي تبايناً متوسطاً (~3.7:1)، مقبول للعناوين العريضة وأضعف للنصوص الصغيرة.
  - 11 قيمة لونية مضمّنة (`Color(0x...)`) خارج `Color.kt` داخل الشاشات والمكوّنات.
- **الشاشات الصغيرة وتكبير الخط وإمكانية الوصول:**
  - مساحات اللمس جيدة إجمالاً (`48.dp` محفوظة على `IconButton`، أزرار الأوضاع، والشريط السفلي).
  - **مشكلة تخطيط على الهواتف الضيقة (≤ 360dp):** في `QueueScreen.kt:369-399` توجد **5 `IconButton`** (`240dp`) + زر **«تشغيل»** في صف أفقي واحد، ما قد يضغط الزر أو يقصّه.
  - **مشكلة تكبير الخط:** في `WinnerDisplayModes.kt:115-144`، 4 تبويبات في صف واحد بنص `maxLines = 1, softWrap = false` بدون `TextOverflow.Ellipsis`، ما يهدّد باقتصاص «التسلسلي» عند تكبير خط النظام.
- **الأخطاء البشرية أثناء البث:**
  - حذف سؤال من الطابور (`QueueScreen.kt:390`) ينفّذ فوراً **بدون نافذة تأكيد وبدون زر تراجع (Undo)**.
  - الضغط على «إيقاف مؤقت» ثم «بدء/استئناف» يمسح الفائزين الحاليين دون تحذير!

---

## 8. الاختبارات والتحقق

### حصر الاختبارات الموجودة

| الملف | عدد الاختبارات | ما تختبره فعلياً | ما لا تختبره |
|---|---:|---|---|
| `TaraqqubEngineUnitTest.kt` | 9 | `ArabicNormalizer`، Gmail، `LiveMatchEngine` (ترتيب/زخم)، URL validators، `sanitizeDisplayText`، `TikTokRelayPool`، `BulkQueueParser`، `WinnerDisplayMode` | التزامن متعدد الخيوط، حد `50,000` مستخدم، IP الخاصة في URL |
| `TikTokLiveConnectionStabilityTest.kt` | 5 | `ReconnectBackoff`، `applyGatewayEvent` (إعادة ربط/اتصال/انقطاع/خطأ) | سلوك `DefaultTikTokLiveGateway` الفعلي مع `OkHttp WebSocket` وسباق الخوادم |
| `RoundAnalyticsUnitTest.kt` | 2 | قائمة فارغة، حساب أكثر 5 وأسرع 5 | بيانات تالفة، أكثر من 10 فائزين، نافذة 30 دقيقة |
| `TikTokLiveParserRobolectricTest.kt` | 2 | تحليل JSON دفعة EulerStream + حدث فردي | إطارات >32KB، JSON معطوب، روابط avatar غير آمنة |
| `ExampleRobolectricTest.kt` | 1 | قراءة `app_name` (قالب) | — |
| `ExampleUnitTest.kt` | 1 | `2 + 2 == 4` (قالب) | — |
| `ExampleInstrumentedTest.kt` (`androidTest`) | 1 | `packageName == APPLICATION_ID` | **لم يُشغَّل** (لا يوجد Emulator/ADB) |
| `firestore.test.js` | 4 | غير مسجّل، ملف المستخدم، طابور 40 وحدوده، ثبات السجل | **لم يُشغَّل** (Emulator غير مفعّل في هذا الفحص) |

> **ملاحظة:** إجمالي الاختبارات في `app/src/test` هو **20** اختباراً (تحديداً: 9 + 5 + 2 + 2 + 1 + 1 = **20 اختباراً**؛ وليس 18 لأن القالبين أُضيفا ضمن التشغيل).

### نتائج التشغيل الفعلي (دون تعديل أي كود)
1. **أمر التشغيل:** `./gradlew :app:testDebugUnitTest --info`
   - **النتيجة:** **`BUILD SUCCESSFUL in 59s`** (`33 actionable tasks: 9 executed, 1 from cache, 23 up-to-date`).
   - **نتائج ملفات XML الفعلية (`app/build/test-results/testDebugUnitTest/TEST-*.xml`):**
     - `ExampleRobolectricTest`: `1/1` ناجح (`7.502s`)
     - `ExampleUnitTest`: `1/1` ناجح (`0.001s`)
     - `RoundAnalyticsUnitTest`: `2/2` ناجح (`0.042s`)
     - `TaraqqubEngineUnitTest`: `9/9` ناجح (`0.065s`)
     - `TikTokLiveConnectionStabilityTest`: `5/5` ناجح (`0.013s`)
     - `TikTokLiveParserRobolectricTest`: `2/2` ناجح (`34.573s`)
     - **الإجمالي المنفّذ فعلياً:** **20/20 ناجح، 0 فشل، 0 أخطاء، 0 متخطّى.**
2. **فحص البناء:** `compile_applet`
   - **النتيجة:** **`Build succeeded - the applet is compiled`**.
   - **مخرج Debug APK الفعلي:** `.build-outputs/app-debug.apk` بحجم **`29,034,723` بايت (~27.7 MB)**.
3. **ما لم يتم تشغيله / التحقق منه:**
   - `firestore.test.js` (مكتوب، وحزمة `@firebase/rules-unit-testing` مثبّتة، لكن لم يُشغَّل محاكي Firestore).
   - `ExampleInstrumentedTest` واختبارات Compose UI (لا يتوفر Emulator/ADB).
   - بناء `assembleRelease` / `bundleRelease` (ينقصه `my-upload-key.jks` وكلمات مرور التوقيع).
   - `lint_applet` (لم يُشغَّل لكونه خارج الفحص الأساسي السريع).

---

## 9. إعدادات الإصدار والنشر

- **بناء Debug مقابل Release (`app/build.gradle.kts:43-57`):**
  - `release`: `isMinifyEnabled = false`, `isCrunchPngs = false` — أي أن **R8/ProGuard غير مفعّلين** حالياً، وبالتالي قواعد `proguard-rules.pro` (بما فيها إزالة `Log.v`/`Log.d`) **لا تعمل** في نسخة الإصدار.
  - `dependenciesInfo`: `includeInApk = false`, `includeInBundle = true` (إعداد سليم لـ Google Play).
- **التوقيع وKeystore:**
  - `signingConfigs.release` يشير إلى `KEYSTORE_PATH` أو `${rootDir}/my-upload-key.jks` مع `STORE_PASSWORD` و`KEY_PASSWORD` (`app/build.gradle.kts:28-34`).
  - **مانع بناء Release:** `my-upload-key.jks` غير موجود في المشروع حالياً، و`.env` غير موجود.
  - `debug.keystore` و`debug.keystore.base64` موجودان (لم تُفحص محتوياتهما).
- **Firebase / Google Services:**
  - `app/google-services.json` موجود ومطابق لـ `com.aistudio.taraqqub.rkaqzv`.
  - `googleServices.missing.passthrough=true` (`gradle.properties:28`) و`MissingGoogleServicesStrategy.WARN` (`app/build.gradle.kts:81`) — يُحذّر فقط ولا يفشل البناء إن غاب الملف.
  - **Firebase App Check غير مفعّل** (التبعيات معلّقة).
- **ملف CI (`.github/workflows/android-debug.yml`):**
  - يبني `assembleDebug` فقط (لا يشغّل `testDebugUnitTest`).
  - **عدم تطابق:** يستخدم **JDK 17** بينما البيئة المحلية تعمل على **JDK 21** مع Gradle `9.3.1` وAGP `9.1.1`. (لم يُتحقق من نجاح CI فعلياً على JDK 17).
- **متطلبات Google Play Store قبل النشر العام:**
  - لا يوجد رابط **سياسة خصوصية** داخل المشروع.
  - يلزم تعبئة **Data Safety** (البريد الإلكتروني، معرّف تيك توك، جلب الصور الاختياري، التخزين السحابي).
  - يلزم استكمال **حذف حساب Firebase Auth** (أو توفير آلية حذف حساب كاملة) لتوافق تام مع سياسة حذف الحسابات في Google Play.
  - التحقق من استقرار `targetSdk = 37` و`agp = 9.1.1` و`composeBom = 2026.06.01` على Play Console عند رفع أول AAB.

---

## 10. سجل المخاطر والتوصيات

> لا توجد مشكلة **Critical** (حرجة مثل تنفيذ كود عن بُعد أو قاعدة بيانات مفتوحة للجميع) مؤكدة ضمن الكود المفحوص.

| # | التصنيف | الوصف | الملف والسطر | الدليل | الأثر | الحل المقترح | مخاطر الإصلاح | الأولوية والاعتماديات |
|---|---|---|---|---|---|---|---|---|
| 1 | **High** | تسابق خيوط على `LiveMatchEngine` غير المتزامن | `ui/state/LiveSessionViewModel.kt:227,247,269,385,407,451,478,500,604,741` | `startCommentConsumer` يعمل على `Dispatchers.Default` بينما أوامر التحكم تستدعي `startRound`/`clearRound`/`getCurrentWinners` من الخيط الرئيسي بدون قفل | احتمالية `ConcurrentModificationException` أو تلف قائمة الفائزين أثناء الضغط العالي | حصر جميع عمليات `matchEngine` داخل المستهلك الأحادي عبر قناة أوامر (`Command Channel`) أو `Mutex` | منخفضة إذا أُضيفت اختبارات تزامن | **P1** — مستقلة |
| 2 | **High** | تسريب مفتاح API المخصّص كمعامل `?apiKey=` لجميع الخوادم بما فيها المدمجة | `data/live/TikTokLiveGateway.kt:315-318` (مقارنةً بـ `330-333`) | `finalUrl` تضيف `apiKey` لكل `baseUrl` بينما الترويسات تستثني `isBuiltIn` | تسريب مفتاح المستخدم المدفوع لخوادم عامة ولسجلات الوصول | إرسال المفتاح **فقط** للخادم المخصّص وتفضيل الترويسات (`Authorization`/`x-api-key`) | منخفضة؛ تأكد من عدم كسر خادم مخصّص يتوقع query param | **P1** — مستقلة |
| 3 | **Medium** | زر «بدء/استئناف» يصفّر الفائزين بعد الإيقاف المؤقت | `ui/state/LiveSessionViewModel.kt:378-402` | `pauseRound` يوقف `roundRunning` فقط، ثم `startOrResumeRound` يستدعي `matchEngine.startRound` فيمسح `winners` | فقدان فائزي السؤال الجاري بالخطأ أثناء البث | فصل `startNewRound` عن `resumeRound` بحيث يحتفظ الاستئناف بالفائزين | منخفضة | **P1** — بعد #1 |
| 4 | **Medium** | إعداد `autoAdvanceQueue` ظاهر للمستخدم لكنه غير موصول بأي منطق | `ui/screens/HistoryAndSettingsScreen.kt:605-610` | البحث عبر كامل المشروع يثبت عدم قراءته إلا في `ToggleRow` و`TaraqqubRepository` | سلوك مضلّل يضعف ثقة المستخدم | إما ربطه وظيفياً بنهاية السؤال/الإغلاق أو حذفه من الواجهة والملف | منخفضة | **P2** — مستقلة |
| 5 | **Medium** | عدم تزامن `activeQueueIndex` مع `matchEngine` عند حذف أو تحريك السؤال النشط | `ui/state/LiveSessionViewModel.kt:202-218,621-643` | `observeQueueClamp` يقتصر على `activeQueueIndex > maxIdx` ولا يتتبع `activeItemId` | قد يطابق المحرك سؤالاً قديماً بينما تعرض الواجهة سؤالاً مختلفاً | حفظ `activeItemId` في الحالة بدلاً من الفهرس فقط | متوسطة (تؤثر على `QueueScreen` و`LiveBoardScreen`) | **P2** — بعد #1 |
| 6 | **Medium** | ابتلاع حالات `UiState.Loading` و`UiState.Error` وتحويلها لقوائم فارغة | `MainActivity.kt:263-265` | `as? UiState.Success` يسقط `Loading` و`Error` بصمت | يظن المضيف أن الطابور أو السجل فارغ عند بطء الشبكة أو خطأ | تمرير `UiState` للشاشات وإظهار مؤشر تحميل أو رسالة خطأ وزر إعادة محاولة | منخفضة | **P1** — مستقلة |
| 7 | **Medium** | حذف البيانات لا يحذف حساب `Firebase Auth` | `data/firestore/TaraqqubRepository.kt:459-480`، `MainActivity.kt:439-443` | يحذف مستندات Firestore ثم يستدعي `signOutUser` فقط | عدم اكتمال متطلب حذف الحساب الكامل في Google Play | طلب إعادة المصادقة عند اللزوم ثم استدعاء `currentUser?.delete()` بعد حذف Firestore | متوسطة (تحتاج اختبار تدفق re-auth) | **P2** — مستقلة |
| 8 | **Medium** | ثغرات تحقق جزئية في `firestore.rules` | `firestore.rules:44-50,60,72-75,87,116` | عدم فحص عناصر `answers[1..9]`، عدم فحص بنية `topWinners`، `wssBridgeUrl` تقبل `wss://a,http://b`، عدم فرض `@gmail.com` خادمياً | إمكانية كتابة بيانات غير مطابقة من عميل معدل (محصورة بحساب المالك فقط) | تشديد القواعد وإضافة اختبارات حالات سلبية في `firestore.test.js` | منخفضة–متوسطة (اختبر بالمحاكي قبل النشر) | **P2** — مستقلة |
| 9 | **Medium** | R8/ProGuard معطّل (`isMinifyEnabled = false`) ومفتاح توقيع Release غير متوفر | `app/build.gradle.kts:28-34,46` | لا يوجد `my-upload-key.jks` و`proguard-rules.pro` غير فعّال | تعذّر بناء نسخة نشر رسمية، وحجم أكبر وسهولة قراءة الشفرة | توفير مفتاح النشر، وتفعيل R8 بعد اختبار Firebase/CredentialManager على جهاز فعلي | متوسطة (قد تحتاج قواعد `-keep` إضافية) | **P2** — قبل النشر العام |
| 10 | **Medium** | نسخ صور شعار البث بالحجم الكامل وبقاء ملفات مؤقتة يتيمة | `ui/screens/LiveBoardScreen.kt:748-759` | `input.copyTo(output)` بلا سقف/تصغير، ولا تُحذف الملفات عند الإلغاء | تضخم مساحة التخزين واستهلاك الذاكرة | تصغير الصورة (`inSampleSize`/max 512px) بحد حجم وحذف المؤقت غير المحفوظ | منخفضة | **P2** — مستقلة |
| 11 | **Medium** | اعتماد خارجي غير موثّق على خوادم TikTok Live العامة | `data/live/TikTokLiveGateway.kt:88-89` | `ws.eulerstream.com` و`api.tik.tools/ws` بدون SLA أو تحقق حي | انقطاع مفاجئ أو `429` أو تغيّر صيغة JSON | إضافة خادم وسيط مملوك أو خطة رصد/توثيق واضحة + مراقب `ConnectivityManager` | متوسطة (تشغيلية) | **P2** — خارج الكود جزئياً |
| 12 | **Medium** | `isValidHttpsUrl` / `isValidWssUrl` لا تقتطع `?`/`#` ولا تحظر IP الداخلية | `domain/ArabicNormalizer.kt:159-178` | الفحص يعتمد على `substringBefore("/")` ويرجع `true` للفارغ | رفض خاطئ لبعض الروابط أو سماح بعناوين داخلية لـ `wss://` | تحليل عبر `URI`/`HttpUrl` مع رفض hostnames الخاصة/loopback | منخفضة | **P2** — مستقلة |
| 13 | **Medium** | تضخّم الملفات ووجود `God ViewModel` | `TaraqqubComponents.kt` (1140)، `HistoryAndSettingsScreen.kt` (989)، `LiveSessionViewModel.kt` (763) | مسؤوليات متداخلة وكود ميت (~300 سطر) | صعوبة الصيانة وزيادة احتمال الأخطاء عند التطوير | تقسيم تدريجي بعد إزالة الكود الميت وتثبيت اختبارات إضافية | متوسطة (refactor واسع) | **P3** — بعد استقرار الأخطاء |
| 14 | **Medium** | تزاحم أزرار `QueueScreen` و`WinnerDisplayMode` على الهواتف الضيقة / خطوط كبيرة | `QueueScreen.kt:369-399`، `WinnerDisplayModes.kt:115-144` | 5 أيقونات (`240dp`) + «تشغيل» بصف واحد؛ و4 تبويبات بـ `softWrap = false` بلا `Ellipsis` | قص نص أو ازدحام لمسي على شاشات `≤ 360dp` | إعادة توزيع صف البطاقة واستخدام `Ellipsis` أو أيقونة فوق النص | منخفضة | **P2** — مستقلة |
| 15 | **Low** | سباق بسيط عند إضافة `candidateSocket` إلى `racingSockets` | `data/live/TikTokLiveGateway.kt:336,423` | الإضافة بعد بدء `newWebSocket` | احتمال تأخر إلغاء خادم أبطأ | تخزين وتفحص آمن أو إضافة حالة إلغاء قبل بدء الفتح (إن أمكن عبر متغير محلي/قفل) | منخفضة | **P3** — مستقلة |
| 16 | **Low** | عدم إغلاق `commentChannel` و`reconnectScope` في `onCleared()` | `LiveSessionViewModel.kt:746-750`، `TikTokLiveGateway.kt:245` | الإغلاق يتم في `teardownBeforeSignOut` فقط | بقاء موارد coroutine فارغة حتى جمع المهملات | إضافة `close()` للـ channel وإلغاء `reconnectScope` عبر دالة `release()` | منخفضة | **P3** — بعد #1 |
| 17 | **Low** | حذف سؤال من الطابور فوراً دون تأكيد أو تراجع | `ui/screens/QueueScreen.kt:390` | يستدعي `onDeleteItem(item)` مباشرةً | حذف عرضي قبل البث | إضافة Snackbar «تراجع» أو حوار تأكيد خفيف | منخفضة | **P2** — مستقلة |
| 18 | **Low** | كود ميت وتبعيات Gradle غير مستخدمة | `TaraqqubComponents.kt:183`، `LiveSessionViewModel.kt:421,436`، `app/build.gradle.kts:101,105` | `BroadcastSafeAnswerCard`, `toggleRevealAnswer`, `setPeeking`, `navigation-compose`, `datastore-preferences` | زيادة حجم APK والتباس القارئ | حذف الكود الميت وتعليق التبعيتين غير المستخدمتين | منخفضة | **P3** — مستقلة |
| 19 | **Low** | `.gitignore` لا يستبعد `*.jks`/`*.keystore`/`debug.keystore.base64` | `.gitignore:1-22` | وجود `debug.keystore.base64` في الجذر | خطر رفع مفاتيح توقيع بالخطأ مستقبلاً | إضافة `*.jks`, `*.keystore`, `*.base64` إلى `.gitignore` | منخفضة | **P3** — قبل النشر |
| 20 | **Low** | قدم `okhttp:4.10.0`، عدم تفعيل App Check، وعدم تشغيل الاختبارات/JDK17 في CI | `gradle/libs.versions.toml:33`، `app/build.gradle.kts:116-117`، `.github/workflows/android-debug.yml:20,34` | إصدار 2022؛ App Check معلّق؛ CI يبني Debug فقط بـ JDK 17 | ثغرات/إصلاحات قديمة، استنزاف حصة Firestore، وعدم اكتشاف الانحدارات في CI | التحديث إلى `okhttp 4.12.x`، تفعيل App Check، إضافة `./gradlew testDebugUnitTest` وتوحيد JDK 21 | منخفضة–متوسطة | **P3** — قبل التوسّع |
| 21 | **Low** | تحسينات بصرية وتنقية نصوص (`UiState` نقل، ألوان مضمّنة، «سجل الجولات»، وضع ليلي، تباين `onSecondary`) | `Color.kt`/`Theme.kt`، `HistoryAndSettingsScreen.kt:941`، `LiveSessionViewModel.kt:648` | 11 لوناً مضمّناً، `lightColorScheme` فقط، عبارة «سجل الجولات» متبقية | عدم اتساق بسيط وإجهاد عين في البثوث الليلية | نقل الألوان إلى `Color.kt`، توحيد المصطلح إلى «سجل الأسئلة»، دراسة وضع داكن | منخفضة | **P3** — مستقلة |

---

## 11. التقرير النهائي وخارطة مراحل الإصلاح المقترحة

### الحالة الراهنة بإيجاز
التطبيق في حالة **نموذج متقدّم قوي وظيفياً وتصميمياً** وقابل للبناء واجتياز اختبارات الوحدة الـ 20 بنجاح، لكنه **غير جاهز بعد للنشر العام الواسع** قبل معالجة أخطاء التزامن والحالة وإعدادات التوقيع/R8 واستكمال حذف الحساب.

### خارطة الإصلاح المرتبة حسب الأولوية والاعتماديات

**المرحلة 1 — الاستقرار والأمن الفوري (قبل أي اختبار بث حي مكثف)**
1. إصلاح تسابق الخيوط في `LiveMatchEngine` (عبر قناة أوامر أو قفل واحد) + اختبار تزامن فعلي.
2. قصر `?apiKey=` على الخادم المخصّص فقط وتفضيل الترويسات، وتشديد `isValidHttpsUrl`/`isValidWssUrl`.
3. فصل `resumeRound` عن `startNewRound` لمنع مسح الفائزين، وتغيير التتبع إلى `activeItemId` (يعتمد على #1).
4. إظهار حالات `UiState.Loading` و`UiState.Error` في الشاشات.

**المرحلة 2 — سلامة الوظائف وتجربة المضيف**
5. الحسم في `autoAdvanceQueue` (تنفيذ حقيقي أو إزالة).
6. إضافة تراجع/تأكيد عند حذف سؤال، وضبط تخطيط صف الطابور وأزرار أوضاع الفائزين للشاشات الضيقة.
7. تصغير/تحديد حجم شعار البث وحذف الملفات المؤقتة اليتيمة.
8. تشديد `firestore.rules` وتشغيل `firestore.test.js` ضد المحاكي للتحقق الفعلي.

**المرحلة 3 — الجاهزية للنشر على Google Play**
9. إضافة حذف حساب `Firebase Auth` الفعلي ضمن تدفق حذف البيانات.
10. إنشاء `my-upload-key.jks` خارج المستودع + تحديث `.gitignore` + اختبار `isMinifyEnabled = true` مع `proguard-rules.pro`.
11. تحديث `okhttp` وتفعيل `Firebase App Check` وإعداد سياسة الخصوصية ونموذج Data Safety.
12. توحيد JDK وتشغيل الاختبارات في CI.

**المرحلة 4 — التنظيف المعماري والتلميع البصري**
13. حذف الكود الميت والتبعيات غير المستخدمة وإغلاق `commentChannel`/`reconnectScope` في `onCleared()`.
14. تقسيم `TaraqqubComponents.kt` و`HistoryAndSettingsScreen.kt` و`TikTokLiveGateway.kt` و`LiveSessionViewModel.kt`.
15. نقل `UiState` لطبقة `ui`، وتوحيد الألوان، وتصحيح «سجل الجولات»، ودراسة الوضع الليلي.

### ما تعذّر التحقق منه في هذا التدقيق (بشفافية كاملة)
- **Git:** المجلد ليس مستودع Git؛ لا يوجد فرع أو سجل commits.
- **الاتصال الحي بـ TikTok Live:** لم يُختبر اتصال حقيقي بـ `ws.eulerstream.com` أو `api.tik.tools/ws`.
- **محاكي Firestore:** لم يُشغَّل `firestore.test.js` رغم وجوده ووجود الحزمة.
- **الأجهزة/المحاكي:** لم يُشغَّل التطبيق أو `ExampleInstrumentedTest` أو قياس استهلاك الذاكرة/البطارية/ANR فعلياً.
- **إصدار Release:** لم يُبنَ AAB/APK موقّع لأن مفتاح النشر غير موجود.
- **فحص CVE خارجي:** لم يُفحص سجل الثغرات العالمي للاعتماديات العابرة (`transitive dependencies`).
- **CI (JDK 17):** لم يُنفَّذ مسار GitHub Actions فعلياً للتحقق من توافقه مع Gradle `9.3.1` / AGP `9.1.1`.
