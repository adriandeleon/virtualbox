package org.vboxfx.model;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.vboxfx.api.GlobalPreferences;

/**
 * Reads and writes the Qt GUI's preference values (see UIExtraDataManager and
 * UIConverterBackendGlobal in the Qt GUI), and checks a Preferences dialog
 * before it is saved.
 */
public final class PreferencesCheck
{
    /** Qt's limits for a "Hint" maximum guest screen size. */
    public static final int MIN_WIDTH = 640, MIN_HEIGHT = 480, MAX_SIZE = 16384;

    /** Qt's limits for the font size, in percent. */
    public static final int MIN_FONT = 40, MAX_FONT = 200;

    /** The Qt update periods, in seconds (VBoxUpdateData::populate). */
    public static final Map<Long, String> UPDATE_PERIODS = periods();

    private static final Pattern FIXED_SIZE = Pattern.compile("([1-9]\\d*),([1-9]\\d*)");

    private PreferencesCheck() {}

    /* ------------------------------------------------------------------ */
    /* Maximum guest screen size                                          */
    /* ------------------------------------------------------------------ */

    public enum SizePolicy
    {
        AUTOMATIC("Automatic"), NONE("None"), HINT("Hint");

        private final String label;

        SizePolicy(String label)
        {
            this.label = label;
        }

        @Override
        public String toString()
        {
            return label;
        }
    }

    public record MaxSize(SizePolicy policy, int width, int height) {}

