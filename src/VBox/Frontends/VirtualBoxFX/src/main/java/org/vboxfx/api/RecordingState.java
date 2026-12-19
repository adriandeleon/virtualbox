package org.vboxfx.api;

import java.util.List;

/**
 * Whether a running machine records its screens now, and the files it
 * records (or would record) to, one for each recorded screen.
 */
public record RecordingState(boolean recording, List<String> files) {}
