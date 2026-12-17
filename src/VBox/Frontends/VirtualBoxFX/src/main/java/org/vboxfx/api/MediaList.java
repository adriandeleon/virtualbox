package org.vboxfx.api;

import java.util.List;

/** All registered media, as the Media Manager shows them. */
public record MediaList(List<MediumInfo> hardDisks, List<MediumInfo> opticalDisks, List<MediumInfo> floppyDisks) {}
