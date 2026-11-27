package io.github.joshuaklassen.fortykcc.ui.feature.common

import io.github.joshuaklassen.fortykcc.data.reference.ReferenceDataRepository
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceKind
import io.github.joshuaklassen.fortykcc.ui.components.SearchOption

fun ReferenceDataRepository.searchOptions(kind: ReferenceKind): List<SearchOption> =
    items(kind).map { SearchOption(key = it.key, label = it.name, iconRes = it.iconRes, group = it.group) }

/** Every edit screen exposes the same lifecycle: loading, editing, saved (close the form). */
enum class FormStatus { LOADING, EDITING, SAVING, SAVED }
