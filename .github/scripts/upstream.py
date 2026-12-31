"""Avisa de cambios en CleanYourTV. Nunca ejecuta código del proyecto observado."""

import json
import os
import re
import sys
import urllib.error
import urllib.request
from collections import Counter

SOURCE = "Gathin23/cleanyourtv"
# Cambiar únicamente después de revisar los cambios y decidir cuáles incorporar.
REVIEWED = "bd19f087e7cad689bceea9c2f1d95c7c92c11d82"
BOT = "github-actions[bot]"
TITLE = "Revisar novedades de CleanYourTV"
BEGIN = "<!-- mi-tv-kit-upstream -->"
END = "<!-- /mi-tv-kit-upstream -->"
AREAS = {
    "launcher": "Launcher",
    "tools": "Herramientas de instalación",
    "docs": "Documentación",
    "examples": "Ejemplos y perfiles de dispositivos",
    "themes": "Temas",
    "addons": "Complementos",
    "tests": "Pruebas",
}
OTHER = "Otros archivos"


# La explicación y la prueba son locales. Nunca se inserta un fragmento del diff en el aviso.
RULES = {
    "Arranque y fondos": (
        r"boot|openonstart|themefolder|externalstorage|media_mounted|wallpaper(size|rotation)|loadwallpaper|storagevolume",
        "Comprueba que Inicio recupere el fondo y el foco al arrancar sin red."),
    "Memoria y rendimiento": (
        r"meminfo|memorytrim|trimmemory|memavailable|memtotal|lowram|lowmemory|outofmemory|lrucache|recycle\(|bitmapfactory|remove(callbacks|messages)|unregister(receiver|listener)",
        "Compara memoria y fluidez con 1 GB de RAM en las mismas condiciones."),
    "Hora, reposo y salvapantallas": (
        r"clock|dreamservice|screensaver|nightmode|timezone|time_(set|changed)|screen_(on|off)|wake(lock|up)|suspend",
        "Prueba el arranque sin hora, la sincronización y la vuelta con una flecha."),
    "Mando, teclado y accesorios": (
        r"bluetooth|a2dp|audio(device|manager)|headset|keyboard|remotekey|keyevent|dispatchkey|inputdevice|keyservice|dpad|requestfocus|focussearch|gridnavigation|gamepad|voice(search|input)",
        "Verifica el foco, los dos gestos de Aplicaciones y los avisos al conectar y desconectar."),
    "Red y Google Cast": (
        r"wi_?fi|networkcallback|connectivitymanager|networkcapabilities|googlecast|chromecast|mediarouter|mediashell|castreceiver",
        "Comprueba que el Wi-Fi se recupere y que el Stick siga disponible para enviar contenido."),
    "Estabilidad y compatibilidad": (
        r"exception|crash|sdk_int|minsdk|uses-permission|accessibilityservice|service(repair|disconnected)|isfinishing\(|isdestroyed\(",
        "Revisa permisos y compatibilidad con Android TV 9 antes de adaptar el cambio."),
}
RECOVERY = "Instalación y recuperación"
CHECKS = {name: check for name, (_, check) in RULES.items()}
CHECKS[RECOVERY] = "Revisa la reversión, la conservación de datos y la protección del Wi-Fi y Cast en un equipo de pruebas."


def candidates(files):
    found = set()
    for item in files:
        paths = [item["filename"].lower()]
        if item.get("previous_filename"):
            paths.append(item["previous_filename"].lower())
        # Solo líneas modificadas, sin el contexto que añade GitHub a cada bloque.
        patch = item.get("patch", "")
        changes = "\n".join(line[1:].strip().lower() for line in patch.splitlines()
                            if line.startswith(("+", "-")) and
                            not line[1:].strip().startswith(("//", "*", "/*", "#")))
        if patch and not changes.strip() and len(paths) == 1:
            continue
        for path in paths:
            if (path in {"examples/xiaomi-mitv-aesp0/tv.json", "examples/xiaomi-mitv-aesp0/debloat.txt"}
                    or re.fullmatch(r"tools/(recovery\.py|adb-closed\.py|(disable|restore)\.(sh|ps1))", path)
                    or (path in {"tools/tv.py", "tools/manage.py", "tools/check.py"} and
                        re.search(r"\badb\b|restore|backup|recovery|uninstall|pm (disable|enable)|aesp0", changes))):
                found.add(RECOVERY)
                continue
            if not (path.startswith("launcher/") and path.endswith((".java", ".kt", "androidmanifest.xml", ".gradle", ".gradle.kts"))):
                continue
            if any(part in path.split("/") for part in ("test", "androidtest", "tests")):
                continue
            name = path.rsplit("/", 1)[-1]
            if name.startswith(("inputnames.", "inputsources.", "coocaasources.")):
                continue
            for area, (pattern, _) in RULES.items():
                if re.search(pattern, name + "\n" + changes):
                    found.add(area)
    return [area for area in CHECKS if area in found]


