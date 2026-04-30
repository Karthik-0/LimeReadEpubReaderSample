# Native Android EPUB Reader POC — Implementation Plan (Readium Toolkit)

> **For the developer picking this up:** This document is self-contained. It includes the full tech stack, Readium-specific setup, Gradle dependencies, code skeletons for the tricky integration points, and a phase-by-phase task list. You should not need open-ended research — just execute. Where a decision needs to be made on the fly, it is called out.

---

## 1. Context and Goal

We are building a **proof-of-concept Kindle-like EPUB reader as a native Android app** using the **Readium Mobile Kotlin toolkit**. Readium handles EPUB parsing, rendering, navigation, and locator-based positioning out of the box, so this POC focuses on integration and UI polish rather than reinventing those primitives.

Four features must work end-to-end:

1. Open an EPUB from device storage
2. View pages with swipe/tap navigation (paginated, not scrolled)
3. Highlight selected text in one of four colors (Kindle parity: yellow, blue, pink, orange)
4. Bookmark pages and return to them

App must work fully offline, persist all data locally, and run on Android 7.0 (API 24) and above. **Target: 2–3 weeks for one developer.**

### What "done" looks like
A user opens the app, picks `pride-and-prejudice.epub` from their device, reads chapter 3, highlights a sentence in yellow, bookmarks the current location, closes the app, reopens it the next day, taps the book, and lands on exactly the same spot with the highlight intact and the bookmark visible.

---

## 2. Why Readium

Readium Mobile Kotlin (`org.readium.kotlin-toolkit`) is the open-source toolkit maintained by the Readium Foundation, used by the Aldiko, Thorium, and many library apps. It gives us:

- EPUB 2 and EPUB 3 parsing including reflowable and fixed-layout content
- A `Navigator` component that handles pagination, swipe gestures, and page rendering inside a WebView
- A `Locator` model — Readium's stable position primitive that survives font changes, screen rotation, and resizing (this is what we want instead of building our own offset tracking)
- Built-in support for highlights via "decorations" applied as overlays on rendered content
- Selection API that gives us the selected text plus its locator
- TOC, search, and CFI handling already implemented

**Trade-off:** Readium renders inside a WebView. Customizing visuals beyond CSS is harder than a fully native renderer. For a Kindle-style POC, this is a good trade — we get correctness for free and spend our time on UX.

---

## 3. Tech Stack — Decisions Already Made

Do not re-litigate these unless you hit a hard blocker.

| Concern | Choice | Why |
|---|---|---|
| Language | Kotlin | Required by Readium; standard for modern Android |
| Min SDK | 24 (Android 7.0) | Readium minimum |
| Target SDK | 34 | Current Play Store requirement |
| UI toolkit | **Jetpack Compose** with interop for Readium's `EpubNavigatorFragment` | Compose for everything except the reader surface, which is a Fragment |
| Architecture | MVVM with ViewModels and Kotlin Flows | Standard, plays well with Compose |
| DI | Hilt | Lightweight, official |
| Reader engine | `org.readium.kotlin-toolkit:readium-navigator` + `readium-shared` + `readium-streamer` | The three core modules |
| Persistence | Room | Type-safe, official, plays well with Flows |
| File picking | Storage Access Framework (SAF) via `ActivityResultContracts.OpenDocument` | No permissions needed on modern Android |
| Async | Kotlin Coroutines + Flow | Standard |
| Image loading (covers) | Coil 2.x | Standard |
| Navigation | Jetpack Navigation Compose | Standard |

### Gradle dependencies

`gradle/libs.versions.toml` (use a version catalog — it scales better than scattered string versions):

