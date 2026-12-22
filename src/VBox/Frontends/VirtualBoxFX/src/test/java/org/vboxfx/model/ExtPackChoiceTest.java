package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ExtPackChoiceTest
{
    @Test
    void comparesVersionsAsIprtDoes()
    {
        assertTrue(VersionCompare.compare("7.10.0", "7.9.2") > 0);
        assertEquals(0, VersionCompare.compare("1.0", "1.0.0.0"));
        assertTrue(VersionCompare.compare("7.2.0r100", "7.2.0r99") > 0);
        /* Pre-release terms come before the release, BETA counts as BETA1, RC after BETA. */
        assertTrue(VersionCompare.compare("7.2.0_BETA1r170000", "7.2.0r169000") < 0);
        assertEquals(0, VersionCompare.compare("7.2.0_BETA", "7.2.0_BETA1"));
        assertTrue(VersionCompare.compare("7.2.0_BETA2", "7.2.0_BETA1") > 0);
        assertTrue(VersionCompare.compare("7.2.0_RC1", "7.2.0_BETA3") > 0);
        assertTrue(VersionCompare.compare("7.2.0_RC1", "7.2.0") < 0);
        /* Other words compare ignoring case, the shorter first. */
        assertEquals(0, VersionCompare.compare("7.2.0r1ENTERPRISE", "7.2.0r1enterprise"));
        assertTrue(VersionCompare.compare("7.2.0r1", "7.2.0r1ENTERPRISE") < 0);
        assertTrue(VersionCompare.compare("", "0.1") < 0);
    }

    @Test
    void choosesQtsQuestion()
    {
        String file = ExtPackChoice.fullVersion("7.2.4", 170995, "");
        assertEquals("7.2.4r170995", file);
        assertEquals("7.2.4r170995ENTERPRISE", ExtPackChoice.fullVersion("7.2.4", 170995, "ENTERPRISE"));
        assertEquals(ExtPackChoice.INSTALL, ExtPackChoice.of(file, null));
        assertEquals(ExtPackChoice.UPGRADE, ExtPackChoice.of(file, "7.2.2r170484"));
        assertEquals(ExtPackChoice.DOWNGRADE, ExtPackChoice.of(file, "7.2.4r171000"));
        assertEquals(ExtPackChoice.REINSTALL, ExtPackChoice.of(file, "7.2.4r170995"));
        assertEquals("Downgrade", ExtPackChoice.DOWNGRADE.verb());
    }

    @Test
    void turnsAnHtmlLicenseIntoText()
    {
        String html = "<html><head><title>T</title><style>p {}</style></head><body>\n"
                      + "<h1>LICENSE</h1>\n<p>Use it\n   freely &amp; &quot;as is&quot;.<br>No warranty&#33;</p>"
                      + "<ul><li>one</li><li>two &#x2013; three</li></ul><p>&copy; 2026 &bogus;</p></body></html>";
        assertEquals("LICENSE\n\nUse it freely & \"as is\".\nNo warranty!\n\n\u2022 one\n\n\u2022 two \u2013 three"
                     + "\n\n\u00a9 2026 &bogus;", LicenseText.fromHtml(html));
    }
}
