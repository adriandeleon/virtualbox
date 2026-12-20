package org.vboxfx.api;

import java.io.StringReader;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * The counters VmActivity needs, out of the XML that IMachineDebugger::getStats
 * returns. The /Public statistics are meant for this; the Qt GUI reads the same.
 */
record VmStatistics(long networkReceived, long networkSent, long diskRead, long diskWritten,
                    long usbRead, long usbWritten, long exits)
{
    /** All of them at once, as each query is a call into the machine's process. */
    static final String PATTERN = "/Public/NetAdapter/*/Bytes*|/Public/Storage/*/Port*/Bytes*|/Public/USB/*/Bytes*"
                                  + "|/PROF/CPU*/EM/RecordedExits";

    private static final XMLInputFactory XML = XMLInputFactory.newFactory();

    static
    {
        XML.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        XML.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
    }

    /** Adds up the counters of all adapters, ports, root hubs and processors. */
    static VmStatistics parse(String xml)
    {
        long[] sums = new long[7];
        if (xml == null || xml.isBlank())
            return new VmStatistics(0, 0, 0, 0, 0, 0, 0);
        try
        {
            XMLStreamReader in = XML.createXMLStreamReader(new StringReader(xml));
            while (in.hasNext())
                if (in.next() == XMLStreamConstants.START_ELEMENT)
                {
                    String value = switch (in.getLocalName())
                    {
                        case "Counter" -> in.getAttributeValue(null, "c");
                        case "U64" -> in.getAttributeValue(null, "val");
                        default -> null;
                    };
                    int i = index(in.getAttributeValue(null, "name"));
                    if (value != null && i >= 0)
                        sums[i] += Long.parseUnsignedLong(value);
                }
        }
        catch (XMLStreamException | NumberFormatException e)
        {
            throw new VBoxApiException("The machine's statistics could not be read.", 0, e);
        }
        return new VmStatistics(sums[0], sums[1], sums[2], sums[3], sums[4], sums[5], sums[6]);
    }

    private static int index(String name)
    {
        if (name == null)
            return -1;
        if (name.startsWith("/Public/NetAdapter/"))
            return name.endsWith("/BytesReceived") ? 0 : name.endsWith("/BytesTransmitted") ? 1 : -1;
        if (name.startsWith("/Public/Storage/"))
            return name.endsWith("/BytesRead") ? 2 : name.endsWith("/BytesWritten") ? 3 : -1;
        if (name.startsWith("/Public/USB/"))
            return name.endsWith("/BytesReceived") ? 4 : name.endsWith("/BytesTransmitted") ? 5 : -1;
        return name.startsWith("/PROF/CPU") && name.endsWith("/EM/RecordedExits") ? 6 : -1;
    }
}
