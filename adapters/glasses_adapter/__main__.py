from __future__ import annotations

import asyncio

from .config import load_settings
from .server import run


def main() -> None:
    settings = load_settings()
    asyncio.run(run(settings))


if __name__ == "__main__":
    main()
