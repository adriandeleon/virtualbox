package org.vboxfx.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * The unattended installation fields of the New VM dialog, checked as the Qt
 * wizard checks them (UIUserNamePasswordEditor, UIHostnameDomainNameEditor,
 * UIWizardNewVMUnattendedPage) plus Main's own rule for the hostname
 * (IUnattended::hostname needs a name and a domain, without a trailing dot).
 * The further options (locale, country, time zone, full name, proxy, a
 * command to run) are checked as IUnattended checks them, and for what would
 * break the answer files: Main puts most of them in unquoted.
 * Every check returns what is wrong in words, or "" when nothing is.
 */
public final class UnattendedCheck
{
    /** Characters Windows does not allow in a local account name. */
    private static final Pattern WINDOWS_USER_BAD = Pattern.compile("[/\\\\\\[\\]:|<>+=;,?*%@]");
    /** systemd's portable user names: https://systemd.io/USER_NAMES/ */
    private static final Pattern UNIX_USER = Pattern.compile("^[a-z][a-z0-9._-]*$");
    private static final Pattern HOSTNAME = Pattern.compile("^[a-zA-Z0-9][a-zA-Z0-9-]{0,61}[a-zA-Z0-9]$");
    private static final Pattern DOMAIN = Pattern.compile(
            "^(?=.{1,253}$)[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$");
    private static final Pattern KEY = Pattern.compile("^[A-Z0-9]{25}$");
    /** IUnattended::locale: two lower-case letters, '_', two capitals. */
    private static final Pattern LOCALE = Pattern.compile("^[a-z]{2}_[A-Z]{2}$");
    private static final Pattern COUNTRY = Pattern.compile("^[A-Z]{2}$");
    /** The time zones IUnattended knows, with their Windows names ("" for none); see timezones.txt. */
    private static Map<String, String> timeZones;

    /** The Qt wizard's default domain. */
    public static final String DEFAULT_DOMAIN = "myguest.virtualbox.org";

    private UnattendedCheck()
    {
    }

    /** User name rules by guest family, as in the Qt wizard: Windows, or Linux and macOS. */
    public static String userProblem(String user, String familyId)
    {
        if (user.isEmpty())
            return "Enter a user name.";
        String family = familyId.toLowerCase(Locale.ROOT);
        if (family.contains("windows"))
        {
            if (WINDOWS_USER_BAD.matcher(user).find())
                return "The user name cannot contain any of / \\ [ ] : | < > + = ; , ? * % @.";
            if (user.equals("NONE"))
                return "The user name cannot be NONE.";
            if (user.length() > 20)
                return "The user name cannot be longer than 20 characters.";
            return "";
        }
        if (family.contains("linux") || family.contains("mac"))
        {
            if (user.length() > 32)
                return "The user name cannot be longer than 32 characters.";
            if (!UNIX_USER.matcher(user).matches())
                return "The user name must start with a lower-case letter and use only a-z, 0-9, '.', '_' and '-'.";
        }
        return "";
    }

    public static String passwordProblem(String password, String repeat)
    {
        if (password.isEmpty())
            return "Enter a password.";
        if (!password.equals(repeat))
            return "The passwords do not match.";
        return "";
    }

    public static String hostnameProblem(String hostname)
    {
        if (!HOSTNAME.matcher(hostname).matches())
            return "The host name needs at least two letters or digits; hyphens are allowed between them.";
        return "";
    }

    public static String domainProblem(String domain)
    {
        if (!DOMAIN.matcher(domain).matches())
            return "The domain is made of labels separated by dots, each 1 to 63 letters, digits or hyphens, "
                 + "not starting or ending with a hyphen.";
        return "";
    }

    /** Letters and digits only, upper case: what the Qt input mask keeps. */
    public static String normaliseKey(String key)
    {
        return key.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    /** Five groups of five, as Windows writes product keys. */
    public static String formatKey(String key)
    {
        String k = normaliseKey(key);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < k.length(); i++)
        {
            if (i > 0 && i % 5 == 0)
                sb.append('-');
            sb.append(k.charAt(i));
        }
        return sb.toString();
    }

