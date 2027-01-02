"""Static integrity check for the ADB Menu IntelliJ plugin manifest.

Verifies META-INF/plugin.xml parses, required metadata is present, every
referenced Kotlin class (action, group, factory, implementation) has a source
file declaring it, every icon path exists under src/main/resources, and that
action/group ids are unique. Paths are resolved relative to this script, so no
machine-specific paths are needed. Exit code 0 = pass, 1 = failure.
"""

from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PLUGIN_XML = ROOT / "src" / "main" / "resources" / "META-INF" / "plugin.xml"
KOTLIN_SRC = ROOT / "src" / "main" / "kotlin"
RESOURCES = ROOT / "src" / "main" / "resources"

CLASS_ATTRS = ("class", "implementation", "factoryClass", "errorHandler")
ID_TAGS = ("action", "group")
PLUGIN_ID_RE = re.compile(r"^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$")

errors: list[str] = []


def fail(msg: str) -> None:
    errors.append(msg)


def find_class_source(fqn: str) -> Path | None:
    """Return the Kotlin/Java file declaring `fqn`, or None."""
    package, _, simple = fqn.rpartition(".")
    rel = Path(*package.split("."))
    for ext in (".kt", ".java"):
        candidate = KOTLIN_SRC / rel / f"{simple}{ext}"
        if candidate.is_file():
            return candidate
    return None


def check_class_declared(fqn: str, where: str) -> None:
    source = find_class_source(fqn)
    if source is None:
        fail(f"{where}: no source file for class '{fqn}' under src/main/kotlin")
        return
    simple = fqn.rpartition(".")[2]
    text = source.read_text(encoding="utf-8")
    if not re.search(rf"\b(class|object)\s+{re.escape(simple)}\b", text):
        fail(f"{where}: '{source.name}' does not declare class/object '{simple}'")


def main() -> int:
    if not PLUGIN_XML.is_file():
        print(f"FAIL: missing {PLUGIN_XML.relative_to(ROOT)}")
        return 1

    try:
        tree = ET.parse(PLUGIN_XML)
    except ET.ParseError as exc:
        print(f"FAIL: plugin.xml is not well-formed XML: {exc}")
        return 1

    root = tree.getroot()
    if root.tag != "idea-plugin":
        fail(f"root element is '{root.tag}', expected 'idea-plugin'")

    plugin_id = (root.findtext("id") or "").strip()
    if not PLUGIN_ID_RE.match(plugin_id):
        fail(f"<id> missing or malformed: '{plugin_id}'")
    for tag in ("name", "vendor"):
        if not (root.findtext(tag) or "").strip():
            fail(f"<{tag}> is missing or empty")
    description = (root.findtext("description") or "").strip()
    if len(description) < 100:
        fail(f"<description> too short ({len(description)} chars); plugin listing needs real text")

    depends = [d.text.strip() for d in root.findall("depends") if d.text]
    if "com.intellij.modules.platform" not in depends:
        fail("<depends> does not include com.intellij.modules.platform")

    extensions = root.find("extensions")
    if extensions is not None:
        for ext in extensions:
            for attr in CLASS_ATTRS:
                value = ext.get(attr)
                if value:
                    check_class_declared(value, f"<{ext.tag} {attr}>")
            if ext.get("icon"):
                check_icon(ext.get("icon"), f"<{ext.tag}>")

    seen_ids: dict[str, str] = {}
    for tag in ID_TAGS:
        for node in root.iter(tag):
            node_id = node.get("id")
            cls = node.get("class")
            where = f"<{tag} id='{node_id}'>"
            if not node_id:
                fail(f"<{tag}> without an id attribute")
            elif node_id in seen_ids:
                fail(f"duplicate id '{node_id}' ({seen_ids[node_id]} and {tag})")
            else:
                seen_ids[node_id] = tag
            if tag == "action" and not (node.get("text") or "").strip():
                fail(f"{where}: missing text attribute")
            if tag == "action" and not cls:
                fail(f"{where}: action has no class attribute")
            if cls:
                check_class_declared(cls, where)
            if node.get("icon"):
                check_icon(node.get("icon"), where)

    if "AdbMenu" not in seen_ids:
        fail("action group 'AdbMenu' is missing from <actions>")
    else:
        check_quick_list_parity(root)

    if errors:
        print(f"FAIL: plugin.xml checks ({len(errors)} problem(s)):")
        for msg in errors:
            print(f"  - {msg}")
        return 1

    actions = sum(1 for _ in root.iter("action"))
    print(f"OK: plugin.xml valid ({plugin_id}, {actions} actions, all classes and icons resolved)")
    return 0


QUICK_LIST_ID = "io.github.raghavsatyadev.adbidea.action.AdbIdeaQuickList"
QUICK_LIST_FQN = "io.github.raghavsatyadev.adbidea.action.QuickListAction"
ADD_ACTION_RE = re.compile(r'\baddAction\(\s*"([^"]+)"')


def check_quick_list_parity(root: ET.Element) -> None:
    adb_menu_group = next(
        (g for g in root.iter("group") if g.get("id") == "AdbMenu"),
        None,
    )
    if adb_menu_group is None:
        return
    menu_ids = {
        a.get("id")
        for a in adb_menu_group.findall("action")
        if a.get("id") and a.get("id") != QUICK_LIST_ID
    }
    source = find_class_source(QUICK_LIST_FQN)
    if source is None:
        fail(f"QuickListAction parity: missing source for '{QUICK_LIST_FQN}'")
        return
    quick_list_ids = ADD_ACTION_RE.findall(source.read_text(encoding="utf-8"))
    seen_quick: set[str] = set()
    for action_id in quick_list_ids:
        if action_id in seen_quick:
            fail(f"QuickListAction.kt: duplicate addAction('{action_id}')")
        seen_quick.add(action_id)
    missing = sorted(menu_ids - seen_quick)
    if missing:
        fail(f"QuickListAction.kt is missing AdbMenu action(s): {', '.join(missing)}")
    extra = sorted(seen_quick - menu_ids)
    if extra:
        fail(
            f"QuickListAction.kt references action(s) not in <group id='AdbMenu'>: "
            f"{', '.join(extra)}"
        )


def check_icon(icon: str, where: str) -> None:
    if not icon.startswith("/"):
        return
    path = RESOURCES / icon.lstrip("/")
    if not path.is_file():
        fail(f"{where}: icon '{icon}' not found under src/main/resources")


if __name__ == "__main__":
    sys.exit(main())
