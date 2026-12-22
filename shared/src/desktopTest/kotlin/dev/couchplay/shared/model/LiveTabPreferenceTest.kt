package dev.couchplay.shared.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveTabPreferenceTest {
    @Test
    fun existingCategoryChoicesRemainIndependentOfLive() {
        val serializer = UserPreferences.serializer()
        val existing = Json.decodeFromString(serializer, """{"enabledCategories":["MOVIES"]}""")
        assertTrue(existing.showLiveTab)
        assertFalse(existing.isCategoryEnabled(ContentCategory.LIVE_SPORTS))

        val hidden = existing.copy(showLiveTab = false)
        val restored = Json.decodeFromString(serializer, Json.encodeToString(serializer, hidden))
        assertFalse(restored.showLiveTab)
        assertEquals(setOf(ContentCategory.MOVIES), restored.enabledCategories)
    }
}
