package org.vboxfx.api;

import java.util.List;

/**
 * An appliance that has been read and interpreted, ready to import. token
 * names the IAppliance that VBoxClient holds until importAppliance or
 * discardAppliance. Each system's items are its IVirtualSystemDescription
 * entries in order; the UI changes value and enabled and gives them back.
 */
public record ApplianceInfo(String token, String path, List<String> warnings, List<VirtualSystem> systems)
{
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
    }
}