def revision(value):
    if not isinstance(value, str) or not re.fullmatch("[0-9a-f]{40}", value):
        raise ValueError("La revisión de Git debe tener 40 caracteres hexadecimales")
    return value


def number(n):
    if type(n) is not int or n < 0:
        raise ValueError("GitHub devolvió un recuento o identificador no válido")
    return n


def destination(repo):
    if not re.fullmatch(r"[A-Za-z0-9-]+/[A-Za-z0-9_.-]+", repo) or repo.split("/")[1] in {".", ".."}:
        raise ValueError("Repositorio de destino no válido")
    if repo.casefold() == SOURCE.casefold():
        raise ValueError("No se permite escribir en CleanYourTV")
    return f"/repos/{repo}/issues"


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class GitHub:
    def __init__(self, repo, token):
        self.issues = destination(repo)
        self.token = token
        self.http = urllib.request.build_opener(NoRedirect)

    def __call__(self, path, method="GET", data=None):
        if method != "GET" and not (
            method == "POST" and (path == self.issues or re.fullmatch(re.escape(self.issues) + r"/[1-9][0-9]*/comments", path))
            or method == "PATCH" and re.fullmatch(re.escape(self.issues) + r"/[1-9][0-9]*", path)
        ):
            raise ValueError("Escritura fuera de los avisos de este proyecto")
        req = urllib.request.Request(
            "https://api.github.com" + path,
            method=method,
            data=None if data is None else json.dumps(data).encode("utf-8"),
            headers={"Accept": "application/vnd.github+json", "Content-Type": "application/json",
                     "Authorization": "Bearer " + self.token, "X-GitHub-Api-Version": "2022-11-28",
                     "User-Agent": "mi-tv-kit-upstream"},
        )
        with self.http.open(req, timeout=30) as response:
            return json.load(response)


def report(base, start, head, comparison, repo, areas):
    # Solo se incluyen cifras, texto fijo y revisiones validadas. Los nombres
    # sirven para contar, jamás se reproducen en el aviso.
    base, head = revision(base), revision(head)
    url = f"https://github.com/{SOURCE}/compare/{base}...{head}"
    lines = [BEGIN, f"[Comparar la revisión analizada con main]({url})",
             "", f"Revisión analizada · {base}", f"Revisión en main · {head}", ""]
    lines += ["### Posibles mejoras para el Mi TV Stick", "",
              "Selección automática para revisión manual en el MiTV-AESP0 con Android TV 9.", ""]
    lines += [f"- **{area}**. {CHECKS[area]}" for area in areas]
    if start != base:
        lines += ["", f"[Ver solo lo nuevo desde el aviso anterior](https://github.com/{SOURCE}/compare/{start}...{head})"]
    # Un mismo archivo puede cambiar en varios tramos de una comparación grande.
    files = {item["filename"]: item for item in comparison["files"]}.values()
    counts = Counter()
    xiaomi = 0
    for f in files:
        path = f["filename"].casefold()
        previous = f.get("previous_filename", "").casefold()
        counts[AREAS.get(path.partition("/")[0], OTHER)] += 1
        if any(part in p for p in (path, previous) for part in ("xiaomi", "mitv", "mi-tv", "mibox", "aesp0")):
            xiaomi += 1
    lines += ["", f"Commits en este intervalo · {number(comparison['ahead_by'])}",
              f"Archivos en el intervalo · {len(files)}", "",
              "| Área | Archivos |", "| --- | ---: |"]
    lines += [f"| {label} | {counts[label]} |" for label in [*AREAS.values(), OTHER]]
    lines += ["", f"De esos archivos, {xiaomi} mencionan Xiaomi o sus modelos en la ruta actual o anterior."]
    lines.extend(["", "Revisa la compatibilidad con Android TV 9, el mando y la restauración antes de incorporar cambios.",
                  "Este aviso no modifica el código. Deja tus notas en comentarios.",
                  f"[Cómo completar la revisión](https://github.com/{repo}/blob/HEAD/documentacion/actualizaciones.md)", END])
    return "\n".join(lines)


