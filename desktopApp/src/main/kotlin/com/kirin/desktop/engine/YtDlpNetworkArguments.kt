package com.kirin.desktop.engine

import com.kirin.desktop.data.DesktopSettings

/** Builds yt-dlp network arguments as argv entries; no shell quoting is used. */
internal object YtDlpNetworkArguments {
    private val ipOptions = listOf("-4", "--force-ipv4", "-6", "--force-ipv6")

    fun applyGeneral(command: List<String>, settings: DesktopSettings): List<String> {
        val args = command.toMutableList()
        if (settings.forceIpv4 && !hasAny(args, ipOptions)) insertBeforeUrl(args, listOf("-4"))
        if (settings.disableCertificateCheck && !hasOption(args, "--no-check-certificates")) {
            insertBeforeUrl(args, listOf("--no-check-certificates"))
        }
        return args
    }

    fun applyDownload(command: List<String>, settings: DesktopSettings, aria2Executable: String?): List<String> {
        val args = applyGeneral(command, settings).toMutableList()
        if (settings.concurrentFragments > 1 && !hasOption(args, "--concurrent-fragments")) {
            insertBeforeUrl(args, listOf("--concurrent-fragments", settings.concurrentFragments.coerceIn(1, 32).toString()))
        }
        if (settings.rateLimitEnabled && !hasAny(args, listOf("-r", "--limit-rate"))) {
            insertBeforeUrl(args, listOf("--limit-rate", settings.maxDownloadRateKbps.coerceIn(1, 1_000_000).toString() + "K"))
        }
        if (settings.aria2Enabled) {
            require(!aria2Executable.isNullOrBlank()) {
                "Aria2 is enabled, but aria2c.exe was not found. Place it in runtime/tools or configure its path in Settings."
            }
            if (!hasOption(args, "--downloader")) {
                insertBeforeUrl(args, listOf("--downloader", "http,https,ftp,ftps:$aria2Executable"))
            }
            if (!hasOption(args, "--external-downloader-args")) {
                val count = settings.aria2Connections.coerceIn(2, 32)
                val value = "aria2c:-x $count -s $count -k 1M --file-allocation=none --max-tries=5 --retry-wait=2 --console-log-level=warn"
                insertBeforeUrl(args, listOf("--external-downloader-args", value))
            }
        }
        return args
    }

    private fun hasAny(args: List<String>, options: List<String>) = options.any { hasOption(args, it) }
    private fun hasOption(args: List<String>, option: String) = args.any { it == option || it.startsWith("$option=") }
    private fun insertBeforeUrl(args: MutableList<String>, values: List<String>) {
        val index = args.indexOfLast { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .let { if (it < 0) args.size else it }
        args.addAll(index, values)
    }
}
