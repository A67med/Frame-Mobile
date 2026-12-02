package com.a67med.frame.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationStyleTest {
  @Test fun preferencesRoundTripAndKeepBounds() {
    val input = NavigationStyle(shape = IslandShape.Rounded, material = IslandMaterial.Frosted, labels = IslandLabels.Active,
      height = 999, intensity = -1, opacity = 12, radius = 99, margin = -7)
    assertEquals(input.copy(height = 80, intensity = 0, opacity = 40, radius = 28, margin = 0), NavigationStyle.decode(NavigationStyle.encode(input)))
    assertEquals(NavigationStyle(), NavigationStyle.decode("bad"))
    assertEquals(NavigationStyle(), NavigationStyle.decode("""{"material":"unknown"}"""))
  }

  @Test fun materialReflectsHardwareCapabilityWithoutChangingPreference() {
    val style = NavigationStyle()
    assertEquals(IslandMaterial.Solid, style.effectiveMaterial(30, true))
    assertEquals(IslandMaterial.Solid, style.effectiveMaterial(36, false))
    assertEquals(IslandMaterial.Frosted, style.effectiveMaterial(32, true))
    assertEquals(IslandMaterial.Liquid, style.effectiveMaterial(33, true))
  }
}
