package io.thernal.otto.buildlogic

import io.thernal.otto.buildlogic.git.restoreExecutableBits
import io.thernal.otto.buildlogic.git.withHooksPath
import io.thernal.otto.buildlogic.git.withReportMergeDriver
import io.thernal.otto.buildlogic.modules.KitModules
import io.thernal.otto.buildlogic.modules.kitModules
import io.thernal.otto.buildlogic.quality.annotate
import io.thernal.otto.buildlogic.quality.clearDetektTodos
import io.thernal.otto.buildlogic.quality.fileBlocks
import io.thernal.otto.buildlogic.quality.isCountedJvmAnalysis
import io.thernal.otto.buildlogic.quality.isCountedMultiplatformAnalysis
import io.thernal.otto.buildlogic.quality.mergeBaseline
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DetektPipelineTest {
    @Test
    fun `counts each multiplatform source once`() {
        listOf("detektMainAndroid", "detektHostTestAndroid", "detektIosMainSourceSet", "detektAppleTestSourceSet")
            .forEach { assertTrue(isCountedMultiplatformAnalysis(it), it) }
        listOf("detekt", "detektCommonMainSourceSet", "detektAndroidMainSourceSet", "detektAndroidHostTestSourceSet")
            .forEach { assertFalse(isCountedMultiplatformAnalysis(it), it) }
    }

    @Test
    fun `counts the JVM compilations only`() {
        assertTrue(isCountedJvmAnalysis("detektMain"))
        assertTrue(isCountedJvmAnalysis("detektTest"))
        assertFalse(isCountedJvmAnalysis("detektMainSourceSet"))
        assertFalse(isCountedJvmAnalysis("detekt"))
    }

    @Test
    fun `clears markers and leaves clean files alone`() {
        assertEquals("val a = 1\nval b = 2\n", clearDetektTodos("val a = 1 // TODO: Detekt [MagicNumber: x]\nval b = 2\n"))
        assertNull(clearDetektTodos("val a = 1\n"))
    }

    @Test
    fun `annotation replaces an old marker and sorts labels`() {
        val annotated = annotate("a // TODO: Detekt [Old]\nb\n", mapOf(1 to setOf("Z: z", "A: a")))
        assertEquals("a // TODO: Detekt [A: a, Z: z]\nb\n", annotated)
    }

    @Test
    fun `a scoped merge replaces only scanned files and drops stale ones`() {
        val previous = mapOf("/a.kt" to "<file name=\"/a.kt\">old</file>", "/b.kt" to "B", "/gone.kt" to "G")
        val merged = mergeBaseline(
            previous = previous,
            fresh = mapOf("/a.kt" to "<file name=\"/a.kt\">new</file>"),
            scanned = setOf("/a.kt", "/clean.kt"),
            stale = setOf("/gone.kt"),
        )
        assertTrue("new" in merged)
        assertFalse("old" in merged)
        assertTrue("B" in merged)
        assertFalse("G" in merged)
    }

    @Test
    fun `a full merge replaces everything`() {
        val merged = mergeBaseline(mapOf("/b.kt" to "B"), mapOf("/a.kt" to "A"), scanned = null, stale = emptySet())
        assertTrue("A" in merged)
        assertFalse("B" in merged)
    }

    @Test
    fun `report paths become absolute`() {
        val root = File("/repo")
        val blocks = fileBlocks("<file name=\"src/A.kt\">\n</file>") { resolveAgainst(root, it).path }
        val (path, block) = blocks.entries.single()
        assertEquals(File("/repo/src/A.kt").canonicalPath, path)
        assertTrue("name=\"$path\"" in block)
    }

    @Test
    fun `hooks path is added, rewritten, or left alone`() {
        assertEquals("[core]\n\thooksPath = .githooks\n", withHooksPath(""))
        assertEquals("[core]\n\thooksPath = .githooks\n", withHooksPath("[core]\n\thooksPath = hooks\n"))
        assertNull(withHooksPath("[core]\n\thooksPath = .githooks\n"))
    }

    @Test
    fun `the report merge driver is declared once`() {
        val once = withReportMergeDriver("[core]\n\tbare = false")!!
        assertTrue("[merge \"generated-report\"]" in once)
        assertTrue("driver = true" in once)
        assertNull(withReportMergeDriver(once))
    }

    @Test
    fun `hooks and scripts become executable again`() {
        val root = kotlin.io.path.createTempDirectory("exec").toFile()
        val hook = root.resolve(".githooks").apply { mkdirs() }.resolve("pre-commit").apply { writeText("#!/bin/sh") }
        val script = root.resolve("scripts").apply { mkdirs() }.resolve("a.sh").apply { writeText("#!/bin/sh") }
        val other = root.resolve("scripts/readme.txt").apply { writeText("x") }
        listOf(hook, script, other).forEach { it.setExecutable(false, false) }

        restoreExecutableBits(root)

        assertTrue(hook.canExecute())
        assertTrue(script.canExecute())
        assertFalse(other.canExecute())
        root.deleteRecursively()
    }

    @Test
    fun `without part lines, kit modules come from the lock's module maps`() {
        val lock = """
            [storage-kit]
            map package io.thernal.storagekit com.example.app
            map module :storage :core:storage
            map alias storagekit app
            [build-kit]
            map package io.thernal.otto com.example.app
        """.trimIndent()
        val modules = kitModules(lock)

        assertEquals(setOf(":core:storage"), modules.prefixes)
        assertTrue(modules.contains(":core:storage:impl"))
        assertTrue(modules.contains(":core:storage"))
        assertFalse(modules.contains(":core:storagex:impl"))
        assertFalse(modules.contains(":features:profile:impl"))
        assertEquals(KitModules(emptySet(), emptySet()), kitModules(null))
    }

    @Test
    fun `part lines name exact modules, so an app module below a kit part stays the app's`() {
        val lock = """
            [arch-kit]
            map module :core :core
            part core/domain
            part core/presentation/api
            [storage-kit]
            map module :storage :core:storage
        """.trimIndent()
        val modules = kitModules(lock)

        assertTrue(modules.contains(":core:domain"))
        assertTrue(modules.contains(":core:presentation:api"))
        assertFalse(modules.contains(":core:domain:wiring"))
        assertFalse(modules.contains(":core:logging:impl"))
        assertTrue(modules.contains(":core:storage:api"))
    }
}
