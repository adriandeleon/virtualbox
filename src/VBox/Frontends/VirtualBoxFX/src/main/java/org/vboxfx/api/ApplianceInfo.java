package org.vboxfx.api;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An appliance that has been read and interpreted, ready to import. token
 * names the IAppliance that VBoxClient holds until importAppliance or
 * discardAppliance. Each system's items are its IVirtualSystemDescription
 * entries in order; the UI changes value, extra and enabled and gives them
 * back. certificate is null when the appliance is not signed. nicTypes and
 * soundCards are the choices for those entries (Main's numeric value and
 * the enum name), maxPorts the ports a disk can use on each kind of
 * controller entry (by type name), groups the machine groups that exist.
 * fromVirtualBox holds the systems VirtualBox exported with its own
 * settings (OvfDescriptor), for which Main keeps the controllers' types.
 */
public record ApplianceInfo(String token, String path, List<String> warnings, List<VirtualSystem> systems,
                            Certificate certificate, List<DeviceType> nicTypes, List<DeviceType> soundCards,
                            Map<String, Long> maxPorts, List<String> groups, Set<Integer> fromVirtualBox)
{
    public ApplianceInfo
    {
        nicTypes = List.copyOf(nicTypes);
        soundCards = List.copyOf(soundCards);
        maxPorts = Map.copyOf(maxPorts);
        groups = List.copyOf(groups);
        fromVirtualBox = Set.copyOf(fromVirtualBox);
    }

    /** An unsigned appliance without choices, as before signatures and device types were shown. */
    public ApplianceInfo(String token, String path, List<String> warnings, List<VirtualSystem> systems)
    {
        this(token, path, warnings, systems, null, List.of(), List.of(), Map.of(), List.of(), Set.of());
    }

    /** A device type for an entry: Main's value ("1") and its enum name ("Am79C970A"). */
    public record DeviceType(String value, String name) {}

    /**
     * The certificate an appliance is signed with, as ICertificate gives it.
     * trusted is false when Main could not verify it against the host's
     * trusted certificates; such an appliance is imported only if the user
     * agrees.
     */
    public record Certificate(String friendlyName, boolean selfSigned, boolean trusted, boolean expired,
                              List<String> issuer, List<String> subject, String notBefore, String notAfter,
                              String serialNumber, boolean authority, String publicKeyAlgorithm,
                              String signatureAlgorithm, String version)
    {
        public Certificate
        {
            issuer = List.copyOf(issuer);
            subject = List.copyOf(subject);
        }
    }

    public record VirtualSystem(int index, List<Item> items)
    {
        /** The first value of the given type, or "" if there is none. */
        public String value(String type)
        {
            return items.stream().filter(i -> i.type().equals(type)).map(Item::value).findFirst().orElse("");
        }
    }

    /**
     * One entry. type is a VirtualSystemDescriptionType name, original the
     * value in the OVF file, value what VirtualBox will use, extra Main's
     * extra configuration (such as "type=Bridged" for a network adapter).
     */
    public record Item(String type, String original, String value, String extra, boolean enabled)
    {
        public Item with(String newValue, boolean nowEnabled)
        {
            return new Item(type, original, newValue, extra, nowEnabled);
        }

        public Item withExtra(String newExtra)
        {
            return new Item(type, original, value, newExtra, enabled);
        }
    }
}
