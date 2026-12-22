package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.vboxfx.api.UnattendedSpec;

class UnattendedCheckTest
{
    @Test
    void userNamesFollowTheGuestFamily()
    {
        assertEquals("Enter a user name.", UnattendedCheck.userProblem("", "Linux"));
        assertEquals("", UnattendedCheck.userProblem("vboxuser", "Linux"));
        assertEquals("", UnattendedCheck.userProblem("a.b_c-1", "MacOS"));
        assertTrue(UnattendedCheck.userProblem("Admin", "Linux").startsWith("The user name must start"));
        assertTrue(UnattendedCheck.userProblem("1user", "Linux").startsWith("The user name must start"));
        assertTrue(UnattendedCheck.userProblem("a".repeat(33), "Linux").contains("32"));
        /* Windows allows upper case and spaces, but not its reserved characters or NONE. */
        assertEquals("", UnattendedCheck.userProblem("Jane Doe", "Windows"));
        assertTrue(UnattendedCheck.userProblem("jane@home", "Windows").contains("@"));
        assertTrue(UnattendedCheck.userProblem("NONE", "Windows").contains("NONE"));
        assertTrue(UnattendedCheck.userProblem("a".repeat(21), "Windows").contains("20"));
        /* Other families have no rule beyond being set, as in the Qt wizard. */
        assertEquals("", UnattendedCheck.userProblem("Any Name", "Solaris"));
    }

    @Test
    void passwordsMustBeSetAndRepeated()
    {
        assertEquals("Enter a password.", UnattendedCheck.passwordProblem("", ""));
        assertEquals("The passwords do not match.", UnattendedCheck.passwordProblem("secret", "secreT"));
        assertEquals("", UnattendedCheck.passwordProblem("secret", "secret"));
    }

    @Test
    void hostAndDomainNamesAreChecked()
    {
        assertEquals("", UnattendedCheck.hostnameProblem("debian-13"));
        assertTrue(!UnattendedCheck.hostnameProblem("d").isEmpty());
        assertTrue(!UnattendedCheck.hostnameProblem("-debian").isEmpty());
        assertTrue(!UnattendedCheck.hostnameProblem("debian 13").isEmpty());
        assertTrue(!UnattendedCheck.hostnameProblem("a".repeat(64)).isEmpty());
        assertEquals("", UnattendedCheck.domainProblem(UnattendedCheck.DEFAULT_DOMAIN));
        assertEquals("", UnattendedCheck.domainProblem("lan"));
        /* Main refuses a trailing dot, so the dialog does too (the Qt validator allows it). */
        assertTrue(!UnattendedCheck.domainProblem("example.org.").isEmpty());
        assertTrue(!UnattendedCheck.domainProblem("").isEmpty());
        assertTrue(!UnattendedCheck.domainProblem("a..b").isEmpty());
        assertTrue(!UnattendedCheck.domainProblem("-a.org").isEmpty());
    }

    @Test
    void hostnamesComeFromTheMachineName()
    {
        assertEquals("Debian-13", UnattendedCheck.defaultHostname("Debian 13"));
        assertEquals("Win11-Pro", UnattendedCheck.defaultHostname("  Win11 (Pro) "));
        assertEquals("vbox-guest", UnattendedCheck.defaultHostname("☃"));
        assertEquals(63, UnattendedCheck.defaultHostname("x".repeat(80)).length());
        assertEquals("", UnattendedCheck.hostnameProblem(UnattendedCheck.defaultHostname("a" + "-".repeat(70) + "b")));
    }

    @Test
    void productKeysAreTwentyFiveLettersAndDigits()
    {
        assertEquals("", UnattendedCheck.productKeyProblem("", false));
        assertEquals("This edition needs a product key.", UnattendedCheck.productKeyProblem(" - ", true));
        assertEquals("", UnattendedCheck.productKeyProblem("abcde-12345-fghij-67890-klmno", true));
        assertEquals("", UnattendedCheck.productKeyProblem("ABCDE12345FGHIJ67890KLMNO", false));
        assertTrue(!UnattendedCheck.productKeyProblem("ABCDE-12345", false).isEmpty());
        assertTrue(!UnattendedCheck.productKeyProblem("ABCDE-12345-FGHIJ-67890-KLMN!", false).isEmpty());
        assertEquals("ABCDE-12345-FGHIJ-67890-KLMNO", UnattendedCheck.formatKey("abcde 12345fghij-67890klmno"));
    }

