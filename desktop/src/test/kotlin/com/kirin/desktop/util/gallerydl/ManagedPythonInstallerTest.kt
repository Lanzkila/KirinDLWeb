package com.kirin.desktop.gallery

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ManagedPythonInstallerTest {
    @Test
    fun buildsTargetInstallCommandWithoutRegisteringSystemPython() {
        val target = Files.createTempDirectory("kirindl-managed-python-target")
        try {
            assertEquals(
                listOf(
                    "py.exe",
                    "install",
                    "--target=" + target.toAbsolutePath().normalize(),
                    "3.14",
                ),
                ManagedPythonInstaller.installCommand("py.exe", target),
            )
        } finally {
            target.toFile().deleteRecursively()
        }
    }

    @Test
    fun acceptsOnlyManagerHelpThatAdvertisesTargetInstall() {
        assertTrue(ManagedPythonInstaller.supportsTargetInstall("py install [-t=|--target=<PATH>] <TAG>"))
        assertTrue(ManagedPythonInstaller.supportsTargetInstall("  --target <PATH>  Extract to directory"))
        assertFalse(ManagedPythonInstaller.supportsTargetInstall("py install <TAG>"))
    }

    @Test
    fun parsesPythonVersionFromCommandOutput() {
        assertEquals("Python 3.14.9", ManagedPythonInstaller.parsePythonVersion("Python 3.14.9"))
        assertEquals("Python 3.14.2", ManagedPythonInstaller.parsePythonVersion("launcher: Python 3.14.2\r\n"))
        assertNull(ManagedPythonInstaller.parsePythonVersion("Python 3.14"))
        assertNull(ManagedPythonInstaller.parsePythonVersion("Python runtime unavailable"))
    }

    @Test
    fun acceptsOnlyTheConfiguredPythonMinorVersion() {
        assertTrue(ManagedPythonInstaller.isSupportedVersion("Python 3.14.9"))
        assertFalse(ManagedPythonInstaller.isSupportedVersion("Python 3.13.9"))
        assertFalse(ManagedPythonInstaller.isSupportedVersion("Python 3.15.0"))
    }

    @Test
    fun findsManagedPythonOnlyInsideItsPrivateDirectory() {
        val dataDirectory = Files.createTempDirectory("kirindl-managed-python-test")
        try {
            val installer = ManagedPythonInstaller(dataDirectory)
            assertNull(installer.managedPythonExecutable())
            val executable = dataDirectory.resolve("runtime/python/managed/python.exe")
            Files.createDirectories(executable.parent)
            Files.createFile(executable)
            assertEquals(executable, installer.managedPythonExecutable())
        } finally {
            dataDirectory.toFile().deleteRecursively()
        }
    }
}
