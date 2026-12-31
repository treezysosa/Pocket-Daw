package studio.pocket

import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption.*
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.*

data class Asset(val name: String, val hash: String) {
    init {
        require(name.length in 1..128 && name.none { it.isISOControl() })
        require(hash.matches(Regex("[0-9a-f]{64}")))
    }
}

data class Project(
    val name: String = "Untitled",
    val bpm: Int = 120,
    val beats: Int = 4,
    val volume: Int = 80,
    val mute: Boolean = false,
    val assets: List<Asset> = emptyList(),
    val id: String = UUID.randomUUID().toString(),
    val arrangement: SongLayout = SongLayout(),
    val writing: Notebook = Notebook()
) {
    init {
        require(name.isNotBlank() && name.length <= 60 && name.none { it.isISOControl() })
        require(bpm in 20..400 && beats in 2..7 && volume in 0..100)
        require(assets.size <= 64 && assets.distinctBy { it.hash }.size == assets.size)
        require(UUID.fromString(id).toString() == id)
    }

    fun duplicate(title: String) = copy(name = title, id = UUID.randomUUID().toString())
}

private const val MAX_METADATA = 4 * 1024 * 1024
private const val MAX_MEDIA = 64L * 1024 * 1024
private class FutureVersion : IOException("Update Pocket Studio to read this project")

private fun encode(items: List<Project>): ByteArray {
    require(items.size in 1..1000 && items.distinctBy { it.id }.size == items.size)
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).use { out ->
        out.writeUTF("PSDAW")
        out.writeInt(11)
        out.writeInt(items.size)
        for (p in items) {
            out.writeUTF(p.id)
            out.writeUTF(p.name)
            out.writeInt(p.bpm)
            out.writeInt(p.beats)
            out.writeInt(p.volume)
            out.writeBoolean(p.mute)
            out.writeInt(p.assets.size)
            p.assets.forEach { out.writeUTF(it.name); out.writeUTF(it.hash) }
            p.arrangement.write(out)
            p.writing.write(out)
            require(bytes.size() <= MAX_METADATA - 8) { "Project index is full" }
        }
        out.writeLong(CRC32().apply { update(bytes.toByteArray()) }.value)
    }
    return bytes.toByteArray()
}

private fun decode(bytes: ByteArray): List<Project> {
    require(bytes.size in 8..MAX_METADATA)
    val crc = CRC32().apply { update(bytes, 0, bytes.size - 8) }.value
    require(DataInputStream(ByteArrayInputStream(bytes, bytes.size - 8, 8)).readLong() == crc)
    val input = DataInputStream(bytes.inputStream())
    with(input) {
        require(readUTF() == "PSDAW")
        val version = readInt()
        if (version !in 1..11) throw FutureVersion()
        val items = List(readInt().also { require(it in 1..1000) }) {
            val id = readUTF()
            Project(readUTF(), readInt(), readInt(), readInt(), readBoolean(),
                List(readInt().also { require(it in 0..64) }) { Asset(readUTF(), readUTF()) }, id,
                if (version == 1) SongLayout() else SongLayout.read(input, version),
                if (version >= 11) Notebook.read(input) else Notebook())
        }
        require(readLong() == crc && read() == -1 && items.distinctBy { it.id }.size == items.size)
        return items
    }
}

// Single writer. The first entry is the active project. No user-supplied paths.
class ProjectStore(private val root: File) {
    private val index = File(root, "projects")
    private val previous = File(root, "previous")
    internal val media = File(root, "media")
    var recovered = false
        private set

    init { check(media.mkdirs() || media.isDirectory) }

    private fun read(file: File): List<Project> {
        require(file.length() <= MAX_METADATA)
        return decode(file.readBytes())
    }

    fun load(): List<Project> {
        if (!index.exists() && !previous.exists()) return listOf(Project())
        return try {
            read(index)
        } catch (e: FutureVersion) {
            throw e
        } catch (e: Exception) {
            read(previous).also { recovered = true }
        }
    }

