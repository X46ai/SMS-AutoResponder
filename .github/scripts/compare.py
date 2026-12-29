"""Compare every APK entry, ignoring ZIP packaging and APK signature blocks."""
import hashlib
import sys
import zipfile


def payload(path):
    with zipfile.ZipFile(path) as apk:
        entries = {}
        for item in apk.infolist():
            if item.filename in entries:
                raise ValueError(f"Duplicate APK entry: {item.filename}")
            entries[item.filename] = hashlib.sha256(apk.read(item)).digest()
        return entries


built, published = map(payload, sys.argv[1:])
for signature in ("MANIFEST.MF", "SMS.RSA", "SMS.SF"):
    published.pop("META-INF/" + signature)
changed = [key for key in built.keys() | published.keys()
           if built.get(key) != published.get(key)]
if changed:
    sys.exit("::error::Different APK entries: " + ", ".join(sorted(changed)))
print(f"All {len(built)} APK entries match.")
