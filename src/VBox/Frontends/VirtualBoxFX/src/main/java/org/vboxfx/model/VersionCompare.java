package org.vboxfx.model;

/**
 * IPRT's RTStrVersionCompare (Runtime/common/string/strversion.cpp), which the Qt manager uses to
 * say whether an extension pack file is newer or older than the installed one: the strings are
 * compared block by block, numbers as numbers ("7.10" after "7.9", "1.0" equal to "1.0.0"), other
 * blocks ignoring case, and RC, PRE, GAMMA, BETA and ALPHA (with an optional number, BETA2) before
 * the release they lead to. An "r" just before a number after letters starts a revision block of
 * its own ("7.2.0_BETA1r123").
 */
public final class VersionCompare
{
    private VersionCompare() {}

    /** Negative, zero or positive, as a is before, the same as or after b. */
    public static int compare(String a, String b)
    {
        Cursor c1 = new Cursor(a);
        Cursor c2 = new Cursor(b);
        while (!c1.atEnd() || !c2.atEnd())
        {
            int start1 = c1.pos;
            int start2 = c2.pos;
            Block b1 = c1.next();
            Block b2 = c2.next();
            if (b1.numeric && b2.numeric)
            {
                if (b1.value != b2.value)
                    return b1.value < b2.value ? -1 : 1;
                continue;
            }
            if (b1.numeric != b2.numeric
                && (b1.numeric ? b1.value == 0 && b2.length == 0 : b2.value == 0 && b1.length == 0))
                continue; /* 1.0 == 1.0.0.0 */
            if (b1.numeric != b2.numeric && (b1.numeric ? b1.value : b2.value) < 0)
                return b1.numeric ? -1 : 1; /* pre-release terms come before any other string */
            String s1 = a.substring(start1, start1 + b1.length);
            String s2 = b.substring(start2, start2 + b2.length);
            int n = Math.min(s1.length(), s2.length());
            int diff = s1.substring(0, n).compareToIgnoreCase(s2.substring(0, n));
            if (diff == 0 && s1.length() != s2.length())
                diff = s1.length() < s2.length() ? -1 : 1;
            if (diff != 0)
                return diff < 0 ? -1 : 1;
        }
        return 0;
    }

    private record Block(boolean numeric, long value, int length) {}

    private static final String[] TERMS = { "RC", "PRE", "GAMMA", "BETA", "ALPHA" };
    private static final int[] TERM_VALUES = { -100000, -200000, -300000, -400000, -500000 };

    private static final class Cursor
    {
        private final String s;
        private int pos;

        Cursor(String s)
        {
            this.s = s;
        }

        boolean atEnd()
        {
            return pos >= s.length();
        }

        private boolean digit(int i)
        {
            return i < s.length() && Character.isDigit(s.charAt(i)) && s.charAt(i) < 128;
        }

        private boolean punctuation(int i)
        {
            if (i >= s.length())
                return false;
            char ch = s.charAt(i);
            return ch < 128 && ch > ' ' && !Character.isLetterOrDigit(ch) && ch != 127;
        }

        Block next()
        {
            if (atEnd())
                return new Block(false, 0, 0);
            int start = pos;
            int p = pos;
            boolean numeric = digit(p);
            long value = 0;
            if (numeric)
            {
                while (digit(p))
                    p++;
                try
                {
                    value = Integer.parseInt(s.substring(start, p));
                }
                catch (NumberFormatException e)
                {
                    numeric = false; /* too big for IPRT's int32 too */
                }
            }
            else
            {
                p++;
                while (p < s.length() && !digit(p) && !punctuation(p))
                    p++;
                if (p - start > 1 && s.charAt(p - 1) == 'r' && digit(p))
                    p--;
                String block = s.substring(start, p);
                int term = 0;
                for (int i = 0; i < TERMS.length; i++)
                    if (block.equals(TERMS[i]))
                    {
                        term = TERM_VALUES[i];
                        break;
                    }
                if (term != 0)
                {
                    /* BETA2 is BETA + 1 (BETA counts as BETA1). */
                    if (digit(p))
                    {
                        int q = p;
                        while (digit(q))
                            q++;
                        try
                        {
                            int n = Integer.parseInt(s.substring(p, q));
                            if (n != 0)
                            {
                                term += n - 1;
                                p = q;
                            }
                        }
                        catch (NumberFormatException e)
                        {
                            /* IPRT leaves the number as a block of its own. */
                        }
                    }
                    numeric = true;
                    value = term;
                }
            }
            int length = p - start;
            if (punctuation(p))
                p++;
            pos = p;
            return new Block(numeric, value, length);
        }
    }
}
