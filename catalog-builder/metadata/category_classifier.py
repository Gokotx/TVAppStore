from __future__ import annotations

from pathlib import Path

import yaml

from storage.models import CategoryAssignment, CategoryDefinition

DEFAULT_CATEGORIES_PATH = Path(__file__).resolve().parents[1] / "config" / "categories.yaml"


class CategoryClassifier:
    def __init__(self, config_path: Path | str = DEFAULT_CATEGORIES_PATH) -> None:
        raw = yaml.safe_load(Path(config_path).read_text(encoding="utf-8"))
        self.rules: list[dict] = raw.get("categories") or []
        self.definitions: list[CategoryDefinition] = [
            CategoryDefinition(
                id=item["id"],
                name=item["name"],
                name_en=item["nameEn"],
                order=int(item.get("order", 0)),
            )
            for item in self.rules
        ]

    def classify(
        self,
        *,
        name: str,
        summary: str = "",
        description: str = "",
        topics: list[str] | None = None,
        tags: list[str] | None = None,
        package_name: str = "",
        max_categories: int = 3,
    ) -> list[CategoryAssignment]:
        corpus = " ".join(
            [name, summary, description, package_name, " ".join(topics or []), " ".join(tags or [])]
        ).lower()
        scored: list[tuple[str, float]] = []
        for rule in self.rules:
            cat_id = rule["id"]
            kws = [str(k).lower() for k in (rule.get("keywords") or [])]
            if not kws:
                continue
            hits = sum(1 for kw in kws if kw in corpus)
            if hits > 0:
                confidence = min(0.95, 0.45 + 0.15 * hits)
                scored.append((cat_id, round(confidence, 2)))

        if not scored:
            return [CategoryAssignment(id="other", confidence=0.3, is_primary=True, source="rule")]

        scored.sort(key=lambda pair: pair[1], reverse=True)
        assignments: list[CategoryAssignment] = []
        for idx, (cat_id, conf) in enumerate(scored[:max_categories]):
            assignments.append(
                CategoryAssignment(
                    id=cat_id,
                    confidence=conf,
                    is_primary=(idx == 0),
                    source="rule",
                )
            )
        return assignments