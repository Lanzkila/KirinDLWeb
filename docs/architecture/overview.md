# Desktop architecture overview

## Application boundary

The Desktop application is independent from the Android Gradle application. Android platform APIs, Android storage APIs, Android services and Android-only downloader wrappers must not be imported into this project.

## Layers

- UI: Compose Desktop screens and navigation.
- Application: use cases coordinating URL inspection, downloads, cancellation and history.
- Domain: platform-neutral download tasks, engine capabilities and progress models.
- Engine adapters: process wrappers for yt-dlp, gallery-dl, FFmpeg and aria2.
- Infrastructure: process execution, filesystem, preferences, persistence and logs.
- Packaging: Windows native application image and installer generation.

## Runtime rules

- Resolve bundled or managed executables from an explicit runtime directory.
- Validate engine versions and checksums before execution.
- Never concatenate untrusted user input into shell command strings. Use process APIs with argument lists.
- Capture stdout/stderr asynchronously and support cancellation without leaving child processes orphaned.
- Keep user data outside the installation directory.
