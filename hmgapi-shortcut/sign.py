#!/usr/bin/env python3
"""HMG-API 모드 zip 만들기: python3 sign.py <개인키.pem> <출력.zip>

형식(nemesis-shortcut 1.1.0 에서 확인):
- META-HMGAPI/manifest.json: format, id, version, uuid, key(SPKI DER base64), files(sha256)
- uuid = sha256(공개키 DER) 앞 16바이트에 버전 8, variant 비트를 넣은 값
- META-HMGAPI/signature: manifest.json 파일 바이트의 ECDSA P-256/SHA-256 서명(DER) base64
개인키는 저장소에 두지 않습니다 (같은 키로 서명해야 업데이트가 같은 제작자로 인식됩니다).
"""
import base64, hashlib, json, os, subprocess, sys, tempfile, zipfile

key, out = sys.argv[1], sys.argv[2]
here = os.path.dirname(os.path.abspath(__file__))
modb = open(os.path.join(here, "mod.json"), "rb").read()
mod = json.loads(modb)
der = subprocess.run(["openssl", "ec", "-in", key, "-pubout", "-outform", "DER"], capture_output=True, check=True).stdout
h = bytearray(hashlib.sha256(der).digest()[:16])
h[6] = (h[6] & 0x0F) | 0x80
h[8] = (h[8] & 0x3F) | 0x80
x = h.hex()
manifest = {"format": 1, "id": mod["id"], "version": mod["version"],
            "uuid": f"{x[:8]}-{x[8:12]}-{x[12:16]}-{x[16:20]}-{x[20:]}",
            "key": base64.b64encode(der).decode(),
            "files": {"mod.json": hashlib.sha256(modb).hexdigest()}}
mb = (json.dumps(manifest, indent=2) + "\n").encode()
with tempfile.NamedTemporaryFile(delete=False) as t:
    t.write(mb)
sig = subprocess.run(["openssl", "dgst", "-sha256", "-sign", key, t.name], capture_output=True, check=True).stdout
os.unlink(t.name)
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("META-HMGAPI/manifest.json", mb)
    z.writestr("META-HMGAPI/signature", base64.b64encode(sig).decode())
    z.writestr("mod.json", modb)
print("wrote", out, manifest["uuid"])
