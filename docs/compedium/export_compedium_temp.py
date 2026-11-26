from __future__ import annotations

import datetime as dt
import hashlib
import os
import pathlib
import re
import subprocess
import sys


ROOT = pathlib.Path(__file__).resolve().parents[2]
OUTPUT_DIR = ROOT / "docs" / "compedium"
EXCLUDED_DIRS = {
    ".git", ".idea", ".mvn", ".vscode", "target", "build", "out",
    "dist", "node_modules", ".gradle", "coverage", "logs", "temp", "tmp",
    "__pycache__", "compedium",
}
EXCLUDED_SUFFIXES = {
    ".class", ".jar", ".war", ".zip", ".png", ".jpg", ".jpeg", ".gif",
    ".pdf", ".p12", ".pfx", ".jks", ".keystore", ".db", ".sqlite",
    ".dump", ".bak", ".log", ".exe", ".dll", ".so", ".woff", ".woff2",
    ".ico",
    ".pem", ".key", ".der", ".cer", ".crt",
}
SECRET_PATTERNS = [
    (re.compile(r'(?im)(\b(?:password|passwd|pwd|client_secret|clientSecret|api[_-]?key|access[_-]?token|refresh[_-]?token|secret|token)\b\s*[=:]\s*)(?!\$\{)("[^"\r\n]*"|\'[^\'\r\n]*\'|[^\s,;]+)'), r"\1[REDACTED]"),
    (re.compile(r"(?im)(Authorization\s*:\s*Bearer\s+)\S+"), r"\1[REDACTED]"),
    (re.compile(r"\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b"), "[REDACTED]"),
    (re.compile(r"(?i)(://[^:/\s]+:)[^@/\s]+(@)"), r"\1[REDACTED]\2"),
    (re.compile(r"(?im)(jdbc:[^\s:]+://[^:/\s]+:)[^@/\s]+(@)"), r"\1[REDACTED]\2"),
    (re.compile(r"(?is)(-----BEGIN [A-Z ]*PRIVATE KEY-----).*?(-----END [A-Z ]*PRIVATE KEY-----)"), r"\1[REDACTED]\2"),
]


def git(*args: str) -> str:
    return subprocess.check_output(["git", *args], cwd=ROOT, text=True).strip()


def source_inventory() -> tuple[list[dict], list[tuple[str, str]]]:
    records: list[dict] = []
    excluded: list[tuple[str, str]] = []
    for current, directories, filenames in os.walk(ROOT, followlinks=False):
        directories[:] = sorted(
            name for name in directories
            if name not in EXCLUDED_DIRS and not (pathlib.Path(current) / name).is_symlink()
        )
        for filename in sorted(filenames):
            path = pathlib.Path(current) / filename
            relative = path.relative_to(ROOT).as_posix()
            if path.is_symlink():
                excluded.append((relative, "enlace simbólico"))
                continue
            if filename.startswith("CommerceCore_Backend_Auditoria_"):
                excluded.append((relative, "exportación anterior"))
                continue
            if path.suffix.lower() in EXCLUDED_SUFFIXES:
                excluded.append((relative, "binario, caché o archivo excluido por formato"))
                continue
            if filename == ".env" or filename.startswith(".env."):
                excluded.append((relative, "archivo de entorno sensible"))
                continue
            try:
                raw = path.read_bytes()
                if b"\0" in raw:
                    excluded.append((relative, "contenido binario"))
                    continue
                original = raw.decode("utf-8-sig")
                normalized = normalize_newlines(original)
                sanitized = sanitize(normalized)
                records.append({
                    "path": relative,
                    "raw": raw,
                    "original": original,
                    "text": sanitized,
                    "redacted": sanitized != normalized,
                    "bytes": len(raw),
                    "lines": sanitized.count("\n") + int(bool(sanitized) and not sanitized.endswith("\n")),
                })
            except (OSError, UnicodeError) as error:
                excluded.append((relative, f"lectura omitida: {type(error).__name__}"))
    records.sort(key=lambda record: record["path"])
    return records, excluded


def normalize_newlines(content: str) -> str:
    return content.replace("\r\n", "\n").replace("\r", "\n")


def sanitize(content: str) -> str:
    for pattern, replacement in SECRET_PATTERNS:
        content = pattern.sub(replacement, content)
    return content


def language(path: str) -> str:
    return {
        ".java": "java", ".xml": "xml", ".sql": "sql", ".md": "markdown",
        ".yml": "yaml", ".yaml": "yaml", ".properties": "properties",
        ".toml": "toml", ".json": "json", ".sh": "bash", ".ps1": "powershell",
        ".cmd": "bat", ".bat": "bat", ".py": "python", ".conf": "conf",
        ".gradle": "groovy",
    }.get(pathlib.PurePosixPath(path).suffix.lower(), "")


