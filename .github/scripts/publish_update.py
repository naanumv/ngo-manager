"""Publishes an already-built, tested NGO Manager APK to everyone (no rebuilding).

Run by .github/workflows/publish.yml. Steps:
  1. Pick the build: BUILD (a build number) or, if empty, the newest successful build of main.
  2. Download that build's signed APK (the same file that was tested). A debug build is never published.
  3. Refuse if it is not newer than the version already published.
  4. Put the APK in the public repository as a release and write ngo/update.json, which every phone reads.

With TEST_ONLY set (owner, 2026-12-20: to test a build even while the bot sleeps), the build is only shared as a test
download (a pre-release named ngo-test-N, its link in the run's summary). update.json is not touched, so no phone is told.

Environment: APP_TOKEN (reads this repository's builds), PUBLIC_TOKEN (writes the public repository),
PUBLIC_REPO, BUILD, NOTES, NOTES_DV, IMPORTANT, PUBLISHED_BY, TEST_ONLY, BRANCH, GITHUB_REPOSITORY, GITHUB_RUN_ID.
"""

import base64
import datetime
import glob
import hashlib
import json
import os
import subprocess
import sys

APP_REPO = os.environ["GITHUB_REPOSITORY"]
PUBLIC_REPO = os.environ.get("PUBLIC_REPO", "naanumv/mns-public")
UPDATE_FILE = "ngo/update.json"


def gh(args, token, data=None):
    env = dict(os.environ, GH_TOKEN=token)
    result = subprocess.run(["gh"] + args, env=env, input=data, capture_output=True, text=True)
    return result.returncode, result.stdout.strip(), result.stderr.strip()


def fail(message):
    print(f"::error::{message}")
    sys.exit(1)


def main():
    app_token, public_token = os.environ.get("APP_TOKEN", ""), os.environ.get("PUBLIC_TOKEN", "")
    if not public_token:
        fail("The MNS_PUBLIC_TOKEN secret is not set in this repository.")

    # 1. The build to publish: only builds of main reach people.
    # Only builds of main reach users; a test download may come from another branch (the redesign, 2026-12-20).
    branch = os.environ.get("BRANCH", "").strip() or "main"
    if branch != "main" and os.environ.get("TEST_ONLY") != "true":
        fail("Only builds of main can be published to users; other branches only as a test download.")
    code, out, err = gh(["run", "list", "--repo", APP_REPO, "--workflow", "build-apk.yml", "--branch", branch, "--status", "success",
                         "--limit", "50", "--json", "databaseId,number"], app_token)
    if code != 0:
        fail(f"Could not list the builds: {err}")
    builds = json.loads(out or "[]")
    wanted = os.environ.get("BUILD", "").strip().lstrip("#")
    if wanted:
        builds = [b for b in builds if str(b["number"]) == wanted]
        if not builds:
            fail(f"Build #{wanted} was not found among the recent successful builds.")
    if not builds:
        fail("There is no successful build to publish.")
    build = max(builds, key=lambda b: b["number"])
    number = build["number"]
    # As app/build.gradle.kts numbers them.
    version, version_code = f"0.1.{number}", number

    # 2. Its signed APK, exactly as it was built and tested.
    code, _, err = gh(["run", "download", str(build["databaseId"]), "--repo", APP_REPO, "-n", "NGO-Manager-APK", "-D", "artifact"], app_token)
    if code != 0:
        fail(f"Could not download build #{number} (builds are kept for 90 days): {err}")
    apk = f"artifact/NGO-Manager-{version}.apk"
    if not os.path.exists(apk):
        fail(f"Build #{number} has no signed APK, only {', '.join(glob.glob('artifact/*')) or 'nothing'}: "
             "a debug build has a temporary signature and is never published.")
    data = open(apk, "rb").read()

    if os.environ.get("TEST_ONLY") == "true":
        tag = f"ngo-test-{number}"
        code, _, err = gh(["release", "create", tag, apk, "--repo", PUBLIC_REPO, "--prerelease", "--title",
                           f"NGO Manager {version} (test)", "--notes", "A test download. Phones are not told about it."], public_token)
        if code != 0:
            fail(f"Could not create the test download: {err}")
        url = f"https://github.com/{PUBLIC_REPO}/releases/download/{tag}/NGO-Manager-{version}.apk"
        print(url)
        with open(os.environ.get("GITHUB_STEP_SUMMARY", os.devnull), "a") as summary:
            summary.write(f"Test download of build #{number}: {url}\n")
        return

    # 3. Phones only install a higher version than they have.
    code, out, _ = gh(["api", f"repos/{PUBLIC_REPO}/contents/{UPDATE_FILE}"], public_token)
    current, current_sha = {}, None
    if code == 0 and out:
        meta = json.loads(out)
        current_sha = meta.get("sha")
        current = json.loads(base64.b64decode(meta.get("content", "")) or b"{}")
    if current.get("versionCode", 0) >= version_code:
        fail(f"Build #{number} ({version}) is not newer than the published {current.get('versionName')}. Publish a newer build.")

    # 4. Release and update.json.
    notes = os.environ.get("NOTES", "").strip()
    # What's new in Dhivehi, shown to people using the app in Dhivehi (English when it is empty).
    notes_dv = os.environ.get("NOTES_DV", "").strip()
    tag = f"ngo-{version}"
    code, _, err = gh(["release", "create", tag, apk, "--repo", PUBLIC_REPO, "--title", f"NGO Manager {version}",
                       "--notes", "\n\n".join(n for n in (notes, notes_dv) if n) or f"NGO Manager {version}"], public_token)
    if code != 0:
        fail(f"Could not create the release: {err}")
    info = {
        "versionCode": version_code,
        "versionName": version,
        "url": f"https://github.com/{PUBLIC_REPO}/releases/download/{tag}/NGO-Manager-{version}.apk",
        "sha256": hashlib.sha256(data).hexdigest().upper(),
        "size": len(data),
        "important": os.environ.get("IMPORTANT") == "true",
        "notes": notes,
        "notesDv": notes_dv,
        "publishedAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "publishedBy": os.environ.get("PUBLISHED_BY", "").strip() or "GitHub (manually)",
        "publishRun": int(os.environ["GITHUB_RUN_ID"]),
    }
    body = {"message": f"NGO Manager {version}", "content": base64.b64encode(json.dumps(info, indent=2).encode()).decode()}
    if current_sha:
        body["sha"] = current_sha
    code, _, err = gh(["api", "-X", "PUT", f"repos/{PUBLIC_REPO}/contents/{UPDATE_FILE}", "--input", "-"], public_token, json.dumps(body))
    if code != 0:
        fail(f"Could not write {UPDATE_FILE}: {err}")
    print(json.dumps(info, indent=2))
    with open(os.environ.get("GITHUB_STEP_SUMMARY", os.devnull), "a") as summary:
        summary.write(f"Published NGO Manager {version} (build #{number}) to everyone.\n")


if __name__ == "__main__":
    main()
