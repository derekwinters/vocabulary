package com.derekwinters.vocabulary.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.ui.icons.TabIcons
import com.derekwinters.vocabulary.ui.review.ReviewModels

/**
 * HOME-001: the bottom navigation bar's four items, in bar order. Every item has its [label],
 * always shown (HOME-001 invariant); [selectedIcon] and [icon] are its icon when selected and
 * not.
 */
enum class TopTab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    TODAY(Routes.TODAY, "Today", Icons.Outlined.Home, Icons.Filled.Home),
    REVIEW(Routes.REVIEW, "Review", Icons.Outlined.ThumbUp, Icons.Filled.ThumbUp),
    PROGRESS(Routes.PROGRESS, "Progress", TabIcons.ShowChartOutlined, TabIcons.ShowChartFilled),
    SETTINGS(Routes.SETTINGS, "Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
    ;

    companion object {
        /** The tab whose screen [route] is, or null for a screen opened above a tab (no bar). */
        fun forRoute(route: String?): TopTab? = entries.firstOrNull { it.route == route }

        /** Identifies an item of the bar in tests. */
        fun testTag(tab: TopTab): String = "tab-${tab.route}"
    }
}

/**
 * HOME-001: the bottom bar, with [selected] highlighted. The Review item carries a badge with
 * [reviewDueCount] when it is above 0, capped at "99+" (REVIEW-005).
 */
@Composable
fun VocabularyBottomBar(selected: TopTab, onSelect: (TopTab) -> Unit, reviewDueCount: Int = 0) {
    NavigationBar {
        TopTab.entries.forEach { tab ->
            val isSelected = tab == selected
            val badge = if (tab == TopTab.REVIEW) ReviewModels.badgeText(reviewDueCount) else null
            // The bar item clears its icon's semantics, so the badge is spoken with the label.
            val badgeDescription = badge?.let {
                "${tab.label}, " + pluralStringResource(R.plurals.review_badge_description, reviewDueCount, it)
            }
            NavigationBarItem(
                selected = isSelected,
                onClick = { onSelect(tab) },
                icon = {
                    BadgedBox(badge = { if (badge != null) Badge { Text(badge) } }) {
                        Icon(if (isSelected) tab.selectedIcon else tab.icon, contentDescription = null)
                    }
                },
                // HOME-001 invariant: the label is shown on every item, selected or not.
                label = { Text(tab.label) },
                alwaysShowLabel = true,
                modifier = Modifier
                    .testTag(TopTab.testTag(tab))
                    .then(
                        if (badgeDescription != null) {
                            Modifier.semantics { contentDescription = badgeDescription }
                        } else {
                            Modifier
                        },
                    ),
            )
        }
    }
}