def section(path: str) -> str:
    value = path.lower()
    if value.startswith("src/main/resources/db/migration/"):
        return "6. Migraciones Flyway"
    if value.startswith("src/main/resources/"):
        return "5. Configuración Quarkus"
    if value.startswith("src/main/docker/"):
        return "4. Maven, Docker y CI/CD"
    if value.startswith("src/main/"):
        return "7. Código productivo por módulo y capa"
    if value.startswith("src/test/"):
        return "8. Pruebas y recursos de pruebas"
    if value.startswith(".codex/"):
        return "10. Configuración de agentes Codex"
    if any(term in value for term in ("application.", "keycloak", "oidc", "postgres", "datasource", "flyway")):
        return "5. Configuración Quarkus"
    if "migration" in value or re.search(r"/v\d+__", value):
        return "6. Migraciones Flyway"
    if any(term in value for term in ("pom.xml", "mvnw", "docker", "compose", ".github", "workflow", "gitignore", "readme", "build", "deploy")):
        return "4. Maven, Docker y CI/CD"
    if "/test/" in value:
        return "8. Pruebas y recursos de pruebas"
    if value.endswith("agents.md"):
        return "10. Configuración de agentes Codex"
    return "9. Documentación funcional y técnica"


def build_document(records: list[dict], excluded: list[tuple[str, str]], stamp: dt.datetime) -> str:
    head = git("rev-parse", "HEAD")
    branch = git("branch", "--show-current")
    status = git("status", "--short", "--", ".", ":(exclude)docs/compedium") or "(limpio)"
    java = subprocess.run(["java", "-version"], cwd=ROOT, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=False).stdout.strip()
    pom = (ROOT / "pom.xml").read_text(encoding="utf-8")
    quarkus_match = re.search(r"<quarkus\.platform\.version>([^<]+)", pom)
    quarkus = quarkus_match.group(1) if quarkus_match else "No detectado"
    hashes = {record["path"]: hashlib.sha256(record["text"].encode("utf-8")).hexdigest() for record in records}
    sections = [
        "4. Maven, Docker y CI/CD", "5. Configuración Quarkus", "6. Migraciones Flyway",
        "7. Código productivo por módulo y capa", "8. Pruebas y recursos de pruebas",
        "9. Documentación funcional y técnica", "10. Configuración de agentes Codex",
        "11. Evidencias de verificación",
    ]
    lines = [
        "# CommerceCore Backend · compendio de auditoría", "", "## 1. Metadatos y alcance",
        f"- Fecha y hora: {stamp:%Y-%m-%d %H:%M:%S %Z} (UTC{stamp:%z})",
        f"- Raíz Git: `{ROOT}`", f"- Rama: `{branch}`", f"- HEAD: `{head}`",
        "- Estado del árbol: instantánea del contenido actual en disco, con modificaciones sin commit y archivos nuevos pertinentes.",
        f"- `git status --short`: `{status}`", f"- Java: `{java}`", f"- Quarkus: `{quarkus}`",
        "- Los contenidos se decodifican como UTF-8 sin BOM y se normalizan CRLF y CR a LF, conservando los saltos finales. El documento se escribe en UTF-8 con LF.",
        "- Se incluyen archivos textuales del árbol del repositorio. Se excluyen íntegramente las rutas y tipos documentados en la sección 12.",
        "", "## 2. Árbol de archivos incluidos",
    ]
    lines.extend(f"- `{record['path']}`" for record in records)
    java_records = [record for record in records if record["path"].endswith(".java")]
    lines.extend(["", "## 2.1 Índice de clases Java"])
    for title, prefix in (("Código productivo", "src/main/java/"), ("Pruebas", "src/test/java/")):
        lines.extend(["", f"### {title}"])
        for record in java_records:
            if not record["path"].startswith(prefix):
                continue
            package_match = re.search(r"(?m)^\s*package\s+([\w.]+)\s*;", record["text"])
            package_name = package_match.group(1) if package_match else "(sin paquete)"
            declarations = re.findall(r"\b(?:class|interface|enum|record)\s+(\w+)", record["text"])
            if declarations:
                for declaration in declarations:
                    qualified_name = declaration if package_name == "(sin paquete)" else f"{package_name}.{declaration}"
                    lines.append(f"- `{qualified_name}` — `{record['path']}`")
            else:
                lines.append(f"- `{record['path']}` (archivo Java sin declaración de tipo detectada)")
    lines.extend(["", "## 3. Manifiesto de integridad", "| Ruta | Bytes originales | Líneas exportadas | SHA-256 exportado | SHA-256 original | Redacción |", "|---|---:|---:|---|---|---|"])
    for record in records:
        original_hash = "no registrado por redacción" if record["redacted"] else hashlib.sha256(record["raw"]).hexdigest()
        lines.append(f"| `{record['path']}` | {record['bytes']} | {record['lines']} | `{hashes[record['path']]}` | `{original_hash}` | {'sí' if record['redacted'] else 'no'} |")
    for heading in sections:
        lines.extend(["", f"## {heading}"])
        for record in records:
            if section(record["path"]) != heading:
                continue
            fence_length = max(3, max((len(match) for match in re.findall(r"`+", record["text"])), default=0) + 1)
            fence = "`" * fence_length
            code = record["text"]
            lines.extend(["", f"ARCHIVO: {record['path']}", fence + language(record["path"])])
            lines.append(code[:-1] if code.endswith("\n") else code)
            lines.extend([fence, f"FIN DEL ARCHIVO: {record['path']}"])
    redacted_paths = [record["path"] for record in records if record["redacted"]]
    lines.extend([
        "", "## 12. Exclusiones y redacciones",
        "- Directorios excluidos: `.git/`, `.idea/`, `.mvn/`, `.vscode/`, `target/`, `build/`, `out/`, `dist/`, `node_modules/`, `.gradle/`, `coverage/`, `logs/`, `temp/`, `tmp/`, `__pycache__/` y `docs/compedium/`.",
        "- Formatos excluidos: binarios, clases, JAR/WAR, archivos de base de datos, copias, logs, cachés, almacenes de claves, archivos `.env` y exportaciones previas. No se siguen enlaces simbólicos.",
        f"- Archivos omitidos detectados ({len(excluded)}):",
    ])
    lines.extend(f"  - `{path}`: {reason}" for path, reason in excluded)
    lines.append(f"- Redacciones ({len(redacted_paths)} archivos): " + (", ".join(f"`{path}`" for path in redacted_paths) if redacted_paths else "no se detectaron patrones sensibles."))
    lines.extend([
        "- Se reemplazaron valores que coinciden con patrones de contraseñas, client secrets, API keys, tokens, JWT, Authorization Bearer, credenciales URL y claves privadas por `[REDACTED]`. No se guardan ni hashean valores secretos originales.",
        "- No se inspeccionaron valores de variables de entorno. Los archivos `.env` se excluyeron por nombre.",
        "- Informes Surefire/Failsafe en `target/` están excluidos; las evidencias que constan en el plan y la matriz se incluyen como documentos fuente.",
        "", "## 13. Resultado de integridad",
        f"- Archivos incluidos: {len(records)}; rutas únicas: {len({record['path'] for record in records})}.",
        "- Los hashes se calculan sobre UTF-8 del texto sanitizado incluido. Los originales redactados no reciben hash en el manifiesto.",
        "- Verificaciones posteriores: cada marcador aparece una vez, contenido y hash coinciden, no hay rutas duplicadas y los archivos fuente permanecen estables durante la exportación.",
        "",
    ])
    return "\n".join(lines)


