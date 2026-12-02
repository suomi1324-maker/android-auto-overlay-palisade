#!/usr/bin/env python3
"""APK v1(JAR) 서명기. Android 4.4에서 확실히 통하는 예전 signapk 형식으로 서명합니다.

- MANIFEST.MF / CERT.SF 는 SHA1-Digest
- CERT.RSA 는 서명 속성 없는 PKCS#7 (openssl smime -noattr, rsaEncryption)
JDK 21 jarsigner 는 서명 속성과 sha1WithRSAEncryption OID 를 넣는데, 이 형식은 4.4 패키지
파서가 받아들이지 않았습니다 (INSTALL_PARSE_FAILED_UNEXPECTED_EXCEPTION).

사용: sign_v1.py unsigned.apk signed.apk key.pem cert.pem
"""
import base64, hashlib, subprocess, sys, tempfile, os, zipfile

def b64sha1(b):
    return base64.b64encode(hashlib.sha1(b).digest()).decode()

def wrap(line):
    # JAR 규칙: 한 줄 72바이트, 이어지는 줄은 공백으로 시작
    b = line.encode()
    out = [b[:70]]
    b = b[70:]
    while b:
        out.append(b' ' + b[:69])
        b = b[69:]
    return b'\r\n'.join(out) + b'\r\n'

def main(src, dst, key, cert):
    zin = zipfile.ZipFile(src)
    names = [i.filename for i in zin.infolist()
             if not i.filename.startswith('META-INF/') and not i.filename.endswith('/')]
    mf = b'Manifest-Version: 1.0\r\nCreated-By: 1.0 (Android)\r\n\r\n'
    sf_entries = b''
    for n in sorted(names):
        sect = wrap('Name: ' + n) + wrap('SHA1-Digest: ' + b64sha1(zin.read(n))) + b'\r\n'
        mf += sect
        sf_entries += wrap('Name: ' + n) + wrap('SHA1-Digest: ' + b64sha1(sect)) + b'\r\n'
    sf = (b'Signature-Version: 1.0\r\nCreated-By: 1.0 (Android)\r\n'
          + wrap('SHA1-Digest-Manifest: ' + b64sha1(mf)) + b'\r\n' + sf_entries)
    with tempfile.TemporaryDirectory() as td:
        p = os.path.join(td, 'CERT.SF')
        open(p, 'wb').write(sf)
        rsa = subprocess.check_output(['openssl', 'smime', '-sign', '-binary', '-noattr',
                                       '-md', 'sha1', '-outform', 'DER', '-in', p,
                                       '-signer', cert, '-inkey', key])
    zout = zipfile.ZipFile(dst, 'w')
    def put(name, data, compress=zipfile.ZIP_DEFLATED):
        zi = zipfile.ZipInfo(name, (2008, 1, 1, 0, 0, 0))
        zi.compress_type = compress
        zi.external_attr = 0o644 << 16
        zout.writestr(zi, data)
    put('META-INF/MANIFEST.MF', mf)
    put('META-INF/CERT.SF', sf)
    put('META-INF/CERT.RSA', rsa)
    for i in zin.infolist():
        if i.filename.startswith('META-INF/'):
            continue
        put(i.filename, zin.read(i.filename), i.compress_type)
    zout.close()

if __name__ == '__main__':
    main(*sys.argv[1:5])
