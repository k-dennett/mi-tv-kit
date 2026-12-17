"""Pruebas del seguimiento con respuestas locales ficticias."""

import unittest
from unittest.mock import patch
from urllib.error import HTTPError

import upstream as up


REPO = "ejemplo/mi-tv-kit"
ISSUES = f"/repos/{REPO}/issues"
BASE, TIP = "b" * 40, "c" * 40


class API:
    def __init__(self):
        self.tip = TIP
        self.diff = {
            "status": "ahead", "ahead_by": 48, "behind_by": 0,
            "files": [{"filename": "launcher/main.java"},
                      {"filename": "tools/programa", "previous_filename": "tools/XIAOMI"},
                      {"filename": "docs/mitv.txt"},
                      {"filename": "otro/@todos [abrir](https://evil.invalid)"}],
            "commits": [{"commit": {"message": "@todos aviso ajeno"}}],
        }
        self.rows = []
        self.calls = []
        self.writes = []

    def __call__(self, path, method="GET", data=None):
        self.calls.append((path, method))
        if method == "GET":
            if path == f"/repos/{up.SOURCE}/git/ref/heads/main":
                return {"object": {"sha": self.tip}}
            if path == f"/repos/{up.SOURCE}/compare/{BASE}...{self.tip}?page=1&per_page=1":
                if isinstance(self.diff, Exception):
                    raise self.diff
                return self.diff
            if path.startswith(ISSUES + "?state=all&creator=github-actions%5Bbot%5D&per_page=100&page="):
                start = 100 * (int(path.split("=")[-1]) - 1)
                return self.rows[start:start + 100]
        self.writes.append((path, method))
        if method == "POST" and path == ISSUES:
            row = dict(data, number=25, user={"login": up.BOT}, state="open")
            self.rows.append(row)
            return row
        if method == "PATCH" and path == ISSUES + "/25":
            self.rows[-1].update(data)
            return self.rows[-1]
        if method == "POST" and path == ISSUES + "/25/comments":
            self.comment = data["body"]
            return {}
        raise AssertionError("Petición inesperada")


class UpstreamTests(unittest.TestCase):
    def setUp(self):
        self.api = API()

    def check(self):
        return up.run(self.api, REPO, BASE)

    def test_al_dia_no_busca_ni_escribe_issues(self):
        self.api.tip = BASE
        self.check()
        self.assertEqual(len(self.api.calls), 1)
        self.assertFalse(self.api.writes)
        self.assertEqual(up.revision(up.REVIEWED), up.REVIEWED)

    def test_avisa_al_dueno_una_vez_por_revision(self):
        with self.assertRaises(ValueError):
            up.run(self.api, REPO, BASE, notify="otro")
        for tip in (TIP, TIP, "d"*40, "d"*40):
            self.api.tip = tip
            up.run(self.api, REPO, BASE, notify="ejemplo")
        self.assertIn("@ejemplo", self.api.rows[0]["body"])
        self.assertIn("@ejemplo", self.api.comment)
        self.assertEqual(self.api.writes, [(ISSUES,"POST"),(ISSUES+"/25","PATCH"),(ISSUES+"/25/comments","POST")])

    def test_crea_una_vez_con_cifras_sin_texto_remoto(self):
        self.check()
        self.check()
        self.assertEqual(self.api.writes, [(ISSUES, "POST")])
        body = self.api.rows[0]["body"]
        for part in (f"/compare/{BASE}...{TIP}", "48", "Launcher | 1",
                     "Herramientas de instalación | 1", "2 mencionan Xiaomi"):
            self.assertIn(part, body)
        for part in ("@todos", "aviso ajeno", "evil.invalid", "main.java", "programa"):
            self.assertNotIn(part, body)

    def test_reutiliza_aviso_cerrado_y_busca_en_todas_las_paginas(self):
        self.api.rows = [{"user": {"login": "otra-persona"}, "body": up.BEGIN}] * 99
        self.api.rows.append({"user": {"login": up.BOT}, "body": up.BEGIN, "pull_request": {}})
        self.check()
        row = self.api.rows[-1]
        row.update(state="closed", body="Notas\n" + row["body"])
        self.check()
        self.assertEqual(row["state"], "closed")
        self.api.tip = "d" * 40
        self.check()
        self.assertEqual(row["state"], "open")
        self.assertTrue(row["body"].startswith("Notas\n"))
        self.assertIn(self.api.tip, row["body"])
        self.assertEqual(self.api.writes, [(ISSUES, "POST"), (ISSUES + "/25", "PATCH")])

    def test_avisa_de_truncamiento_y_de_historial_distinto(self):
        self.api.diff.update(status="diverged", behind_by=3, files=[{"filename":"README"}] * 300)
        self.check()
        body = self.api.rows[0]["body"]
        self.assertIn("300", body)
        self.assertIn("incompleto", body)
        self.assertIn("divergido", body)
        del self.api.diff["files"]
        self.api.diff.update(status="behind", ahead_by=0)
        self.check()
        self.assertIn("no incluyó", self.api.rows[0]["body"])

    def test_base_inaccesible_y_fallo_temporal(self):
        self.api.diff = HTTPError("https://example.invalid", 503, "", {}, None)
        with self.assertRaises(HTTPError):
            self.check()
        self.assertFalse(self.api.writes)
        self.api.diff = HTTPError("https://example.invalid", 404, "", {}, None)
        self.check()
        self.assertIn("no puede comparar", self.api.rows[0]["body"])

    def test_no_acepta_datos_invalidos_ni_el_repositorio_original(self):
        for repo in (up.SOURCE.upper(), "repo/../issues", "//otro"):
            with self.assertRaises(ValueError):
                up.run(self.api, repo, BASE)
        self.api.tip = "bad/ref"
        with self.assertRaises(ValueError):
            self.check()
        self.api.tip = TIP
        self.api.diff["ahead_by"] = "@foo"
        with self.assertRaises(ValueError):
            self.check()
        self.assertFalse(self.api.writes)

    def test_bloquea_escritura_fuera_del_issue_local(self):
        api = up.GitHub(REPO, "token-de-prueba")
        with patch.object(api.http, "open", side_effect=AssertionError):
            for path, verb in [(f"/repos/{up.SOURCE}/issues","POST"),
                               (ISSUES + "/25", "DELETE"), (ISSUES + "/../", "PATCH")]:
                with self.assertRaises(ValueError):
                    api(path, verb, {})


if __name__ == "__main__":
    unittest.main()