def verify_document(document: str, records: list[dict]) -> None:
    if len({record["path"] for record in records}) != len(records):
        raise RuntimeError("rutas de origen duplicadas")
    cursor = 0
    ordered = sorted(records, key=lambda record: (
        ["4. Maven, Docker y CI/CD", "5. Configuración Quarkus", "6. Migraciones Flyway",
         "7. Código productivo por módulo y capa", "8. Pruebas y recursos de pruebas",
         "9. Documentación funcional y técnica", "10. Configuración de agentes Codex",
         "11. Evidencias de verificación"].index(section(record["path"])), record["path"]))
    outside = []
    for record in ordered:
        exported_hash = hashlib.sha256(record["text"].encode("utf-8")).hexdigest()
        original_hash = "no registrado por redacción" if record["redacted"] else hashlib.sha256(record["raw"]).hexdigest()
        manifest_row = (f"| `{record['path']}` | {record['bytes']} | {record['lines']} | "
                        f"`{exported_hash}` | `{original_hash}` | {'sí' if record['redacted'] else 'no'} |")
        if document.count(manifest_row) != 1:
            raise RuntimeError(f"manifiesto ausente o inconsistente: {record['path']}")
        marker = f"\nARCHIVO: {record['path']}\n"
        start = document.find(marker, cursor)
        if start < 0:
            raise RuntimeError(f"bloque faltante o fuera de orden: {record['path']}")
        outside.append(document[cursor:start])
        fence_start = start + len(marker)
        fence_match = re.match(r"(`{3,})[^\n]*\n", document[fence_start:])
        if not fence_match:
            raise RuntimeError(f"delimitador incorrecto: {record['path']}")
        fence = fence_match.group(1)
        body_start = fence_start + fence_match.end()
        expected = record["text"]
        body_length = len(expected) - int(expected.endswith("\n"))
        body = document[body_start:body_start + body_length]
        content = body + ("\n" if expected.endswith("\n") else "")
        suffix = f"\n{fence}\nFIN DEL ARCHIVO: {record['path']}\n"
        if document[body_start + body_length:body_start + body_length + len(suffix)] != suffix:
            raise RuntimeError(f"cierre o longitud incorrecta: {record['path']}")
        if hashlib.sha256(content.encode("utf-8")).digest() != hashlib.sha256(expected.encode("utf-8")).digest():
            raise RuntimeError(f"contenido truncado o hash distinto: {record['path']}")
        cursor = body_start + body_length + len(suffix)
    outside.append(document[cursor:])
    remaining = "".join(outside)
    if re.search(r"(?m)^(?:ARCHIVO: |FIN DEL ARCHIVO: )", remaining):
        raise RuntimeError("bloques adicionales o duplicados")


