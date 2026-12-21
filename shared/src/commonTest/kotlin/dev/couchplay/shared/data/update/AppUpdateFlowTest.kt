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
import kotlin.test.assertIs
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
    fun parsesCategorizedChangesAndMultiPlatformNativeDesktopSchema() {
        val rawStructured = """
            {
              "version": "1.2.0",
              "versionCode": 7,
              "pub_date": "2026-12-06T18:00:00Z",
              "notes": "[feature] Native Windows & Mac app",
              "changes": [
                {"category": "feature", "en": "Native Windows desktop app", "fr": "Application native Windows"},
                {"category": "option", "en": "Check for Updates in Settings", "fr": "Bouton de mise à jour"},
                {"category": "performance", "en": "Faster TV modals", "fr": "Modales TV plus rapides"},
                {"category": "ui", "en": "Color-coded badges", "fr": "Pastilles colorées"},
                {"category": "fix", "en": "Checksum verification", "fr": "Vérification SHA-256"}
              ],
              "platforms": {
                "mac": {"url": "https://example.com/Andromeda-macOS.zip", "downloadUrl": "https://example.com/Andromeda-macOS.zip", "dmgUrl": "https://example.com/Andromeda-macOS.dmg", "sha256": "${"a".repeat(64)}", "signature": "bWFjLXNpZw==", "sizeBytes": 42000000},
                "darwin-aarch64": {"url": "https://example.com/Andromeda-macOS.zip", "signature": "bWFjLXNpZw=="},
                "windows": {"url": "https://example.com/Andromeda-Windows-Setup.exe", "downloadUrl": "https://example.com/Andromeda-Windows-Setup.exe", "sha256": "${"c".repeat(64)}", "signature": "d2luLXNpZw==", "sizeBytes": 58000000},
                "windows-x86_64": {"url": "https://example.com/Andromeda-Windows-Setup.exe", "signature": "d2luLXNpZw=="},
                "androidTv": {"version": "1.2.0", "versionCode": 7, "downloadUrl": "https://example.com/Andromeda-TV.apk", "latestUrl": "https://github.com/Frvnch/andromeda/releases/latest/download/Andromeda-TV.apk", "sha256": "${"b".repeat(64)}", "sizeBytes": 5100000}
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
        assertEquals("UI & Design", changes[3].resolvedCategory().label(isFrench = false))
        assertEquals("Interface", changes[3].resolvedCategory().label(isFrench = true))
        assertEquals("Bug Fix", changes[4].resolvedCategory().label(isFrench = false))
        assertEquals("Correctif", changes[4].resolvedCategory().label(isFrench = true))
        assertEquals("New Features & Performance", manifest.summaryHighlightTag(isFrench = false))
        assertEquals("Nouveautés & Performance", manifest.summaryHighlightTag(isFrench = true))
        assertEquals("Application native Windows", changes[0].localizedDescription(isFrench = true))

        // Verify all 3 native platforms resolve cleanly
        assertEquals("https://example.com/Andromeda-macOS.zip", manifest.artifactFor(UpdatePlatform.MAC)?.primaryDownloadUrl())
        assertEquals("https://example.com/Andromeda-Windows-Setup.exe", manifest.artifactFor(UpdatePlatform.WINDOWS)?.primaryDownloadUrl())
        assertEquals("https://example.com/Andromeda-TV.apk", manifest.artifactFor(UpdatePlatform.ANDROID_TV)?.primaryDownloadUrl())

        // Verify arch-only native schema fallback (`darwin-aarch64` / `windows-x86_64`) works even without `mac`/`windows` keys
        val archOnlyJson = """
            {
              "version": "1.3.0",
              "versionCode": 8,
              "notes": "[fix] Fixed Chromecast focus ring\n[performance] Cut cold start by 30%",
              "platforms": {
                "darwin-aarch64": {"url": "https://example.com/mac-arm64.zip", "signature": "sig1"},
                "windows-x86_64": {"url": "https://example.com/win-x64.exe", "signature": "sig2"}
              }
            }
        """.trimIndent()
        val archOnly = json.decodeFromString<ReleaseManifest>(archOnlyJson)
        assertEquals("https://example.com/mac-arm64.zip", archOnly.artifactFor(UpdatePlatform.MAC)?.primaryDownloadUrl())
        assertEquals("https://example.com/win-x64.exe", archOnly.artifactFor(UpdatePlatform.WINDOWS)?.primaryDownloadUrl())
        assertEquals("Performance & Stability", archOnly.summaryHighlightTag(isFrench = false))
    }

    @Test
    fun enforcesVersionCodeSemverFallbackCacheBustingAndMultiSourceFallback() = runBlocking {
        val manifest = ReleaseManifest(
            version = "1.2.0",
            versionCode = 4,
            platforms = ReleasePlatformsDto(
                mac = PlatformReleaseArtifact(downloadUrl = "https://releases.example.com/mac.zip"),
                windows = PlatformReleaseArtifact(downloadUrl = "https://releases.example.com/win.exe"),
                androidTv = PlatformReleaseArtifact(downloadUrl = "https://releases.example.com/Andromeda-TV.apk"),
            ),
        )
        // Strictly higher versionCode triggers update; equal versionCode falls back to semver; lower does not
        assertNotNull(AppUpdateClient.resolveInstallableUpdate(manifest, installedVersionCode = 3, platform = UpdatePlatform.MAC))
        assertNotNull(AppUpdateClient.resolveInstallableUpdate(manifest, installedVersionCode = 3, platform = UpdatePlatform.WINDOWS))
        assertNotNull(AppUpdateClient.resolveInstallableUpdate(manifest, installedVersionCode = 3, platform = UpdatePlatform.ANDROID_TV))
        assertNull(AppUpdateClient.resolveInstallableUpdate(manifest, installedVersionCode = 4, installedVersionName = "1.2.0", platform = UpdatePlatform.MAC))
        assertNotNull(AppUpdateClient.resolveInstallableUpdate(manifest, installedVersionCode = 4, installedVersionName = "1.1.9", platform = UpdatePlatform.WINDOWS))
        assertNull(AppUpdateClient.resolveInstallableUpdate(manifest, installedVersionCode = 5, platform = UpdatePlatform.ANDROID_TV))

        // Cache-busting appends ?t=, skips stale manifests, and always selects freshest downloadable release across sources
        val seenUrls = mutableListOf<String>()
        val client = AppUpdateClient(
            nowMsProvider = { 1700000000000L },
            fetchJsonOverride = { url ->
                seenUrls += url
                if (url.startsWith("https://primary.test")) {
                    """{"version":"1.1.0","versionCode":6,"platforms":{"windows":{"downloadUrl":"https://stale.example.com/old.exe"}}}"""
                } else {
                    """{"version":"1.2.0","versionCode":7,"platforms":{"windows":{"downloadUrl":"https://github.com/Frvnch/andromeda/releases/download/v1.2.0/Andromeda-Windows-Setup.exe"}}}"""
                }
            },
        )
        val best = client.fetchBestManifest(
            listOf("https://primary.test/latest.json", "https://fallback.test/latest.json"),
            UpdatePlatform.WINDOWS,
        )
        val ok = assertIs<ManifestFetchResult.Success>(best)
        assertTrue(seenUrls.all { it.contains("t=1700000000000") })
        assertEquals("https://fallback.test/latest.json", ok.sourceUrl)
        assertTrue(ok.manifest.artifactFor(UpdatePlatform.WINDOWS)?.isDownloadable() == true)

        val now = 10_000_000_000L
        val recent = UpdateCheckPersistence(lastAutoCheckMs = now - (15L * 60 * 1000))
        val stale = UpdateCheckPersistence(lastAutoCheckMs = now - (2L * 60 * 60 * 1000))
        assertFalse(AppUpdateClient.shouldRunAutoCheck(recent, now))
        assertTrue(AppUpdateClient.shouldRunAutoCheck(stale, now))

        val snoozed = UpdateCheckPersistence(snoozedVersionCode = 4, snoozedUntilMs = now + 3600_000L)
        assertTrue(AppUpdateClient.isSnoozed(snoozed, candidateVersionCode = 4, nowMs = now))
        assertFalse(AppUpdateClient.isSnoozed(snoozed, candidateVersionCode = 5, nowMs = now))
        assertFalse(AppUpdateClient.isSnoozed(snoozed, candidateVersionCode = 4, nowMs = now + 4000_000L))
    }

    @Test
    fun controllerTriggersModalKeepsWhatsNewDuringDownloadAndHandlesSettingsInlineUpdateAndNativeErrors() = runBlocking {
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
                  "version": "1.2.0",
                  "versionCode": 4,
                  "downloadUrl": "https://releases.example.com/Andromeda-TV.apk",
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

            // 2. Manual offline check surfaces a clean diagnostic error message (never silent!)
            controller.checkForUpdates(manual = true)
            waitUntil { !controller.updateUi.value.checking && controller.updateUi.value.lastCheckIsError }
            assertFalse(controller.updateUi.value.modalVisible)
            assertTrue(controller.updateUi.value.lastCheckIsError)
            assertTrue(controller.updateUi.value.lastCheckMessage?.contains("offline", ignoreCase = true) == true)

            // 3. Online check triggers focus-trapped Update Available modal with categorized changes + inline Settings state
            failNetwork = false
            controller.checkForUpdates(manual = true)
            waitUntil { !controller.updateUi.value.checking && controller.updateUi.value.modalVisible }
            val available = controller.updateUi.value
            assertTrue(available.modalVisible)
            assertTrue(available.hasInstallableUpdate)
            assertEquals("1.2.0", available.availableManifest?.version)
            assertEquals(2, available.availableManifest?.resolvedChanges()?.size)
            assertEquals(UpdateInstallPhase.AVAILABLE, available.phase)

            // 4. Clicking "Later" hides modal, snoozes versionCode 4, AND keeps inline "Update Now (v1.2.0)" available in Settings
            controller.snoozeAvailableUpdate()
            waitUntil { controller.store.getUpdateCheckPersistence().snoozedVersionCode == 4 }
            assertFalse(controller.updateUi.value.modalVisible)
            assertTrue(controller.updateUi.value.hasInstallableUpdate)
            assertEquals(4, controller.store.getUpdateCheckPersistence().snoozedVersionCode)

            // 5. Clicking inline "Update Now (v1.2.0)" in Settings re-opens modal immediately
            controller.openAvailableUpdateModal()
            assertTrue(controller.updateUi.value.modalVisible)

            // 6. Update Now checks Android TV install permission FIRST (before downloading), then auto-downloads & installs once granted
            controller.startUpdateInstall()
            waitUntil { controller.updateUi.value.phase == UpdateInstallPhase.NEEDS_PERMISSION }
            val needsPerm = controller.updateUi.value
            assertEquals(UpdateInstallPhase.NEEDS_PERMISSION, needsPerm.phase)
            assertEquals(0L, needsPerm.bytesDownloaded)
            assertNotNull(needsPerm.availableManifest)

            allowInstallPerm = true
            controller.resumeUpdateInstallAfterPermission()
            waitUntil { controller.updateUi.value.phase == UpdateInstallPhase.INSTALLED_GUIDED }
            assertEquals(UpdateInstallPhase.INSTALLED_GUIDED, controller.updateUi.value.phase)
            assertEquals(5_000_000L, controller.updateUi.value.bytesDownloaded)

            // 7. Native PackageInstaller conflict/error propagates directly into modal ERROR phase
            controller.onNativeInstallResult(false, "Signature mismatch with currently installed build.")
            assertEquals(UpdateInstallPhase.ERROR, controller.updateUi.value.phase)
            assertTrue(controller.updateUi.value.errorMessage?.contains("Signature mismatch") == true)
        } finally {
            controller.dispose()
        }
    }

    @Test
    fun silentManifestStagesInBackgroundOnDesktopWithoutOpeningModal() = runBlocking {
        val silentManifestJson = """
            {
              "version": "1.3.5",
              "versionCode": 20,
              "pub_date": "2026-12-21T21:00:00Z",
              "silent": true,
              "notes": "[fix] Small background patch",
              "platforms": {
                "mac": {
                  "downloadUrl": "https://releases.example.com/Andromeda-macOS.zip",
                  "sha256": "${"a".repeat(64)}",
                  "signature": "c2ln",
                  "sizeBytes": 42000000
                }
              }
            }
        """.trimIndent()

        var silentStageCount = 0
        val fakeMacUpdater = object : PlatformAppUpdater {
            override val platform: UpdatePlatform = UpdatePlatform.MAC
            override val installedVersionName: String = "1.3.4"
            override val installedVersionCode: Int = 19
            override val manifestUrlOverride: String = "https://updates.example.com/latest.json"

            override suspend fun downloadAndInstall(
                manifest: ReleaseManifest,
                artifact: PlatformReleaseArtifact,
                onProgress: (UpdateProgressEvent) -> Unit,
            ): UpdateInstallOutcome = UpdateInstallOutcome.InstalledOrLaunched()

            override suspend fun stageSilentUpdate(
                manifest: ReleaseManifest,
                artifact: PlatformReleaseArtifact,
            ): Boolean {
                silentStageCount += 1
                return true
            }
        }

        val controller = CouchPlayController(
            stateFileStore = InMemoryFileStore(),
            secretStore = InMemorySecretStore(),
            simklCacheStore = InMemoryFileStore(),
            platformUpdater = fakeMacUpdater,
            updateClient = AppUpdateClient(fetchJsonOverride = { silentManifestJson }),
        )
        try {
            // Auto check with silent=true must NOT open modal, and must stage silently in the background.
            controller.checkForUpdates(manual = false, bypassThrottle = true)
            waitUntil { silentStageCount == 1 }
            assertFalse(controller.updateUi.value.modalVisible)
            assertTrue(controller.updateUi.value.hasInstallableUpdate)
            assertTrue(controller.updateUi.value.availableManifest?.silent == true)
            assertEquals(1, silentStageCount)

            // Manual check from Settings still opens the modal so the user can update immediately if desired.
            controller.checkForUpdates(manual = true)
            waitUntil { controller.updateUi.value.modalVisible }
            assertTrue(controller.updateUi.value.modalVisible)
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
