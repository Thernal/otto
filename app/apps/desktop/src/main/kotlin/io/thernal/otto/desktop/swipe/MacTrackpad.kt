package io.thernal.otto.desktop.swipe

import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure

/**
 * The trackpad as macOS tells it, before the window's views: Java's wheel events say neither when the fingers touch nor
 * when they are up, and a swipe is let go only then. [listen] puts AppKit's own monitor on the scrolls of one window;
 * a step the listener takes goes nowhere else.
 */
internal object MacTrackpad {
    private val objc by lazy { NativeLibrary.getInstance("objc") }
    private val system by lazy { NativeLibrary.getInstance("System") }
    private val send: Function by lazy { objc.getFunction("objc_msgSend") }

    /** Hears the scrolls of the window [handle] (its `NSWindow`) until the returned is called. */
    fun listen(
        handle: Long,
        onStep: (step: ScrollStep, x: Float, fromBottom: Float) -> Boolean,
    ): () -> Unit {
        val listener = Listener(handle, onStep)
        onMain(listener::start)
        return { onMain(listener::stop) }
    }

    /** The trackpad's tick under the fingers; nothing on one that has none. */
    fun tick() {
        val performer = ask(type("NSHapticFeedbackManager"), "defaultPerformer") ?: return
        send.invokeVoid(arrayOf(performer, name("performFeedbackPattern:performanceTime:"), HAPTIC_ALIGNMENT, HAPTIC_NOW))
    }

    /** Whether the owner asked the system for less motion. */
    fun isMotionReduced(): Boolean {
        val workspace = ask(type("NSWorkspace"), "sharedWorkspace") ?: return false
        return isTrue(workspace, "accessibilityDisplayShouldReduceMotion")
    }

    private class Listener(
        private val handle: Long,
        private val onStep: (step: ScrollStep, x: Float, fromBottom: Float) -> Boolean,
    ) {
        // The system keeps only the block's address: these must live as long as it listens.
        private val hear = object : Hear {
            override fun invoke(
                block: Pointer?,
                event: Pointer?,
            ): Pointer? {
                val isTaken = event != null && runCatching { isTaken(event) }.getOrDefault(false)
                return if (isTaken) null else event
            }
        }
        private val descriptor = Memory(DESCRIPTOR_SIZE).apply {
            setLong(0, 0)
            setLong(LONG, BLOCK_SIZE)
        }

        /** An Objective-C block by hand: its class, flags, function and descriptor. */
        private val block = Memory(BLOCK_SIZE).apply {
            setPointer(0, system.getGlobalVariableAddress("_NSConcreteGlobalBlock"))
            setInt(LONG, BLOCK_IS_GLOBAL)
            setInt(LONG + INT, 0)
            setPointer(LONG * 2, com.sun.jna.CallbackReference.getFunctionPointer(hear))
            setPointer(LONG * 3, descriptor)
        }
        private var monitor: Pointer? = null

        fun start() {
            val made = send.invokePointer(arrayOf(type("NSEvent"), name("addLocalMonitorForEventsMatchingMask:handler:"), SCROLL_MASK, block))
            monitor = made?.let { ask(it, "retain") }
        }

        fun stop() {
            val made = monitor ?: return
            monitor = null
            send.invokeVoid(arrayOf(type("NSEvent"), name("removeMonitor:"), made))
            send.invokeVoid(arrayOf(made, name("release")))
        }

        private fun isTaken(event: Pointer): Boolean {
            if (Pointer.nativeValue(ask(event, "window")) != handle) return false
            val step = ScrollStep(
                dx = number(event, "scrollingDeltaX"),
                dy = number(event, "scrollingDeltaY"),
                phase = phaseOf(event),
            )
            val at = send.invoke(PointByValue::class.java, arrayOf(event, name("locationInWindow"))) as PointByValue
            return onStep(step, at.x.toFloat(), at.y.toFloat())
        }

        private fun phaseOf(event: Pointer): ScrollPhase {
            val phase = send.invokeLong(arrayOf(event, name("phase")))
            return when {
                send.invokeLong(arrayOf(event, name("momentumPhase"))) != 0L -> ScrollPhase.Momentum
                phase and PHASE_BEGAN != 0L -> ScrollPhase.Began
                phase and PHASE_ENDED != 0L -> ScrollPhase.Ended
                phase and PHASE_CANCELLED != 0L -> ScrollPhase.Cancelled
                phase and (PHASE_CHANGED or PHASE_STATIONARY) != 0L -> ScrollPhase.Moved
                else -> ScrollPhase.Wheel
            }
        }
    }

    private interface Hear : Callback {
        fun invoke(
            block: Pointer?,
            event: Pointer?,
        ): Pointer?
    }

    private interface Work : Callback {
        fun invoke(context: Pointer?)
    }

    /** `NSPoint`. */
    @Structure.FieldOrder("x", "y")
    open class PointByValue : Structure(), Structure.ByValue {
        @JvmField
        var x: Double = 0.0

        @JvmField
        var y: Double = 0.0
    }

    /** What waits for the main thread, kept from the collector until it has run. */
    private val waiting = java.util.Collections.synchronizedSet(mutableSetOf<Work>())

    /** Runs [work] on the system's main thread, where monitors are put on and taken off. */
    private fun onMain(work: () -> Unit) {
        val call = object : Work {
            override fun invoke(context: Pointer?) {
                runCatching(work)
                waiting.remove(this)
            }
        }
        waiting.add(call)
        system.getFunction("dispatch_async_f").invokeVoid(arrayOf(system.getGlobalVariableAddress("_dispatch_main_q"), null, call))
    }

    private fun type(name: String): Pointer? = objc.getFunction("objc_getClass").invokePointer(arrayOf(name))

    private fun name(selector: String): Pointer? = objc.getFunction("sel_registerName").invokePointer(arrayOf(selector))

    private fun ask(
        target: Pointer?,
        selector: String,
    ): Pointer? = send.invokePointer(arrayOf(target, name(selector)))

    private fun number(
        target: Pointer,
        selector: String,
    ): Float = send.invokeDouble(arrayOf(target, name(selector))).toFloat()

    private fun isTrue(
        target: Pointer,
        selector: String,
    ): Boolean = send.invokeInt(arrayOf(target, name(selector))) and BYTE != 0

    private const val INT = 4L
    private const val LONG = 8L
    private const val BYTE = 0xFF
    private const val BLOCK_SIZE = LONG * 4
    private const val DESCRIPTOR_SIZE = LONG * 2
    private const val BLOCK_IS_GLOBAL = 1 shl 28
    private const val SCROLL_MASK = 1L shl 22
    private const val PHASE_BEGAN = 1L
    private const val PHASE_STATIONARY = 2L
    private const val PHASE_CHANGED = 4L
    private const val PHASE_ENDED = 8L
    private const val PHASE_CANCELLED = 16L
    private const val HAPTIC_ALIGNMENT = 1L
    private const val HAPTIC_NOW = 1L
}
