package io.github.conditionstech.sdm.downloads

import io.github.conditionstech.sdm.engine.Units

/** What the "Downloading" notification says about the running downloads. Tested on the PC. */
class RunningProgress private constructor(val text: String, /** 0..1000, or null when it can't be known. */ val perMille: Int?) {
    companion object {
        fun of(running: List<DownloadItem>): RunningProgress {
            // Making an MP3 can take minutes after the last byte: "31.0 MB of 31.1 MB" looked stuck.
            val stage = running.firstOrNull()?.stage
            if (stage != null && running.all { it.stage != null }) return RunningProgress(stage, null)
            val received = running.sumOf { it.receivedBytes }
            val total = running.mapNotNull { it.totalBytes }.sum()
            val known = total > 0 && running.all { it.totalBytes != null }
            val speed = running.sumOf { it.bytesPerSecond ?: 0.0 }
            val text = buildString {
                append(Units.formatSize(received.toDouble()))
                if (known) append(" of ").append(Units.formatSize(total.toDouble()))
                if (speed > 0) append(" · ").append(Units.formatSpeed(speed))
            }
            return RunningProgress(text, if (known) (received * 1000 / total).toInt() else null)
        }
    }
}