def verify_sources(records: list[dict]) -> None:
    for record in records:
        if (ROOT / record["path"]).read_bytes() != record["raw"]:
            raise RuntimeError(f"fuente cambió durante exportación: {record['path']}")


def main() -> int:
    if not (ROOT / "pom.xml").is_file() or not (ROOT / "src").is_dir():
        raise RuntimeError("raíz de repositorio inválida")
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    head_before = git("rev-parse", "HEAD")
    status_before = git("status", "--short", "--", ".", ":(exclude)docs/compedium")
    records, excluded = source_inventory()
    included_paths = {record["path"] for record in records}
    expected_java = {
        path.relative_to(ROOT).as_posix()
        for source_root in (ROOT / "src" / "main" / "java", ROOT / "src" / "test" / "java")
        if source_root.is_dir()
        for path in source_root.rglob("*.java")
        if not path.is_symlink()
    }
    missing_java = sorted(expected_java - included_paths)
    if missing_java:
        raise RuntimeError(f"clases Java no exportadas: {', '.join(missing_java)}")
    migrations = sorted(
        path for path in included_paths
        if path.startswith("src/main/resources/db/migration/") and path.lower().endswith(".sql")
    )
    type_count = sum(
        len(re.findall(r"\b(?:class|interface|enum|record)\s+\w+", record["text"]))
        for record in records if record["path"].endswith(".java")
    )
    stamp = dt.datetime.now().astimezone()
    destination = OUTPUT_DIR / f"CommerceCore_Backend_Auditoria_POST_E_{stamp:%Y-%m-%d_%H%M%S}.md"
    if destination.exists():
        raise FileExistsError(f"no se sobrescribe una exportación existente: {destination.name}")
    document = build_document(records, excluded, stamp)
    verify_document(document, records)
    verify_sources(records)
    with destination.open("xb") as output:
        output.write(document.encode("utf-8"))
    saved = destination.read_bytes().decode("utf-8")
    verify_document(saved, records)
    verify_sources(records)
    current_records, current_excluded = source_inventory()
    if [(r["path"], r["raw"]) for r in records] != [(r["path"], r["raw"]) for r in current_records] or excluded != current_excluded:
        raise RuntimeError("inventario de fuentes cambió durante la exportación")
    if head_before != git("rev-parse", "HEAD") or status_before != git("status", "--short", "--", ".", ":(exclude)docs/compedium"):
        raise RuntimeError("estado Git cambió durante la exportación")
    print(f"OUTPUT={destination}")
    print(f"BYTES={destination.stat().st_size}")
    print(f"LINES={saved.count(chr(10))}")
    print(f"FILES={len(records)}")
    print(f"JAVA_FILES={len(expected_java)}")
    print(f"JAVA_TYPE_DECLARATIONS={type_count}")
    print(f"MIGRATIONS={len(migrations)}")
    print(f"REDACTIONS={sum(record['redacted'] for record in records)}")
    print(f"EXCLUSIONS={len(excluded)}")
    print(f"SHA256={hashlib.sha256(saved.encode('utf-8')).hexdigest()}")
    print(f"HEAD={head_before}")
    print("INTEGRITY=PASS")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as error:
        print(f"ERROR={type(error).__name__}: {error}", file=sys.stderr)
        raise
