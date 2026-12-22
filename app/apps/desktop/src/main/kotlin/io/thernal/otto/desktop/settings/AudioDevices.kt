package io.thernal.otto.desktop.settings

import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Line
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.TargetDataLine

/** The sound devices of this computer, by the names `javax.sound.sampled` gives its mixers. */
object AudioDevices {
    /** Microphones: the mixers that can capture. */
    fun microphones(): List<String> = names(TargetDataLine::class.java)

    /** Speakers: the mixers that can play. */
    fun speakers(): List<String> = names(SourceDataLine::class.java)

    private fun names(line: Class<out Line>): List<String> = runCatching {
        val info = Line.Info(line)
        AudioSystem.getMixerInfo()
            .filter { mixer -> AudioSystem.getMixer(mixer).isLineSupported(info) }
            .map { mixer -> mixer.name }
            .distinct()
    }.getOrDefault(emptyList())
}