```toml
[versions]
kotlin = "1.9.24"
compose-bom = "2024.06.00"
readium = "3.0.0"
room = "2.6.1"
hilt = "2.51.1"
coroutines = "1.8.1"
nav-compose = "2.7.7"
coil = "2.6.0"
lifecycle = "2.8.2"

[libraries]
# Compose
androidx-compose-bom = { module = "androidx.compose:compose-bom", version.ref = "compose-bom" }
androidx-compose-ui = { module = "androidx.compose.ui:ui" }
androidx-compose-material3 = { module = "androidx.compose.material3:material3" }
androidx-compose-tooling = { module = "androidx.compose.ui:ui-tooling" }
androidx-activity-compose = "androidx.activity:activity-compose:1.9.0"
androidx-fragment-compose = "androidx.fragment:fragment-compose:1.8.0"
androidx-lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
androidx-nav-compose = { module = "androidx.navigation:navigation-compose", version.ref = "nav-compose" }

# Readium
readium-shared = { module = "org.readium.kotlin-toolkit:readium-shared", version.ref = "readium" }
readium-streamer = { module = "org.readium.kotlin-toolkit:readium-streamer", version.ref = "readium" }
readium-navigator = { module = "org.readium.kotlin-toolkit:readium-navigator", version.ref = "readium" }

# Room
room-runtime = { module = "androidx.room:room-runtime", version.ref = "room" }
room-ktx = { module = "androidx.room:room-ktx", version.ref = "room" }
room-compiler = { module = "androidx.room:room-compiler", version.ref = "room" }

# Hilt
hilt-android = { module = "com.google.dagger:hilt-android", version.ref = "hilt" }
hilt-compiler = { module = "com.google.dagger:hilt-android-compiler", version.ref = "hilt" }
hilt-nav-compose = "androidx.hilt:hilt-navigation-compose:1.2.0"

# Other
coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
coil-compose = { module = "io.coil-kt:coil-compose", version.ref = "coil" }
```

> ⚠️ **Verify the Readium version before starting.** Check `https://github.com/readium/kotlin-toolkit/releases` for the latest stable release and update accordingly. The API surface used in this plan is stable as of 3.x.

`build.gradle.kts` (app module) needs:

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("kotlin-kapt")
    id("com.google.dagger.hilt.android")
}

android {
    compileSdk = 34
    defaultConfig {
        minSdk = 24
        targetSdk = 34
    }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    packaging {
        resources.excludes += setOf("META-INF/LICENSE.md", "META-INF/LICENSE-notice.md")
    }
}
```

Readium ships some native libraries; the `packaging` block prevents merge conflicts.

---

## 4. Project Structure

```
app/src/main/java/com/example/reader/
├── ReaderApp.kt                       # @HiltAndroidApp
├── MainActivity.kt                    # Single activity, hosts Compose nav graph
├── di/
│   ├── DatabaseModule.kt
│   └── ReadiumModule.kt               # Provides AssetRetriever, PublicationOpener
├── data/
│   ├── db/
│   │   ├── ReaderDatabase.kt
│   │   ├── BookEntity.kt
│   │   ├── HighlightEntity.kt
│   │   ├── BookmarkEntity.kt
│   │   ├── BookDao.kt
│   │   ├── HighlightDao.kt
│   │   └── BookmarkDao.kt
│   ├── repository/
│   │   ├── BookRepository.kt
│   │   ├── HighlightRepository.kt
│   │   └── BookmarkRepository.kt
│   └── readium/
│       ├── ReadiumServices.kt         # Holds AssetRetriever + PublicationOpener
│       └── BookImporter.kt            # Imports an EPUB, extracts cover, persists
├── ui/
│   ├── theme/
│   │   ├── KindleTheme.kt             # Compose theme: sepia, white, dark
│   │   ├── KindleColors.kt
│   │   └── KindleTypography.kt        # Literata serif for body
│   ├── library/
│   │   ├── LibraryScreen.kt
│   │   ├── LibraryViewModel.kt
│   │   └── BookCover.kt
│   ├── reader/
│   │   ├── ReaderScreen.kt            # Compose wrapper around the fragment
│   │   ├── ReaderViewModel.kt
│   │   ├── ReaderFragmentHost.kt      # AndroidView/Fragment interop
│   │   ├── ReaderChrome.kt            # Top/bottom bars, hidden by default
│   │   ├── TypographySheet.kt
│   │   ├── SelectionToolbar.kt
│   │   └── DecorationFactory.kt       # Builds Readium Decorations from highlights
│   ├── toc/TocScreen.kt
│   ├── highlights/HighlightsScreen.kt
│   └── bookmarks/BookmarksScreen.kt
└── util/
    └── KindleCss.kt                   # Custom CSS injected into Readium WebView