    public static String productKeyProblem(String key, boolean required)
    {
        String k = normaliseKey(key);
        if (k.isEmpty() && !required)
            return "";
        if (k.isEmpty())
            return "This edition needs a product key.";
        if (!KEY.matcher(k).matches())
            return "A product key is 25 letters and digits, such as XXXXX-XXXXX-XXXXX-XXXXX-XXXXX.";
        return "";
    }

    public static String additionsProblem(String path, Predicate<String> readable)
    {
        if (path.isBlank())
            return "Choose the Guest Additions ISO image.";
        if (!readable.test(path))
            return "The Guest Additions ISO image does not exist or cannot be read.";
        return "";
    }

    /**
     * A host name made from the machine's name: the Qt wizard uses the name
     * as it is, which fails its own check for a name such as "Debian 13".
     */
    public static String defaultHostname(String machineName)
    {
        String h = machineName.replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (h.length() > 63)
            h = h.substring(0, 63).replaceAll("-+$", "");
        return h.length() < 2 ? "vbox-guest" : h;
    }

    /** The locale, "" for the host's. */
    public static String localeProblem(String locale)
    {
        if (!locale.isEmpty() && !LOCALE.matcher(locale).matches())
            return "The locale is two lower-case letters, '_' and two capitals, such as en_US.";
        return "";
    }

    /** The country, "" for the host's. */
    public static String countryProblem(String country)
    {
        if (!country.isEmpty() && !COUNTRY.matcher(country).matches())
            return "The country is two capitals, such as US.";
        return "";
    }

    /** The names of the time zones VirtualBox knows, in its order (by name). */
    public static List<String> timeZoneNames()
    {
        return List.copyOf(timeZones().keySet());
    }

    /** Whether VirtualBox knows the time zone, as IPRT looks it up: capitals do not matter. */
    public static boolean knownTimeZone(String zone)
    {
        return windowsZone(zone) != null;
    }

    /** The zone's Windows name; "" when it has none, null when VirtualBox does not know the zone. */
    private static String windowsZone(String zone)
    {
        for (Map.Entry<String, String> e : timeZones().entrySet())
            if (e.getKey().equalsIgnoreCase(zone))
                return e.getValue();
        return null;
    }

    /**
     * The time zone the guest gets: zone, or the host's (hostZone) when it
     * is "". Main only logs a zone it does not know and passes it on as it
     * is, which a Windows guest cannot read; for a zone without a Windows
     * name it gives a Windows guest GMT.
     */
    public static String timeZoneProblem(String zone, String hostZone, String familyId)
    {
        String z = zone.isEmpty() ? hostZone : zone;
        if (z.isEmpty())
            return "";
        String windows = windowsZone(z);
        if (windows == null)
            return zone.isEmpty() ? "" : "VirtualBox does not know the time zone " + zone + ".";
        if (windows.isEmpty() && familyId.toLowerCase(Locale.ROOT).contains("windows"))
        {
            String alias = windowsAlias(z);
            return "Windows has no time zone for " + z + "; it would get GMT. "
                 + (alias.isEmpty() ? "Choose another name for the place" : "Choose " + alias + " (the same place)")
                 + (zone.isEmpty() ? " in More options." : ".");
        }
        return "";
    }

    /**
     * Another name in VirtualBox's table for the same place that has a
     * Windows name, such as Asia/Calcutta for Asia/Kolkata: the zones'
     * whole history must match (tzdb links), not just today's offset.
     * "" when there is none or Java does not know the zone.
     */
    public static String windowsAlias(String zone)
    {
        java.time.zone.ZoneRules rules = rules(zone);
        if (rules == null)
            return "";
        for (Map.Entry<String, String> e : timeZones().entrySet())
            if (!e.getValue().isEmpty() && !e.getKey().equalsIgnoreCase(zone) && rules.equals(rules(e.getKey())))
                return e.getKey();
        return "";
    }