def existing(api, issues):
    page = 1
    while True:
        rows = api(f"{issues}?state=all&creator=github-actions%5Bbot%5D&per_page=100&page={page}")
        if not isinstance(rows, list):
            raise ValueError("No se pudo comprobar si ya existe un aviso")
        for row in rows:
            if "pull_request" in row or row["user"]["login"] != BOT:
                continue
            if BEGIN in (row.get("body") or ""):
                return row
        if len(rows) < 100:
            return None
        page += 1


def compare(api, start, head, depth=0):
    url = f"/repos/{SOURCE}/compare/{start}...{head}"
    data = api(url + "?page=1&per_page=1")
    if data["status"] != "ahead" or number(data["behind_by"]):
        raise ValueError("El historial ha divergido o retrocedido")
    files = data.get("files")
    count = number(data["ahead_by"])
    if isinstance(files, list) and len(files) < 300:
        return data
    # La API solo incluye los primeros 300 archivos. Divide el historial sin
    # ejecutar el código observado y limita las consultas si hubo muchas fusiones.
    if not isinstance(files, list) or count < 2 or depth >= 4:
        raise ValueError("Comparación incompleta. Revisa el intervalo en GitHub.")
    page = api(url + f"?page={count // 2}&per_page=1")
    middle = revision(page["commits"][0]["sha"])
    if middle in (start, head):
        raise ValueError("No se pudo dividir la comparación")
    before = compare(api, start, middle, depth + 1)
    after = compare(api, middle, head, depth + 1)
    return {"files": before["files"] + after["files"], "ahead_by": count}


def run(api, repo, base=REVIEWED, notify=""):
    issues, base = destination(repo), revision(base)
    if notify and notify != repo.split("/")[0]:
        raise ValueError("Solo se admite avisar a la cuenta propietaria")
    source = f"/repos/{SOURCE}"
    head = revision(api(source + "/git/ref/heads/main")["object"]["sha"])
    if base == head:
        return "Se han revisado todos los commits de CleanYourTV en main. Mi TV Kit incorpora cambios seleccionados."
    row = existing(api, issues)
    start = base
    if row is not None:
        current = row["body"]
        if current.count(BEGIN) != 1 or current.count(END) != 1 or current.index(END) < current.index(BEGIN):
            raise ValueError("Corrige los delimitadores del aviso antes de reintentar")
        section = current.split(BEGIN)[1].split(END)[0]
        # Evita repetir hallazgos antiguos cuando solo cambian las traducciones o la documentación.
        last = re.search(r"^Revisión analizada · ([0-9a-f]{40})\nRevisión en main · ([0-9a-f]{40})$", section, re.M)
        if last and last[1] == base:
            start = revision(last[2])
        if start == head:
            return f"El issue #{number(row['number'])} ya contiene esta revisión."
    comparison = compare(api, start, head)
    areas = candidates(comparison["files"])
    if not areas:
        return f"Sin candidatos para el Stick en los {number(comparison['ahead_by'])} commits comparados."
    body = report(base, start, head, comparison, repo, areas)
    if row is None:
        intro = f"@{notify} hay posibles mejoras para el Mi TV Stick.\n\n" if notify else ""
        issue = api(issues, "POST", {"title": TITLE, "body": intro + body})
        return f"Aviso creado en el issue #{number(issue['number'])}."
    n = number(row["number"])
    updated = current[:current.index(BEGIN)] + body + current[current.index(END) + len(END):]
    if updated == current:
        return f"El issue #{n} ya contiene esta revisión."
    api(f"{issues}/{n}", "PATCH", {"body": updated, "state": "open"})
    if notify and f"Revisión en main · {head}" not in current:
        api(f"{issues}/{n}/comments", "POST", {
            "body": f"@{notify} posibles mejoras para el Stick en {', '.join(areas)}. [Ver cambios](https://github.com/{SOURCE}/compare/{start}...{head})."
        })
    return f"Aviso actualizado en el issue #{n}."


def main():
    repo = os.environ["GITHUB_REPOSITORY"]
    result = run(GitHub(repo, os.environ["GITHUB_TOKEN"]), repo, notify=os.getenv("NOTICE_OWNER", ""))
    print(result)
    if os.getenv("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as out:
            print(result, file=out)


if __name__ == "__main__":
    try:
        main()
    except urllib.error.HTTPError as error:
        error.close()
        sys.exit(f"GitHub devolvió HTTP {error.code}. Revisa los permisos de Actions, Issues y los límites de la API.")
    except (ValueError, TypeError, OSError, KeyError):
        sys.exit("No se pudo completar la revisión. Comprueba la conexión, el historial, el límite de 300 archivos y la configuración de Actions.")
