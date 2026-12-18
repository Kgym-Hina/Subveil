"""Generates a self-signed ECDSA TLS certificate for local LAN HTTPS access.

iOS Safari requires a Secure Context (HTTPS) to grant microphone access via
navigator.mediaDevices.getUserMedia(). Using the already-bundled cryptography
package, we generate an iOS-compliant (<= 825 day, SAN IP, serverAuth EKU)
self-signed certificate for the TV's local IP addresses.
"""

import base64
import datetime
import ipaddress
import json

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.x509.oid import ExtendedKeyUsageOID, NameOID


def generate_cert(ips_json: str) -> str:
    ips = json.loads(ips_json) if ips_json else []
    key = ec.generate_private_key(ec.SECP256R1())

    subject = issuer = x509.Name([
        x509.NameAttribute(NameOID.COMMON_NAME, "Subveil TV"),
        x509.NameAttribute(NameOID.ORGANIZATION_NAME, "Subveil Local"),
    ])

    now = datetime.datetime.now(datetime.timezone.utc)
    san_entries = [
        x509.DNSName("localhost"),
        x509.IPAddress(ipaddress.ip_address("127.0.0.1")),
    ]
    seen = {"127.0.0.1"}
    for ip in ips:
        if ip and ip not in seen:
            try:
                san_entries.append(x509.IPAddress(ipaddress.ip_address(ip)))
                seen.add(ip)
            except ValueError:
                pass

    cert = (
        x509.CertificateBuilder()
        .subject_name(subject)
        .issuer_name(issuer)
        .public_key(key.public_key())
        .serial_number(x509.random_serial_number())
        .not_valid_before(now - datetime.timedelta(days=1))
        # Apple iOS enforces a maximum 825-day validity period for TLS certs.
        .not_valid_after(now + datetime.timedelta(days=800))
        .add_extension(x509.BasicConstraints(ca=False, path_length=None), critical=True)
        .add_extension(
            x509.KeyUsage(
                digital_signature=True,
                content_commitment=False,
                key_encipherment=False,
                data_encipherment=False,
                key_agreement=True,
                key_cert_sign=False,
                crl_sign=False,
                encipher_only=False,
                decipher_only=False,
            ),
            critical=True,
        )
        .add_extension(
            x509.ExtendedKeyUsage([ExtendedKeyUsageOID.SERVER_AUTH]),
            critical=False,
        )
        .add_extension(x509.SubjectAlternativeName(san_entries), critical=False)
        .sign(key, hashes.SHA256())
    )

    key_der = key.private_bytes(
        encoding=serialization.Encoding.DER,
        format=serialization.PrivateFormat.PKCS8,
        encryption_algorithm=serialization.NoEncryption(),
    )
    cert_der = cert.public_bytes(serialization.Encoding.DER)

    return json.dumps({
        "key_b64": base64.b64encode(key_der).decode("ascii"),
        "cert_b64": base64.b64encode(cert_der).decode("ascii"),
    })
