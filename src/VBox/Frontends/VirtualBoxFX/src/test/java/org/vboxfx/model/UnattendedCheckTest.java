package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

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
}