```

Single-Activity architecture. The reader hosts Readium's `EpubNavigatorFragment` inside a Compose `AndroidFragment` host. Everything else is pure Compose.

---

## 5. Data Model (Room)

`BookEntity.kt`:

```kotlin
@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,                    // UUID
    val title: String,
    val author: String?,
    val coverPath: String?,                        // app-internal file path
    val filePath: String,                          // copied EPUB path
    val lastLocatorJson: String?,                  // Readium Locator serialized as JSON
    val progressPercent: Float = 0f,
    val addedAt: Long,
    val lastOpenedAt: Long?
)
```

`HighlightEntity.kt`:

```kotlin
@Entity(
    tableName = "highlights",
    foreignKeys = [ForeignKey(
        entity = BookEntity::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("bookId")]
)
data class HighlightEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val locatorJson: String,                       // Readium Locator (includes CFI + text context)
    val highlightedText: String,
    val color: String,                             // "yellow" | "blue" | "pink" | "orange"
    val note: String? = null,
    val createdAt: Long
)
```

`BookmarkEntity.kt`:

```kotlin
@Entity(
    tableName = "bookmarks",
    foreignKeys = [ForeignKey(
        entity = BookEntity::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("bookId")]
)
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val locatorJson: String,
    val snippet: String,                           // first ~80 chars of page
    val createdAt: Long
)
```

> **Why store `locatorJson` as a string?** A Readium `Locator` is a structured object (href + locations + text). Round-tripping through JSON is the simplest way to persist it without writing a custom Room TypeConverter for every nested field. Use `Locator.toJSON().toString()` to serialize and `Locator.fromJSON(JSONObject(string))` to deserialize.

---

## 6. Readium Integration — Reference Snippets

### 6.1 Setting up Readium services (Hilt module)

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object ReadiumModule {

    @Provides
    @Singleton
    fun provideHttpClient(): DefaultHttpClient = DefaultHttpClient()

    @Provides
    @Singleton
    fun provideAssetRetriever(
        @ApplicationContext context: Context,
        httpClient: DefaultHttpClient
    ): AssetRetriever = AssetRetriever(context.contentResolver, httpClient)

    @Provides
    @Singleton
    fun providePublicationOpener(
        assetRetriever: AssetRetriever,
        httpClient: DefaultHttpClient
    ): PublicationOpener {
        val parser = DefaultPublicationParser(
            context = /* application context */,
            httpClient = httpClient,
            assetRetriever = assetRetriever,
            pdfFactory = null
        )
        return PublicationOpener(
            publicationParser = parser,
            contentProtections = emptyList()
        )
    }
}
```

> ⚠️ The exact constructor signatures shift slightly between Readium versions. Open the latest sample app at `github.com/readium/kotlin-toolkit/tree/main/test-app` and copy the wiring from there if anything mismatches.

### 6.2 Importing an EPUB

`BookImporter.kt` skeleton:

```kotlin
class BookImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val assetRetriever: AssetRetriever,
    private val publicationOpener: PublicationOpener,
    private val bookDao: BookDao
) {
    suspend fun import(sourceUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val id = UUID.randomUUID().toString()
            val booksDir = File(context.filesDir, "books").apply { mkdirs() }
            val destFile = File(booksDir, "$id.epub")

            // Copy from SAF Uri to internal file
            context.contentResolver.openInputStream(sourceUri)!!.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            }

            // Open as a Readium Publication to extract metadata + cover
            val asset = assetRetriever.retrieve(destFile).getOrThrow()
            val publication = publicationOpener.open(asset, allowUserInteraction = false).getOrThrow()

            val title = publication.metadata.title ?: "Untitled"
            val author = publication.metadata.authors.firstOrNull()?.name

            // Extract cover
            val coverPath = publication.cover()?.let { bitmap ->
                val coverFile = File(booksDir, "$id-cover.png")
                FileOutputStream(coverFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                coverFile.absolutePath
            }

            publication.close()

            bookDao.insert(
                BookEntity(
                    id = id,
                    title = title,
                    author = author,
                    coverPath = coverPath,
                    filePath = destFile.absolutePath,
                    lastLocatorJson = null,
                    addedAt = System.currentTimeMillis(),
                    lastOpenedAt = null
                )
            )
            id
        }
    }
}
```

### 6.3 Hosting the navigator fragment in Compose

`ReaderFragmentHost.kt`:

