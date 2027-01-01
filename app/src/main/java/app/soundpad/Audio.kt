package app.soundpad

import android.content.ContentValues
import android.content.Context
import android.media.*
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

class Pcm(val l: FloatArray, val r: FloatArray, val rate: Int)

/** 24-bit stereo WAV files. */
object Wav {
    fun header(frames: Int, rate: Int = 48000): ByteArray { val n = frames * 6; return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).put("RIFF".toByteArray()).putInt(36 + n).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(rate).putInt(rate * 6).putShort(6).putShort(24).put("data".toByteArray()).putInt(n).array() }
    fun pack(f: FloatArray, n: Int, out: ByteArray) { var k = 0; for (i in 0 until n) { val x = (f[i].coerceIn(-1f, 1f) * 8388607).roundToInt(); out[k++] = x.toByte(); out[k++] = (x shr 8).toByte(); out[k++] = (x shr 16).toByte() } }
    fun write(f: File, p: Pcm) { val n = p.l.size; val a = FloatArray(n * 2) { if (it % 2 == 0) p.l[it / 2] else p.r[it / 2] }; val b = ByteArray(n * 6); pack(a, a.size, b); f.outputStream().use { it.write(header(n, p.rate)); it.write(b) } }
    /** Rates a real recording can have. Anything else, such as a negative one, would make the engine read outside the sample. */
    val RATES = 1000..768000
    fun rate(d: ByteArray) = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN).getInt(24)
    /** Reads only what [write] makes. */
    fun read(f: File): Pcm { val d = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN); val n = (d.capacity() - 44) / 6; require(n > 0 && d.getInt(24) in RATES) { "Damaged sample" }; val l = FloatArray(n); val r = FloatArray(n); var k = 44; fun s(): Float { val x = (d.get(k).toInt() and 255) or ((d.get(k + 1).toInt() and 255) shl 8) or (d.get(k + 2).toInt() shl 16); k += 3; return x / 8388608f }; for (i in 0 until n) { l[i] = s(); r[i] = s() }; return Pcm(l, r, d.getInt(24)) }
}

/** The only place that gives samples their file names, one at a time, so that two imports never write to the same file. */
object SampleFiles {
    /** Stores what [write] makes as [title].wav, with a number when that is taken, and returns the name. */
    @Synchronized fun add(dir: File, title: String, write: (File) -> Unit): String {
        val tmp = File.createTempFile("new", ".tmp", dir)
        try { write(tmp); var f = File(dir, "$title.wav"); var k = 2; while (f.exists()) f = File(dir, "$title ${k++}.wav"); if (!tmp.renameTo(f)) throw IOException("The sample could not be stored"); return f.name } finally { tmp.delete() }
    }
}

