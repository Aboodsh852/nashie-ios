"""Takes the pictures out of the test results: python3 scripts/collect.py light dark"""
import json, os, re, subprocess, sys

os.makedirs("out/shots", exist_ok=True)
for look in sys.argv[1:]:
    if not os.path.isdir(f"{look}.xcresult"):
        continue
    subprocess.run(["xcrun", "xcresulttool", "export", "attachments", "--path", f"{look}.xcresult", "--output-path", f"raw-{look}"], check=False)
    manifest = f"raw-{look}/manifest.json"
    if not os.path.exists(manifest):
        continue
    for test in json.load(open(manifest)):
        for item in test.get("attachments", []):
            source = f"raw-{look}/{item['exportedFileName']}"
            if not source.endswith(".png"):
                continue
            name = re.sub(r"_\d+_[0-9A-Fa-f-]{36}\.png$", "", item.get("suggestedHumanReadableName", os.path.basename(source)))
            subprocess.run(["sips", "-s", "format", "jpeg", "-s", "formatOptions", "80", "-Z", "1100", source, "--out", f"out/shots/{look}-{name}.jpg"], stdout=subprocess.DEVNULL)
print(len(os.listdir("out/shots")), "pictures")