```kotlin
@Composable
fun ReaderFragmentHost(
    publication: Publication,
    initialLocator: Locator?,
    onLocatorChanged: (Locator) -> Unit,
    onSelection: (Selection) -> Unit,
    onTap: (TapEvent) -> Unit,
    decorationsByGroup: Map<String, List<Decoration>>,
    modifier: Modifier = Modifier
) {
    val fragmentManager = LocalContext.current.findActivity().supportFragmentManager
    val tag = "epub-navigator"

    AndroidView(
        modifier = modifier,
        factory = { context ->
            FragmentContainerView(context).apply { id = View.generateViewId() }
        },
        update = { container ->
            if (fragmentManager.findFragmentByTag(tag) == null) {
                val factory = EpubNavigatorFragment.createFactory(
                    publication = publication,
                    initialLocator = initialLocator,
                    listener = object : EpubNavigatorFragment.Listener { /* tap, selection */ }
                )
                fragmentManager.commit {
                    add(container.id, factory.instantiate(/* classloader */, EpubNavigatorFragment::class.java.name), tag)
                }
            }
        }
    )

    // After the fragment exists, push decorations and observe locator
    LaunchedEffect(decorationsByGroup) {
        val fragment = fragmentManager.findFragmentByTag(tag) as? EpubNavigatorFragment
        decorationsByGroup.forEach { (group, decorations) ->
            fragment?.applyDecorations(decorations, group)
        }
    }
}
```

> The exact `Listener` and decoration APIs vary slightly by Readium version — use the Readium sample app's `EpubReaderFragment` and `DecorationsViewModel` as your reference. Do **not** reimplement decoration plumbing from scratch.

### 6.4 Building decorations from highlights

```kotlin
object DecorationFactory {
    fun fromHighlights(highlights: List<HighlightEntity>): List<Decoration> {
        return highlights.map { h ->
            Decoration(
                id = h.id,
                locator = Locator.fromJSON(JSONObject(h.locatorJson))!!,
                style = Decoration.Style.Highlight(
                    tint = colorFor(h.color),
                    isActive = false
                )
            )
        }
    }

    private fun colorFor(name: String): Int = when (name) {
        "yellow" -> 0xFFFFEB3B.toInt()
        "blue"   -> 0xFF90CAF9.toInt()
        "pink"   -> 0xFFF8BBD0.toInt()
        "orange" -> 0xFFFFCC80.toInt()
        else     -> 0xFFFFEB3B.toInt()
    }
}
```

Push these into the navigator under a stable group name (e.g. `"highlights"`). Readium re-applies them automatically when pages render.

### 6.5 Reading position — use Readium Locators

Do not invent your own offset scheme. Every locator change emitted by the navigator is persisted as JSON to `BookEntity.lastLocatorJson`. On reopen, deserialize and pass to `EpubNavigatorFragment.createFactory(initialLocator = ...)`. Locators survive font-size changes, screen rotation, and re-pagination — that is the whole point of using Readium.

---

## 7. Phase-by-Phase Task List

### Phase 0 — Setup (1 day) ✅

- [x] Create new project: Empty Compose Activity, Kotlin, min SDK 24, target 34
- [x] Add the version catalog from section 3
- [x] Apply Hilt plugin, add `@HiltAndroidApp` to Application class
- [x] Verify Readium dependencies resolve — run `./gradlew app:dependencies | grep readium`
- [x] Add SAF file-picker scaffolding (no manifest permissions needed for SAF)
- [x] Confirm app builds and launches a blank Compose screen

### Phase 1 — Database and DI (1 day) ✅

- [x] Create the three Room entities, DAOs, and `ReaderDatabase` from section 5
- [x] DAOs return `Flow<List<...>>` for reactive screens
- [x] `DatabaseModule` provides `ReaderDatabase` and DAOs as singletons
- [x] `ReadiumModule` provides `AssetRetriever` and `PublicationOpener` per section 6.1
- [x] Write a smoke test: insert and read a `BookEntity` round-trip

### Phase 2 — Library and Import (2 days) ✅

- [x] `LibraryViewModel` exposes `Flow<List<BookEntity>>`
- [x] `LibraryScreen`: 2-column `LazyVerticalGrid` of book covers with title + author below
- [x] Empty state: muted message, no big illustration (Kindle-style restraint)
- [x] Top app bar with "+" icon → launches SAF `OpenDocument` for `application/epub+zip`
- [x] On URI returned → call `BookImporter.import(uri)` → progress dialog → grid auto-refreshes via Flow
- [x] Long-press on a book → Compose `DropdownMenu` with "Remove" option
- [x] Tap on book → navigate to reader with `bookId`
- [ ] Test with the 5 EPUBs from section 9

### Phase 3 — Reader Core (3 days) ✅

