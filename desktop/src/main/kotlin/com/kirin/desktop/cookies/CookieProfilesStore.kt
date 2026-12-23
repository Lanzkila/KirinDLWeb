package com.kirin.desktop.cookies

import com.kirin.desktop.data.AppPaths
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class CookieProfile(
    val id: String,
    val name: String,
    val fileName: String,
    val cookieCount: Int,
    val domainCount: Int,
    val expiredCookieCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * Stores Netscape jars separately from the profile index. The jar is plaintext because yt-dlp
 * requires the Netscape format; Windows user-profile ACLs protect the application directory.
 */
class CookieProfilesStore(
    dataDirectory: Path = AppPaths.dataDirectory(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val root = dataDirectory.resolve("cookie-profiles")
    private val jars = root.resolve("profiles")
    private val index = root.resolve("profiles.json")
    private val activeFile = root.resolve("active-profile.txt")
    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    fun loadProfiles(): List<CookieProfile> = synchronized(lock) {
        val active = activeId()
        readProfiles().sortedWith(
            compareByDescending<CookieProfile> { it.id == active }
                .thenBy { it.name.lowercase() },
        )
    }

    fun getActiveProfile(): CookieProfile? = synchronized(lock) {
        val id = activeId() ?: return@synchronized null
        readProfiles().firstOrNull { it.id == id && jarPath(it.id)?.let { file -> Files.isRegularFile(file) } == true }
    }

    fun getActiveCookieFile(): Path? = synchronized(lock) {
        getActiveProfileLocked()?.let { jarPath(it.id) }
    }

    fun importProfile(name: String, content: String): CookieProfile = synchronized(lock) {
        val safeName = sanitizeName(name)
        val current = readProfiles()
        require(current.size < MAX_PROFILES) { "Maximum of $MAX_PROFILES cookie profiles reached." }
        val parsed = NetscapeCookieParser.parse(content, clock())
        val id = UUID.randomUUID().toString()
        val jar = jarPath(id)!!
        writeAtomically(jar, parsed.normalizedContent)
        val now = clock()
        val profile = CookieProfile(
            id = id,
            name = safeName,
            fileName = "$id.txt",
            cookieCount = parsed.cookies.size,
            domainCount = parsed.domainCount,
            expiredCookieCount = parsed.expiredCookieCount,
            createdAt = now,
            updatedAt = now,
        )
        try {
            saveProfiles(current + profile)
            if (activeId() == null) writeAtomically(activeFile, id)
        } catch (error: Exception) {
            runCatching { saveProfiles(current) }
            Files.deleteIfExists(jar)
            throw error
        }
        profile
    }

    fun renameProfile(id: String, name: String) = synchronized(lock) {
        val clean = sanitizeName(name)
        require(readProfiles().any { it.id == id }) { "Cookie profile no longer exists." }
        saveProfiles(readProfiles().map { if (it.id == id) it.copy(name = clean, updatedAt = clock()) else it })
    }

    fun setActiveProfile(id: String?) = synchronized(lock) {
        if (id == null) {
            Files.deleteIfExists(activeFile)
            return@synchronized
        }
        require(readProfiles().any { it.id == id && jarPath(it.id)?.let { file -> Files.isRegularFile(file) } == true }) {
            "Cookie profile no longer exists."
        }
        writeAtomically(activeFile, id)
    }

    fun deleteProfile(id: String) = synchronized(lock) {
        val current = readProfiles()
        val remaining = current.filterNot { it.id == id }
        saveProfiles(remaining)
        jarPath(id)?.let { Files.deleteIfExists(it) }
        if (activeId() == id) {
            if (remaining.isNotEmpty()) writeAtomically(activeFile, remaining.first().id)
            else Files.deleteIfExists(activeFile)
        }
    }

    fun exportProfile(id: String, destination: Path): Path = synchronized(lock) {
        val profile = readProfiles().firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("Cookie profile no longer exists.")
        val source = jarPath(profile.id)?.takeIf { Files.isRegularFile(it) }
            ?: throw IOException("Cookie profile file is missing.")
        val target = destination.toAbsolutePath().normalize()
        val parent = target.parent ?: throw IOException("Export destination has no parent folder.")
        Files.createDirectories(parent)
        val temporary = Files.createTempFile(parent, ".kirindl-cookie-export-", ".tmp")
        try {
            Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING)
            moveAtomically(temporary, target)
        } finally {
            Files.deleteIfExists(temporary)
        }
        target
    }

    private fun getActiveProfileLocked(): CookieProfile? {
        val id = activeId() ?: return null
        return readProfiles().firstOrNull { it.id == id && jarPath(it.id)?.let { file -> Files.isRegularFile(file) } == true }
    }

    private fun readProfiles(): List<CookieProfile> {
        if (!Files.isRegularFile(index)) return emptyList()
        val size = runCatching { Files.size(index) }.getOrDefault(0L)
        if (size !in 1..MAX_INDEX_BYTES.toLong()) return emptyList()
        return runCatching {
            json.decodeFromString<List<CookieProfile>>(Files.readString(index))
                .filter { profile ->
                    runCatching { UUID.fromString(profile.id) }.isSuccess &&
                        profile.fileName == profile.id + ".txt" &&
                        profile.name.isNotBlank()
                }.take(MAX_PROFILES)
        }.getOrDefault(emptyList())
    }

    private fun saveProfiles(profiles: List<CookieProfile>) {
        Files.createDirectories(root)
        writeAtomically(index, json.encodeToString(profiles.take(MAX_PROFILES)))
    }

    private fun activeId(): String? {
        if (!Files.isRegularFile(activeFile)) return null
        return runCatching { Files.readString(activeFile).trim() }.getOrNull()
            ?.takeIf { runCatching { UUID.fromString(it) }.isSuccess }
    }

    private fun jarPath(id: String): Path? =
        if (runCatching { UUID.fromString(id) }.isSuccess) jars.resolve("$id.txt") else null

    private fun sanitizeName(value: String): String {
        val name = value.trim().replace(Regex("[\\p{Cntrl}]"), " ").take(MAX_NAME_LENGTH)
        require(name.isNotBlank()) { "Cookie profile name cannot be empty." }
        return name
    }

    private fun writeAtomically(target: Path, content: String) {
        Files.createDirectories(target.parent)
        val temporary = Files.createTempFile(target.parent, target.fileName.toString(), ".tmp")
        try {
            Files.writeString(temporary, content)
            moveAtomically(temporary, target)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun moveAtomically(source: Path, target: Path) {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private companion object {
        const val MAX_PROFILES = 100
        const val MAX_INDEX_BYTES = 1024 * 1024
        const val MAX_NAME_LENGTH = 120
    }
}
