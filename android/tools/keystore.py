"""Imzo kalitini SIRLI SO'Z (GitHub Secret ANDROID_SIGN_SEED) dan har safar BIR XIL qilib yaratadi.
Shunda har bir yangi APK eskisining ustiga o'rnatiladi. Kalit ham, so'z ham repoga yozilmaydi.
Foydalanish: SEED=... python3 keystore.py chiqish.p12   (parol: KS_PASS muhit o'zgaruvchisiga chiqariladi)"""
import hashlib, hmac, os, sys, datetime
from cryptography import x509
from cryptography.x509.oid import NameOID
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa, padding
from cryptography.hazmat.primitives.serialization import pkcs12

seed = os.environ["SEED"].encode()
if len(seed) < 20:
    sys.exit("ANDROID_SIGN_SEED juda qisqa (kamida 20 belgi)")
prk = hmac.new(b"fi-agents-apk-sign-v1", seed, hashlib.sha256).digest()

class Drbg:
    def __init__(self, key): self.key, self.n = key, 0
    def bytes(self, k):
        out = b""
        while len(out) < k:
            self.n += 1
            out += hmac.new(self.key, self.n.to_bytes(8, "big"), hashlib.sha256).digest()
        return out[:k]
    def int(self, bits): return int.from_bytes(self.bytes(bits // 8), "big")

def is_prime(n, rng):
    if n < 2: return False
    for p in (2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37):
        if n % p == 0: return n == p
    d, s = n - 1, 0
    while d % 2 == 0: d //= 2; s += 1
    for _ in range(48):
        a = 2 + rng.int(n.bit_length() + 64) % (n - 3)
        x = pow(a, d, n)
        if x in (1, n - 1): continue
        for _ in range(s - 1):
            x = pow(x, 2, n)
            if x == n - 1: break
        else: return False
    return True

E = 65537
def prime(rng, bits):
    while True:
        c = rng.int(bits) | (3 << (bits - 2)) | 1
        if (c - 1) % E and is_prime(c, rng): return c

rng = Drbg(prk)
p, q = prime(rng, 1536), prime(rng, 1536)
if p < q: p, q = q, p
n = p * q
d = pow(E, -1, (p - 1) * (q - 1))
key = rsa.RSAPrivateNumbers(p, q, d, rsa.rsa_crt_dmp1(d, p), rsa.rsa_crt_dmq1(d, q), rsa.rsa_crt_iqmp(p, q),
                            rsa.RSAPublicNumbers(E, n)).private_key()
name = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "FI Agents"), x509.NameAttribute(NameOID.ORGANIZATION_NAME, "FI"),
                  x509.NameAttribute(NameOID.COUNTRY_NAME, "UZ")])
cert = (x509.CertificateBuilder().subject_name(name).issuer_name(name).public_key(key.public_key()).serial_number(1)
        .not_valid_before(datetime.datetime(2026, 1, 1, tzinfo=datetime.timezone.utc))
        .not_valid_after(datetime.datetime(2076, 1, 1, tzinfo=datetime.timezone.utc))
        .sign(key, hashes.SHA256()))          # RSA PKCS#1 v1.5 — deterministik: sertifikat har safar bir xil
pw = hashlib.sha256(prk + b"pw").hexdigest()[:32]
open(sys.argv[1], "wb").write(pkcs12.serialize_key_and_certificates(b"fi", key, cert, None,
                                serialization.BestAvailableEncryption(pw.encode())))
print(pw)  # workflow uni darhol yashiradi (add-mask)
print("sertifikat SHA-256:", cert.fingerprint(hashes.SHA256()).hex(), file=sys.stderr)
