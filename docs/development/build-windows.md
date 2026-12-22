# Windows development build

## Prerequisites

- Windows 10/11 x64
- JDK 21
- Gradle 9.8.1

## Commands

Run the application:

```powershell
gradle :desktopApp:run
```

Run tests and static checks:

```powershell
gradle :desktopApp:test :desktopApp:check
```

Create a local application image:

```powershell
gradle :desktopApp:createDistributable
```

Create Windows installers:

```powershell
gradle :desktopApp:packageExe :desktopApp:packageMsi
```

The Windows installer tasks must run on Windows. Cross-OS installer generation is not supported by the Compose packaging plugin.
