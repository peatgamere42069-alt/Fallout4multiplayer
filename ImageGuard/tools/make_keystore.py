#!/usr/bin/env python3
"""Recreate ImageGuard's signing keystore from a secret seed phrase.

Android only lets a new version install over an old one when both are signed with the same
certificate. Instead of storing a keystore file, CI derives the key from one secret phrase
(repository secret IG_SIGNING_SEED). The EC key and the self-signed certificate (fixed
dates, fixed serial, deterministic ECDSA) come out byte-for-byte identical on every run.

Usage: make_keystore.py OUT.p12 STORE_PASSWORD   (seed read from $IG_SIGNING_SEED)
"""
import datetime
import hashlib
import os
import sys

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.serialization import pkcs12
from cryptography.x509.oid import NameOID

ALIAS = "imageguard"


def build(seed: str):
    order = 0xFFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551  # P-256
    digest = hashlib.pbkdf2_hmac("sha256", seed.encode(), b"imageguard-signing-v1", 200_000)
    private_value = int.from_bytes(digest, "big") % (order - 1) + 1
    key = ec.derive_private_key(private_value, ec.SECP256R1())
    name = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "ImageGuard")])
    cert = (
        x509.CertificateBuilder()
        .subject_name(name)
        .issuer_name(name)
        .public_key(key.public_key())
        .serial_number(int.from_bytes(hashlib.sha256(digest).digest()[:8], "big") | 1)
        .not_valid_before(datetime.datetime(2026, 1, 1, tzinfo=datetime.timezone.utc))
        .not_valid_after(datetime.datetime(2076, 1, 1, tzinfo=datetime.timezone.utc))
        .sign(key, hashes.SHA256(), ecdsa_deterministic=True)
    )
    return key, cert


def main():
    out, password = sys.argv[1], sys.argv[2]
    seed = os.environ.get("IG_SIGNING_SEED", "")
    if len(seed) < 16:
        sys.exit("IG_SIGNING_SEED must be at least 16 characters")
    key, cert = build(seed)
    data = pkcs12.serialize_key_and_certificates(
        ALIAS.encode(), key, cert, None,
        serialization.BestAvailableEncryption(password.encode()),
    )
    with open(out, "wb") as f:
        f.write(data)
    print("Signing certificate SHA-256:", cert.fingerprint(hashes.SHA256()).hex())


if __name__ == "__main__":
    main()
