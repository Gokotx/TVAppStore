from __future__ import annotations

import json
from pathlib import Path
from typing import Any

from jsonschema import Draft202012Validator, FormatChecker

DEFAULT_SCHEMA_PATH = Path(__file__).resolve().parents[2] / "schema" / "catalog.schema.json"


class CatalogValidator:
    """Validates catalog payloads against schema/catalog.schema.json."""

    def __init__(self, schema_path: Path | str = DEFAULT_SCHEMA_PATH) -> None:
        self.schema_path = Path(schema_path)
        self.schema: dict[str, Any] = json.loads(self.schema_path.read_text(encoding="utf-8"))
        self._validator = Draft202012Validator(self.schema, format_checker=FormatChecker())

    def iter_errors(self, payload: dict[str, Any]) -> list[str]:
        return [
            f"{'/'.join(str(p) for p in err.path) or '<root>'}: {err.message}"
            for err in self._validator.iter_errors(payload)
        ]

    def validate(self, payload: dict[str, Any]) -> None:
        errors = self.iter_errors(payload)
        if errors:
            raise ValueError("Catalog schema validation failed:\n- " + "\n- ".join(errors))