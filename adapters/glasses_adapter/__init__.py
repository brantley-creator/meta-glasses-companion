"""Glasses Companion sidecar — speaks the phone WebSocket protocol, talks to a harness over HTTP."""

from .config import Settings, load_settings
from .server import run

__all__ = ["Settings", "load_settings", "run"]
