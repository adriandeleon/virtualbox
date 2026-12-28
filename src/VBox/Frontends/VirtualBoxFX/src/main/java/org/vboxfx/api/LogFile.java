package org.vboxfx.api;

/**
 * One of a machine's log files, as IMachine::queryLogFilename names them:
 * index 0 is VBox.log, then the older VBox.log.1, .2, ..., and the last is
 * VBoxHardening.log.
 */
public record LogFile(int index, String name, String path) {}
