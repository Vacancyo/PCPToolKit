package com.pcptoolkit.app.feature.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SandboxPrimarySelectionTest {
    private fun app(name: String) = SandboxApp(name, name, "1.0", null)

    @Test
    fun prefersRememberedPrimaryEvenWhenNotLaunchable() {
        val apps = listOf(app("a"), app("b"), app("c"))
        val selected = selectPrimaryApp(apps, "b") { it == "c" }
        assertEquals("b", selected?.packageName)
    }

    @Test
    fun fallsBackToFirstLaunchableThenFirstApp() {
        val apps = listOf(app("a"), app("b"), app("c"))
        assertEquals("b", selectPrimaryApp(apps, "missing") { it == "b" || it == "c" }?.packageName)
        assertEquals("a", selectPrimaryApp(apps, null) { false }?.packageName)
        assertEquals("a", selectPrimaryApp(apps, null) { true }?.packageName)
    }

    @Test
    fun noAppsReturnsNull() {
        assertNull(selectPrimaryApp(emptyList(), "a") { true })
    }
}
