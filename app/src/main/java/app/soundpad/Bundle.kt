package app.soundpad

import java.io.*
import java.util.zip.*

/** A project with its samples in one .soundpad file (a zip), for moving between this app and SoundPad on Windows and Mac. */
object Bundle {
    const val END = "soundpad"
    private const val MAX = 128 shl 20

    fun write(out: OutputStream, json: String, dir: File) {
        val names = names(Project.parse(json)); check(names, dir)
        ZipOutputStream(BufferedOutputStream(out)).use { z ->
            z.putNextEntry(ZipEntry("project.json")); z.write(json.toByteArray()); z.closeEntry()
            for (n in names) { z.putNextEntry(ZipEntry("samples/$n")); File(dir, File(n).name).inputStream().use { it.copyTo(z) }; z.closeEntry() }
        }
    }
    fun names(p: Project) = p.tracks.flatMap { it.samples.filterNotNull() }.distinct().sorted()
    /** A file without one of its samples would play something else, or nothing, on the other device. */
    fun check(names: List<String>, dir: File) { names.firstOrNull { !File(dir, File(it).name).isFile }?.let { throw IOException("the sample ${it.removeSuffix(".wav")} is missing") } }
    /** Reads a bundle, or a bare project.json, and stores the samples that came with it in [dir]. */
    fun read(input: InputStream, dir: File): Project {
        val s = BufferedInputStream(input); s.mark(4)
        val zip = s.read() == 'P'.code && s.read() == 'K'.code; s.reset()
        if (!zip) return Project.parse(String(bytes(s)))
        var p: Project? = null; val names = HashMap<String, String>()
        ZipInputStream(s).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name == "project.json") p = Project.parse(String(bytes(z)))
                else if (e.name.startsWith("samples/") && !e.isDirectory) { val n = e.name.removePrefix("samples/"); if (n in names || names.size >= TRACKS * PADS) throw IOException("There are too many samples in this file"); names[n] = adopt(n, bytes(z), dir) }
            }
        }
        val q = p ?: throw IOException("There is no project in this file")
        for (t in q.tracks) for (i in t.samples.indices) names[t.samples[i]]?.let { t.samples[i] = it }
        return q
    }
    private fun bytes(s: InputStream): ByteArray {
        val o = ByteArrayOutputStream(); val b = ByteArray(1 shl 16)
        while (true) { val n = s.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > MAX) throw IOException("This file is too large") }
        return o.toByteArray()
    }
    /** A sample that is already here is used as it is; a different one with the same name is never replaced. */
    private fun adopt(name: String, data: ByteArray, dir: File): String {
        if (data.size < 50 || String(data, 0, 4) != "RIFF" || data[22].toInt() != 2 || data[34].toInt() != 24 || Wav.rate(data) !in Wav.RATES) throw IOException("A sample in this file is damaged")
        val title = name.removeSuffix(".wav").replace(Regex("[^A-Za-z0-9 _-]"), "").trim().take(40).ifEmpty { "Sample" }
        synchronized(SampleFiles) {
        val same = { f: File -> f.isFile && f.length() == data.size.toLong() && f.readBytes().contentEquals(data) }
        (listOf(File(dir, "$title.wav")) + (dir.listFiles { f -> f.name.startsWith(title) && f.name.endsWith(".wav") }?.sorted() ?: emptyList())).firstOrNull(same)?.let { return it.name }
        return SampleFiles.add(dir, title) { it.writeBytes(data) }
        }
    }
}
