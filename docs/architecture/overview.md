# Desktop architecture overview

## Application boundary

The Desktop application is independent from the Android Gradle application. Android platform APIs, Android storage APIs, Android services and Android-only downloader wrappers must not be imported into this project.

## Layers

- UI: Compose Desktop screens follow the Android feature grouping: `ui/common`, `ui/component`, `ui/page`, `ui/navigation` and `ui/theme`.
- Persistent data: `database` contains desktop settings, task models and local history.
- Download lifecycle: `download` owns queue scheduling, concurrency, cancellation and pause/resume.
- Runtime adapters: `util/ytdlp`, `util/gallerydl`, `util/diagnostics` and feature-specific helpers.
- Feature pages: `ui/page/home`, `ui/page/download`, `ui/page/search`, `ui/page/settings` and `ui/page/tools`.
- The source namespace remains `com.kirin.desktop`; Android-only APIs are replaced with desktop implementations. No Android Activity, Service, Context or Room runtime is imported.
- Packaging: Windows native application image and installer generation.

## Runtime rules

- Resolve bundled or managed executables from an explicit runtime directory.
- Validate engine versions and checksums before execution.
- Never concatenate untrusted user input into shell command strings. Use process APIs with argument lists.
- Capture stdout/stderr asynchronously and support cancellation without leaving child processes orphaned.
- Keep user data outside the installation directory.
