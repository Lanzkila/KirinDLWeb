import os
import sys
import traceback

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

import gallery_bridge


def main():
    args = sys.argv[1:]
    if not args:
        raise SystemExit("Missing Gallery-DL bridge command")

    command = args[0]
    if command == "diagnostics":
        if len(args) != 2:
            raise SystemExit("diagnostics requires the engine directory")
        result = gallery_bridge.diagnostics(args[1])
    elif command == "inspect":
        if len(args) != 6:
            raise SystemExit("inspect requires URL, engine, config, cookies and cache paths")
        result = gallery_bridge.inspect_url(
            args[1], args[2], args[3], args[4], args[5]
        )
    elif command == "download":
        if len(args) != 7:
            raise SystemExit("download requires URL, output, engine, config, cookies and cache paths")
        result = gallery_bridge.download(
            args[1], args[2], args[3], args[4], args[5], args[6]
        )
    else:
        raise SystemExit("Unknown Gallery-DL bridge command")

    sys.stdout.write(result if isinstance(result, str) else str(result))
    sys.stdout.write("\n")


if __name__ == "__main__":
    try:
        main()
    except Exception:
        traceback.print_exc(file=sys.stderr)
        raise
