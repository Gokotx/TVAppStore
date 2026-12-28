"""Collect the Android permissions an app's TV build really declares.

A TV manifest often declares no <uses-permission> of its own:

- a build-flavor manifest such as `app/src/tv/AndroidManifest.xml` inherits the
  permissions of the module's `src/main/AndroidManifest.xml` through Gradle's
  manifest merger;
- a separate TV app module such as `tv/src/main/AndroidManifest.xml` receives
  permissions from the library modules it depends on (`core/src/main/...`),
  declared in its build file as `project(":core")` or `projects.core`.

This module unions those real manifests from the same repository, so the catalog
only shows permissions that are actually declared in the project (nothing is
inferred or invented). Separate application modules (for example the phone app of
a repo that also ships a TV app) are deliberately left out.
"""

from __future__ import annotations

import re
from typing import Callable

import httpx

try:  # imported as a package module (catalog-builder on sys.path)
    from discover_all_sources import PERMISSION_RE
except ImportError:  # pragma: no cover - direct execution fallback
    from .discover_all_sources import PERMISSION_RE  # type: ignore

MANIFEST_NAME = "AndroidManifest.xml"
GRADLE_NAMES = ("build.gradle.kts", "build.gradle")
SETTINGS_NAMES = ("settings.gradle.kts", "settings.gradle")
MAX_MODULES = 24
MAX_LIBRARY_SCAN = 60

SOURCE_SET_RE = re.compile(r"^(?P<module>(?:.*/)?)src/(?P<set>[^/]+)/AndroidManifest\.xml$")
EXCLUDED_MANIFEST_RE = re.compile(
    r"(^|/)(src/(androidTest|test|androidDeviceTest|debug|profile)|testing|e2e|fixtures?|benchmark|"
    r"samples?|examples?|demo|third_party|tools|docs|templates?)(/|$)",
    re.IGNORECASE,
)
PROJECT_CALL_RE = re.compile(r"""project\(\s*["'](:?[^"']+)["']\s*\)""")
PROJECT_ACCESSOR_RE = re.compile(r"\bprojects\.([A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)*)")
INCLUDE_NAME_RE = re.compile(r"""["'](:[^"']+)["']""")


def permissions_in(manifest_text: str) -> list[str]:
    """Unique `<uses-permission>` names in declaration order."""
    return list(dict.fromkeys(PERMISSION_RE.findall(manifest_text or "")))


def merge_permissions(current: list[str], extra: list[str]) -> list[str]:
    merged = list(current)
    for perm in extra:
        if perm not in merged:
            merged.append(perm)
    return merged


def split_manifest_path(path: str) -> tuple[str, str]:
    """Return (module_dir, source_set) for a Gradle module manifest path.

    `app/src/tv/AndroidManifest.xml` -> ("app", "tv").
    A root-level manifest returns ("", "root").
    """
    match = SOURCE_SET_RE.match(path or "")
    if match:
        return match.group("module").rstrip("/"), match.group("set")
    return "", "root"


def _camel(segment: str) -> str:
    parts = [p for p in re.split(r"[-_]+", segment) if p]
    if not parts:
        return ""
    return parts[0] + "".join(p[:1].upper() + p[1:] for p in parts[1:])


def accessor_for(module_path: str) -> str:
    """Gradle type-safe accessor for a module: "app/shared/ui-episode" -> "app.shared.uiEpisode"."""
    return ".".join(filter(None, (_camel(part) for part in module_path.split("/"))))


def parse_settings_modules(settings_text: str) -> list[str]:
    """Module paths (e.g. "core/model") from `include` statements in settings.gradle(.kts)."""
    modules: list[str] = []
    for line in (settings_text or "").splitlines():
        stripped = line.strip()
        if not stripped.startswith("include"):
            continue
        for name in INCLUDE_NAME_RE.findall(stripped):
            path = name.strip(":").replace(":", "/")
            if path and path not in modules:
                modules.append(path)
    return modules


def project_dependencies(build_text: str, modules: list[str]) -> list[str]:
    """Module paths referenced by a build file via `project(":x")` or `projects.x` accessors."""
    text = build_text or ""
    deps: list[str] = []

    def add(path: str) -> None:
        if path and path not in deps:
            deps.append(path)

    for match in PROJECT_CALL_RE.finditer(text):
        add(match.group(1).strip(":").replace(":", "/"))

    accessors = {accessor_for(mod): mod for mod in modules}
    for match in PROJECT_ACCESSOR_RE.finditer(text):
        chain = match.group(1)
        if chain in accessors:
            add(accessors[chain])
            continue
        # Longest module accessor that prefixes the chain (e.g. projects.app.shared.uiEpisode).
        best = ""
        for mod_acc in accessors:
            if chain.startswith(mod_acc + ".") and len(mod_acc) > len(best):
                best = mod_acc
        if best:
            add(accessors[best])
    return deps


