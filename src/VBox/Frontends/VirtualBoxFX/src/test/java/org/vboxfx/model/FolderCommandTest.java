package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class FolderCommandTest
{
    @Test
    void opensTheFolderOrSelectsTheFile()
    {
        assertEquals(List.of("xdg-open", "/vms/My VM"), FolderCommand.forFile("Linux", "/vms/My VM/My VM.vbox"));
        assertEquals(List.of("xdg-open", "/"), FolderCommand.forFile("Linux", "/a.vbox"));
        assertEquals(List.of("open", "-R", "/vms/a/a.vbox"), FolderCommand.forFile("Mac OS X", "/vms/a/a.vbox"));
        assertEquals(List.of("explorer.exe", "/select,", "C:\\vms\\a.vbox"),
                     FolderCommand.forFile("Windows 11", "C:\\vms\\a.vbox"));
    }

    @Test
    void exitCodes()
    {
        assertTrue(FolderCommand.hasExitCode("Linux"));
        assertFalse(FolderCommand.hasExitCode("Windows 11"));
    }
}