    /** As the Qt GUI reads GUI/MaxGuestResolution: empty or "auto", "any", "w,h"; anything else is "any". */
    public static MaxSize parseMaxSize(String raw)
    {
        String s = raw == null ? "" : raw.strip();
        if (s.isEmpty() || s.equalsIgnoreCase("auto"))
            return new MaxSize(SizePolicy.AUTOMATIC, 1920, 1080);
        if (s.equalsIgnoreCase("any"))
            return new MaxSize(SizePolicy.NONE, 1920, 1080);
        Matcher m = FIXED_SIZE.matcher(s);
        if (m.find())
        {
            try
            {
                return new MaxSize(SizePolicy.HINT, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
            }
            catch (NumberFormatException e)
            {
                /* Too large for an int: the Qt GUI would fall back to 640x480. */
                return new MaxSize(SizePolicy.HINT, MIN_WIDTH, MIN_HEIGHT);
            }
        }
        return new MaxSize(SizePolicy.NONE, 1920, 1080);
    }

    public static String formatMaxSize(MaxSize size)
    {
        return switch (size.policy())
        {
            case AUTOMATIC -> "";
            case NONE -> "any";
            case HINT -> size.width() + "," + size.height();
        };
    }

    /* ------------------------------------------------------------------ */
    /* Scale factor                                                       */
    /* ------------------------------------------------------------------ */

    /** The first screen's scale factor in percent; the Qt GUI uses it for screens not listed. */
    public static int scalePercent(String raw)
    {
        List<Double> f = scaleFactors(raw);
        return f.isEmpty() ? 100 : (int) Math.round(f.get(0) * 100);
    }

    /** True when the stored factors differ between screens, which one value would replace. */
    public static boolean scaleDiffersPerScreen(String raw)
    {
        return scaleFactors(raw).stream().distinct().count() > 1;
    }

    /** One factor for every screen, written like Qt's QString::number: "1", "1.5", "1.25". */
    public static String formatScale(int percent)
    {
        return BigDecimal.valueOf(percent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                         .stripTrailingZeros().toPlainString();
    }

    private static List<Double> scaleFactors(String raw)
    {
        List<Double> out = new ArrayList<>();
        if (raw == null || raw.isBlank())
            return out;
        for (String s : raw.split(","))
        {
            try
            {
                out.add(Double.parseDouble(s.strip()));
            }
            catch (NumberFormatException e)
            {
                out.add(1.0); /* As the Qt GUI does. */
            }
        }
        return out;
    }

    /* ------------------------------------------------------------------ */
    /* Font size and colour theme                                         */
    /* ------------------------------------------------------------------ */

    /** UIExtraDataManager::fontScaleFactor: 100 unless a number within the limits is stored. */
    public static int fontPercent(String raw)
    {
        try
        {
            int percent = Integer.parseInt(raw == null ? "" : raw.strip());
            return percent < MIN_FONT || percent > MAX_FONT ? 100 : percent;
        }
        catch (NumberFormatException e)
        {
            return 100;
        }
    }

    /** "Light", "Dark", or "" for the host's theme, which anything else means too. */
    public static String theme(String raw)
    {
        String s = raw == null ? "" : raw.strip();
        return Stream.of("Light", "Dark").filter(s::equalsIgnoreCase).findFirst().orElse("");
    }

    /* ------------------------------------------------------------------ */
    /* Feature flags                                                      */
    /* ------------------------------------------------------------------ */

    /** UIExtraDataManager::isFeatureAllowed: "true", "yes", "on" or "1". */
    public static boolean allowed(String raw)
    {
        return raw != null && Stream.of("true", "yes", "on", "1").anyMatch(raw.strip()::equalsIgnoreCase);
    }

    /** toFeatureAllowed: "true", or no key at all. */
    public static String allowedValue(boolean on)
    {
        return on ? "true" : "";
    }

    /** UIExtraDataManager::isFeatureRestricted: "false", "no", "off" or "0". */
    public static boolean restricted(String raw)
    {
        return raw != null && Stream.of("false", "no", "off", "0").anyMatch(raw.strip()::equalsIgnoreCase);
    }

    /**
     * Whether VM windows capture the keyboard when focused. With no value the
     * Qt GUI decides by build: off for Linux debug builds, on otherwise.
     */
    public static boolean autoCapture(String raw, boolean unsetDefault)
    {
        if (raw == null || raw.isEmpty())
            return unsetDefault;
        return !restricted(raw);
    }

    /** toFeatureState: always "true" or "false", as the Qt GUI stores auto-capture. */
    public static String stateValue(boolean on)
    {
        return on ? "true" : "false";
    }

    /* ------------------------------------------------------------------ */
    /* Languages                                                          */
    /* ------------------------------------------------------------------ */

    /** Language IDs with a VirtualBox_<id>.qm translation in nlsDir, sorted; empty if none. */
    public static List<String> languageIds(Path nlsDir)
    {
        try (Stream<Path> files = Files.list(nlsDir))
        {
            return files.map(p -> p.getFileName().toString())
                        .filter(n -> n.startsWith("VirtualBox_") && n.endsWith(".qm"))
                        .map(n -> n.substring("VirtualBox_".length(), n.length() - ".qm".length()))
                        .sorted()
                        .toList();
        }
        catch (IOException e)
        {
            return List.of();
        }
    }

    /** "Deutsch / German" for "de"; the two special IDs get their Qt meanings. */
    public static String languageName(String id)
    {
        if (id.isEmpty())
            return "Same as the host: " + Locale.getDefault().getDisplayName(Locale.ENGLISH);
        if (id.equals("C"))
            return "English (built-in)";
        if (id.equals("ca_VA"))
            return "Valencià / Valencian";
        Locale l = Locale.forLanguageTag(id.replace('_', '-'));
        String english = l.getDisplayName(Locale.ENGLISH);
        String own = l.getDisplayName(l);
        if (english.isEmpty())
            return id;
        own = own.isEmpty() ? english : own.substring(0, 1).toUpperCase(l) + own.substring(1);
        return own.equals(english) ? english : own + " / " + english;
    }

    /* ------------------------------------------------------------------ */
    /* Update period                                                      */
    /* ------------------------------------------------------------------ */

    /** The Qt label for a period, or "Every N days" for one the Qt GUI does not offer. */
    public static String periodLabel(long seconds)
    {
        String known = UPDATE_PERIODS.get(seconds);
        if (known != null)
            return known;
        long days = Math.max(1, Math.round(seconds / 86400.0));
        return days == 1 ? "Every day" : "Every " + days + " days";
    }

    private static Map<Long, String> periods()
    {
        Map<Long, String> m = new LinkedHashMap<>();
        m.put(86400L, "Every day");
        for (int d = 2; d <= 6; d++)
            m.put(d * 86400L, "Every " + d + " days");
        m.put(604800L, "Every week");
        m.put(1209600L, "Every 2 weeks");
        m.put(1814400L, "Every 3 weeks");
        m.put(2592000L, "Every month");
        return m;
    }

    /* ------------------------------------------------------------------ */
    /* Checks                                                             */
    /* ------------------------------------------------------------------ */

    /**
     * Problems that stop the preferences from being saved, in words.
     *
     * @param notAFolder  true for a path that exists but is not a folder
     * @param maxScale    the largest scale factor offered, in percent
     */
    public static List<String> problems(GlobalPreferences p, Predicate<String> notAFolder, int maxScale)
    {
        List<String> out = new ArrayList<>();
        String folder = p.defaultMachineFolder().strip();
        if (folder.isEmpty())
            out.add("Choose a default machine folder.");
        else if (!Path.of(folder).isAbsolute())
            out.add("The default machine folder must be a full path, such as /home/you/VirtualBox VMs.");
        else if (notAFolder.test(folder))
            out.add(folder + " is a file, not a folder.");

        if ("Manual".equals(p.proxyMode()))
        {
            String url = p.proxyUrl().strip();
            if (url.isEmpty())
                out.add("Enter the proxy's address, such as proxy.example.com:8080.");
            else if (proxyUri(url) == null)
                out.add("\"" + url + "\" is not a proxy address. Use host:port, such as proxy.example.com:8080.");
        }

        MaxSize size = parseMaxSize(p.maxGuestResolution());
        if (size.policy() == SizePolicy.HINT
            && (size.width() < MIN_WIDTH || size.width() > MAX_SIZE
                || size.height() < MIN_HEIGHT || size.height() > MAX_SIZE))
            out.add("The maximum guest screen size must be between " + MIN_WIDTH + "×" + MIN_HEIGHT + " and "
                    + MAX_SIZE + "×" + MAX_SIZE + ".");

        int scale = scalePercent(p.scaleFactors());
        if (scale < 100 || scale > maxScale)
            out.add("The scale factor must be between 100% and " + maxScale + "%.");
        out.addAll(Shortcuts.problems(Shortcuts.Pool.MACHINE,
                                      Shortcuts.read(Shortcuts.Pool.MACHINE, p.machineShortcuts())));
        out.addAll(Shortcuts.problems(Shortcuts.Pool.MANAGER,
                                      Shortcuts.read(Shortcuts.Pool.MANAGER, p.managerShortcuts())));
        return out;
    }

    /** A warning about a proxy address that is valid but unwise, or null. */
    public static String proxyWarning(String url)
    {
        URI u = proxyUri(url.strip());
        if (u != null && u.getUserInfo() != null && u.getUserInfo().contains(":"))
            return "This address has a password in it, which is stored in plain text. "
                   + "A proxy set for the whole system may be safer.";
        return null;
    }

    /** The proxy address as a URI with a host, adding http:// when no scheme is given; null if invalid. */
    static URI proxyUri(String url)
    {
        if (url.isEmpty() || url.chars().anyMatch(Character::isWhitespace))
            return null;
        try
        {
            URI u = new URI(url.contains("://") ? url : "http://" + url);
            if (u.getHost() == null || u.getHost().isEmpty())
                return null;
            if (u.getPort() == 0 || u.getPort() > 65535)
                return null;
            return u;
        }
        catch (URISyntaxException e)
        {
            return null;
        }
    }
}
