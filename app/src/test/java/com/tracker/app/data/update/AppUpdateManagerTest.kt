package com.tracker.app.data.update

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun normalizeVersionStripsPrefixAndDebugSuffix() {
        assertThat(AppUpdateManager.normalizeVersion("v1.0.2")).isEqualTo("1.0.2")
        assertThat(AppUpdateManager.normalizeVersion("V1.2.0")).isEqualTo("1.2.0")
        assertThat(AppUpdateManager.normalizeVersion("1.0.1-debug")).isEqualTo("1.0.1")
    }

    @Test
    fun compareVersionsHandlesSemanticVersions() {
        assertThat(AppUpdateManager.compareVersions("1.0.2", "1.0.1")).isGreaterThan(0)
        assertThat(AppUpdateManager.compareVersions("v1.1.0", "1.0.9")).isGreaterThan(0)
        assertThat(AppUpdateManager.compareVersions("2.0", "1.9.9")).isGreaterThan(0)
        assertThat(AppUpdateManager.compareVersions("1.0.1", "1.0.1")).isEqualTo(0)
        assertThat(AppUpdateManager.compareVersions("1.0.0", "1.0.1")).isLessThan(0)
    }
}