    private fun replace(file: File, data: ByteArray) {
        val tmp = File(root, "pending")
        FileOutputStream(tmp).use { it.write(data); it.fd.sync() }
        check(read(tmp) == decode(data))
        Files.move(tmp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    fun save(items: List<Project>) {
        val data = encode(items)
        if (index.exists() && !recovered) {
            require(index.length() <= MAX_METADATA) { "Project index is too large" }
            val old = index.readBytes()
            decode(old)
            if (!old.contentEquals(data)) replace(previous, old)
            else {
                // An unchanged save must not rotate a good recovery snapshot away.
                try {
                    read(previous)
                } catch (e: FutureVersion) {
                    throw e
                } catch (_: Exception) {
                    replace(previous, old)
                }
                return
            }
        } else if (!previous.exists()) replace(previous, data)
        replace(index, data)
        recovered = false
        // A backup must retain its media even after deletion from the active list.
        runCatching {
            val keep = (items + read(previous)).flatMap { it.assets }.mapTo(hashSetOf()) { it.hash }
            media.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
        }
    }

    fun mediaFile(asset: Asset) = File(media, asset.hash)

    fun available(asset: Asset) = File(media, asset.hash).isFile

    // Stream from disk on the project worker. Never materialize a second WAV.
    fun damagedMedia(project: Project): Set<Asset> = project.assets.filterNotTo(linkedSetOf()) { asset ->
        try {
            mediaFile(asset).inputStream().use { transfer(it, null, MAX_MEDIA).first == asset.hash }
        } catch (_: IOException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun transfer(input: InputStream, output: OutputStream?, limit: Long): Pair<String, Long> {
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        val buffer = ByteArray(32768)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            size += n
            require(size <= limit) { "Media exceeds 64 MiB per project" }
            digest.update(buffer, 0, n)
            output?.write(buffer, 0, n)
        }
        require(size > 0) { "Empty file" }
        return digest.digest().joinToString("") { "%02x".format(it) } to size
    }

    fun attach(p: Project, name: String, input: InputStream, expected: Asset? = null, inspect: (File, Asset) -> Unit = { _, _ -> }): Project {
        val tmp = File(root, "incoming")
        try {
            val used = p.assets.filter { it != expected }.sumOf { File(media, it.hash).length() }
            val hash = FileOutputStream(tmp).use { out ->
                transfer(input, out, MAX_MEDIA - used).first.also { out.fd.sync() }
            }
            require(expected == null || expected.hash == hash) { "File does not match the original" }
            val asset = expected ?: Asset(name.take(128), hash)
            inspect(tmp, asset)
            val updated = p.copy(assets = (p.assets + asset).distinctBy { it.hash })
            Files.move(tmp.toPath(), File(media, hash).toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            return updated
        } finally { tmp.delete() }
    }

    fun export(p: Project, output: OutputStream) {
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("project"))
            zip.write(encode(listOf(p)))
            var left = MAX_MEDIA
            for (asset in p.assets) {
                zip.putNextEntry(ZipEntry(asset.hash))
                val (hash, size) = File(media, asset.hash).inputStream().use { transfer(it, zip, left) }
                check(hash == asset.hash) { "Media damaged. Relink the original file." }
                left -= size
            }
        }
    }

    fun importProject(input: InputStream): Project {
        ZipInputStream(input.buffered()).use { zip ->
            require(zip.nextEntry?.name == "project") { "Invalid .psdaw archive" }
            val bytes = ByteArrayOutputStream()
            transfer(zip, bytes, MAX_METADATA.toLong())
            val source = decode(bytes.toByteArray()).single()
            var result = source.duplicate(source.name).copy(assets = emptyList())
            // Do not publish any of the incoming media until every entry validates.
            if (source.assets.isEmpty()) {
                require(zip.nextEntry == null)
                return result
            }
            val staging = Files.createTempDirectory(root.toPath(),"import-").toFile()
            try {
                val scratch = ProjectStore(staging)
                for (asset in source.assets) {
                    require(zip.nextEntry?.name == asset.hash) { "Missing project media" }
                    result = scratch.attach(result, asset.name, zip, asset)
                }
                require(zip.nextEntry == null)
                for (asset in result.assets) {
                    Files.move(scratch.mediaFile(asset).toPath(), mediaFile(asset).toPath(),
                        ATOMIC_MOVE, REPLACE_EXISTING)
                }
            } finally { staging.deleteRecursively() }
            return result
        }
    }
}
