package mv.mns.ngo.ui.members

import androidx.compose.runtime.compositionLocalOf
import mv.mns.ngo.R

/**
 * The words the list tools say (filter, export, one answer for many), so the same tools serve members and every
 * other group in People (owner, 2026-12-01: "every group can work with it"): members' tools keep saying "members",
 * a group's say "people". Provided with [LocalToolWords]; members' are the default.
 */
internal data class ToolWords(
    val filterMatch: Int = R.plurals.filter_match,
    val filterShowCount: Int = R.plurals.filter_show_count,
    val showWhose: Int = R.string.filter_show_whose,
    val whoCurrent: Int = R.string.filter_who_current,
    val whoFormer: Int = R.string.filter_who_former,
    val updated: Int = R.plurals.import_updated,
    val setButton: Int = R.plurals.set_answer_button,
    val setIntro: Int = R.plurals.set_answer_intro,
    val onlyEmpty: Int = R.string.set_answer_only_empty,
    val exportHeading: Int = R.string.export_heading,
    val exportFilterHeading: Int = R.string.export_filter_heading,
    val exportCount: Int = R.plurals.export_members,
    val exportWho: Int = R.string.export_members,
    val activeColumn: Int = R.string.member_current_title,
    val back: Int = R.string.back_to_members
) {
    companion object {
        /** For a group of people in People, any group: the same tools, said of people. */
        val GROUP = ToolWords(
            filterMatch = R.plurals.group_tools_match,
            filterShowCount = R.plurals.group_tools_show_count,
            showWhose = R.string.group_tools_show_whose,
            whoCurrent = R.string.group_tools_who_current,
            whoFormer = R.string.group_tools_who_former,
            updated = R.plurals.group_tools_updated,
            setButton = R.plurals.group_tools_set_button,
            setIntro = R.plurals.group_tools_set_intro,
            onlyEmpty = R.string.group_tools_only_empty,
            exportHeading = R.string.group_tools_export_heading,
            exportFilterHeading = R.string.group_tools_export_filter_heading,
            exportCount = R.plurals.group_tools_export_count,
            exportWho = R.string.group_tools_export_who,
            activeColumn = R.string.group_tools_who_current,
            back = R.string.group_tools_back
        )
    }
}

internal val LocalToolWords = compositionLocalOf { ToolWords() }
