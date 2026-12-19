package org.vboxfx.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * The unattended installation fields of the New VM dialog, checked as the Qt
 * wizard checks them (UIUserNamePasswordEditor, UIHostnameDomainNameEditor,
 * UIWizardNewVMUnattendedPage) plus Main's own rule for the hostname
 * (IUnattended::hostname needs a name and a domain, without a trailing dot).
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
}
