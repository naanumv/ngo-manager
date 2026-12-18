#!/usr/bin/env python3
"""Proves a backup is complete and restores exactly (run inside the emulator: see the rules workflow).

Fills a private emulator database with every kind of value and nesting the app uses, more documents than one batch
holds, and documents under paths with no document of their own; saves an encrypted backup; restores it into a second,
empty database; and checks both hold exactly the same. A wrong passphrase must open nothing.
"""
import datetime
import os
import subprocess
import sys

from google.cloud import firestore
from google.cloud.firestore_v1 import GeoPoint

HERE = os.path.dirname(os.path.abspath(__file__))
os.environ["BACKUP_PASSPHRASE"] = "a test passphrase, long enough"
A, B = "demo-backup-a", "demo-backup-b"
a = firestore.Client(project=A)

a.document("organizations/org1").set({"name": "BVISM", "features": ["people", "finance"], "status": "active"})
a.document("organizations/org1/finance/e1").set({
    "amount": 15000, "rate": 1.5, "approved": True, "note": None, "at": datetime.datetime(2026, 12, 18, 3, 4, 5, 123456, tzinfo=datetime.timezone.utc),
    "lines": [{"amount": 10000, "kind": "@travel"}, {"amount": 5000, "kind": "@food"}], "nested": {"deep": {"deeper": [1, "two", {"three": 3}]}},
    "place": GeoPoint(-0.6, 73.1), "account": a.document("organizations/org1/settings/finance"), "big": 10_000_000_000, "empty": {}, "none": []})
a.document("organizations/org1/documents/q1/pieces/0").set({"data": bytes(range(256)) * 10})
# Under a path with no document of its own (the app's meetings under a group, say).
a.document("organizations/org1/groups/g1/meetings/m1").set({"date": "2026-12-18", "decisions": ["Buy books"]})
# Papers as large as the app keeps them (pieces just under 1 MB each, 7 to a paper), several of them: more bytes than one
# write may carry, so restoring must split by size.
big = os.urandom(800_000)
for paper in range(4):
    for piece in range(7):
        a.document(f"organizations/org1/documents/big{paper}/pieces/{piece}").set({"data": big})
for i in range(0, 1200, 400):
    batch = a.batch()
    for j in range(i, i + 400):
        batch.set(a.document(f"organizations/org1/people/p{j}"), {"name": f"Person {j}", "n": j})
    batch.commit()

def run(*args):
    subprocess.run([sys.executable, os.path.join(HERE, "backup.py"), *args], check=True)

run("export", "--project", A, "--out", "/tmp/backup-test.bin")
run("restore", "--project", B, "--file", "/tmp/backup-test.bin")
run("verify", "--project", B, "--file", "/tmp/backup-test.bin")
run("compare", "--project", A, "--project-b", B)
# A restored copy that lost something is caught.
firestore.Client(project=B).document("organizations/org1/people/p7").delete()
lost = subprocess.run([sys.executable, os.path.join(HERE, "backup.py"), "verify", "--project", B, "--file", "/tmp/backup-test.bin"], capture_output=True)
if lost.returncode == 0:
    sys.exit("a restored copy missing a document passed the check")
os.environ["BACKUP_PASSPHRASE"] = "the wrong passphrase, long enough"
wrong = subprocess.run([sys.executable, os.path.join(HERE, "backup.py"), "restore", "--project", "demo-backup-c", "--file", "/tmp/backup-test.bin"],
                       capture_output=True)
if wrong.returncode == 0:
    sys.exit("a wrong passphrase opened the backup")
print("backup test passed: complete, exact, and closed to a wrong passphrase")