**3a. Open and render (1 day)**
- [x] `ReaderViewModel` loads `BookEntity` by id, opens publication via `publicationOpener`, deserializes `lastLocatorJson` if present
- [x] `ReaderScreen` wraps `ReaderFragmentHost` from section 6.3
- [x] Locator change callback updates `BookEntity.lastLocatorJson` (debounced 500ms)
- [x] On reopen, navigator starts at the saved locator
- [x] Verify swipe page-turn works out of the box (Readium handles this)

**3b. Tap zones and chrome (1 day)**
- [x] Override Readium's tap behavior so center taps toggle chrome instead of turning pages
- [x] Left-third tap = previous page (`navigator.goBackward()`)
- [x] Right-third tap = next page (`navigator.goForward()`)
- [x] Chrome state lives in `ReaderViewModel` as `StateFlow<Boolean>`
- [x] Top bar: back arrow, book title, three icons (Aa, bookmark, hamburger). Fades in/out 200ms
- [x] Bottom bar: progress slider + location text. Fades with top bar
- [ ] When chrome hidden, status bar uses the page background color (use `WindowCompat.setDecorFitsSystemWindows`)

**3c. TOC navigation (0.5 day)**
- [x] Hamburger icon opens `TocScreen` as a slide-in route
- [x] List `publication.tableOfContents` as a flat list (titles + indent for depth)
- [x] Tap entry → `navigator.go(tocLink.locator)` → close TOC

**3d. Typography sheet (0.5 day)**
- [x] Aa icon opens `TypographySheet` as a Material `ModalBottomSheet`
- [x] Three font-size presets (small/medium/large) → apply via Readium's `EpubPreferences` (`fontSize`)
- [x] Three theme swatches (white/sepia/dark) → apply via `EpubPreferences` (`theme`)
- [x] Persist preferences in DataStore so they survive app restarts

### Phase 4 — Highlights (2 days) ✅

- [x] Configure navigator listener to capture text selection (`selectionActionModeCallback` in `EpubNavigatorFragment.Configuration` with custom "Highlight" menu item)
- [x] On selection, show a Compose `Dialog` with 4 color circles (yellow/blue/pink/orange) + Cancel (`HighlightColorPicker`)
- [x] On color tap: build a `HighlightEntity` from the selection's `Locator` + `text`, save via `HighlightRepository`
- [x] `ReaderViewModel` exposes `highlights: StateFlow<List<HighlightEntity>>` per book + `saveHighlight`, `deleteHighlight`, `updateHighlightColor`
- [x] Convert to `List<Decoration>` via `Decoration.Style.Highlight(tint, isActive)` and push to navigator via `applyDecorations("highlights")`
- [x] Tap on an existing highlight (`DecorableNavigator.Listener.onDecorationActivated`) → bottom sheet with "Change color" / "Delete" (`HighlightActionSheet`)
- [x] `HighlightsScreen`: list all highlights for current book; tap navigates back to reader and `navigator.go(locator)`

### Phase 5 — Bookmarks (1 day) ✅

- [x] Bookmark icon in top bar toggles current locator; shows filled icon when current page is bookmarked
- [x] "Is current page bookmarked" check compares `href` and `totalProgression` with epsilon matching
- [x] On bookmark add, captures snippet from `currentLocator.text.highlight` / before / after fallback, trimmed to 80 chars
- [x] Visual indicator on bookmarked page implemented as a top-right ribbon above reader content
- [x] `BookmarksScreen`: list with snippet + chapter name, tap to jump, swipe-to-delete

### Phase 6 — Polish (2 days)

- [x] Apply Kindle-style theme via Readium CSS properties + reader defaults in `KindleCss.kt`
- [x] Body font: Literata bundled as asset (`app/src/main/assets/fonts/Literata-Variable.ttf`) and registered in `EpubNavigatorFragment.Configuration`
- [x] Page margins tuned per device class (phone/tablet) and applied through `EpubPreferences.pageMargins`
- [x] Status bar matches page background (sepia / white / black) and reacts to theme/chrome visibility changes
- [x] Page-turn animation remains Readium default (no curl enabled)
- [ ] Test on a phone (API 24, 28, 34) and a tablet
- [ ] Profile cold-open of a 500-page EPUB — should be under 3 seconds
- [ ] Run `./gradlew lint` and clean up remaining warnings

### Phase 7 — Deliverables (0.5 day)

