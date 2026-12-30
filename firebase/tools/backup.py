#!/usr/bin/env python3
"""A complete, encrypted copy of the database, and putting one back, on Firebase's free plan.

What it covers: the Firestore database only (every document of NGO Manager). Not Firebase Authentication's accounts
(people sign in with Google or a password again; their access is in the database), not GitHub (the code), Render (the
helper server) or any cloud setting; those are kept by their own services.

The free plan has no export, so every document is read (as the database's own admin tools do) and written to one
file: each document with its path and all its fields, kinds kept exactly (times, bytes, references, places). The file
is compressed and encrypted with a passphrase only the owner keeps (scrypt and AES-GCM), so a copy that leaks says
nothing. Restoring is tested in a private emulator, never on the real database without the owner's word.

    backup.py export  --project ID --out FILE        (passphrase from the BACKUP_PASSPHRASE environment variable)
    backup.py restore --project ID --file FILE       (into the database FIRESTORE_EMULATOR_HOST points at, if set)
    backup.py verify  --project ID --file FILE       (the database holds exactly what the file holds)
    backup.py compare --project ID --project-b ID2   (two databases hold exactly the same documents)

Reading the real database needs a key with read-only access ("Cloud Datastore Viewer"), set up only with the owner's
agreement (security review, 2026-12-18). Each document read counts against the free plan's 50,000 reads a day.
"""
import argparse
import base64
import datetime
import gzip
import json
import os
import sys
from concurrent.futures import ThreadPoolExecutor

from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.scrypt import Scrypt
from google.cloud import firestore
from google.cloud.firestore_v1 import GeoPoint
from google.cloud.firestore_v1.document import DocumentReference

MAGIC = b"NGOBACKUP1"
# A write to Firestore may carry at most 500 documents and about 10 MB; batches stay well within both, by size, since
# receipts and papers come close to 1 MB each.
BATCH_DOCS = 400
BATCH_BYTES = 6_000_000


# -- Values, with their kind kept ------------------------------------------------------------------------------------
def encode(v):
    if isinstance(v, bool) or v is None or isinstance(v, str):
        return v
    if isinstance(v, int):
        return {"$int": str(v)}
    if isinstance(v, float):
        return {"$float": repr(v)}
    if isinstance(v, datetime.datetime):
        # Firestore keeps microseconds; nanoseconds beyond them are not kept by the library either.
        return {"$time": v.astimezone(datetime.timezone.utc).isoformat()}
    if isinstance(v, bytes):
        return {"$bytes": base64.b64encode(v).decode()}
    if isinstance(v, GeoPoint):
        return {"$geo": [v.latitude, v.longitude]}
    if isinstance(v, DocumentReference):
        return {"$ref": v.path}
    if isinstance(v, list):
        return [encode(x) for x in v]
    if isinstance(v, dict):
        return {"$map": {k: encode(x) for k, x in v.items()}}
    raise TypeError(f"a value of kind {type(v)} cannot be kept")


def decode(v, db):
    if isinstance(v, list):
        return [decode(x, db) for x in v]
    if isinstance(v, dict):
        (kind, x), = v.items()
        if kind == "$int":
            return int(x)
        if kind == "$float":
            return float(x)
        if kind == "$time":
            return datetime.datetime.fromisoformat(x)
        if kind == "$bytes":
            return base64.b64decode(x)
        if kind == "$geo":
            return GeoPoint(x[0], x[1])
        if kind == "$ref":
            return db.document(x)
        if kind == "$map":
            return {k: decode(y, db) for k, y in x.items()}
        raise ValueError(f"unknown kind {kind}")
    return v


