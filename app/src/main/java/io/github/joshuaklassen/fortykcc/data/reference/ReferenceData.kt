package io.github.joshuaklassen.fortykcc.data.reference

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import androidx.annotation.ArrayRes
import androidx.annotation.DrawableRes
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.joshuaklassen.fortykcc.R
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class ReferenceKind(@param:ArrayRes val dataArray: Int, @param:ArrayRes val headerArray: Int) {
    FACTION(R.array.Factions, R.array.FactionsHeader),
    PRIMARY_MISSION(R.array.PrimaryMissions, R.array.PrimaryMissionHeader),
    DEPLOYMENT(R.array.Deployments, R.array.DeploymentHeader),
}

data class ReferenceDetail(val label: String, val text: String)

/**
 * One faction, mission or deployment. [key] is the resource entry name of its array
 * (e.g. `Necrons`), which stays the same in every language (decision D6).
 */
data class ReferenceItem(
    val kind: ReferenceKind,
    val key: String,
    val name: String,
    @param:DrawableRes val iconRes: Int? = null,
    @param:DrawableRes val imageRes: Int? = null,
    val group: String? = null,
    val detachments: List<String> = emptyList(),
    val details: List<ReferenceDetail> = emptyList(),
)

interface ReferenceDataRepository {
    fun items(kind: ReferenceKind): List<ReferenceItem>
    fun item(kind: ReferenceKind, key: String?): ReferenceItem? =
        key?.let { k -> items(kind).firstOrNull { it.key == k } }

    /** Display name for [key], falling back to the key itself if it is unknown. */
    fun name(kind: ReferenceKind, key: String?): String = key?.let { item(kind, it)?.name ?: it }.orEmpty()
}

@Singleton
class ResourceReferenceDataRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ReferenceDataRepository {
    private val cache = ConcurrentHashMap<Pair<Locale, ReferenceKind>, List<ReferenceItem>>()

    override fun items(kind: ReferenceKind): List<ReferenceItem> {
        val resources = context.resources
        val locale = resources.configuration.locales[0]
        return cache.getOrPut(locale to kind) { ReferenceDataParser.parse(resources, kind) }
    }
}

/** Reads the reference arrays in res/values. Separate from the repository so tests can use it directly. */
object ReferenceDataParser {
    private const val LINE_SEPARATOR = "|"
    private const val NOT_APPLICABLE = "N/A"

    @SuppressLint("Recycle") // recycled in finally blocks
    fun parse(resources: Resources, kind: ReferenceKind): List<ReferenceItem> {
        val headers = resources.getStringArray(kind.headerArray)
        val entries = resources.obtainTypedArray(kind.dataArray)
        try {
            return (0 until entries.length()).mapNotNull { index ->
                val entryId = entries.getResourceId(index, 0)
                if (entryId == 0) null else parseEntry(resources, kind, entryId, headers)
            }.sortedBy { it.name.lowercase() }
        } finally {
            entries.recycle()
        }
    }

    @SuppressLint("Recycle")
    private fun parseEntry(
        resources: Resources,
        kind: ReferenceKind,
        entryId: Int,
        headers: Array<String>,
    ): ReferenceItem? {
        val key = resources.getResourceEntryName(entryId)
        val values = resources.obtainTypedArray(entryId)
        try {
            val name = values.getString(0) ?: return null
            var iconRes: Int? = null
            var group: String? = null
            var detachments = emptyList<String>()
            val details = mutableListOf<ReferenceDetail>()
            for (i in 1 until values.length()) {
                val label = headers.getOrNull(i - 1).orEmpty()
                val resId = values.getResourceId(i, 0)
                if (resId != 0 && resources.getResourceTypeName(resId) == "drawable") {
                    iconRes = resId
                    continue
                }
                val text = values.getString(i)?.trim().orEmpty()
                when {
                    kind == ReferenceKind.FACTION && i == 2 -> group = text
                    kind == ReferenceKind.FACTION && i == 3 ->
                        detachments = text.split(LINE_SEPARATOR).map(String::trim).filter(String::isNotEmpty)
                    text.isNotEmpty() && text != NOT_APPLICABLE ->
                        details += ReferenceDetail(label, text.replace(LINE_SEPARATOR, "\n"))
                }
            }
            val isMap = kind == ReferenceKind.DEPLOYMENT
            return ReferenceItem(
                kind = kind,
                key = key,
                name = name,
                iconRes = if (isMap) null else iconRes,
                imageRes = if (isMap) iconRes else null,
                group = group,
                detachments = detachments,
                details = details,
            )
        } finally {
            values.recycle()
        }
    }
}