    @Test
    void listsEveryProblemInFieldOrder()
    {
        List<String> none = UnattendedCheck.problems("vboxuser", "Linux", "pw", "pw", "deb", "lan", "", false,
                                                     false, "", p -> false);
        assertEquals(List.of(), none);
        List<String> all = UnattendedCheck.problems("", "Linux", "pw", "", "d", "", "", true, true, "/no.iso",
                                                    p -> false);
        assertEquals(6, all.size());
        assertEquals("Enter a user name.", all.getFirst());
        assertTrue(all.getLast().contains("cannot be read"));
        /* The Guest Additions ISO only matters when they are to be installed. */
        assertEquals(List.of(), UnattendedCheck.problems("vboxuser", "Linux", "pw", "pw", "deb", "lan", "", false,
                                                         false, "/no.iso", p -> false));
        assertEquals(List.of("Choose the Guest Additions ISO image."),
                     UnattendedCheck.problems("vboxuser", "Linux", "pw", "pw", "deb", "lan", "", false,
                                              true, " ", p -> true));
    }

    @Test
    void localeAndCountryAreAsMainWantsThem()
    {
        assertEquals("", UnattendedCheck.localeProblem(""));
        assertEquals("", UnattendedCheck.localeProblem("de_DE"));
        assertTrue(UnattendedCheck.localeProblem("de-DE").contains("en_US"));
        assertTrue(UnattendedCheck.localeProblem("de_de").contains("en_US"));
        assertEquals("", UnattendedCheck.countryProblem("DE"));
        assertTrue(UnattendedCheck.countryProblem("Germany").contains("two capitals"));
    }

    @Test
    void timeZonesAreThoseVirtualBoxKnows()
    {
        assertEquals(594, UnattendedCheck.timeZoneNames().size());
        assertTrue(UnattendedCheck.knownTimeZone("europe/berlin"));
        assertEquals("", UnattendedCheck.timeZoneProblem("Europe/Berlin", "", "Windows"));
        assertTrue(UnattendedCheck.timeZoneProblem("Mars/Olympus", "", "Linux").contains("does not know"));
        /* Without a Windows name, Main gives a Windows guest GMT. */
        assertEquals("", UnattendedCheck.timeZoneProblem("Asia/Kolkata", "", "Linux"));
        assertTrue(UnattendedCheck.timeZoneProblem("Asia/Kolkata", "", "Windows").contains("GMT"));
        assertTrue(UnattendedCheck.timeZoneProblem("Asia/Kolkata", "", "Windows").contains("Choose Asia/Calcutta"));
        assertEquals("Asia/Calcutta", UnattendedCheck.windowsAlias("Asia/Kolkata"));
        assertEquals("America/Buenos_Aires", UnattendedCheck.windowsAlias("America/Argentina/Buenos_Aires"));
        /* Same offset today but another place: not offered. */
        assertEquals("", UnattendedCheck.windowsAlias("Mars/Olympus"));
        assertTrue(UnattendedCheck.timeZoneProblem("", "Asia/Kolkata", "Windows").contains("More options"));
        /* An unknown host zone is the host's business. */
        assertEquals("", UnattendedCheck.timeZoneProblem("", "Local/Odd", "Windows"));
    }

    @Test
    void valuesMainPutsInUnquotedCannotBreakTheScripts()
    {
        assertEquals("", UnattendedCheck.fullNameProblem("Ada Lovelace"));
        assertTrue(UnattendedCheck.fullNameProblem("O'Brien").contains("quotes"));
        assertTrue(UnattendedCheck.fullNameProblem("$(reboot)").contains("$"));
        assertEquals("", UnattendedCheck.proxyProblem("http://user@proxy:3128"));
        assertTrue(UnattendedCheck.proxyProblem("http://proxy 3128").contains("without spaces"));
        assertEquals("", UnattendedCheck.commandProblem("touch /target/root/done"));
        assertTrue(UnattendedCheck.commandProblem("a\nb").contains("one line"));
        assertEquals(List.of(), UnattendedCheck.moreProblems("", "", "", "", "Europe/Berlin", "Linux", "", ""));
        assertEquals(2, UnattendedCheck.moreProblems("", "en", "U", "", "", "Linux", "", "").size());
    }

    @Test
    void kernelParameters()
    {
        /* Debian's end in "--": the extra ones go before, for the installer only. */
        assertEquals(" auto=true priority=critical quiet nomodeset console=ttyS0 --",
                     UnattendedSpec.installParameters(" auto=true priority=critical quiet --",
                                                      " nomodeset console=ttyS0 "));
        assertEquals(" ks=cdrom:/ks.cfg nomodeset", UnattendedSpec.installParameters(" ks=cdrom:/ks.cfg ", "nomodeset"));
        assertEquals(" ks=cdrom:/ks.cfg ", UnattendedSpec.installParameters(" ks=cdrom:/ks.cfg ", "  "));
        assertEquals(List.of(), UnattendedCheck.kernelParametersProblem("nomodeset console=ttyS0,115200n8"));
        assertEquals(List.of("Write the kernel parameters on one line."),
                     UnattendedCheck.kernelParametersProblem("a\nb"));
        assertEquals(List.of("The kernel parameters cannot contain \";\": they go into the boot menus as they are."),
                     UnattendedCheck.kernelParametersProblem("quiet; reboot"));
    }
}
