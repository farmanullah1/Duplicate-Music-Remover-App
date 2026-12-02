package com.example.util

enum class SynthWaveform(val label: String) {
    SINE_WARM("Warm Sine"),
    TRIANGLE_MELLOW("Mellow Triangle"),
    SQUARE_CHIPTUNE("8-Bit Square"),
    SAW_SYNTHWAVE("Retro Saw")
}

enum class SynthScale(val label: String, val defaultKey: String) {
    MAJOR_BRIGHT("Major Bright", "G Major"),
    MINOR_DARK("Minor Dark", "A Minor"),
    PENTATONIC_CALM("Pentatonic Calm", "C Pentatonic"),
    DORIAN_JAZZ("Dorian Jazz", "D Minor")
}

data class SynthParameters(
    val waveform: SynthWaveform,
    val scale: SynthScale,
    val musicalKey: String,
    val chordMood: String,
    val arpeggioSubdivision: Int,
    val padDensity: Double,
    val hasDrums: Boolean,
    val hasVinylCrackle: Boolean,
    val stereoWidth: Double,
    val explicitPromptBpm: Int? = null
) {
    fun summaryTags(): List<String> = buildList {
        add(waveform.label)
        add(scale.label)
        add("Arp ${arpeggioSubdivision}x")
        add(if (hasDrums) "Drums On" else "Beatless")
        if (hasVinylCrackle) add("Vinyl Texture")
        add(if (stereoWidth >= 0.35) "Wide Stereo" else if (stereoWidth <= 0.15) "Focused" else "Balanced Stereo")
        explicitPromptBpm?.let { add("Detected ${it} BPM") }
    }
}

object PromptSynthInterpreter {

    private val BPM_REGEX = Regex("""\b([4-9]\d|1[0-8]\d)\s*bpm\b""", RegexOption.IGNORE_CASE)

    fun interpret(
        prompt: String,
        selectedGenre: String,
        userBpm: Int = 100
    ): SynthParameters {
        val text = prompt.lowercase()
        val genre = selectedGenre.lowercase()

        val explicitBpm = BPM_REGEX.find(prompt)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?.coerceIn(60, 160)

        val waveform = when {
            containsAny(text, "8-bit", "8bit", "chiptune", "arcade", "square", "gameboy", "retro game") ->
                SynthWaveform.SQUARE_CHIPTUNE
            containsAny(text, "synth", "synthwave", "cyberpunk", "saw", "electric", "neon", "pulsing", "laser") ->
                SynthWaveform.SAW_SYNTHWAVE
            containsAny(text, "piano", "guitar", "acoustic", "lo-fi", "lofi", "mellow", "keys", "warm", "rhodes") ->
                SynthWaveform.TRIANGLE_MELLOW
            containsAny(text, "pad", "ambient", "cosmic", "meditation", "sine", "bell", "chime", "ringtone", "zen") ->
                SynthWaveform.SINE_WARM
            genre.contains("chiptune") -> SynthWaveform.SQUARE_CHIPTUNE
            genre.contains("synthwave") -> SynthWaveform.SAW_SYNTHWAVE
            genre.contains("ambient") -> SynthWaveform.SINE_WARM
            else -> SynthWaveform.TRIANGLE_MELLOW
        }

        val scale = when {
            containsAny(text, "jazz", "dorian", "cafe", "swing", "funk", "groove", "walking bass") ->
                SynthScale.DORIAN_JAZZ
            containsAny(text, "dark", "minor", "rainy", "midnight", "moody", "cyberpunk", "melancholy", "noir") ->
                SynthScale.MINOR_DARK
            containsAny(text, "calm", "zen", "meditation", "peaceful", "sleep", "pentatonic", "lullaby", "soft") ->
                SynthScale.PENTATONIC_CALM
            containsAny(text, "bright", "happy", "sunrise", "morning", "uplifting", "major", "cheerful", "sunny") ->
                SynthScale.MAJOR_BRIGHT
            genre.contains("synthwave") -> SynthScale.MINOR_DARK
            genre.contains("jazz") -> SynthScale.DORIAN_JAZZ
            genre.contains("ambient") -> SynthScale.PENTATONIC_CALM
            else -> SynthScale.MAJOR_BRIGHT
        }

        val musicalKey = when (scale) {
            SynthScale.MINOR_DARK -> if (genre.contains("jazz")) "D Minor" else "A Minor"
            SynthScale.DORIAN_JAZZ -> "D Minor"
            SynthScale.PENTATONIC_CALM -> "C Pentatonic"
            SynthScale.MAJOR_BRIGHT -> if (genre.contains("sunrise")) "G Major" else "C Major"
        }

        val explicitlyBeatless = containsAny(
            text,
            "no drums", "drumless", "beatless", "without drums", "meditation", "sleep", "drone", "solo"
        )
        val sanitizedForRhythm = text
            .replace("no drums", " ")
            .replace("without drums", " ")
            .replace("drumless", " ")
            .replace("beatless", " ")
        val explicitlyRhythmic = containsAny(sanitizedForRhythm, "drums", "beat", "kick", "snare", "groove", "driving", "percussion")
        val hasDrums = when {
            explicitlyBeatless && !explicitlyRhythmic -> false
            explicitlyRhythmic -> true
            genre.contains("ambient") -> false
            else -> true
        }

        val hasVinylCrackle = !containsAny(text, "clean digital", "no crackle", "hi-fi") && (
            containsAny(text, "vinyl", "crackle", "rain", "rainy", "lo-fi", "lofi", "tape", "nostalgic", "dusty") ||
                genre.contains("lo-fi")
            )

        val effectiveBpm = explicitBpm ?: userBpm
        val arpeggioSubdivision = when {
            containsAny(text, "fast", "arp", "arpeggio", "energetic", "arcade", "driving", "racing") || effectiveBpm >= 130 -> 6
            containsAny(text, "slow", "ambient", "meditation", "sleep", "drone", "calm", "laid-back") || effectiveBpm <= 75 -> 2
            else -> 4
        }

        val padDensity = when {
            containsAny(text, "lush", "atmospheric", "cosmic", "ambient", "warm", "pad", "rich") -> 1.15
            containsAny(text, "minimal", "dry", "sparse", "clean", "8-bit") -> 0.55
            else -> 0.85
        }

        val stereoWidth = when {
            containsAny(text, "wide", "cosmic", "atmospheric", "immersive", "spacious", "surround") -> 0.40
            containsAny(text, "mono", "focused", "8-bit", "tight") -> 0.12
            else -> 0.25
        }

        val chordMood = when {
            genre.contains("synthwave") || waveform == SynthWaveform.SAW_SYNTHWAVE -> "Retro Pulse"
            genre.contains("chiptune") || waveform == SynthWaveform.SQUARE_CHIPTUNE -> "8-Bit Arcade"
            genre.contains("jazz") || scale == SynthScale.DORIAN_JAZZ -> "Jazz Seventh"
            genre.contains("sunrise") -> "Acoustic Strum"
            !hasDrums -> "Ambient Pad"
            else -> "Warm Lo-Fi"
        }

        return SynthParameters(
            waveform = waveform,
            scale = scale,
            musicalKey = musicalKey,
            chordMood = chordMood,
            arpeggioSubdivision = arpeggioSubdivision,
            padDensity = padDensity,
            hasDrums = hasDrums,
            hasVinylCrackle = hasVinylCrackle,
            stereoWidth = stereoWidth,
            explicitPromptBpm = explicitBpm
        )
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it) }
}
