package org.vboxfx.api;

/**
 * The global preferences, as the Qt manager's Preferences dialog shows them.
 * The first group lives in Main (ISystemProperties, the host's update agent);
 * the rest is global extradata in the Qt GUI's own format, kept raw here and
 * read and written by PreferencesCheck, so the Qt VM windows and manager
 * follow what is set in either manager.
 *
 * @param updateSupported      false when this build has no update agent
 * @param updateFrequency      seconds between checks
 * @param updateChannel        UpdateChannel name: Stable, All, WithBetas, WithTesting
 * @param lastUpdateCheck      ISO date of the last check, or ""
 * @param proxyMode            ProxyMode name: System, NoProxy, Manual
 * @param languageId           GUI/LanguageID: "" for the host's language, "C" for built-in English
 * @param maxGuestResolution   GUI/MaxGuestResolution
 * @param scaleFactors         GUI/ScaleFactor: one factor per screen, comma separated
 * @param activateHoveredWindow GUI/ActivateHoveredMachineWindow
 * @param disableHostScreenSaver GUI/DisableHostScreenSaver
 * @param autoCapture          GUI/Input/AutoCapture
 */
public record GlobalPreferences(String defaultMachineFolder, String vrdeAuthLibrary,
                                boolean updateSupported, boolean updateEnabled, long updateFrequency,
                                String updateChannel, String lastUpdateCheck,
                                String proxyMode, String proxyUrl,
                                String languageId,
                                String maxGuestResolution, String scaleFactors,
                                String activateHoveredWindow, String disableHostScreenSaver,
                                String autoCapture)
{
    /** The extradata keys, in the Qt GUI's names. */
    public static final String KEY_LANGUAGE = "GUI/LanguageID";
    public static final String KEY_MAX_RESOLUTION = "GUI/MaxGuestResolution";
    public static final String KEY_SCALE = "GUI/ScaleFactor";
    public static final String KEY_HOVER = "GUI/ActivateHoveredMachineWindow";
    public static final String KEY_SCREEN_SAVER = "GUI/DisableHostScreenSaver";
    public static final String KEY_AUTO_CAPTURE = "GUI/Input/AutoCapture";
}
