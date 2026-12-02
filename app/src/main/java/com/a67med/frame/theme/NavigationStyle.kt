/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.a67med.frame.theme

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class IslandShape(val label: String) { Capsule("Floating capsule"), Rounded("Floating rounded rectangle"), Edge("Edge-to-edge") }
enum class IslandMaterial(val label: String) { Solid("Solid"), Frosted("Frosted glass"), Liquid("Liquid glass") }
enum class IslandIndicator(val label: String) { Pill("Pill"), Dot("Dot"), Tint("Icon tint") }
enum class IslandLabels(val label: String) { Always("Always"), Active("Active only"), Hidden("Hidden") }

@Serializable
data class NavigationStyle(
  val shape: IslandShape = IslandShape.Capsule,
  val material: IslandMaterial = IslandMaterial.Liquid,
  val indicator: IslandIndicator = IslandIndicator.Pill,
  val labels: IslandLabels = IslandLabels.Always,
  val intensity: Int = 25,
  val opacity: Int = 66,
  val blur: Int = 16,
  val height: Int = 60,
  val radius: Int = 18,
  val margin: Int = 16,
  val highlight: Int = 18,
) {
  fun normalized() = copy(
    intensity = intensity.coerceIn(0, 100), opacity = opacity.coerceIn(40, 100), blur = blur.coerceIn(0, 32),
    height = height.coerceIn(48, 80), radius = radius.coerceIn(2, 28), margin = margin.coerceIn(0, 32),
    highlight = highlight.coerceIn(0, 100),
  )

  fun effectiveMaterial(api: Int, supportsEffects: Boolean) = when {
    api < 31 || !supportsEffects -> IslandMaterial.Solid
    api < 33 && material == IslandMaterial.Liquid -> IslandMaterial.Frosted
    else -> material
  }

  companion object {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    fun encode(style: NavigationStyle) = json.encodeToString(style.normalized())
    fun decode(raw: String) = runCatching { json.decodeFromString<NavigationStyle>(raw).normalized() }.getOrDefault(NavigationStyle())
  }
}
