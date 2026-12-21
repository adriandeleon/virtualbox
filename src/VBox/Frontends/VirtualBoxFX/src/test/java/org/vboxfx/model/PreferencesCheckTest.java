package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.vboxfx.api.GlobalPreferences;
import org.vboxfx.model.PreferencesCheck.MaxSize;
import org.vboxfx.model.PreferencesCheck.SizePolicy;

class PreferencesCheckTest
{
    private static GlobalPreferences prefs(String folder, String proxyMode, String proxyUrl, String maxSize,
                                           String scale)
    {
        return new GlobalPreferences(folder, "VBoxAuth", true, true, 86400, "Stable", "", proxyMode, proxyUrl, "",
                                     maxSize, scale, "", "", "", "", "", "", "", "");
    }

    @Test
    void readsAndWritesTheQtFormats()
    {
        assertEquals(SizePolicy.AUTOMATIC, PreferencesCheck.parseMaxSize("").policy());
        assertEquals(SizePolicy.AUTOMATIC, PreferencesCheck.parseMaxSize("auto").policy());
        assertEquals(SizePolicy.NONE, PreferencesCheck.parseMaxSize("any").policy());
        assertEquals(SizePolicy.NONE, PreferencesCheck.parseMaxSize("nonsense").policy());
        assertEquals(new MaxSize(SizePolicy.HINT, 1920, 1200), PreferencesCheck.parseMaxSize("1920,1200"));
        assertEquals("", PreferencesCheck.formatMaxSize(new MaxSize(SizePolicy.AUTOMATIC, 1, 1)));
        assertEquals("any", PreferencesCheck.formatMaxSize(new MaxSize(SizePolicy.NONE, 1, 1)));
        assertEquals("800,600", PreferencesCheck.formatMaxSize(new MaxSize(SizePolicy.HINT, 800, 600)));

        assertEquals(100, PreferencesCheck.scalePercent(""));
        assertEquals(150, PreferencesCheck.scalePercent("1.5,2"));
        assertTrue(PreferencesCheck.scaleDiffersPerScreen("1.5,2"));
        assertFalse(PreferencesCheck.scaleDiffersPerScreen("1.5,1.5"));
        assertEquals("1", PreferencesCheck.formatScale(100));
        assertEquals("1.25", PreferencesCheck.formatScale(125));
        assertEquals("2", PreferencesCheck.formatScale(200));

        assertTrue(PreferencesCheck.allowed("Yes"));
        assertFalse(PreferencesCheck.allowed(""));
        assertEquals("", PreferencesCheck.allowedValue(false));
        assertTrue(PreferencesCheck.autoCapture("", true));
        assertFalse(PreferencesCheck.autoCapture("", false));
        assertFalse(PreferencesCheck.autoCapture("off", true));
        assertTrue(PreferencesCheck.autoCapture("true", false));
        assertEquals("false", PreferencesCheck.stateValue(false));
        assertEquals("Every 2 weeks", PreferencesCheck.periodLabel(1209600));
        assertEquals("Every 10 days", PreferencesCheck.periodLabel(864000));
    }

    @Test
    void findsLanguagesAndNamesThem(@TempDir Path nls) throws Exception
    {
        for (String f : List.of("VirtualBox_de.qm", "VirtualBox_pt_BR.qm", "qt_de.qm", "VirtualBox_ca_VA.qm"))
            Files.createFile(nls.resolve(f));
        assertEquals(List.of("ca_VA", "de", "pt_BR"), PreferencesCheck.languageIds(nls));
        assertEquals(List.of(), PreferencesCheck.languageIds(nls.resolve("missing")));
        assertEquals("Deutsch / German", PreferencesCheck.languageName("de"));
        assertEquals("Português (Brasil) / Portuguese (Brazil)", PreferencesCheck.languageName("pt_BR"));
        assertEquals("English (built-in)", PreferencesCheck.languageName("C"));
        assertTrue(PreferencesCheck.languageName("").startsWith("Same as the host: "));
    }

    @Test
    void reportsProblemsInWords()
    {
        assertEquals(List.of(), PreferencesCheck.problems(prefs("/vms", "System", "", "", ""), p -> false, 200));
        assertEquals(List.of("The default machine folder must be a full path, such as /home/you/VirtualBox VMs."),
                     PreferencesCheck.problems(prefs("vms", "System", "", "", ""), p -> false, 200));
        assertEquals(List.of("/vms is a file, not a folder."),
                     PreferencesCheck.problems(prefs("/vms", "System", "", "", ""), p -> true, 200));
        assertEquals(1, PreferencesCheck.problems(prefs("/vms", "Manual", "", "", ""), p -> false, 200).size());
        assertEquals(List.of(), PreferencesCheck.problems(prefs("/vms", "Manual", "proxy.example.com:3128", "", ""),
                                                         p -> false, 200));
        assertEquals(List.of(), PreferencesCheck.problems(prefs("/vms", "Manual", "http://p:8080", "", ""),
                                                         p -> false, 200));
        assertEquals(1, PreferencesCheck.problems(prefs("/vms", "Manual", "p:99999", "", ""), p -> false, 200).size());
        assertEquals(1, PreferencesCheck.problems(prefs("/vms", "Manual", "a b", "", ""), p -> false, 200).size());
        assertEquals(1, PreferencesCheck.problems(prefs("/vms", "System", "", "320,200", ""), p -> false, 200).size());
        assertEquals(1, PreferencesCheck.problems(prefs("/vms", "System", "", "", "2.5"), p -> false, 200).size());
        assertEquals(List.of(), PreferencesCheck.problems(prefs("/vms", "System", "", "", "2.5"), p -> false, 300));
        assertNull(PreferencesCheck.proxyWarning("proxy:3128"));
        assertTrue(PreferencesCheck.proxyWarning("http://me:secret@proxy:3128").contains("plain text"));
    }

    @Test
    void readsTheFontSizeAndTheTheme()
    {
        assertEquals(100, PreferencesCheck.fontPercent(""));
        assertEquals(130, PreferencesCheck.fontPercent("130"));
        assertEquals(100, PreferencesCheck.fontPercent("30"));
        assertEquals(100, PreferencesCheck.fontPercent("201"));
        assertEquals(100, PreferencesCheck.fontPercent("big"));
        assertEquals("Dark", PreferencesCheck.theme("dark"));
        assertEquals("", PreferencesCheck.theme("Auto"));
    }
}
