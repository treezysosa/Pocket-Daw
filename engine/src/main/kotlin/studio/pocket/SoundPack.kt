package studio.pocket

import java.io.*
import java.nio.file.Files
import java.util.zip.*

// Only decoded WAV bytes reach the project. Never use archive paths on disk.
fun ProjectStore.importPack(project: Project, source: InputStream): Project {
    val temp = Files.createTempDirectory(media.toPath(),"pack").toFile()
    try {
        val files = linkedMapOf<String,File>()
        var remaining = 64L*1024*1024
        var count = 0
        val buffer = ByteArray(32768)
        ZipInputStream(source.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                require(++count <= 128 && name.length in 1..128 && name.none { it.isISOControl() || it in "\\:" } &&
                    name.removeSuffix("/").split('/').none { it in listOf("",".","..") }) { "Invalid ZIP path or entry count" }
                if (entry.isDirectory) {
                    require(zip.read() == -1)
                    continue
                }
                require(name.endsWith(".wav",true) && files.size < 64 && name !in files) { "Choose a ZIP with up to 64 unique WAV paths" }
                val file = File(temp,count.toString())
                file.outputStream().use { out ->
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        remaining -= n
                        require(remaining >= 0) { "Sound pack exceeds 64 MiB" }
                        out.write(buffer,0,n)
                    }
                }
                Wave.inspect(file)
                files[name] = file
            }
        }
        require(files.isNotEmpty()) { "No WAV samples found" }
        return files.entries.fold(project) { p,(name,file) ->
            file.inputStream().use { attach(p,name,it) }
        }
    } finally { temp.deleteRecursively() }
}

fun ProjectStore.exportPack(project: Project, output: OutputStream, selected: List<String>? = null) {
    val waves = if (selected == null) {
        project.assets.filter { runCatching { Wave.inspect(mediaFile(it)) }.isSuccess }
    } else {
        require(selected.size in 1..64 && selected.distinct().size == selected.size) { "Select up to 64 different WAVs." }
        val assets = project.assets.associateBy { it.hash }
        selected.map { hash ->
            val asset = requireNotNull(assets[hash]) { "Selected sample is no longer attached." }
            Wave.inspect(mediaFile(asset))
            asset
        }
    }
    require(waves.isNotEmpty()) { "Attach WAV samples before exporting" }
    ZipOutputStream(output.buffered()).use { zip ->
        waves.forEachIndexed { i,asset ->
            val name = asset.name.substringAfterLast('/').substringBeforeLast('.').replace(Regex("[^A-Za-z0-9 _-]"),"_")
            zip.putNextEntry(ZipEntry("$i-${name.take(100)}.wav"))
            mediaFile(asset).inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
}

// Stage and validate the entire selection before attaching any files.
fun ProjectStore.importWaves(project: Project, names: List<String>, open: (Int) -> InputStream): Project {
    require(names.size in 1..64) { "Select up to 64 WAV files." }
    val temp = Files.createTempDirectory(media.toPath(),"waves").toFile()
    try {
        var remaining = 64L*1024*1024
        val buffer = ByteArray(32768)
        val files = names.mapIndexed { i, name ->
            val file = File(temp,i.toString())
            open(i).use { input ->
                file.outputStream().use { output ->
                    while (true) {
                        val size = input.read(buffer)
                        if (size < 0) break
                        remaining -= size
                        require(remaining >= 0) { "Selection exceeds 64 MiB." }
                        output.write(buffer,0,size)
                    }
                }
            }
            Wave.inspect(file)
            val base = name.substringAfterLast('/').substringBeforeLast('.').filterNot { it.isISOControl() }
            "Imported/${base.take(115).ifBlank { "Sample ${i+1}" }}.wav" to file
        }
        return files.fold(project) { p,(name,file) -> file.inputStream().use { attach(p,name,it) } }
    } finally { temp.deleteRecursively() }
}