# -- Reading everything ----------------------------------------------------------------------------------------------
def documents(db):
    """Every document, with those under it, including under paths that have no document of their own.

    Read level by level, many at once (owner, 2026-12-30: the first backup took 26 minutes reading one document at a
    time): each level's collections are listed together, their documents fetched in batches, and the collections under
    them found together. The same documents as reading one by one; every run is then proved by restoring and checking.
    """
    with ThreadPoolExecutor(max_workers=16) as pool:
        level = list(db.collections())
        while level:
            refs = [r for found in pool.map(lambda c: list(c.list_documents(page_size=1000)), level) for r in found]
            batches = [refs[i:i + 300] for i in range(0, len(refs), 300)]
            for snaps in pool.map(lambda batch: list(db.get_all(batch)), batches):
                for snap in snaps:
                    if snap.exists:
                        yield snap.reference.path, snap.to_dict()
            level = [c for found in pool.map(lambda r: list(r.collections()), refs) for c in found]


def dump(db):
    return sorted(((path, encode(data)) for path, data in documents(db)), key=lambda d: d[0])


# -- The file ---------------------------------------------------------------------------------------------------------
def key(passphrase, salt):
    return Scrypt(salt=salt, length=32, n=2 ** 15, r=8, p=1).derive(passphrase.encode())


def seal(docs, passphrase):
    body = gzip.compress("\n".join(json.dumps({"path": p, "data": d}, sort_keys=True) for p, d in docs).encode())
    salt, nonce = os.urandom(16), os.urandom(12)
    return MAGIC + salt + nonce + AESGCM(key(passphrase, salt)).encrypt(nonce, body, MAGIC)


def unseal(blob, passphrase):
    if not blob.startswith(MAGIC):
        raise ValueError("not a backup file")
    salt, nonce, sealed = blob[10:26], blob[26:38], blob[38:]
    body = gzip.decompress(AESGCM(key(passphrase, salt)).decrypt(nonce, sealed, MAGIC))
    return [(d["path"], d["data"]) for d in map(json.loads, body.decode().splitlines()) if d]


def batches(docs):
    """[docs] in groups small enough for one write, counted by their encoded size (larger than stored: bytes as base64)."""
    group, size = [], 0
    for path, data in docs:
        n = len(path) + len(json.dumps(data))
        if group and (len(group) >= BATCH_DOCS or size + n > BATCH_BYTES):
            yield group
            group, size = [], 0
        group.append((path, data))
        size += n
    if group:
        yield group


def passphrase():
    p = os.environ.get("BACKUP_PASSPHRASE", "")
    if len(p) < 16:
        sys.exit("BACKUP_PASSPHRASE must be set, at least 16 characters")
    return p


def main():
    a = argparse.ArgumentParser()
    a.add_argument("what", choices=["export", "restore", "verify", "compare"])
    a.add_argument("--project", required=True)
    a.add_argument("--project-b")
    a.add_argument("--out")
    a.add_argument("--file")
    args = a.parse_args()
    db = firestore.Client(project=args.project)
    if args.what == "export":
        docs = dump(db)
        open(args.out, "wb").write(seal(docs, passphrase()))
        print(f"{len(docs)} documents saved, encrypted, in {args.out}")
    elif args.what == "restore":
        if not os.environ.get("FIRESTORE_EMULATOR_HOST"):
            sys.exit("Restoring is done into the emulator; into the real database only with the owner's word (not here).")
        docs = unseal(open(args.file, "rb").read(), passphrase())
        writes = 0
        for group in batches(docs):
            batch = db.batch()
            for path, data in group:
                batch.set(db.document(path), decode(data, db))
            batch.commit()
            writes += 1
        print(f"{len(docs)} documents restored into {args.project}, in {writes} writes")
    elif args.what == "verify":
        # Read back and compared with the file itself, document by document and value by value.
        expected = unseal(open(args.file, "rb").read(), passphrase())
        found = dump(db)
        if found != expected:
            missing = {p for p, _ in expected} - {p for p, _ in found}
            sys.exit(f"the database does not hold what the file holds: {len(expected)} in the file, {len(found)} found, "
                     f"{len(missing)} missing")
        print(f"verified: the database holds exactly the {len(expected)} documents of the file")
    else:
        one, two = dump(db), dump(firestore.Client(project=args.project_b))
        if one != two:
            sys.exit(f"different: {len(one)} documents and {len(two)}")
        print(f"the same: {len(one)} documents")


if __name__ == "__main__":
    main()
