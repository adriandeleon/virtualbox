package org.vboxfx.api;

/**
 * A log file's text as read through IMachine::readLog.
 *
 * @param bytes      bytes read
 * @param totalBytes the file's size when it was read
 * @param truncated  true when only the first part was read
 */
public record LogText(LogFile file, String text, long bytes, long totalBytes, boolean truncated) {}
