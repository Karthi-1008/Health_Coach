package com.healthcoach.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Maps the icon keys sent by the Rust core (nutrients.rs) to Material icons.
 * If one of these icon names does not exist in your icons-extended version, swap it for a similar one.
 */
fun iconFor(key: String): ImageVector = when (key) {
    "flame" -> Icons.Filled.LocalFireDepartment
    "protein" -> Icons.Filled.Restaurant
    "grain" -> Icons.Filled.Grain
    "oil" -> Icons.Filled.Opacity
    "fiber" -> Icons.Filled.Grass
    "sugar" -> Icons.Filled.Cake
    "heart" -> Icons.Filled.Favorite
    "eye" -> Icons.Filled.Visibility
    "citrus", "leaf" -> Icons.Filled.Eco
    "sun" -> Icons.Filled.WbSunny
    "shield" -> Icons.Filled.Shield
    "science" -> Icons.Filled.Science
    "blood" -> Icons.Filled.Bloodtype
    "bone" -> Icons.Filled.Accessibility
    "bolt" -> Icons.Filled.Bolt
    "salt" -> Icons.Filled.Grain
    "water" -> Icons.Filled.WaterDrop
    "moon" -> Icons.Filled.Bedtime
    "walk", "steps" -> Icons.Filled.DirectionsWalk
    "scale" -> Icons.Filled.MonitorWeight
    else -> Icons.Filled.Favorite
}