/** The player's own sounds: anything Android can decode, kept as WAV inside the app. */
class Samples(private val ctx: Context) {
    val dir = File(ctx.filesDir, "samples").apply { mkdirs() }; private val cache = java.util.concurrent.ConcurrentHashMap<String, Pcm>()
    fun names() = dir.list()?.filter { it.endsWith(".wav") }?.sorted() ?: emptyList()
    /** Damaged files and when they were written, so that the screen never reads one a second time. */
    private val damaged = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun get(name: String): Pcm? = cache[name] ?: run { val f = File(dir, File(name).name); val at = f.lastModified(); if (at == 0L || damaged[name] == at) null else try { Wav.read(f).also { cache[name] = it } } catch (_: Exception) { damaged[name] = at; null } }
    /** Decodes [uri] (up to 30 seconds) and returns the name it was stored under. Call from a background thread. */
    fun import(uri: Uri): String {
        var title = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Sample"
        title = title.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9 _-]"), "").trim().take(28).ifEmpty { "Sample" }
        val p = decode(uri); return SampleFiles.add(dir, title) { Wav.write(it, p) }
    }
    private fun decode(uri: Uri): Pcm {
        val ex = MediaExtractor(); var codec: MediaCodec? = null
        try {
            ex.setDataSource(ctx, uri, null); val t = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: throw IOException("No audio in this file"); ex.selectTrack(t); val f = ex.getTrackFormat(t); val c = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!); codec = c; c.configure(f, null, null, 0); c.start()
            var rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var enc = AudioFormat.ENCODING_PCM_16BIT; val out = ByteArrayOutputStream(); val info = MediaCodec.BufferInfo(); var fed = false; var done = false; var limit = Long.MAX_VALUE; val start = System.currentTimeMillis()
            while (!done && out.size() < limit) {
                if (System.currentTimeMillis() - start > 60000) throw IOException("This file takes too long to read")
                if (!fed) { val i = c.dequeueInputBuffer(5000); if (i >= 0) { val n = ex.readSampleData(c.getInputBuffer(i)!!, 0); if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { c.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() } } }
                val o = c.dequeueOutputBuffer(info, 5000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { val g = c.outputFormat; rate = g.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT); enc = if (g.containsKey(MediaFormat.KEY_PCM_ENCODING)) g.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT }
                else if (o >= 0) { val b = ByteArray(info.size); c.getOutputBuffer(o)!!.apply { position(info.offset); get(b) }; out.write(b); c.releaseOutputBuffer(o, false); limit = 30L * rate * ch * width(enc); if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) done = true }
            }
            val d = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN); val w = width(enc); val n = d.capacity() / (w * ch); if (n == 0) throw IOException("This file is empty")
            fun at(i: Int, k: Int): Float { val q = (i * ch + k) * w; return when (enc) { AudioFormat.ENCODING_PCM_FLOAT -> d.getFloat(q); AudioFormat.ENCODING_PCM_8BIT -> ((d.get(q).toInt() and 255) - 128) / 128f; AudioFormat.ENCODING_PCM_24BIT_PACKED -> ((d.get(q).toInt() and 255) or ((d.get(q + 1).toInt() and 255) shl 8) or (d.get(q + 2).toInt() shl 16)) / 8388608f; AudioFormat.ENCODING_PCM_32BIT -> d.getInt(q) / 2147483648f; else -> d.getShort(q) / 32768f } }
            return Pcm(FloatArray(n) { at(it, 0) }, FloatArray(n) { at(it, if (ch > 1) 1 else 0) }, rate)
        } finally { try { codec?.stop() } catch (_: Exception) {}; codec?.release(); ex.release() }
    }
    private fun width(e: Int) = when (e) { AudioFormat.ENCODING_PCM_8BIT -> 1; AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3; AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_32BIT -> 4; else -> 2 }
}

