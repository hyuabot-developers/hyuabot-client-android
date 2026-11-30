package app.kobuggi.hyuabot.ui.setting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LicenseLogicTest {
    private val libraries = listOf(
        LibraryLicense("zeta", "1.0", LicenseKind.Mit, "Z", "https://z"),
        LibraryLicense("Alpha", "2.0", LicenseKind.Apache, "A", "https://a"),
        LibraryLicense("beta", "3.0", LicenseKind.Apache, "B", "https://b"),
        LibraryLicense("Play SDK", "4.0", LicenseKind.Terms, "G", "https://g"),
    )

    @Test
    fun groupsFollowKindOrderAndSortNamesIgnoringCase() {
        val groups = groupLicenses(libraries, "")
        assertEquals(listOf(LicenseKind.Apache, LicenseKind.Mit, LicenseKind.Terms), groups.map { it.kind })
        assertEquals(listOf("Alpha", "beta"), groups.first().libraries.map { it.name })
    }

    @Test
    fun queryIsTrimmedAndCaseInsensitiveAndHidesEmptyGroups() {
        val groups = groupLicenses(libraries, "  ALP ")
        assertEquals(1, groups.size)
        assertEquals(listOf("Alpha"), groups.single().libraries.map { it.name })
    }

    @Test
    fun unmatchedQueryGivesNoGroups() {
        assertTrue(groupLicenses(libraries, "nothing").isEmpty())
    }

    @Test
    fun catalogGroupsCoverEveryLibrary() {
        val total = groupLicenses(LicenseCatalog.libraries, "").sumOf { it.libraries.size }
        assertEquals(LicenseCatalog.libraries.size, total)
    }

    @Test
    fun displaySourceStripsSchemeSlashAndGitSuffix() {
        assertEquals("github.com/SnapKit/SnapKit", displaySource("https://github.com/SnapKit/SnapKit"))
        assertEquals("github.com/a/b", displaySource("http://github.com/a/b.git"))
        assertEquals("developer.android.com/jetpack/androidx", displaySource("https://developer.android.com/jetpack/androidx/"))
    }

    @Test
    fun displaySourceHidesNonUrls() {
        assertNull(displaySource("Copyright Foo"))
        assertNull(displaySource(""))
    }
}
