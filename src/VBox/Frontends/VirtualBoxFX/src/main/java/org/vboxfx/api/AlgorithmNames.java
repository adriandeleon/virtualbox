package org.vboxfx.api;

import java.util.Map;

/**
 * Names for the certificate algorithms IPRT knows (iprt/crypto/x509.h).
 * ICertificate's own names are not used: Certificate::i_getAlgorithmName
 * picks the first name whose OID does not match, so an RSA key reads as
 * "md2WithRSAEncryption".
 */
final class AlgorithmNames
{
    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("1.2.840.113549.1.1.1", "rsaEncryption"),
            Map.entry("1.2.840.113549.1.1.2", "md2WithRSAEncryption"),
            Map.entry("1.2.840.113549.1.1.3", "md4WithRSAEncryption"),
            Map.entry("1.2.840.113549.1.1.4", "md5WithRSAEncryption"),
            Map.entry("1.2.840.113549.1.1.5", "sha1WithRSAEncryption"),
            Map.entry("1.2.840.113549.1.1.11", "sha256WithRSAEncryption"),
            Map.entry("1.2.840.113549.1.1.12", "sha384WithRSAEncryption"),
            Map.entry("1.2.840.113549.1.1.13", "sha512WithRSAEncryption"),
            Map.entry("1.2.840.113549.1.1.14", "sha224WithRSAEncryption"),
            Map.entry("1.2.840.113549.1.1.15", "sha512-224WithRSAEncryption"),
            Map.entry("1.2.840.113549.1.1.16", "sha512-256WithRSAEncryption"),
            Map.entry("2.16.840.1.101.3.4.3.13", "sha3-224WithRSAEncryption"),
            Map.entry("2.16.840.1.101.3.4.3.14", "sha3-256WithRSAEncryption"),
            Map.entry("2.16.840.1.101.3.4.3.15", "sha3-384WithRSAEncryption"),
            Map.entry("2.16.840.1.101.3.4.3.16", "sha3-512WithRSAEncryption"),
            Map.entry("1.2.840.10045.2.1", "ecPublicKey"),
            Map.entry("1.2.840.10045.4.1", "ecdsa-with-SHA1"),
            Map.entry("1.2.840.10045.4.3.1", "ecdsa-with-SHA224"),
            Map.entry("1.2.840.10045.4.3.2", "ecdsa-with-SHA256"),
            Map.entry("1.2.840.10045.4.3.3", "ecdsa-with-SHA384"),
            Map.entry("1.2.840.10045.4.3.4", "ecdsa-with-SHA512"),
            Map.entry("2.16.840.1.101.3.4.3.9", "ecdsa-with-SHA3-224"),
            Map.entry("2.16.840.1.101.3.4.3.10", "ecdsa-with-SHA3-256"),
            Map.entry("2.16.840.1.101.3.4.3.11", "ecdsa-with-SHA3-384"),
            Map.entry("2.16.840.1.101.3.4.3.12", "ecdsa-with-SHA3-512"));

    private AlgorithmNames() {}

    /** "name (OID)" for a known OID, the OID alone otherwise. */
    static String describe(String oid)
    {
        String name = NAMES.get(oid);
        return name == null ? oid : name + " (" + oid + ")";
    }
}
