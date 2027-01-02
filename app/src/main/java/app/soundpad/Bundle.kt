package app.soundpad

import java.io.*
import java.util.zip.*

/** A project with its samples in one .soundpad file (a zip), for moving between this app and SoundPad on Windows and Mac. */
object Bundle {
    const val END = "soundpad"
    private const val PROJECT = 64 shl 20
    private const val SAMPLE = 128 shl 20
    private const val TOTAL = 256 shl 20

    fun write(out: OutputStream, json: String, dir: File) {
        val names = check(json, dir)
        ZipOutputStream(BufferedOutputStream(out)).use { z ->
            z.putNextEntry(ZipEntry("project.json")); z.write(json.toByteArray()); z.closeEntry()
            for (n in names) { z.putNextEntry(ZipEntry("samples/$n")); File(dir, File(n).name).inputStream().use { it.copyTo(z) }; z.closeEntry() }
        }
    }
    fun names(p: Project) = p.tracks.flatMap { it.samples.filterNotNull() }.distinct().sorted()
    /** A file without one of its samples would play something else, or nothing, on the other device. */
    fun check(json: String, dir: File): List<String> {
        val names = names(Project.parse(json).also(::validate))
        var total = json.toByteArray().size.toLong()
        if (total > PROJECT) throw IOException("Project JSON is too large")
        for (name in names) {
            val file = File(dir, name)
            if (!file.isFile) throw IOException("the sample ${name.removeSuffix(".wav")} is missing")
            total += file.length()
            if (file.length() > SAMPLE || total > TOTAL) throw IOException("This project is too large")
        }
        return names
    }
    /** Reads a bundle, or a bare project.json, and stores the samples that came with it in [dir]. */
    fun read(input: InputStream, dir: File): Project {
        val s = BufferedInputStream(input); s.mark(4)
        val zip = s.read() == 'P'.code && s.read() == 'K'.code; s.reset()
        if (!zip) return parse(s, PROJECT)
        val staged = linkedMapOf<String, File>()
        var project: Project? = null
        var remaining = TOTAL
        var entries = 0
        try {
            ZipInputStream(s).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (++entries > TRACKS * PADS + 2) throw IOException("Too many entries in this project")
                    when {
                        e.name == "project.json" && project == null -> {
                            val data = ByteArrayOutputStream()
                            remaining -= copyLimited(z, data, minOf(PROJECT, remaining))
                            project = Project.parse(data.toString("UTF-8"))
                        }
                        e.name == "samples/" -> copyLimited(z, ByteArrayOutputStream(), 0)
                        e.name.startsWith("samples/") -> {
                            val n = e.name.removePrefix("samples/")
                            if (!valid(n) || n in staged || staged.size >= TRACKS * PADS)
                                throw IOException("Invalid or duplicate sample in project")
                            val tmp = File.createTempFile("import", ".tmp", dir)
                            staged[n] = tmp
                            tmp.outputStream().use { remaining -= copyLimited(z, it, minOf(SAMPLE, remaining)) }
                            val header = ByteArray(44)
                            if (tmp.length() < 50) throw IOException("Incomplete sample")
                            DataInputStream(tmp.inputStream()).use { it.readFully(header) }
                            if (String(header, 0, 4) != "RIFF" || header[22].toInt() != 2 ||
                                header[34].toInt() != 24 || Wav.rate(header) !in Wav.RATES)
                                throw IOException("A sample in this file is damaged")
                        }
                        else -> throw IOException("Unexpected project entry")
                    }
                }
            }
            val q = project ?: throw IOException("There is no project in this file")
            validate(q)
            val names = staged.mapValues { (name, file) -> adopt(name, file, dir) }
            for (t in q.tracks) for (i in t.samples.indices) names[t.samples[i]]?.let { t.samples[i] = it }
            return q
        } finally {
            staged.values.forEach { it.delete() }
        }
    }
    private fun valid(n: String) = n.endsWith(".wav") && n.none { it in "/\\:" || it.isISOControl() }
    private fun validate(p: Project) {
        if (!names(p).all(::valid)) throw IOException("Invalid sample name")
    }
    private fun parse(input: InputStream, limit: Int): Project {
        val data = ByteArrayOutputStream()
        copyLimited(input, data, limit)
        return Project.parse(data.toString("UTF-8")).also(::validate)
    }
    internal fun copyLimited(input: InputStream, out: OutputStream, limit: Int): Int {
        val buf = ByteArray(65536)
        var count = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) return count
            if (n > limit - count) throw IOException("This project is too large")
            out.write(buf, 0, n)
            count += n
        }
    }
    private fun adopt(name: String, data: File, dir: File): String {
        val title = name.removeSuffix(".wav").replace(Regex("[^A-Za-z0-9 _-]"), "").trim().take(40).ifEmpty { "Sample" }
        synchronized(SampleFiles) {
            val matches = dir.listFiles { f -> f.name.startsWith(title) && f.name.endsWith(".wav") }?.sorted().orEmpty()
            for (f in matches) {
                if (f.isFile && f.length() == data.length() && identical(f, data)) return f.name
            }
            return SampleFiles.add(dir, title) { if (!data.renameTo(it)) throw IOException("Could not store sample") }
        }
    }
    private fun identical(a: File, b: File): Boolean {
        DataInputStream(a.inputStream()).use { left ->
            DataInputStream(b.inputStream()).use { right ->
                val x = ByteArray(65536)
                val y = ByteArray(x.size)
                var remaining = a.length()
                while (remaining > 0) {
                    val n = minOf(remaining, x.size.toLong()).toInt()
                    left.readFully(x, 0, n)
                    right.readFully(y, 0, n)
                    if (!x.contentEquals(y)) return false
                    remaining -= n
                }
                return true
            }
        }
    }
}
