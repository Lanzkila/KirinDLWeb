# Gallery-DL desktop adapter

The desktop adapter follows the KirinDL Android engine strategy:

1. Resolve the current master commit through the Codeberg Forgejo API.
2. Download the archive for that immutable commit.
3. Safely extract only the upstream gallery_dl package into a staging directory.
4. Swap the staged package into the current engine directory with rollback support.
5. Invoke the original bridge through an isolated Python virtual environment.

The bridge source is packaged under desktopApp/src/main/resources/python/. Config, cookies and cache remain outside the engine directory so engine updates do not delete user settings.
