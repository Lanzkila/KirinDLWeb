# Gallery-DL Python runtime

KirinDL Desktop uses an isolated Python virtual environment under the KirinDL application data directory.

- Select a Python 3.9+ executable in Gallery-DL settings.
- The setup action creates a private virtual environment; it does not install packages into system Python.
- Requests is installed inside that virtual environment because upstream gallery-dl requires it.
- The Gallery-DL source package is downloaded separately from the official Codeberg repository and stored in the application data directory.
- The packaged gallery bridge resources are copied to the application data directory on first use.
- sqlite3 comes from Python's standard library.

Optional modules such as yt-dlp, PySocks, PyYAML, Brotli and Zstandard are reported by diagnostics when unavailable. They are not required for every extractor.
