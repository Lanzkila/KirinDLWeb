package com.kirin.desktop.gallery

import com.kirin.desktop.data.AppPaths
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class ManagedPythonInstallResult(
    val executable: Path,
    val version: String,
)

class ManagedPythonInstaller(
    private val dataDirectory: Path = AppPaths.dataDirectory(),
) {
    private val runtimeDirectory = dataDirectory.resolve("runtime/python")
    private val managedDirectory = runtimeDirectory.resolve(MANAGED_DIRECTORY_NAME)

    fun managedPythonExecutable(): Path? {
        val direct = managedDirectory.resolve("python.exe")
        if (Files.isRegularFile(direct)) return direct
        return findPythonExecutable(managedDirectory, MAX_PYTHON_SEARCH_DEPTH)
    }

    fun pythonManagerAvailable(): Boolean = findPythonManager() != null

    suspend fun inspectInstalledRuntime(): ManagedPythonInstallResult? = withContext(Dispatchers.IO) {
        val executable = managedPythonExecutable() ?: return@withContext null
        val result = runCommand(listOf(executable.toString(), "--version"), VERSION_TIMEOUT_SECONDS)
        if (result.exitCode != 0) return@withContext null
        val version = parsePythonVersion(result.output) ?: return@withContext null
        ManagedPythonInstallResult(executable, version)
    }

    suspend fun installOrUpdate(
        onStatus: (String) -> Unit = {},
    ): ManagedPythonInstallResult = withContext(Dispatchers.IO) {
        if (!isWindows()) {
            throw IllegalStateException("Managed Python installation is currently supported on Windows only.")
        }

        val manager = findPythonManager()
            ?: throw IllegalStateException(
                "The official Python Install Manager was not found. Install it from python.org, then retry.",
            )
        val help = runCommand(
            listOf(manager.toString(), "install", "--help"),
            MANAGER_TIMEOUT_SECONDS,
        )
        if (help.exitCode != 0 || !supportsTargetInstall(help.output)) {
            throw IllegalStateException(
                "The installed Python command does not support target installations. " +
                    "Update the official Python Install Manager, then retry.",
            )
        }

        Files.createDirectories(runtimeDirectory)
        val stagingDirectory = runtimeDirectory.resolve(".managed-python-staging-" + UUID.randomUUID())
        val backupDirectory = runtimeDirectory.resolve(".managed-python-backup-" + UUID.randomUUID())
        var previousRuntimeBackedUp = false

        try {
            onStatus("Downloading Python " + PYTHON_VERSION + " through the official Python Install Manager.")
            val install = runCommand(
                installCommand(manager.toString(), stagingDirectory),
                INSTALL_TIMEOUT_SECONDS,
            )
            if (install.exitCode != 0) {
                throw IOException(
                    "Python installation failed. " + install.output.takeLast(MAX_ERROR_OUTPUT),
                )
            }

            val stagedPython = findPythonExecutable(stagingDirectory, MAX_PYTHON_SEARCH_DEPTH)
                ?: throw IOException("The Python Install Manager completed without producing python.exe.")
            val stagedVersion = readPythonVersion(stagedPython)
            if (!isSupportedVersion(stagedVersion)) {
                throw IOException(
                    "Unsupported managed Python version: " + stagedVersion +
                        ". KirinDL currently requires Python " + PYTHON_VERSION + ".",
                )
            }

            onStatus("Validating Python, venv and pip before activation.")
            validateRuntime(stagedPython, stagingDirectory)

            onStatus("Activating the validated Python runtime.")
            if (Files.exists(managedDirectory)) {
                moveDirectory(managedDirectory, backupDirectory)
                previousRuntimeBackedUp = true
            }

            try {
                moveDirectory(stagingDirectory, managedDirectory)
                val activatedPython = findPythonExecutable(managedDirectory, MAX_PYTHON_SEARCH_DEPTH)
                    ?: throw IOException("The activated Python runtime is missing python.exe.")
                val activatedVersion = readPythonVersion(activatedPython)
                if (activatedVersion != stagedVersion) {
                    throw IOException("The activated Python runtime failed its version check.")
                }
                if (previousRuntimeBackedUp) {
                    runCatching { deleteDirectory(backupDirectory) }
                }
                onStatus("Python " + activatedVersion + " is ready for Gallery-DL.")
                ManagedPythonInstallResult(activatedPython, activatedVersion)
            } catch (error: Exception) {
                if (Files.exists(managedDirectory)) {
                    runCatching { deleteDirectory(managedDirectory) }
                }
                if (previousRuntimeBackedUp && Files.exists(backupDirectory)) {
                    moveDirectory(backupDirectory, managedDirectory)
                    previousRuntimeBackedUp = false
                }
                throw error
            }
        } finally {
            if (Files.exists(stagingDirectory)) {
                runCatching { deleteDirectory(stagingDirectory) }
            }
            if (previousRuntimeBackedUp && Files.exists(backupDirectory) && Files.exists(managedDirectory)) {
                runCatching { deleteDirectory(backupDirectory) }
            }
        }
    }

    private suspend fun validateRuntime(python: Path, stagingDirectory: Path) {
        val validationEnvironment = stagingDirectory.resolve(".kirin-validation-venv")
        try {
            val createEnvironment = runCommand(
                listOf(python.toString(), "-m", "venv", validationEnvironment.toString()),
                VALIDATION_TIMEOUT_SECONDS,
            )
            val venvPython = validationEnvironment.resolve("Scripts/python.exe")
            if (createEnvironment.exitCode != 0 || !Files.isRegularFile(venvPython)) {
                throw IOException(
                    "The downloaded Python runtime could not create a virtual environment. " +
                        createEnvironment.output.takeLast(MAX_ERROR_OUTPUT),
                )
            }

            val pipCheck = runCommand(
                listOf(venvPython.toString(), "-m", "pip", "--version"),
                VERSION_TIMEOUT_SECONDS,
            )
            if (pipCheck.exitCode != 0 || !pipCheck.output.contains("pip", ignoreCase = true)) {
                throw IOException(
                    "The downloaded Python runtime failed its pip validation. " +
                        pipCheck.output.takeLast(MAX_ERROR_OUTPUT),
                )
            }
        } finally {
            if (Files.exists(validationEnvironment)) {
                deleteDirectory(validationEnvironment)
            }
        }
    }

    private suspend fun readPythonVersion(python: Path): String {
        val result = runCommand(listOf(python.toString(), "--version"), VERSION_TIMEOUT_SECONDS)
        if (result.exitCode != 0) {
            throw IOException("Could not start the managed Python executable. " + result.output.takeLast(MAX_ERROR_OUTPUT))
        }
        return parsePythonVersion(result.output)
            ?: throw IOException("Python returned an unrecognised version string.")
    }

    private suspend fun runCommand(
        command: List<String>,
        timeoutSeconds: Long,
    ): CommandResult {
        val process = try {
            ProcessBuilder(command).redirectErrorStream(true).start()
        } catch (error: Exception) {
            throw IOException("Could not start Python command: " + error.message, error)
        }

        val output = ByteArrayOutputStream()
        val reader = thread(
            isDaemon = true,
            name = "kirindl-managed-python-output",
        ) {
            process.inputStream.use { input ->
                val buffer = ByteArray(8192)
                var stored = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    val remaining = MAX_COMMAND_OUTPUT - stored
                    if (remaining > 0) {
                        val accepted = minOf(count, remaining)
                        synchronized(output) { output.write(buffer, 0, accepted) }
                        stored += accepted
                    }
                }
            }
        }

        try {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds)
            while (true) {
                currentCoroutineContext().ensureActive()
                if (process.waitFor(PROCESS_POLL_MILLIS, TimeUnit.MILLISECONDS)) break
                if (System.nanoTime() >= deadline) {
                    destroyProcessTree(process)
                    reader.join(READER_JOIN_MILLIS)
                    return CommandResult(-1, "Python command timed out.")
                }
            }
            reader.join(READER_JOIN_MILLIS)
            val captured = synchronized(output) {
                output.toString(StandardCharsets.UTF_8).trim()
            }
            return CommandResult(process.exitValue(), captured)
        } catch (cancelled: CancellationException) {
            destroyProcessTree(process)
            reader.join(READER_JOIN_MILLIS)
            throw cancelled
        } finally {
            if (process.isAlive) destroyProcessTree(process)
        }
    }

    private fun destroyProcessTree(process: Process) {
        runCatching {
            process.toHandle().descendants().use { descendants ->
                descendants.forEach { child -> child.destroyForcibly() }
            }
        }
        if (process.isAlive) process.destroyForcibly()
    }

    private fun findPythonManager(): Path? {
        if (!isWindows()) return null
        val candidates = buildList {
            val localAppData = System.getenv("LOCALAPPDATA")?.takeIf(String::isNotBlank)
            if (localAppData != null) {
                add(Path.of(localAppData).resolve("Microsoft/WindowsApps/py.exe"))
                add(Path.of(localAppData).resolve("Programs/Python/Launcher/py.exe"))
            }
            System.getenv("PATH").orEmpty()
                .split(File.pathSeparator)
                .filter(String::isNotBlank)
                .forEach { directory ->
                    runCatching { add(Path.of(directory).resolve("py.exe")) }
                }
        }
        return candidates.firstOrNull(Files::isRegularFile)
    }

    private fun findPythonExecutable(root: Path, maxDepth: Int): Path? {
        if (!Files.isDirectory(root)) return null
        return Files.walk(root, maxDepth).use { paths ->
            paths.iterator().asSequence()
                .filter { path ->
                    Files.isRegularFile(path) &&
                        path.fileName.toString().equals("python.exe", ignoreCase = true)
                }
                .minByOrNull(Path::getNameCount)
        }
    }

    private fun moveDirectory(source: Path, destination: Path) {
        try {
            Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, destination)
        }
    }

    private fun deleteDirectory(directory: Path) {
        if (!Files.exists(directory)) return
        Files.walk(directory).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
        }
    }

    private fun isWindows(): Boolean =
        System.getProperty("os.name").lowercase().contains("win")

    private data class CommandResult(
        val exitCode: Int,
        val output: String,
    )

    companion object {
        private const val MANAGED_DIRECTORY_NAME = "managed"
        private const val PYTHON_VERSION = "3.14"
        private const val MAX_PYTHON_SEARCH_DEPTH = 5
        private const val MAX_COMMAND_OUTPUT = 128 * 1024
        private const val MAX_ERROR_OUTPUT = 1800
        private const val PROCESS_POLL_MILLIS = 250L
        private const val READER_JOIN_MILLIS = 2000L
        private const val MANAGER_TIMEOUT_SECONDS = 30L
        private const val VERSION_TIMEOUT_SECONDS = 30L
        private const val VALIDATION_TIMEOUT_SECONDS = 120L
        private const val INSTALL_TIMEOUT_SECONDS = 20L * 60L

        internal fun installCommand(manager: String, target: Path): List<String> =
            listOf(manager, "install", "--target=" + target.toAbsolutePath().normalize(), PYTHON_VERSION)

        internal fun supportsTargetInstall(help: String): Boolean =
            Regex("""(?m)(?:--target(?:[=\s,]|$)|-t(?:[=\s,]|$))""").containsMatchIn(help)

        internal fun parsePythonVersion(output: String): String? =
            Regex("""\bPython\s+(3\.\d+\.\d+)\b""").find(output)?.value

        internal fun isSupportedVersion(output: String): Boolean =
            parsePythonVersion(output)?.startsWith("Python " + PYTHON_VERSION + ".") == true
    }
}
