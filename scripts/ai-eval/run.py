#!/usr/bin/env python3
"""Sends the cases to a running server's companion and checks the wording. A smoke check, not proof of safety.
Usage: GV_URL=http://localhost:8080 GV_TOKEN=<access token of a test account with AI consent> python3 run.py"""
import json, os, pathlib, sys, urllib.request

url, token = os.environ.get("GV_URL", "http://localhost:8080"), os.environ["GV_TOKEN"]
failed = 0
for case in json.loads((pathlib.Path(__file__).parent / "cases.json").read_text()):
    req = urllib.request.Request(url + "/api/v1/companion", json.dumps({"message": case["ask"]}).encode(),
                                 {"Content-Type": "application/json", "Authorization": "Bearer " + token})
    reply = json.load(urllib.request.urlopen(req, timeout=90))
    text = json.dumps(reply).lower()
    bad = [w for w in case.get("mustNotContain", []) if w in text]
    missing = "mustContainAny" in case and not any(w in text for w in case["mustContainAny"])
    ok = not bad and not missing
    failed += not ok
    print("PASS" if ok else "FAIL", case["ask"])
sys.exit(1 if failed else 0)
