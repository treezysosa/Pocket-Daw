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

fun ProjectStore.exportPack(project: Project, output: OutputStream) {
    val waves = project.assets.filter { runCatching { Wave.inspect(mediaFile(it)) }.isSuccess }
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
