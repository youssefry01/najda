"""Urgency levels (moved out of load_data so the service does not need openpyxl)."""

from enum import Enum


class Level(str, Enum):
    NONE = "NONE"
    LOW = "LOW"
    MEDIUM = "MEDIUM"
    HIGH = "HIGH"
    CRITICAL = "CRITICAL"