def is_library_build(build_text: str) -> bool:
    """True when a module build file describes a library, not a standalone application."""
    text = build_text or ""
    if "com.android.application" in text or "applicationId" in text:
        return False
    return any(
        marker in text
        for marker in (
            "com.android.library",
            "java-library",
            'kotlin("jvm")',
            "org.jetbrains.kotlin.jvm",
            "org.jetbrains.kotlin.multiplatform",
        )
    )


def api_headers() -> dict[str, str]:
    """Headers for api.github.com, using GITHUB_TOKEN / GH_TOKEN when available."""
    import os

    headers = {"User-Agent": "TVAppStore-CatalogBuilder/1.0", "Accept": "application/vnd.github+json"}
    token = os.getenv("GITHUB_TOKEN") or os.getenv("GH_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    return headers


class PermissionCollector:
    """Union the permissions declared across one repository's TV app manifests."""

    def __init__(
        self,
        client: httpx.Client,
        api_client: httpx.Client | None,
        repo: str,
        branch: str,
        raw_url: Callable[[str, str, str], str],
    ) -> None:
        self.client = client
        self.api_client = api_client
        self.repo = repo
        self.branch = branch
        self.raw_url = raw_url
        self._files: dict[str, str | None] = {}
        self._tree: list[str] | None = None
        self._modules: list[str] | None = None

    # -- fetching helpers -------------------------------------------------
    def _raw(self, path: str) -> str | None:
        if path in self._files:
            return self._files[path]
        text: str | None = None
        try:
            resp = self.client.get(self.raw_url(self.repo, self.branch, path), timeout=8.0)
            if resp.status_code == 200:
                text = resp.text
        except httpx.HTTPError:
            text = None
        self._files[path] = text
        return text

    def _build_file(self, module_dir: str) -> str | None:
        for name in GRADLE_NAMES:
            text = self._raw(f"{module_dir}/{name}" if module_dir else name)
            if text:
                return text
        return None

    def _tree_paths(self) -> list[str]:
        if self._tree is not None:
            return self._tree
        paths: list[str] = []
        if self.api_client is not None:
            try:
                resp = self.api_client.get(
                    f"https://api.github.com/repos/{self.repo}/git/trees/{self.branch}",
                    params={"recursive": 1},
                    timeout=20.0,
                )
                if resp.status_code == 200:
                    paths = [
                        str(item.get("path") or "")
                        for item in (resp.json().get("tree") or [])
                        if item.get("type") == "blob"
                    ]
            except (httpx.HTTPError, ValueError):
                paths = []
        self._tree = paths
        return paths

    def _settings_modules(self) -> list[str]:
        if self._modules is not None:
            return self._modules
        modules: list[str] = []
        for name in SETTINGS_NAMES:
            text = self._raw(name)
            if text:
                modules = parse_settings_modules(text)
                break
        self._modules = modules
        return modules

    # -- collection -------------------------------------------------------
    def collect(self, manifest_path: str, manifest_text: str) -> list[str]:
        perms = permissions_in(manifest_text)
        module_dir, source_set = split_manifest_path(manifest_path)

        # 1. A flavor manifest (src/tv, src/phone, ...) is merged with the module's main manifest.
        if source_set not in ("main", "root") and module_dir:
            main_text = self._raw(f"{module_dir}/src/main/{MANIFEST_NAME}")
            if main_text:
                perms = merge_permissions(perms, permissions_in(main_text))

        # 2. Permissions from library modules referenced through the module's build file.
        modules = self._settings_modules()
        seen: set[str] = {module_dir}
        queue: list[str] = []
        build = self._build_file(module_dir)
        if build:
            queue.extend(d for d in project_dependencies(build, modules) if d not in seen)
        while queue and len(seen) < MAX_MODULES:
            mod = queue.pop(0)
            if mod in seen:
                continue
            seen.add(mod)
            dep_text = self._raw(f"{mod}/src/main/{MANIFEST_NAME}")
            if dep_text:
                perms = merge_permissions(perms, permissions_in(dep_text))
            dep_build = self._build_file(mod)
            if dep_build:
                queue.extend(d for d in project_dependencies(dep_build, modules) if d not in seen)
        if perms:
            return perms

        # 3. Still nothing: the TV module's dependencies may live in a Gradle convention
        #    plugin. Fall back to every library module in the repo (never other app modules).
        scanned = 0
        for path in self._tree_paths():
            if scanned >= MAX_LIBRARY_SCAN:
                break
            if not path.endswith("/" + MANIFEST_NAME) or EXCLUDED_MANIFEST_RE.search(path):
                continue
            mod, dep_set = split_manifest_path(path)
            if not mod or dep_set != "main" or mod in seen:
                continue
            seen.add(mod)
            scanned += 1
            mod_build = self._build_file(mod)
            if not mod_build or not is_library_build(mod_build):
                continue
            text = self._raw(path)
            if text:
                perms = merge_permissions(perms, permissions_in(text))
        return perms
