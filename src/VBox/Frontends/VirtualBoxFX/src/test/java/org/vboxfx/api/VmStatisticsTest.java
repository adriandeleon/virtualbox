package org.vboxfx.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VmStatisticsTest
{
    @Test
    void addsUpAllDevicesAndProcessors()
    {
        assertEquals(new VmStatistics(5, 7, 557568, 11, 13, 17, 410), VmStatistics.parse("""
                <?xml version="1.0" encoding="UTF-8" standalone="no"?>
                <Statistics>
                <U64 val="407" unit="times" name="/PROF/CPU0/EM/RecordedExits"/>
                <U64 val="3" unit="times" name="/PROF/CPU1/EM/RecordedExits"/>
                <Counter c="2" unit="bytes" name="/Public/NetAdapter/0/BytesReceived"/>
                <Counter c="3" unit="bytes" name="/Public/NetAdapter/1/BytesReceived"/>
                <Counter c="7" unit="bytes" name="/Public/NetAdapter/0/BytesTransmitted"/>
                <U32 val="0" unit="" name="/Public/NetAdapter/0/e1000"/>
                <Counter c="557056" unit="bytes" vis="used" name="/Public/Storage/AHCI0/Port0/BytesRead"/>
                <Counter c="512" unit="bytes" vis="used" name="/Public/Storage/I820780/Port0/BytesRead"/>
                <Counter c="11" unit="bytes" name="/Public/Storage/AHCI0/Port0/BytesWritten"/>
                <Counter c="99" unit="count" name="/Public/Storage/AHCI0/Port0/ReqsRead"/>
                <Counter c="13" unit="bytes" name="/Public/USB/0/BytesReceived"/>
                <Counter c="17" unit="bytes" name="/Public/USB/0/BytesTransmitted"/>
                </Statistics>
                """));
    }

    @Test
    void nothingToReadIsZeroAndNonsenseIsAnError()
    {
        assertEquals(new VmStatistics(0, 0, 0, 0, 0, 0, 0), VmStatistics.parse(""));
        assertEquals(new VmStatistics(0, 0, 0, 0, 0, 0, 0), VmStatistics.parse("<Statistics>\n</Statistics>\n"));
        assertThrows(VBoxApiException.class, () -> VmStatistics.parse("<Statistics><Counter"));
        assertThrows(VBoxApiException.class,
                     () -> VmStatistics.parse("<S><Counter c=\"x\" name=\"/Public/USB/0/BytesReceived\"/></S>"));
    }

    @Test
    void aCounterThatWentBackMeansTheMachineWasRestarted()
    {
        VmActivity a = new VmActivity(0, 0, 0, 0, 0, 0, 0, 100, 0, 0, 0, 5);
        assertTrue(new VmActivity(1, 0, 0, 0, 0, 0, 0, 50, 0, 0, 0, 9).restartedSince(a));
        assertFalse(new VmActivity(1, 0, 0, 0, 0, 0, 0, 100, 0, 0, 0, 5).restartedSince(a));
    }
}
