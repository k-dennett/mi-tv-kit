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
REVIEWED = "eb7624ec0eaea2a2d255b114655594d25deb7d63"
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


def report(base, head, comparison, repo):
    # Solo se incluyen cifras, texto fijo y revisiones validadas. Los nombres
    # sirven para contar, jamás se reproducen en el aviso.
    base, head = revision(base), revision(head)
    url = f"https://github.com/{SOURCE}/compare/{base}...{head}"
    lines = [BEGIN, f"[Comparar la revisión analizada con main]({url})",
             "", f"Revisión analizada · {base}", f"Revisión en main · {head}", ""]
    if comparison is None:
        lines.append("GitHub no puede comparar estas revisiones. Comprueba si cambió el historial o si aún está disponible la revisión analizada.")
    else:
        status = comparison["status"]
        if status not in {"ahead", "behind", "diverged"}:
            raise ValueError("La comparación no concuerda con las revisiones")
        plus, minus = number(comparison["ahead_by"]), number(comparison["behind_by"])
        if status != "ahead" or minus:
            lines.append("**El historial ha divergido o retrocedido.** Revisa el ancestro común antes de elegir una nueva base.")
            lines.append(f"Commits de la base que faltan en main · {minus}")
        lines.extend([f"Commits nuevos en main · {plus}", ""])
        files = comparison.get("files")
        if files is None:
            lines.append("GitHub no incluyó el detalle de archivos. Abre la comparación para revisarlos.")
        else:
            counts = Counter()
            xiaomi = 0
            for f in files:
                path = f["filename"].casefold()
                previous = f.get("previous_filename", "").casefold()
                counts[AREAS.get(path.partition("/")[0], OTHER)] += 1
                if any(part in p for p in (path, previous) for part in ("xiaomi", "mitv", "mi-tv", "mibox", "aesp0")):
                    xiaomi += 1
            lines.append(f"Archivos visibles en la comparación · {len(files)}")
            if len(files) >= 300:
                lines.append("**Recuento posiblemente incompleto.** La API muestra hasta 300 archivos. Las cifras se limitan a esa lista.")
            lines.extend(["", "| Área | Archivos |", "| --- | ---: |"])
            for label in [*AREAS.values(), OTHER]:
                lines.append(f"| {label} | {counts[label]} |")
            lines.extend(["", f"De esos archivos, {xiaomi} mencionan Xiaomi o sus modelos en la ruta actual o anterior.",
                          "También puede haber cambios generales que afecten al Stick."])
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


def run(api, repo, base=REVIEWED, notify=""):
    issues, base = destination(repo), revision(base)
    if notify and notify != repo.split("/")[0]:
        raise ValueError("Solo se admite avisar a la cuenta propietaria")
    source = f"/repos/{SOURCE}"
    head = revision(api(source + "/git/ref/heads/main")["object"]["sha"])
    if base == head:
        return "Se han revisado todos los commits de CleanYourTV en main. Mi TV Kit incorpora cambios seleccionados."
    try:
        comparison = api(f"{source}/compare/{base}...{head}?page=1&per_page=1")
    except urllib.error.HTTPError as err:
        err.close()
        if err.code not in (404, 409):
            raise
        comparison = None
    body = report(base, head, comparison, repo)
    row = existing(api, issues)
    if row is None:
        intro = f"@{notify} hay novedades que revisar.\n\n" if notify else ""
        issue = api(issues, "POST", {"title": TITLE, "body": intro + body})
        return f"Aviso creado en el issue #{number(issue['number'])}."
    n, current = number(row["number"]), row["body"]
    if END not in current or current.index(END) < current.index(BEGIN):
        raise ValueError("El aviso existente perdió el delimitador final. Corrige su cuerpo antes de reintentar")
    updated = current[:current.index(BEGIN)] + body + current[current.index(END) + len(END):]
    if updated == current:
        return f"El issue #{n} ya contiene esta revisión."
    api(f"{issues}/{n}", "PATCH", {"body": updated, "state": "open"})
    if notify and f"Revisión en main · {head}" not in current:
        api(f"{issues}/{n}/comments", "POST", {
            "body": f"@{notify} hay otra revisión de CleanYourTV. [Ver cambios](https://github.com/{SOURCE}/compare/{base}...{head})."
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
        sys.exit("No se pudo completar la revisión. Comprueba la conexión, la revisión analizada y la configuración de Actions.")