    private static java.time.zone.ZoneRules rules(String zone)
    {
        try
        {
            return java.time.ZoneId.of(zone).getRules();
        }
        catch (java.time.DateTimeException e)
        {
            return null;
        }
    }

    /** The full name, "" for the user name. Shell scripts and preseed files take it unquoted, on one line. */
    public static String fullNameProblem(String fullName)
    {
        if (fullName.chars().anyMatch(c -> "\"'\\$`\r\n".indexOf(c) >= 0))
            return "The full name cannot contain quotes, \\, $, ` or a line break.";
        return "";
    }

    /** The proxy, "" for none. The scripts put it between double quotes, unescaped. */
    public static String proxyProblem(String proxy)
    {
        if (proxy.chars().anyMatch(c -> "\"'\\$` \t\r\n".indexOf(c) >= 0))
            return "The proxy is an address such as http://proxy.example.com:3128, without spaces, quotes, \\, "
                 + "$ or `.";
        return "";
    }

    /** The command to run after the installation: one line, inserted as it is. */
    public static String commandProblem(String command)
    {
        if (command.indexOf('\n') >= 0 || command.indexOf('\r') >= 0)
            return "The command to run after the installation must be one line.";
        return "";
    }

    /** The further options' problems, in the order of their fields. */
    public static List<String> moreProblems(String fullName, String locale, String country, String timeZone,
                                            String hostZone, String familyId, String proxy, String command)
    {
        List<String> out = new ArrayList<>();
        for (String p : List.of(fullNameProblem(fullName), localeProblem(locale), countryProblem(country),
                                timeZoneProblem(timeZone, hostZone, familyId), proxyProblem(proxy),
                                commandProblem(command)))
            if (!p.isEmpty())
                out.add(p);
        return out;
    }

    private static synchronized Map<String, String> timeZones()
    {
        if (timeZones != null)
            return timeZones;
        Map<String, String> m = new LinkedHashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(UnattendedCheck.class.getResourceAsStream("timezones.txt")),
                StandardCharsets.UTF_8)))
        {
            for (String line = r.readLine(); line != null; line = r.readLine())
            {
                if (line.isBlank() || line.startsWith("#"))
                    continue;
                int bar = line.indexOf('|');
                m.put(line.substring(0, bar), line.substring(bar + 1));
            }
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
        timeZones = java.util.Collections.unmodifiableMap(m);
        return timeZones;
    }

    /** All problems of the form, in the order of its fields. */
    public static List<String> problems(String user, String familyId, String password, String repeat,
                                        String hostname, String domain, String productKey, boolean keyRequired,
                                        boolean installAdditions, String additionsIso, Predicate<String> readable)
    {
        List<String> out = new ArrayList<>();
        for (String p : List.of(userProblem(user, familyId), passwordProblem(password, repeat),
                                hostnameProblem(hostname), domainProblem(domain),
                                productKeyProblem(productKey, keyRequired),
                                installAdditions ? additionsProblem(additionsIso, readable) : ""))
            if (!p.isEmpty())
                out.add(p);
        return out;
    }

    /**
     * Extra kernel parameters for the installer. Main writes them as they
     * are into the ISO's isolinux and GRUB menus, where GRUB would take a
     * ";" as the end of the command, "$" and quotes for its own, and a line
     * break as the next line.
     */
    public static List<String> kernelParametersProblem(String parameters)
    {
        if (parameters.contains("\n") || parameters.contains("\r"))
            return List.of("Write the kernel parameters on one line.");
        for (String c : List.of(";", "$", "`", "\\", "\"", "'", "{", "}", "#"))
            if (parameters.contains(c))
                return List.of("The kernel parameters cannot contain \"" + c + "\": they go into the boot menus "
                               + "as they are.");
        return List.of();
    }
}
