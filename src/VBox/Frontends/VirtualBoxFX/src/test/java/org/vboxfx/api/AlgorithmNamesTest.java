package org.vboxfx.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AlgorithmNamesTest
{
    @Test
    void namesTheOidsIprtKnows()
    {
        assertEquals("rsaEncryption (1.2.840.113549.1.1.1)", AlgorithmNames.describe("1.2.840.113549.1.1.1"));
        assertEquals("sha256WithRSAEncryption (1.2.840.113549.1.1.11)",
                     AlgorithmNames.describe("1.2.840.113549.1.1.11"));
        assertEquals("ecdsa-with-SHA384 (1.2.840.10045.4.3.3)", AlgorithmNames.describe("1.2.840.10045.4.3.3"));
        assertEquals("1.3.101.112", AlgorithmNames.describe("1.3.101.112"));
    }
}
