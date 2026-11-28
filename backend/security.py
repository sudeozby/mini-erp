"""Seed dosyasindaki PBKDF2 sifre ozetlerini dogrular."""

import hashlib
import hmac


def verify_password(password: str, stored_hash: str) -> bool:
    try:
        algorithm, iterations, salt, expected = stored_hash.split("$")
        if algorithm != "pbkdf2_sha256" or int(iterations) != 600000:
            return False
        if len(salt) != 32 or len(expected) != 64:
            return False
        actual = hashlib.pbkdf2_hmac(
            "sha256", password.encode("utf-8"), bytes.fromhex(salt), int(iterations)
        ).hex()
        return hmac.compare_digest(actual, expected)
    except (ValueError, TypeError, AttributeError):
        return False
