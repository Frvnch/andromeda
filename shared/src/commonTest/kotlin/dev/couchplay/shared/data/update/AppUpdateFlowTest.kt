package dev.couchplay.shared.data.update

import dev.couchplay.shared.platform.InMemoryFileStore
import dev.couchplay.shared.platform.InMemorySecretStore
import dev.couchplay.shared.ui.CouchPlayController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdateFlowTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun parsesCategorizedChangesFromStructuredJsonAndTauriStyleNotes() {
        val rawStructured = """
            {
              "version": "1.2.0",
              "versionCode": 5,
              "pub_date": "2026-12-06T18:00:00Z",
              "notes": "[feature] Native Mac app",
              "changes": [
                {"category": "feature", "en": "Native macOS packaging", "fr": "Application native macOS"},
                {"category": "option", "en": "Check for Updates in Settings", "fr": "Bouton de mise à jour"},
                {"category": "performance", "en": "Faster TV modals", "fr": "Modales TV plus rapides"},
                {"category": "ui", "en": "Color-coded badges", "fr": "Pastilles colorées"},
                {"category": "fix", "en": "Checksum verification", "fr": "Vérification SHA-256"}
              ],
              "platforms": {
                "mac": {"downloadUrl": "https://example.com/Andromeda-macOS.zip", "sha256": "${"a".repeat(64)}", "sizeBytes": 42000000},
                "androidTv": {"downloadUrl": "https://example.com/andromeda-tv-release.apk", "sha256": "${"b".repeat(64)}", "sizeBytes": 5100000}
              }
            }
        """.trimIndent()

        val manifest = json.decodeFromString<ReleaseManifest>(rawStructured)
        val changes = manifest.resolvedChanges()
        assertEquals(5, changes.size)
        assertEquals(ReleaseChangeCategory.FEATURE, changes[0].resolvedCategory())
        assertEquals("New Feature", changes[0].resolvedCategory().label(isFrench = false))
        assertEquals("Nouveauté", changes[0].resolvedCategory().label(isFrench = true))
        assertEquals("New Option", changes[1].resolvedCategory().label(isFrench = false))
        assertEquals("Nouvelle option", changes[1].resolvedCategory().label(isFrench = true))
        assertEquals("Performance", changes[2].resolvedCategory().label(isFrench = false))
        assertEquals("Performance", changes[2].resolvedCategory().label(isFrench = true))
        assertEquals("UI & Design", changes[3].resolvedCategory().label(isFrench = false))
        assertEquals("Interface", changes[3].resolvedCategory().label(isFrench = true))
        assertEquals("Bug Fix", changes[4].resolvedCategory().label(isFrench = false))
        assertEquals("Correctif", changes[4].resolvedCategory().label(isFrench = true))
        assertEquals("New Features & Performance", manifest.summaryHighlightTag(isFrench = false))
        assertEquals("Nouveautés & Performance", manifest.summaryHighlightTag(isFrench = true))
        assertEquals("Application native macOS", changes[0].localizedDescription(isFrench = true))

        // Tauri-schema-safe fallback when `changes` array is absent and only `notes` string is present
        val notesOnly = ReleaseManifest(
            version = "1.2.1",
            versionCode = 6,
            notes = "[fix] Fixed Chromecast focus ring\n[performance] Cut cold start by 30%",
        )
        val parsed = notesOnly.resolvedChanges()
        assertEquals(2, parsed.size)
        assertEquals(ReleaseChangeCategory.FIX, parsed[0].resolvedCategory())
        assertEquals(ReleaseChangeCategory.PERFORMANCE, parsed[1].resolvedCategory())
        assertEquals("Performance & Stability", notesOnly.summaryHighlightTag(isFrench = false))
        assertEquals("Performance & Stabilité", notesOnly.summaryHighlightTag(isFrench = true))
    }

    @Test
    fun enforcesVersionCodeComparisonThrottleAndSnooze() {
        val manifest = ReleaseManifest(
            version = "1.2.0",
            versionCode = 4,
            platforms = ReleasePlatformsDto(
                mac = PlatformReleaseArtifact(downloadUrl = "https://releases.example.com/mac.zip"),
                androidTv = PlatformReleaseArtifact(downloadUrl = "https://releases.example.com/tv.apk"),
            ),
        )
        // Strictly higher versionCode triggers update; equal/lower does not
        assertNotNull(AppUpdateClient.resolveInstallableUpdate(manifest, installedVersionCode = 3, platform = UpdatePlatform.MAC))
        assertNotNull(AppUpdateClient.resolveInstallableUpdate(manifest, installedVersionCode = 3, platform = UpdatePlatform.ANDROID_TV))
        assertNull(AppUpdateClient.resolveInstallableUpdate(manifest, installedVersionCode = 4, platform = UpdatePlatform.MAC))
        assertNull(AppUpdateClient.resolveInstallableUpdate(manifest, installedVersionCode = 5, platform = UpdatePlatform.ANDROID_TV))

        val now = 10_000_000_000L
        val recent = UpdateCheckPersistence(lastAutoCheckMs = now - (12L * 60 * 60 * 1000))
        val stale = UpdateCheckPersistence(lastAutoCheckMs = now - (25L * 60 * 60 * 1000))
        assertFalse(AppUpdateClient.shouldRunAutoCheck(recent, now))
        assertTrue(AppUpdateClient.shouldRunAutoCheck(stale, now))

        val snoozed = UpdateCheckPersistence(snoozedVersionCode = 4, snoozedUntilMs = now + 3600_000L)
        assertTrue(AppUpdateClient.isSnoozed(snoozed, candidateVersionCode = 4, nowMs = now))
        assertFalse(AppUpdateClient.isSnoozed(snoozed, candidateVersionCode = 5, nowMs = now))
        assertFalse(AppUpdateClient.isSnoozed(snoozed, candidateVersionCode = 4, nowMs = now + 4000_000L))
    }

    @Test
    fun controllerTriggersModalKeepsWhatsNewDuringDownloadAndHandlesLaterAndOfflineErrors() = runBlocking {
        var failNetwork = false
        val manifestJson = """
            {
              "version": "1.2.0",
              "versionCode": 4,
              "pub_date": "2026-12-06T18:00:00Z",
              "notes": "[feature] Faster Mac updates\n[fix] Fixed subtitle sync",
              "changes": [
                {"category": "feature", "en": "Faster Mac updates", "fr": "Mises à jour Mac plus rapides"},
                {"category": "fix", "en": "Fixed subtitle sync", "fr": "Correction de synchro sous-titres"}
              ],
              "platforms": {
                "androidTv": {
                  "downloadUrl": "https://releases.example.com/andromeda-v1.2.0.apk",
                  "sha256": "${"c".repeat(64)}",
                  "sizeBytes": 5000000
                }
              }
            }
        """.trimIndent()

        val testUpdateClient = AppUpdateClient(
            fetchJsonOverride = { if (failNetwork) throw RuntimeException("offline") else manifestJson },
        )
        var allowInstallPerm = false
        val fakeUpdater = object : PlatformAppUpdater {
            override val platform: UpdatePlatform = UpdatePlatform.ANDROID_TV
            override val installedVersionName: String = "1.0.0"
            override val installedVersionCode: Int = 3
            override val manifestUrlOverride: String = "https://andromeda-cloud.test/releases/latest.json"

            override fun canInstallPackagesDirectly(): Boolean = allowInstallPerm

            override suspend fun downloadAndInstall(
                manifest: ReleaseManifest,
                artifact: PlatformReleaseArtifact,
                onProgress: (UpdateProgressEvent) -> Unit,
            ): UpdateInstallOutcome {
                onProgress(UpdateProgressEvent(UpdateInstallPhase.DOWNLOADING, 2_500_000L, 5_000_000L))
                onProgress(UpdateProgressEvent(UpdateInstallPhase.VERIFYING, 5_000_000L, 5_000_000L))
                return if (!allowInstallPerm) {
                    UpdateInstallOutcome.NeedsInstallPermission
                } else {
                    UpdateInstallOutcome.InstalledOrLaunched("Prompt opened")
                }
            }

            override suspend fun resumeInstallAfterPermission(
                onProgress: (UpdateProgressEvent) -> Unit,
            ): UpdateInstallOutcome {
                onProgress(UpdateProgressEvent(UpdateInstallPhase.INSTALLING, 5_000_000L, 5_000_000L))
                return UpdateInstallOutcome.InstalledOrLaunched("Installing update")
            }
        }

        val controller = CouchPlayController(
            stateFileStore = InMemoryFileStore(),
            secretStore = InMemorySecretStore(),
            simklCacheStore = InMemoryFileStore(),
            platformUpdater = fakeUpdater,
            updateClient = testUpdateClient,
            autoCheckUpdatesOnStartup = false,
        )

        try {
            // 1. Offline silent check fails completely silently (no modal, no error string)
            failNetwork = true
            controller.checkForUpdates(manual = false)
            waitUntil { !controller.updateUi.value.checking }
            delay(50L)
            assertFalse(controller.updateUi.value.modalVisible)
            assertNull(controller.updateUi.value.lastCheckMessage)

            // 2. Manual offline check surfaces a clean error message
            controller.checkForUpdates(manual = true)
            waitUntil { !controller.updateUi.value.checking && controller.updateUi.value.lastCheckMessage != null }
            assertFalse(controller.updateUi.value.modalVisible)
            assertTrue(controller.updateUi.value.lastCheckIsError)

            // 3. Online check triggers focus-trapped Update Available modal with categorized changes
            failNetwork = false
            controller.checkForUpdates(manual = true)
            waitUntil { !controller.updateUi.value.checking && controller.updateUi.value.modalVisible }
            val available = controller.updateUi.value
            assertTrue(available.modalVisible)
            assertEquals("1.2.0", available.availableManifest?.version)
            assertEquals(2, available.availableManifest?.resolvedChanges()?.size)
            assertEquals(UpdateInstallPhase.AVAILABLE, available.phase)

            // 4. Clicking "Later" hides modal and snoozes versionCode 4
            controller.snoozeAvailableUpdate()
            waitUntil { controller.store.getUpdateCheckPersistence().snoozedVersionCode == 4 }
            assertFalse(controller.updateUi.value.modalVisible)
            assertEquals(4, controller.store.getUpdateCheckPersistence().snoozedVersionCode)

            // 5. Manual check overrides snooze, then Update Now keeps What's New visible through download -> permission -> install
            controller.checkForUpdates(manual = true)
            waitUntil { !controller.updateUi.value.checking && controller.updateUi.value.modalVisible }
            assertTrue(controller.updateUi.value.modalVisible)

            controller.startUpdateInstall()
            waitUntil { controller.updateUi.value.phase == UpdateInstallPhase.NEEDS_PERMISSION }
            val needsPerm = controller.updateUi.value
            assertEquals(UpdateInstallPhase.NEEDS_PERMISSION, needsPerm.phase)
            assertEquals(5_000_000L, needsPerm.bytesDownloaded)
            assertNotNull(needsPerm.availableManifest) // What's New remains visible!

            allowInstallPerm = true
            controller.resumeUpdateInstallAfterPermission()
            waitUntil { controller.updateUi.value.phase == UpdateInstallPhase.INSTALLED_GUIDED }
            assertEquals(UpdateInstallPhase.INSTALLED_GUIDED, controller.updateUi.value.phase)
        } finally {
            controller.dispose()
        }
    }

    private suspend fun waitUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = dev.couchplay.shared.platform.currentTimeMillis() + timeoutMs
        while (!predicate() && dev.couchplay.shared.platform.currentTimeMillis() < deadline) {
            delay(15L)
        }
    }
}
