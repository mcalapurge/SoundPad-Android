package app.soundpad

import java.io.*
import java.util.zip.*

/** A project with its samples in one .soundpad file (a zip), for moving between this app and SoundPad on Windows and Mac. */
object Bundle {
    const val END = "soundpad"
    private const val MAX = 128 shl 20

    fun write(out: OutputStream, json: String, dir: File) {
        val p = Project.parse(json)
        ZipOutputStream(BufferedOutputStream(out)).use { z ->
            z.putNextEntry(ZipEntry("project.json")); z.write(json.toByteArray()); z.closeEntry()
            for (n in p.tracks.flatMap { it.samples.filterNotNull() }.distinct().sorted()) {
                val f = File(dir, File(n).name)
                if (f.isFile) { z.putNextEntry(ZipEntry("samples/$n")); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            }
        }
    }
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
                else if (e.name.startsWith("samples/") && names.size <= TRACKS * PADS) { val n = e.name.removePrefix("samples/"); names[n] = adopt(n, bytes(z), dir) }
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
        if (data.size < 50 || String(data, 0, 4) != "RIFF" || data[22].toInt() != 2 || data[34].toInt() != 24) throw IOException("A sample in this file is damaged")
        val title = name.removeSuffix(".wav").replace(Regex("[^A-Za-z0-9 _-]"), "").trim().take(40).ifEmpty { "Sample" }
        val same = { f: File -> f.isFile && f.length() == data.size.toLong() && f.readBytes().contentEquals(data) }
        (listOf(File(dir, "$title.wav")) + (dir.listFiles { f -> f.name.startsWith(title) && f.name.endsWith(".wav") }?.sorted() ?: emptyList())).firstOrNull(same)?.let { return it.name }
        var f = File(dir, "$title.wav"); var k = 2; while (f.exists()) f = File(dir, "$title ${k++}.wav")
        val tmp = File(dir, f.name + ".tmp"); tmp.writeBytes(data); if (!tmp.renameTo(f)) throw IOException("The sample could not be stored")
        return f.name
    }
}
