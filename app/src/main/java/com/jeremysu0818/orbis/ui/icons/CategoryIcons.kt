package com.jeremysu0818.orbis.ui.icons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Registry mapping persisted icon keys to official Material vector icons.
 * No emoji anywhere: every glyph is a material-icons-extended vector.
 */
object CategoryIcons {

    data class IconOption(val key: String, val icon: ImageVector)

    /** All selectable icons (order = picker order). */
    val ALL: List<IconOption> = listOf(
        IconOption("food", Icons.Rounded.Restaurant),
        IconOption("transport", Icons.Rounded.DirectionsBus),
        IconOption("groceries", Icons.Rounded.ShoppingCart),
        IconOption("housing", Icons.Rounded.Home),
        IconOption("utilities", Icons.Rounded.Bolt),
        IconOption("health", Icons.Rounded.Favorite),
        IconOption("entertainment", Icons.Rounded.SportsEsports),
        IconOption("shopping", Icons.Rounded.ShoppingBag),
        IconOption("education", Icons.Rounded.School),
        IconOption("travel", Icons.Rounded.Flight),
        IconOption("subscriptions", Icons.Rounded.Subscriptions),
        IconOption("other_expense", Icons.Rounded.Category),
        IconOption("salary", Icons.Rounded.Payments),
        IconOption("bonus", Icons.Rounded.CardGiftcard),
        IconOption("investment", Icons.Rounded.TrendingUp),
        IconOption("refund", Icons.Rounded.Restore),
        IconOption("other_income", Icons.Rounded.Savings),
        IconOption("budget", Icons.Rounded.AccountBalanceWallet),
    )

    /** Resolves a persisted key, falling back to the generic category icon. */
    fun iconFor(key: String): ImageVector =
        ALL.firstOrNull { it.key == key }?.icon ?: Icons.Rounded.Category
}