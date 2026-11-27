package io.github.joshuaklassen.fortykcc.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceKind
import io.github.joshuaklassen.fortykcc.data.reference.ResourceReferenceDataRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ReferenceDataTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repository = ResourceReferenceDataRepository(context)

    @Test
    fun everyKindHasEntriesWithUniqueKeys() {
        ReferenceKind.entries.forEach { kind ->
            val items = repository.items(kind)
            assertTrue("$kind is empty", items.isNotEmpty())
            assertEquals("$kind has duplicate keys", items.size, items.map { it.key }.toSet().size)
            assertTrue(items.all { it.name.isNotBlank() })
        }
    }

    @Test
    fun factionsHaveIconsGroupsAndDetachments() {
        repository.items(ReferenceKind.FACTION).forEach { faction ->
            assertNotNull("${faction.key} has no icon", faction.iconRes)
            assertTrue("${faction.key} has no super faction", !faction.group.isNullOrBlank())
            assertTrue("${faction.key} has no detachments", faction.detachments.isNotEmpty())
        }
    }

    @Test
    fun deploymentsHaveMaps() {
        repository.items(ReferenceKind.DEPLOYMENT).forEach { assertNotNull("${it.key} has no map", it.imageRes) }
    }

    @Test
    fun keysAreResourceEntryNamesAndResolveToNames() {
        assertEquals("Necrons", repository.name(ReferenceKind.FACTION, "Necrons"))
        assertEquals("Take and Hold", repository.name(ReferenceKind.PRIMARY_MISSION, "TakeAndHold"))
        assertEquals("unknown-key", repository.name(ReferenceKind.FACTION, "unknown-key"))
        assertEquals("", repository.name(ReferenceKind.FACTION, null))
    }

    /** Stable keys (decision D6) must not depend on the UI language. */
    @Test
    @Config(qualifiers = "de")
    fun keysAreTheSameInOtherLanguages() {
        val german = ResourceReferenceDataRepository(context).items(ReferenceKind.FACTION).map { it.key }.toSet()
        assertTrue(german.contains("Necrons"))
        assertTrue(german.contains("AdeptaSororitas"))
    }

    @Test
    fun missionRulesKeepLineBreaks() {
        val withRules = repository.items(ReferenceKind.PRIMARY_MISSION).filter { it.details.isNotEmpty() }
        assertTrue(withRules.isNotEmpty())
        assertTrue(withRules.none { item -> item.details.any { it.text.contains('|') } })
    }
}
