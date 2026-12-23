package com.kirin.desktop.gallery

import com.kirin.desktop.data.AppPaths
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class GalleryPythonRuntimeStatus(
    val ready: Boolean,
    val executable: String? = null,
    val version: String? = null,
    val requestsVersion: String? = null,
    val message: String,
)

class GalleryDlPythonRuntime(
    private val preferences: GalleryDlPreferences = GalleryDlPreferences(),
) {
    private val runtimeRoot = AppPaths.dataDirectory().resolve("runtime/python")
    private val bridgeDirectory = runtimeRoot.resolve("bridge")
    private val virtualEnvironment = runtimeRoot.resolve("gallerydl-venv")

    suspend fun setup(): GalleryPythonRuntimeStatus = withContext(Dispatchers.IO) {
        prepareBridgeResources()
        val baseCommand = findBasePython()
            ?: return@withContext GalleryPythonRuntimeStatus(
                ready = false,
                message = "Python 3.9 or newer was not found. Install Python and select python.exe.",
            )

        Files.createDirectories(runtimeRoot)
        val baseIdentity = baseCommand.joinToString("\n") + "\n" +
            runCommand(baseCommand + listOf("--version"), 10).output.trim()
        val identityFile = virtualEnvironment.resolve("BASE_PYTHON")
        val venvPython = venvExecutable()
        val existingIdentity = runCatching {
            if (Files.isRegularFile(identityFile)) Files.readString(identityFile) else ""
        }.getOrDefault("")

        if (!Files.isRegularFile(venvPython) || existingIdentity != baseIdentity) {
            virtualEnvironment.toFile().deleteRecursively()
            val result = runCommand(
                baseCommand + listOf("-m", "venv", virtualEnvironment.toString()),
                300,
            )
            if (result.exitCode != 0 || !Files.isRegularFile(venvPython)) {
                throw IOException(
                    "Could not create the private Python environment. " +
                        result.output.takeLast(1200),
                )
            }
            Files.writeString(identityFile, baseIdentity)
        }

        var dependencyCheck = runCommand(
            listOf(venvPython.toString(), "-c", "import requests, sqlite3; print(requests.__version__)"),
            20,
        )
        if (dependencyCheck.exitCode != 0) {
            val pip = runCommand(
                listOf(
                    venvPython.toString(),
                    "-m", "pip",
                    "install",
                    "--disable-pip-version-check",
                    "requests",
                ),
                600,
            )
            if (pip.exitCode != 0) {
                throw IOException(
                    "Could not install Requests in KirinDL's private Python environment. " +
                        pip.output.takeLast(1600),
                )
            }
            dependencyCheck = runCommand(
                listOf(venvPython.toString(), "-c", "import requests, sqlite3; print(requests.__version__)"),
                20,
            )
        }
        if (dependencyCheck.exitCode != 0) {
            throw IOException("The private Python environment is missing its required Requests module.")
        }

        val version = runCommand(
            listOf(venvPython.toString(), "--version"),
            15,
        ).output.trim().lineSequence().firstOrNull().orEmpty()
        GalleryPythonRuntimeStatus(
            ready = true,
            executable = venvPython.toString(),
            version = version,
            requestsVersion = dependencyCheck.output.trim(),
            message = "Private Python runtime is ready.",
        )
    }

    suspend fun check(): GalleryPythonRuntimeStatus = withContext(Dispatchers.IO) {
        val python = venvExecutable()
        if (!Files.isRegularFile(python)) {
            return@withContext GalleryPythonRuntimeStatus(
                ready = false,
                message = "Private Python runtime is not set up yet.",
            )
        }
        prepareBridgeResources()
        val result = runCommand(
            listOf(python.toString(), "-c", "import requests, sqlite3; print(requests.__version__)"),
            20,
        )
        if (result.exitCode != 0) {
            GalleryPythonRuntimeStatus(
                ready = false,
                executable = python.toString(),
                message = "Private Python environment needs repair: " + result.output.takeLast(1000),
            )
        } else {
            val version = runCommand(listOf(python.toString(), "--version"), 15)
            GalleryPythonRuntimeStatus(
                ready = true,
                executable = python.toString(),
                version = version.output.trim(),
                requestsVersion = result.output.trim(),
                message = "Private Python runtime is ready.",
            )
        }
    }

    fun pythonExecutable(): Path {
        val executable = venvExecutable()
        if (!Files.isRegularFile(executable)) {
            throw IllegalStateException("Set up the private Python runtime before using Gallery-DL.")
        }
        return executable
    }

    fun cliScript(): Path {
        prepareBridgeResources()
        val script = bridgeDirectory.resolve("gallery_cli.py")
        if (!Files.isRegularFile(script)) {
            throw IllegalStateException("Gallery-DL command bridge was not installed.")
        }
        return script
    }

    private fun prepareBridgeResources() {
        Files.createDirectories(bridgeDirectory)
        copyResource("/python/gallery_bridge.py", bridgeDirectory.resolve("gallery_bridge.py"))
        copyResource("/python/gallery_cli.py", bridgeDirectory.resolve("gallery_cli.py"))
    }

    private fun copyResource(resource: String, destination: Path) {
        val input = GalleryDlPythonRuntime::class.java.getResourceAsStream(resource)
            ?: throw IOException("Bundled Gallery-DL bridge resource is missing: " + resource)
        val temporary = Files.createTempFile(destination.parent, "gallery-bridge-", ".tmp")
        try {
            input.use { Files.copy(it, temporary, StandardCopyOption.REPLACE_EXISTING) }
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun venvExecutable(): Path =
        if (System.getProperty("os.name").lowercase().contains("win")) {
            virtualEnvironment.resolve("Scripts/python.exe")
        } else {
            virtualEnvironment.resolve("bin/python")
        }

    private fun findBasePython(): List<String>? {
        val configured = preferences.load().pythonExecutable.trim()
        if (configured.isNotBlank()) {
            val configuredPath = runCatching { Path.of(configured).toAbsolutePath().normalize() }.getOrNull()
            if (configuredPath != null && Files.isRegularFile(configuredPath)) {
                val launcher = configuredPath.fileName.toString().lowercase()
                return if (launcher == "py.exe" || launcher == "py") {
                    listOf(configuredPath.toString(), "-3")
                } else {
                    listOf(configuredPath.toString())
                }
            }
        }

        val managedPython = ManagedPythonInstaller().managedPythonExecutable()
        if (managedPython != null) {
            val version = runCommand(listOf(managedPython.toString(), "--version"), 10)
            if (version.exitCode == 0 && isSupportedPython(version.output)) {
                return listOf(managedPython.toString())
            }
        }

        val pathDirectories = System.getenv("PATH").orEmpty().split(java.io.File.pathSeparator)
        val names = if (System.getProperty("os.name").lowercase().contains("win")) {
            listOf("python.exe", "python3.exe", "py.exe")
        } else {
            listOf("python3", "python")
        }
        for (directory in pathDirectories) {
            if (directory.isBlank()) continue
            for (name in names) {
                val candidate = runCatching { Path.of(directory).resolve(name) }.getOrNull() ?: continue
                if (!Files.isRegularFile(candidate)) continue
                val command = if (name.equals("py.exe", true) || name == "py") {
                    listOf(candidate.toString(), "-3")
                } else listOf(candidate.toString())
                val version = runCommand(command + listOf("--version"), 10)
                if (version.exitCode == 0 && isSupportedPython(version.output)) return command
            }
        }
        return null
    }

    private fun isSupportedPython(output: String): Boolean {
        val match = Regex("""Python\s+(\d+)\.(\d+)""").find(output) ?: return false
        val major = match.groupValues[1].toIntOrNull() ?: return false
        val minor = match.groupValues[2].toIntOrNull() ?: return false
        return major > 3 || (major == 3 && minor >= 9)
    }

    private fun runCommand(command: List<String>, timeoutSeconds: Long): CommandResult {
        val process = try {
            ProcessBuilder(command).redirectErrorStream(true).start()
        } catch (error: Exception) {
            return CommandResult(-1, error.message ?: "Process could not start.")
        }
        val output = ByteArrayOutputStream()
        val reader = thread(isDaemon = true, name = "kirindl-python-setup-reader") {
            process.inputStream.use { input ->
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    val remaining = MAX_COMMAND_OUTPUT - total
                    if (remaining > 0) {
                        val accepted = minOf(count, remaining)
                        output.write(buffer, 0, accepted)
                        total += accepted
                    }
                }
            }
        }

        val completed = runCatching { process.waitFor(timeoutSeconds, TimeUnit.SECONDS) }
            .getOrDefault(false)
        if (!completed) {
            destroyProcessTree(process)
            reader.join(2000)
            return CommandResult(-1, "Python command timed out.")
        }
        reader.join(5000)
        return CommandResult(process.exitValue(), output.toString(StandardCharsets.UTF_8).trim())
    }

    private fun destroyProcessTree(process: Process) {
        runCatching {
            process.toHandle().descendants().use { children ->
                children.forEach { it.destroyForcibly() }
            }
        }
        if (process.isAlive) process.destroyForcibly()
    }

    private data class CommandResult(val exitCode: Int, val output: String)

    companion object {
        private const val MAX_COMMAND_OUTPUT = 128 * 1024
    }
}
