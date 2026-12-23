package io.thernal.otto.desktop.layout

import java.awt.Rectangle
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

class DeskLayoutTest {
    private val node = Preferences.userRoot().node("io/thernal/otto/desktop-test/${System.nanoTime()}")

    @AfterTest
    fun forget() {
        node.removeNode()
    }

    @Test
    fun `the frame comes back from the preferences`() {
        assertNull(DeskLayout(node).frame)
        val frame = WindowFrame(10, 20, 1280, 828, isMaximised = true)
        DeskLayout(node).saveFrame(frame)
        assertEquals(frame, DeskLayout(node).frame)
    }

    @Test
    fun `a drag writes once it settles, and a quit writes at once`() {
        val layout = DeskLayout(node, CoroutineScope(Dispatchers.Default), debounce = 100.milliseconds)
        repeat(DRAGS) { layout.saveFrame(WindowFrame(it, 0, 1280, 828)) }
        assertNull(DeskLayout(node).frame)
        Thread.sleep(SETTLE_MS)
        assertEquals(DRAGS - 1, DeskLayout(node).frame?.x)
        layout.saveFrame(WindowFrame(500, 0, 1280, 828))
        layout.flush()
        assertEquals(500, DeskLayout(node).frame?.x)
    }

    @Test
    fun `a frame is restored only inside a connected screen`() {
        val screens = listOf(Rectangle(0, 0, 1920, 1080), Rectangle(1920, 0, 1280, 800))
        assertTrue(WindowFrame(100, 100, 1280, 828).fits(screens))
        assertTrue(WindowFrame(2000, 10, 1000, 700).fits(screens))
        assertFalse(WindowFrame(3000, 100, 1280, 828).fits(screens))
        assertFalse(WindowFrame(100, 100, 1280, 828).fits(emptyList()))
    }

    private companion object {
        const val DRAGS = 20
        const val SETTLE_MS = 600L
    }
}