- [ ] Build release APK: `./gradlew assembleRelease` (debug-signed is fine for POC)
- [ ] Record a 2-minute demo video of the four core flows
- [ ] Write `README.md` covering setup, build, known limitations
- [ ] Write `DECISIONS.md`: why Readium, locator-based positions, what broke and how, what's missing for V1
- [ ] Commit, tag `poc-v1`, hand off

---

## 8. Kindle-Style CSS for Readium

`KindleCss.kt` — injected into the WebView via Readium's user CSS hook:

```kotlin
object KindleCss {
    val sepia = """
        :root {
            --readium-bg-color: #FBF0D9;
            --readium-text-color: #3A2E1F;
        }
        body {
            font-family: 'Literata', Georgia, serif !important;
            line-height: 1.55 !important;
            text-align: justify;
            hyphens: auto;
        }
        p { text-indent: 1.2em; margin: 0; }
        h1, h2, h3 { font-weight: 700; text-align: center; }
    """.trimIndent()
}
```

Apply via `EpubPreferences(publisherStyles = false, ...)` and the navigator's CSS API. Refer to Readium's `ReadiumCSS` docs for exact injection points — they shift slightly by version.

---

## 9. Test EPUBs

| Source | What it tests |
|---|---|
| Project Gutenberg — *Pride and Prejudice* | Vanilla long novel |
| Standard Ebooks — *The Time Machine* | Modern, well-formed EPUB 3 |
| Project Gutenberg — *Alice in Wonderland (illustrated)* | Inline images |
| O'Reilly free EPUB sampler | Code blocks, monospace, complex CSS |
| Any non-Latin EPUB (Tamil/Hindi from archive.org) | Font fallback, RTL safety |

Log any breakage in `DECISIONS.md`.

---

## 10. Known Pitfalls and Mitigations

**Readium WebView is not visually customizable beyond CSS.** Mitigation: every Kindle-style visual decision goes through `KindleCss`. Do not try to overlay native views on top of the WebView for typography effects.

**Decoration redraw can flicker on page turns.** Mitigation: push decorations once on highlight-list change, not on every locator change. Readium re-applies them per page automatically.

**Selection callback fires before the popup can position itself.** Mitigation: capture the selection rect from the callback and pass it to a Compose `Popup` with `offset` derived from the rect; do not rely on Android's default selection ActionMode (suppress it).

**SAF returns a non-persistent URI.** Mitigation: always copy into app `filesDir` (we do this in `BookImporter`).

**Some EPUBs have aggressive publisher CSS.** Mitigation: set `publisherStyles = false` in `EpubPreferences` so our Kindle CSS wins.

**Locator JSON shape varies between Readium versions.** Mitigation: do not hand-roll the JSON. Always use `Locator.toJSON()` and `Locator.fromJSON()`.

**Hilt + Fragment + Compose interop has sharp edges.** Mitigation: keep the reader as a single Activity-hosted Fragment via `AndroidFragment` in Compose; do not nest fragments.

---

## 11. Out of Scope

Cloud sync, accounts, in-app store, dictionary, TTS, in-book search, notes (beyond highlights), DRM (LCP), PDF, audiobooks, sharing, social, multi-device sync. If asked, log to `V2_WISHLIST.md`.

---

## 12. Estimated Timeline

| Phase | Duration |
|---|---|
| 0. Setup | 1d |
| 1. DB + DI | 1d |
| 2. Library + import | 2d |
| 3. Reader core | 3d |
| 4. Highlights | 2d |
| 5. Bookmarks | 1d |
| 6. Polish | 2d |
| 7. Deliverables | 0.5d |
| **Total** | **~12.5 working days (≈2.5 weeks)** |

Add 20% buffer. Plan for 3 calendar weeks.

---

## 13. Definition of Done

1. App builds and runs on Android 7.0+
2. User imports a `.epub` from device storage and sees it in the library
3. User opens a book, swipes through pages, changes font size and theme, uses the TOC
4. User long-presses text, picks a color, sees the highlight persist after restart
5. User bookmarks a page, sees it in the bookmarks list, taps it to return
6. Closing and reopening the app resumes at the exact same locator with all highlights and bookmarks intact
7. All 5 test EPUBs open without crashing
8. Demo video, README, and DECISIONS writeup are checked in
9. `./gradlew lint` is clean of errors

If any of these fail, the POC is not done.