/** Renders a project faster than real time with an engine of its own, so playing can go on meanwhile. */
class Export(private val ctx: Context, private val p: Project, private val samples: Samples) {
    @Volatile var progress = 0f; @Volatile var cancelled = false
    /** Bars to render: the whole timeline, or with an empty one the clips in [slots] until the longest has gone round, at least 8 bars. */
    fun bars(slots: IntArray) = if (p.songBars > 0) p.songBars else maxOf(8, slots.indices.maxOf { t -> (p.tracks[t].clips.getOrNull(slots[t])?.len ?: 0) / BAR })
    /** Returns the names of the files, all in Music/SoundPad. */
    fun run(slots: IntArray, stems: Boolean): List<String> {
        val base = p.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "SoundPad" } + " " + java.text.SimpleDateFormat("yyyy-MM-dd HHmmss", java.util.Locale.US).format(java.util.Date()); val n = bars(slots); val song = p.songBars > 0
        val jobs = listOf(-1) + if (stems) (0 until TRACKS).filter { t -> if (song) p.tracks[t].blocks.isNotEmpty() else p.tracks[t].clips.getOrNull(slots[t]) != null } else emptyList()
        return jobs.mapIndexedNotNull { i, t -> if (cancelled) null else one("$base${if (t < 0) "" else " - ${t + 1} ${p.tracks[t].name.replace(Regex("[^A-Za-z0-9 _-]"), "")}"}.wav", t, n, song, slots, i, jobs.size) }
    }
    private fun one(name: String, stem: Int, bars: Int, song: Boolean, slots: IntArray, job: Int, jobs: Int): String? {
        val h = Native.create(); val cv = ContentValues().apply { put(MediaStore.Audio.Media.DISPLAY_NAME, name); put(MediaStore.Audio.Media.MIME_TYPE, "audio/x-wav"); put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/SoundPad"); put(MediaStore.Audio.Media.IS_PENDING, 1) }
        val cr = ctx.contentResolver; val uri = cr.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), cv) ?: throw IOException("Cannot write to the Music folder"); var ok = false
        try {
            Loader.all(h, p, samples, loop = false); Native.flags(h, p.bpm, p.swing, song, false, false, 0); Native.stem(h, stem); val b = FloatArray(2048); val o = ByteArray(1024 * 6); repeat(24) { Native.render(h, b, 1024) } // levels settle before the first note
            if (!song) for (t in 0 until TRACKS) Native.cmd(h, Native.LAUNCH, t, if (p.tracks[t].clips.getOrNull(slots[t]) != null) slots[t] else -1, 0f); Native.cmd(h, Native.PLAY, 0, 0, 0f)
            val body = (bars * 4 * 60.0 / p.bpm * 48000).toInt(); val total = body + 48000 * 4; var left = total; var stopped = song
            BufferedOutputStream(cr.openOutputStream(uri) ?: throw IOException("Cannot write to the Music folder"), 1 shl 16).use { s -> s.write(Wav.header(total)); while (left > 0 && !cancelled) { if (!stopped && total - left >= body) { Native.cmd(h, Native.STOP, 0, 0, 0f); stopped = true }; val n = minOf(1024, left, if (!stopped) body - (total - left) else 1024); Native.render(h, b, n); Wav.pack(b, n * 2, o); s.write(o, 0, n * 6); left -= n; progress = (job + 1 - left / total.toFloat()) / jobs } }
            ok = !cancelled
        } finally { Native.destroy(h); if (ok) cr.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null) else cr.delete(uri, null, null) }
        return if (ok) name else null
    }
}

/** Sends parts of a project to an engine. */
object Loader {
    fun clip(h: Long, t: Int, s: Int, c: Clip?) { if (c == null) { Native.clip(h, t, s, 0, IntArray(0), IntArray(0), FloatArray(0)); return }; val n = IntArray(c.notes.size * 4); c.notes.forEachIndexed { i, x -> n[i * 4] = x.start; n[i * 4 + 1] = x.len; n[i * 4 + 2] = x.pitch; n[i * 4 + 3] = x.vel }; val ids = c.lanes.keys.toIntArray(); val v = FloatArray(ids.size * c.steps); ids.forEachIndexed { i, id -> c.lanes[id]!!.copyInto(v, i * c.steps, 0, c.steps) }; Native.clip(h, t, s, c.len, n, ids, v) }
    fun song(h: Long, p: Project, loop: Boolean) { val b = p.tracks.flatMapIndexed { t, x -> x.blocks.filter { x.clips[it.clip] != null }.flatMap { listOf(t, it.bar * BAR, it.bars * BAR, it.clip, 0) } }; Native.song(h, b.toIntArray(), p.songBars * BAR, loop && p.loop, p.loopA * BAR, p.loopB * BAR) }
    fun sample(h: Long, t: Int, pad: Int, name: String?, s: Samples) { val x = name?.let { s.get(it) }; Native.sample(h, t, pad, x?.l, x?.r, x?.rate ?: 48000) }
    fun all(h: Long, p: Project, s: Samples, loop: Boolean) { for (b in 0 until BUSES) Native.setAll(h, b, p.v(b)); for (t in 0 until TRACKS) { for (i in 0 until SCENES) clip(h, t, i, p.tracks[t].clips[i]); for (i in 0 until PADS) sample(h, t, i, p.tracks[t].samples[i], s) }; song(h, p, loop) }
}
