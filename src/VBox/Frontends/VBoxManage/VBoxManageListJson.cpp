/* $Id$ */
/** @file
 * VBoxManage - The 'list' command, JSON output.
 */

/*
 * Copyright (C) 2026 Oracle and/or its affiliates.
 *
 * This file is part of VirtualBox base platform packages, as
 * available from https://www.virtualbox.org.
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation, in version 3 of the
 * License.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, see <https://www.gnu.org/licenses>.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */



/*********************************************************************************************************************************
*   Header Files                                                                                                                 *
*********************************************************************************************************************************/
#include <VBox/com/com.h>
#include <VBox/com/string.h>
#include <VBox/com/Guid.h>
#include <VBox/com/array.h>
#include <VBox/com/ErrorInfo.h>
#include <VBox/com/errorprint.h>

#include <VBox/com/VirtualBox.h>

#include <iprt/string.h>

#include <vector>
#include <algorithm>

#include "VBoxManage.h"
#include "VBoxManageJson.h"
#include "StringifyEnums.h"

using namespace com;


/**
 * Gets the IHost interface.
 */
static HRESULT jsonGetHost(const ComPtr<IVirtualBox> &pVirtualBox, ComPtr<IHost> &rpHost)
{
    CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(Host)(rpHost.asOutParam()), hrcCheck);
    return S_OK;
}


/**
 * Gets the ISystemProperties interface.
 */
static HRESULT jsonGetSystemProperties(const ComPtr<IVirtualBox> &pVirtualBox, ComPtr<ISystemProperties> &rpSysProps)
{
    CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(SystemProperties)(rpSysProps.asOutParam()), hrcCheck);
    return S_OK;
}


/**
 * Gets the array indexes in the order the elements should be listed.
 *
 * @returns The indexes.
 * @param   aObjects    The array to list.
 * @param   fSorted     Whether to sort by name or stick to the array order.
 * @param   pfnGetName  The attribute getter for the name.
 */
template<class ObjectType>
static std::vector<size_t> jsonGetOrder(const com::SafeIfaceArray<ObjectType> &aObjects, bool fSorted,
                                        HRESULT (*pfnGetName)(ObjectType *pObject, Bstr &rbstrName))
{
    std::vector<std::pair<Bstr, size_t> > vecNames;
    for (size_t i = 0; i < aObjects.size(); i++)
    {
        Bstr bstrName;
        if (fSorted)
            pfnGetName(aObjects[i], bstrName); /* On failure it goes first, producing it will then fail properly. */
        vecNames.push_back(std::pair<Bstr, size_t>(bstrName, i));
    }
    if (fSorted)
        std::sort(vecNames.begin(), vecNames.end());

    std::vector<size_t> vecOrder;
    for (size_t i = 0; i < vecNames.size(); i++)
        vecOrder.push_back(vecNames[i].second);
    return vecOrder;
}


/** @name jsonGetOrder() callbacks
 * @{ */
static HRESULT jsonGetMachineName(IMachine *pMachine, Bstr &rbstrName)
{
    return pMachine->COMGETTER(Name)(rbstrName.asOutParam());
}

static HRESULT jsonGetGuestOSTypeId(IGuestOSType *pType, Bstr &rbstrName)
{
    return pType->COMGETTER(Id)(rbstrName.asOutParam());
}

static HRESULT jsonGetNATNetworkName(INATNetwork *pNetwork, Bstr &rbstrName)
{
    return pNetwork->COMGETTER(NetworkName)(rbstrName.asOutParam());
}

static HRESULT jsonGetCPUProfileName(ICPUProfile *pProfile, Bstr &rbstrName)
{
    return pProfile->COMGETTER(Name)(rbstrName.asOutParam());
}
/** @} */


/**
 * list vms, list runningvms
 */
HRESULT jsonListVMs(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fRunningOnly, bool fLong, bool fSorted)
{
    com::SafeIfaceArray<IMachine> aMachines;
    CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(Machines)(ComSafeArrayAsOutParam(aMachines)), hrcCheck);
    com::SafeArray<MachineState_T> aenmStates;
    if (fRunningOnly)
    {
        CHECK_ERROR2I_RET(pVirtualBox, GetMachineStates(ComSafeArrayAsInParam(aMachines), ComSafeArrayAsOutParam(aenmStates)),
                          hrcCheck);
    }

    std::vector<size_t> const vecOrder = jsonGetOrder(aMachines, fSorted, jsonGetMachineName);
    rJson.beginArray();
    for (size_t i = 0; i < vecOrder.size(); i++)
    {
        size_t const idx = vecOrder[i];
        if (fRunningOnly)
            switch (aenmStates[idx])
            {
                case MachineState_Running:
                case MachineState_Teleporting:
                case MachineState_LiveSnapshotting:
                case MachineState_Paused:
                case MachineState_TeleportingPausedVM:
                    break;
                default:
                    continue;
            }
        HRESULT hrc = jsonVMInfo(rJson, pVirtualBox, aMachines[idx], ComPtr<ISession>(), fLong);
        if (FAILED(hrc))
            return hrc;
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list ostypes
 */
HRESULT jsonListGuestOSTypes(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fSorted,
                             PlatformArchitecture_T enmFilterByPlatformArch)
{
    com::SafeIfaceArray<IGuestOSType> aTypes;
    CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(GuestOSTypes)(ComSafeArrayAsOutParam(aTypes)), hrcCheck);

    std::vector<size_t> const vecOrder = jsonGetOrder(aTypes, fSorted, jsonGetGuestOSTypeId);
    rJson.beginArray();
    for (size_t i = 0; i < vecOrder.size(); i++)
    {
        ComPtr<IGuestOSType> pType = aTypes[vecOrder[i]];
        PlatformArchitecture_T enmArch = PlatformArchitecture_None;
        CHECK_ERROR2I_RET(pType, COMGETTER(PlatformArchitecture)(&enmArch), hrcCheck);
        if (   enmFilterByPlatformArch != PlatformArchitecture_None
            && enmFilterByPlatformArch != enmArch)
            continue;

        rJson.beginObject();
        JSON_ADD_STRING(        rJson, "id",                pType, Id);
        JSON_ADD_STRING(        rJson, "description",       pType, Description);
        JSON_ADD_STRING(        rJson, "familyId",          pType, FamilyId);
        JSON_ADD_STRING(        rJson, "familyDescription", pType, FamilyDescription);
        JSON_ADD_STRING_OR_NULL(rJson, "subtype",           pType, Subtype);
        rJson.addString("platformArchitecture", stringifyPlatformArchitecture(enmArch));
        JSON_ADD_BOOL(          rJson, "is64Bit",           pType, Is64Bit);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list ossubtypes
 */
HRESULT jsonListGuestOSSubtypes(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    com::SafeArray<BSTR> aFamilies;
    CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(GuestOSFamilies)(ComSafeArrayAsOutParam(aFamilies)), hrcCheck);

    rJson.beginArray();
    for (size_t i = 0; i < aFamilies.size(); i++)
    {
        com::SafeArray<BSTR> aSubtypes;
        CHECK_ERROR2I_RET(pVirtualBox, GetGuestOSSubtypesByFamilyId(aFamilies[i], ComSafeArrayAsOutParam(aSubtypes)), hrcCheck);

        rJson.beginObject();
        rJson.addBstr("familyId", aFamilies[i]);
        rJson.beginArray("subtypes");
        for (size_t j = 0; j < aSubtypes.size(); j++)
        {
            com::SafeArray<BSTR> aDescriptions;
            CHECK_ERROR2I_RET(pVirtualBox, GetGuestOSDescsBySubtype(aSubtypes[j], ComSafeArrayAsOutParam(aDescriptions)),
                              hrcCheck);
            rJson.beginObject();
            rJson.addBstr("subtype", aSubtypes[j]);
            jsonAddStringArray(rJson, "descriptions", aDescriptions);
            rJson.endObject();
        }
        rJson.endArray();
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list hostdvds, list hostfloppies
 */
HRESULT jsonListHostOpticalAndFloppyDrives(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, DeviceType_T enmType)
{
    ComPtr<IHost> pHost;
    HRESULT hrc = jsonGetHost(pVirtualBox, pHost);
    if (FAILED(hrc))
        return hrc;
    com::SafeIfaceArray<IMedium> aDrives;
    if (enmType == DeviceType_DVD)
    {
        CHECK_ERROR2I_RET(pHost, COMGETTER(DVDDrives)(ComSafeArrayAsOutParam(aDrives)), hrcCheck);
    }
    else
    {
        CHECK_ERROR2I_RET(pHost, COMGETTER(FloppyDrives)(ComSafeArrayAsOutParam(aDrives)), hrcCheck);
    }

    rJson.beginArray();
    for (size_t i = 0; i < aDrives.size(); i++)
    {
        ComPtr<IMedium> pDrive = aDrives[i];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "id",       pDrive, Id);
        JSON_ADD_STRING(rJson, "location", pDrive, Location);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list intnets
 */
HRESULT jsonListInternalNetworks(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    JSON_ADD_STRING_ARRAY(rJson, NULL, pVirtualBox, InternalNetworks);
    return S_OK;
}


/**
 * list bridgedifs, list hostonlyifs
 */
HRESULT jsonListNetworkInterfaces(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fBridged)
{
    ComPtr<IHost> pHost;
    HRESULT hrc = jsonGetHost(pVirtualBox, pHost);
    if (FAILED(hrc))
        return hrc;
    com::SafeIfaceArray<IHostNetworkInterface> aInterfaces;
#ifdef VBOX_WITH_NETFLT
    CHECK_ERROR2I_RET(pHost, FindHostNetworkInterfacesOfType(fBridged ? HostNetworkInterfaceType_Bridged
                                                                      : HostNetworkInterfaceType_HostOnly,
                                                             ComSafeArrayAsOutParam(aInterfaces)), hrcCheck);
#else
    RT_NOREF(fBridged);
    CHECK_ERROR2I_RET(pHost, COMGETTER(NetworkInterfaces)(ComSafeArrayAsOutParam(aInterfaces)), hrcCheck);
#endif

    rJson.beginArray();
    for (size_t i = 0; i < aInterfaces.size(); i++)
    {
        ComPtr<IHostNetworkInterface> pInterface = aInterfaces[i];
        rJson.beginObject();
        JSON_ADD_STRING(        rJson, "name",                        pInterface, Name);
        JSON_ADD_STRING(        rJson, "id",                          pInterface, Id);
#ifdef VBOX_WITH_HOSTNETIF_API
        JSON_ADD_STRING(        rJson, "networkName",                 pInterface, NetworkName);
        JSON_ADD_BOOL(          rJson, "DHCPEnabled",                 pInterface, DHCPEnabled);
        JSON_ADD_STRING_OR_NULL(rJson, "IPAddress",                   pInterface, IPAddress);
        JSON_ADD_STRING_OR_NULL(rJson, "networkMask",                 pInterface, NetworkMask);
        JSON_ADD_STRING_OR_NULL(rJson, "IPV6Address",                 pInterface, IPV6Address);
        JSON_ADD_ULONG(         rJson, "IPV6NetworkMaskPrefixLength", pInterface, IPV6NetworkMaskPrefixLength);
        JSON_ADD_STRING(        rJson, "hardwareAddress",             pInterface, HardwareAddress);
        JSON_ADD_ENUM(          rJson, "mediumType",                  pInterface, MediumType, HostNetworkInterfaceMediumType);
        JSON_ADD_BOOL(          rJson, "wireless",                    pInterface, Wireless);
        JSON_ADD_ENUM(          rJson, "status",                      pInterface, Status,     HostNetworkInterfaceStatus);
#endif
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


#ifdef VBOX_WITH_VMNET
/**
 * list hostonlynets
 */
HRESULT jsonListHostOnlyNetworks(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    com::SafeIfaceArray<IHostOnlyNetwork> aNetworks;
    CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(HostOnlyNetworks)(ComSafeArrayAsOutParam(aNetworks)), hrcCheck);

    rJson.beginArray();
    for (size_t i = 0; i < aNetworks.size(); i++)
    {
        ComPtr<IHostOnlyNetwork> pNetwork = aNetworks[i];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "networkName", pNetwork, NetworkName);
        JSON_ADD_STRING(rJson, "id",          pNetwork, Id);
        JSON_ADD_BOOL(  rJson, "enabled",     pNetwork, Enabled);
        JSON_ADD_STRING(rJson, "networkMask", pNetwork, NetworkMask);
        JSON_ADD_STRING(rJson, "lowerIP",     pNetwork, LowerIP);
        JSON_ADD_STRING(rJson, "upperIP",     pNetwork, UpperIP);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}
#endif /* VBOX_WITH_VMNET */


#ifdef VBOX_WITH_CLOUD_NET
/**
 * list cloudnets
 */
HRESULT jsonListCloudNetworks(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    com::SafeIfaceArray<ICloudNetwork> aNetworks;
    CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(CloudNetworks)(ComSafeArrayAsOutParam(aNetworks)), hrcCheck);

    rJson.beginArray();
    for (size_t i = 0; i < aNetworks.size(); i++)
    {
        ComPtr<ICloudNetwork> pNetwork = aNetworks[i];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "networkName", pNetwork, NetworkName);
        JSON_ADD_BOOL(  rJson, "enabled",     pNetwork, Enabled);
        JSON_ADD_STRING(rJson, "provider",    pNetwork, Provider);
        JSON_ADD_STRING(rJson, "profile",     pNetwork, Profile);
        JSON_ADD_STRING(rJson, "networkId",   pNetwork, NetworkId);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}
#endif /* VBOX_WITH_CLOUD_NET */


/**
 * list hostinfo
 */
HRESULT jsonListHostInfo(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<IHost> pHost;
    HRESULT hrc = jsonGetHost(pVirtualBox, pHost);
    if (FAILED(hrc))
        return hrc;

    rJson.beginObject();
    JSON_ADD_TIME(  rJson, "UTCTime",                  pHost, UTCTime);
    JSON_ADD_ENUM(  rJson, "architecture",             pHost, Architecture, PlatformArchitecture);
    JSON_ADD_STRING(rJson, "operatingSystem",          pHost, OperatingSystem);
    JSON_ADD_STRING(rJson, "OSVersion",                pHost, OSVersion);
    JSON_ADD_ULONG( rJson, "memorySize",               pHost, MemorySize);
    JSON_ADD_ULONG( rJson, "memoryAvailable",          pHost, MemoryAvailable);
    JSON_ADD_ULONG( rJson, "processorOnlineCount",     pHost, ProcessorOnlineCount);
    JSON_ADD_ULONG( rJson, "processorCount",           pHost, ProcessorCount);
    JSON_ADD_ULONG( rJson, "processorOnlineCoreCount", pHost, ProcessorOnlineCoreCount);
    JSON_ADD_ULONG( rJson, "processorCoreCount",       pHost, ProcessorCoreCount);

    static ProcessorFeature_T const s_aenmFeatures[] =
    {
        ProcessorFeature_HWVirtEx,          ProcessorFeature_PAE,          ProcessorFeature_LongMode,
        ProcessorFeature_NestedPaging,      ProcessorFeature_UnrestrictedGuest,
        ProcessorFeature_NestedHWVirt,      ProcessorFeature_VirtVmsaveVmload,
    };
    rJson.beginObject("processorFeatures");
    for (size_t i = 0; i < RT_ELEMENTS(s_aenmFeatures); i++)
    {
        BOOL fSupported = FALSE;
        CHECK_ERROR2I_RET(pHost, GetProcessorFeature(s_aenmFeatures[i], &fSupported), hrcCheck);
        rJson.addBool(stringifyProcessorFeature(s_aenmFeatures[i]), fSupported != FALSE);
    }
    rJson.endObject();

    ULONG cProcessors = 0;
    CHECK_ERROR2I_RET(pHost, COMGETTER(ProcessorCount)(&cProcessors), hrcCheck);
    rJson.beginArray("processors");
    for (ULONG i = 0; i < cProcessors; i++)
    {
        ULONG uMHz = 0;
        CHECK_ERROR2I_RET(pHost, GetProcessorSpeed(i, &uMHz), hrcCheck);
        Bstr bstrDescription;
        CHECK_ERROR2I_RET(pHost, GetProcessorDescription(i, bstrDescription.asOutParam()), hrcCheck);
        rJson.beginObject();
        if (uMHz)
            rJson.addUnsigned("speed", uMHz);
        else
            rJson.addNull("speed");
        rJson.addBstr("description", bstrDescription.raw());
        rJson.endObject();
    }
    rJson.endArray();
    rJson.endObject();
    return S_OK;
}


/**
 * list hostcpuids
 */
HRESULT jsonListHostCpuIDs(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<IHost> pHost;
    HRESULT hrc = jsonGetHost(pVirtualBox, pHost);
    if (FAILED(hrc))
        return hrc;
    PlatformArchitecture_T enmArch = PlatformArchitecture_None;
    CHECK_ERROR2I_RET(pHost, COMGETTER(Architecture)(&enmArch), hrcCheck);

    rJson.beginArray();
    if (enmArch == PlatformArchitecture_x86) /* CPUID is x86 only. */
    {
        ComPtr<IHostX86> pHostX86;
        CHECK_ERROR2I_RET(pHost, COMGETTER(X86)(pHostX86.asOutParam()), hrcCheck);

        ULONG const uCpu = 0; /* ASSUMES that CPU#0 is online. */
        static uint32_t const s_auRanges[] = { UINT32_C(0x00000000), UINT32_C(0x80000000), UINT32_C(0xc0000000) };
        for (size_t i = 0; i < RT_ELEMENTS(s_auRanges); i++)
        {
            ULONG uLastLeaf, uEax, uEbx, uEcx, uEdx;
            CHECK_ERROR2I_RET(pHostX86, GetProcessorCPUIDLeaf(uCpu, s_auRanges[i], 0, &uLastLeaf, &uEbx, &uEcx, &uEdx), hrcCheck);
            if (uLastLeaf < s_auRanges[i] || uLastLeaf > s_auRanges[i] + 0x7f)
                continue;
            for (ULONG uLeaf = s_auRanges[i]; uLeaf <= uLastLeaf; uLeaf++)
            {
                CHECK_ERROR2I_RET(pHostX86, GetProcessorCPUIDLeaf(uCpu, uLeaf, 0, &uEax, &uEbx, &uEcx, &uEdx), hrcCheck);
                rJson.beginObject();
                rJson.addUnsigned("leaf", uLeaf);
                rJson.addUnsigned("eax", uEax);
                rJson.addUnsigned("ebx", uEbx);
                rJson.addUnsigned("ecx", uEcx);
                rJson.addUnsigned("edx", uEdx);
                rJson.endObject();
            }
        }
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list hddbackends
 */
HRESULT jsonListHddBackends(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<ISystemProperties> pSysProps;
    HRESULT hrc = jsonGetSystemProperties(pVirtualBox, pSysProps);
    if (FAILED(hrc))
        return hrc;
    com::SafeIfaceArray<IMediumFormat> aFormats;
    CHECK_ERROR2I_RET(pSysProps, COMGETTER(MediumFormats)(ComSafeArrayAsOutParam(aFormats)), hrcCheck);

    rJson.beginArray();
    for (size_t i = 0; i < aFormats.size(); i++)
    {
        ComPtr<IMediumFormat> pFormat = aFormats[i];
        rJson.beginObject();
        JSON_ADD_STRING(    rJson, "id",           pFormat, Id);
        JSON_ADD_STRING(    rJson, "name",         pFormat, Name);
        JSON_ADD_ENUM_ARRAY(rJson, "capabilities", pFormat, Capabilities, MediumFormatCapabilities);

        com::SafeArray<BSTR>         aExtensions;
        com::SafeArray<DeviceType_T> aenmTypes;
        CHECK_ERROR2I_RET(pFormat, DescribeFileExtensions(ComSafeArrayAsOutParam(aExtensions), ComSafeArrayAsOutParam(aenmTypes)),
                          hrcCheck);
        AssertReturn(aExtensions.size() == aenmTypes.size(), E_UNEXPECTED);
        rJson.beginArray("fileExtensions");
        for (size_t j = 0; j < aExtensions.size(); j++)
        {
            rJson.beginObject();
            rJson.addBstr("extension", aExtensions[j]);
            rJson.addString("type", stringifyDeviceType(aenmTypes[j]));
            rJson.endObject();
        }
        rJson.endArray();

        com::SafeArray<BSTR>       aNames;
        com::SafeArray<BSTR>       aDescriptions;
        com::SafeArray<DataType_T> aenmDataTypes;
        com::SafeArray<ULONG>      afFlags;
        com::SafeArray<BSTR>       aDefaults;
        CHECK_ERROR2I_RET(pFormat, DescribeProperties(ComSafeArrayAsOutParam(aNames), ComSafeArrayAsOutParam(aDescriptions),
                                                      ComSafeArrayAsOutParam(aenmDataTypes), ComSafeArrayAsOutParam(afFlags),
                                                      ComSafeArrayAsOutParam(aDefaults)), hrcCheck);
        AssertReturn(   aNames.size() == aDescriptions.size()
                     && aNames.size() == aenmDataTypes.size()
                     && aNames.size() == afFlags.size()
                     && aNames.size() == aDefaults.size(), E_UNEXPECTED);
        rJson.beginArray("properties");
        for (size_t j = 0; j < aNames.size(); j++)
        {
            rJson.beginObject();
            rJson.addBstr("name", aNames[j]);
            rJson.addBstr("description", aDescriptions[j]);
            rJson.addString("type", stringifyDataType(aenmDataTypes[j]));
            rJson.addUnsigned("flags", afFlags[j]);
            rJson.addBstr("default", aDefaults[j]);
            rJson.endObject();
        }
        rJson.endArray();
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * Adds media and (recursively) their children to the current array.
 */
static HRESULT jsonAddMedia(JsonWriter &rJson, const com::SafeIfaceArray<IMedium> &aMedia, CBSTR pwszParentId)
{
    for (size_t i = 0; i < aMedia.size(); i++)
    {
        ComPtr<IMedium> pMedium = aMedia[i];
        Bstr bstrId;
        CHECK_ERROR2I_RET(pMedium, COMGETTER(Id)(bstrId.asOutParam()), hrcCheck);
        MediumState_T enmState = MediumState_NotCreated;
        CHECK_ERROR2I_RET(pMedium, RefreshState(&enmState), hrcCheck);
        com::SafeIfaceArray<IMedium> aChildren;
        CHECK_ERROR2I_RET(pMedium, COMGETTER(Children)(ComSafeArrayAsOutParam(aChildren)), hrcCheck);

        rJson.beginObject();
        rJson.addBstr("id", bstrId.raw());
        rJson.addBstrOrNull("parent", pwszParentId);
        rJson.beginArray("children");
        for (size_t j = 0; j < aChildren.size(); j++)
        {
            ComPtr<IMedium> pChild = aChildren[j];
            JSON_ADD_STRING(rJson, NULL, pChild, Id);
        }
        rJson.endArray();
        rJson.addString("state", stringifyMediumState(enmState));
        JSON_ADD_STRING_OR_NULL(rJson, "lastAccessError", pMedium, LastAccessError);
        JSON_ADD_STRING(    rJson, "location",    pMedium, Location);
        JSON_ADD_STRING(    rJson, "description", pMedium, Description);
        JSON_ADD_ENUM(      rJson, "deviceType",  pMedium, DeviceType, DeviceType);
        JSON_ADD_ENUM(      rJson, "type",        pMedium, Type, MediumType);
        JSON_ADD_STRING(    rJson, "format",      pMedium, Format);
        JSON_ADD_ENUM_ARRAY(rJson, "variant",     pMedium, Variant, MediumVariant);
        JSON_ADD_LONG64(    rJson, "logicalSize", pMedium, LogicalSize);
        JSON_ADD_LONG64(    rJson, "size",        pMedium, Size);
        JSON_ADD_BOOL(      rJson, "autoReset",   pMedium, AutoReset);

        /* This fails if the medium isn't encrypted, so no error reporting. */
        Bstr bstrCipher;
        Bstr bstrPasswordId;
        HRESULT hrc = pMedium->GetEncryptionSettings(bstrCipher.asOutParam(), bstrPasswordId.asOutParam());
        if (SUCCEEDED(hrc))
        {
            rJson.beginObject("encryption");
            rJson.addBstr("cipher", bstrCipher.raw());
            rJson.addBstr("passwordId", bstrPasswordId.raw());
            rJson.endObject();
        }
        else
            rJson.addNull("encryption");

        com::SafeArray<BSTR> aNames;
        com::SafeArray<BSTR> aValues;
        CHECK_ERROR2I_RET(pMedium, GetProperties(Bstr().raw(), ComSafeArrayAsOutParam(aNames), ComSafeArrayAsOutParam(aValues)),
                          hrcCheck);
        jsonAddStringMap(rJson, "properties", aNames, aValues);

        com::SafeArray<BSTR> aMachineIds;
        CHECK_ERROR2I_RET(pMedium, COMGETTER(MachineIds)(ComSafeArrayAsOutParam(aMachineIds)), hrcCheck);
        rJson.beginArray("machines");
        for (size_t j = 0; j < aMachineIds.size(); j++)
        {
            com::SafeArray<BSTR> aSnapshotIds;
            CHECK_ERROR2I_RET(pMedium, GetSnapshotIds(aMachineIds[j], ComSafeArrayAsOutParam(aSnapshotIds)), hrcCheck);

            /* If attached to the current state, the machine ID is returned as the first element. */
            size_t const iFirst = aSnapshotIds.size() > 0 && Guid(aSnapshotIds[0]) == Guid(aMachineIds[j]) ? 1 : 0;
            rJson.beginObject();
            rJson.addBstr("id", aMachineIds[j]);
            rJson.addBool("inCurrentState", iFirst == 1);
            rJson.beginArray("snapshotIds");
            for (size_t k = iFirst; k < aSnapshotIds.size(); k++)
                rJson.addBstr(NULL, aSnapshotIds[k]);
            rJson.endArray();
            rJson.endObject();
        }
        rJson.endArray();
        rJson.endObject();

        hrc = jsonAddMedia(rJson, aChildren, bstrId.raw());
        if (FAILED(hrc))
            return hrc;
    }
    return S_OK;
}


/**
 * list hdds, list dvds, list floppies
 */
HRESULT jsonListMedia(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, DeviceType_T enmType)
{
    com::SafeIfaceArray<IMedium> aMedia;
    if (enmType == DeviceType_HardDisk)
    {
        CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(HardDisks)(ComSafeArrayAsOutParam(aMedia)), hrcCheck);
    }
    else if (enmType == DeviceType_DVD)
    {
        CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(DVDImages)(ComSafeArrayAsOutParam(aMedia)), hrcCheck);
    }
    else
    {
        CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(FloppyImages)(ComSafeArrayAsOutParam(aMedia)), hrcCheck);
    }

    rJson.beginArray();
    HRESULT hrc = jsonAddMedia(rJson, aMedia, NULL);
    rJson.endArray();
    return hrc;
}


/**
 * list usbhost
 */
HRESULT jsonListUsbHost(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<IHost> pHost;
    HRESULT hrc = jsonGetHost(pVirtualBox, pHost);
    if (FAILED(hrc))
        return hrc;
    com::SafeIfaceArray<IHostUSBDevice> aDevices;
    CHECK_ERROR2I_RET(pHost, COMGETTER(USBDevices)(ComSafeArrayAsOutParam(aDevices)), hrcCheck);

    rJson.beginArray();
    for (size_t i = 0; i < aDevices.size(); i++)
    {
        ComPtr<IHostUSBDevice> pDevice = aDevices[i];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "id",        pDevice, Id);
        JSON_ADD_USHORT(rJson, "vendorId",  pDevice, VendorId);
        JSON_ADD_USHORT(rJson, "productId", pDevice, ProductId);
        JSON_ADD_USHORT(rJson, "revision",  pDevice, Revision);

        /* The device info falls back on the USB ID database if the device doesn't supply the strings. */
        com::SafeArray<BSTR> aInfo;
        CHECK_ERROR2I_RET(pDevice, COMGETTER(DeviceInfo)(ComSafeArrayAsOutParam(aInfo)), hrcCheck);
        rJson.addBstrOrNull("manufacturer", aInfo.size() >= 1 ? aInfo[0] : NULL);
        rJson.addBstrOrNull("product",      aInfo.size() >= 2 ? aInfo[1] : NULL);

        JSON_ADD_STRING_OR_NULL(rJson, "serialNumber", pDevice, SerialNumber);
        JSON_ADD_STRING_OR_NULL(rJson, "address",      pDevice, Address);
        JSON_ADD_USHORT(rJson, "port",      pDevice, Port);
        JSON_ADD_STRING_OR_NULL(rJson, "portPath",     pDevice, PortPath);
        JSON_ADD_USHORT(rJson, "version",   pDevice, Version);
        JSON_ADD_ENUM(  rJson, "speed",     pDevice, Speed, USBConnectionSpeed);
        JSON_ADD_ENUM(  rJson, "state",     pDevice, State, USBDeviceState);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list usbfilters
 */
HRESULT jsonListUsbFilters(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<IHost> pHost;
    HRESULT hrc = jsonGetHost(pVirtualBox, pHost);
    if (FAILED(hrc))
        return hrc;
    com::SafeIfaceArray<IHostUSBDeviceFilter> aFilters;
    CHECK_ERROR2I_RET(pHost, COMGETTER(USBDeviceFilters)(ComSafeArrayAsOutParam(aFilters)), hrcCheck);

    rJson.beginArray();
    for (size_t i = 0; i < aFilters.size(); i++)
    {
        ComPtr<IHostUSBDeviceFilter> pFilter = aFilters[i];
        rJson.beginObject();
        hrc = jsonAddUsbFilterMembers(rJson, pFilter);
        if (FAILED(hrc))
            return hrc;
        JSON_ADD_ENUM(rJson, "action", pFilter, Action, USBDeviceFilterAction);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * Adds an object with platform properties.
 */
static HRESULT jsonAddPlatformProperties(JsonWriter &rJson, const char *pszKey, const ComPtr<IPlatformProperties> &pProps)
{
    static StorageBus_T const s_aenmBuses[] =
    {
        StorageBus_IDE, StorageBus_SATA, StorageBus_SCSI,       StorageBus_Floppy,
        StorageBus_SAS, StorageBus_PCIe, StorageBus_VirtioSCSI,
    };

    rJson.beginObject(pszKey);
    JSON_ADD_BOOL( rJson, "rawModeSupported",  pProps, RawModeSupported);
    JSON_ADD_BOOL( rJson, "exclusiveHwVirt",   pProps, ExclusiveHwVirt);
    JSON_ADD_ULONG(rJson, "serialPortCount",   pProps, SerialPortCount);
    JSON_ADD_ULONG(rJson, "parallelPortCount", pProps, ParallelPortCount);
    JSON_ADD_ULONG(rJson, "maxBootPosition",   pProps, MaxBootPosition);

    rJson.beginObject("storageBuses");
    for (size_t i = 0; i < RT_ELEMENTS(s_aenmBuses); i++)
    {
        ULONG cPorts = 0;
        CHECK_ERROR2I_RET(pProps, GetMaxPortCountForStorageBus(s_aenmBuses[i], &cPorts), hrcCheck);
        ULONG cDevices = 0;
        CHECK_ERROR2I_RET(pProps, GetMaxDevicesPerPortForStorageBus(s_aenmBuses[i], &cDevices), hrcCheck);
        rJson.beginObject(stringifyStorageBus(s_aenmBuses[i]));
        rJson.addUnsigned("maxPortCount", cPorts);
        rJson.addUnsigned("maxDevicesPerPort", cDevices);
        rJson.endObject();
    }
    rJson.endObject();

    com::SafeArray<ChipsetType_T> aenmChipsets;
    CHECK_ERROR2I_RET(pProps, COMGETTER(SupportedChipsetTypes)(ComSafeArrayAsOutParam(aenmChipsets)), hrcCheck);
    rJson.beginObject("chipsets");
    for (size_t i = 0; i < aenmChipsets.size(); i++)
    {
        ULONG cAdapters = 0;
        CHECK_ERROR2I_RET(pProps, GetMaxNetworkAdapters(aenmChipsets[i], &cAdapters), hrcCheck);
        rJson.beginObject(stringifyChipsetType(aenmChipsets[i]));
        rJson.addUnsigned("maxNetworkAdapters", cAdapters);
        rJson.beginObject("maxInstancesOfStorageBus");
        for (size_t j = 0; j < RT_ELEMENTS(s_aenmBuses); j++)
        {
            ULONG cInstances = 0;
            CHECK_ERROR2I_RET(pProps, GetMaxInstancesOfStorageBus(aenmChipsets[i], s_aenmBuses[j], &cInstances), hrcCheck);
            rJson.addUnsigned(stringifyStorageBus(s_aenmBuses[j]), cInstances);
        }
        rJson.endObject();
        rJson.endObject();
    }
    rJson.endObject();
    rJson.endObject();
    return S_OK;
}


/**
 * list systemproperties
 */
HRESULT jsonListSystemProperties(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<ISystemProperties> pSysProps;
    HRESULT hrc = jsonGetSystemProperties(pVirtualBox, pSysProps);
    if (FAILED(hrc))
        return hrc;

    rJson.beginObject();
    JSON_ADD_STRING(rJson, "APIVersion",            pVirtualBox, APIVersion);
    JSON_ADD_ULONG( rJson, "minGuestRAM",           pSysProps, MinGuestRAM);
    JSON_ADD_ULONG( rJson, "maxGuestRAM",           pSysProps, MaxGuestRAM);
    JSON_ADD_ULONG( rJson, "minGuestVRAM",          pSysProps, MinGuestVRAM);
    JSON_ADD_ULONG( rJson, "maxGuestVRAM",          pSysProps, MaxGuestVRAM);
    JSON_ADD_ULONG( rJson, "maxGuestMonitors",      pSysProps, MaxGuestMonitors);
    JSON_ADD_ULONG( rJson, "minGuestCPUCount",      pSysProps, MinGuestCPUCount);
    JSON_ADD_ULONG( rJson, "maxGuestCPUCount",      pSysProps, MaxGuestCPUCount);
    JSON_ADD_LONG64(rJson, "infoVDSize",            pSysProps, InfoVDSize);
    JSON_ADD_STRING(rJson, "defaultMachineFolder",  pSysProps, DefaultMachineFolder);
    JSON_ADD_STRING(rJson, "defaultHardDiskFormat", pSysProps, DefaultHardDiskFormat);
    JSON_ADD_STRING(rJson, "VRDEAuthLibrary",       pSysProps, VRDEAuthLibrary);
    JSON_ADD_STRING(rJson, "webServiceAuthLibrary", pSysProps, WebServiceAuthLibrary);
    JSON_ADD_STRING_OR_NULL(rJson, "defaultVRDEExtPack",    pSysProps, DefaultVRDEExtPack);
    JSON_ADD_STRING_OR_NULL(rJson, "defaultCryptoExtPack",  pSysProps, DefaultCryptoExtPack);
    JSON_ADD_ULONG( rJson, "logHistoryCount",       pSysProps, LogHistoryCount);
    JSON_ADD_STRING_OR_NULL(rJson, "defaultFrontend",       pSysProps, DefaultFrontend);
    JSON_ADD_ENUM(  rJson, "defaultAudioDriver",    pSysProps, DefaultAudioDriver, AudioDriverType);
    JSON_ADD_STRING_OR_NULL(rJson, "autostartDatabasePath", pSysProps, AutostartDatabasePath);
    JSON_ADD_STRING_OR_NULL(rJson, "defaultAdditionsISO",   pSysProps, DefaultAdditionsISO);
    JSON_ADD_STRING_OR_NULL(rJson, "loggingLevel",          pSysProps, LoggingLevel);
    JSON_ADD_ENUM(  rJson, "proxyMode",             pSysProps, ProxyMode, ProxyMode);
    JSON_ADD_STRING_OR_NULL(rJson, "proxyURL",              pSysProps, ProxyURL);
#ifdef VBOX_WITH_MAIN_NLS
    JSON_ADD_STRING(rJson, "languageId",            pSysProps, LanguageId);
#endif

    ComPtr<IPlatformProperties> pPlatformProps;
    CHECK_ERROR2I_RET(pSysProps, COMGETTER(Platform)(pPlatformProps.asOutParam()), hrcCheck);
    hrc = jsonAddPlatformProperties(rJson, "platform", pPlatformProps);
    if (FAILED(hrc))
        return hrc;

    com::SafeArray<PlatformArchitecture_T> aenmArchs;
    CHECK_ERROR2I_RET(pSysProps, COMGETTER(SupportedPlatformArchitectures)(ComSafeArrayAsOutParam(aenmArchs)), hrcCheck);
    rJson.beginObject("supportedPlatformArchitectures");
    for (size_t i = 0; i < aenmArchs.size(); i++)
    {
        pPlatformProps.setNull();
        CHECK_ERROR2I_RET(pVirtualBox, GetPlatformProperties(aenmArchs[i], pPlatformProps.asOutParam()), hrcCheck);
        hrc = jsonAddPlatformProperties(rJson, stringifyPlatformArchitecture(aenmArchs[i]), pPlatformProps);
        if (FAILED(hrc))
            return hrc;
    }
    rJson.endObject();
    rJson.endObject();
    return S_OK;
}


#ifdef VBOX_WITH_UPDATE_AGENT
/**
 * list updates
 */
HRESULT jsonListUpdateAgents(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<IHost> pHost;
    HRESULT hrc = jsonGetHost(pVirtualBox, pHost);
    if (FAILED(hrc))
        return hrc;
    ComPtr<IUpdateAgent> pAgent;
    CHECK_ERROR2I_RET(pHost, COMGETTER(UpdateHost)(pAgent.asOutParam()), hrcCheck);

    /** @todo Add other update agents here. */
    rJson.beginArray();
    rJson.beginObject();
    JSON_ADD_STRING(rJson, "name",           pAgent, Name);
    JSON_ADD_BOOL(  rJson, "enabled",        pAgent, Enabled);
    JSON_ADD_ULONG( rJson, "checkCount",     pAgent, CheckCount);
    JSON_ADD_ULONG( rJson, "checkFrequency", pAgent, CheckFrequency);
    JSON_ADD_ENUM(  rJson, "channel",        pAgent, Channel, UpdateChannel);
    JSON_ADD_STRING(rJson, "repositoryURL",  pAgent, RepositoryURL);
    JSON_ADD_STRING_OR_NULL(rJson, "lastCheckDate", pAgent, LastCheckDate);
    rJson.endObject();
    rJson.endArray();
    return S_OK;
}
#endif /* VBOX_WITH_UPDATE_AGENT */


/**
 * Adds an array of DHCP option numbers and names.
 */
static void jsonAddDhcpOptions(JsonWriter &rJson, const char *pszKey, const com::SafeArray<DHCPOption_T> &aenmOptions)
{
    rJson.beginArray(pszKey);
    for (size_t i = 0; i < aenmOptions.size(); i++)
    {
        rJson.beginObject();
        rJson.addUnsigned("option", (uint32_t)aenmOptions[i]);
        rJson.addString("name", stringifyDHCPOption(aenmOptions[i]));
        rJson.endObject();
    }
    rJson.endArray();
}


/**
 * Adds the members common to all the DHCP configuration scopes.
 */
static HRESULT jsonAddDhcpConfigMembers(JsonWriter &rJson, const ComPtr<IDHCPConfig> &pConfig)
{
    JSON_ADD_ULONG(rJson, "minLeaseTime",     pConfig, MinLeaseTime);
    JSON_ADD_ULONG(rJson, "defaultLeaseTime", pConfig, DefaultLeaseTime);
    JSON_ADD_ULONG(rJson, "maxLeaseTime",     pConfig, MaxLeaseTime);

    com::SafeArray<DHCPOption_T> aenmOptions;
    CHECK_ERROR2I_RET(pConfig, COMGETTER(ForcedOptions)(ComSafeArrayAsOutParam(aenmOptions)), hrcCheck);
    jsonAddDhcpOptions(rJson, "forcedOptions", aenmOptions);
    aenmOptions.setNull();
    CHECK_ERROR2I_RET(pConfig, COMGETTER(SuppressedOptions)(ComSafeArrayAsOutParam(aenmOptions)), hrcCheck);
    jsonAddDhcpOptions(rJson, "suppressedOptions", aenmOptions);

    aenmOptions.setNull();
    com::SafeArray<DHCPOptionEncoding_T> aenmEncodings;
    com::SafeArray<BSTR>                 aValues;
    CHECK_ERROR2I_RET(pConfig, GetAllOptions(ComSafeArrayAsOutParam(aenmOptions), ComSafeArrayAsOutParam(aenmEncodings),
                                             ComSafeArrayAsOutParam(aValues)), hrcCheck);
    AssertReturn(aenmOptions.size() == aenmEncodings.size() && aenmOptions.size() == aValues.size(), E_UNEXPECTED);
    rJson.beginArray("options");
    for (size_t i = 0; i < aenmOptions.size(); i++)
    {
        rJson.beginObject();
        rJson.addUnsigned("option", (uint32_t)aenmOptions[i]);
        rJson.addString("name", stringifyDHCPOption(aenmOptions[i]));
        rJson.addString("encoding", stringifyDHCPOptionEncoding(aenmEncodings[i]));
        rJson.addBstr("value", aValues[i]);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list dhcpservers
 */
HRESULT jsonListDhcpServers(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    com::SafeIfaceArray<IDHCPServer> aServers;
    CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(DHCPServers)(ComSafeArrayAsOutParam(aServers)), hrcCheck);

    rJson.beginArray();
    for (size_t i = 0; i < aServers.size(); i++)
    {
        ComPtr<IDHCPServer> pServer = aServers[i];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "networkName", pServer, NetworkName);
        JSON_ADD_BOOL(  rJson, "enabled",     pServer, Enabled);
        JSON_ADD_STRING(rJson, "IPAddress",   pServer, IPAddress);
        JSON_ADD_STRING(rJson, "networkMask", pServer, NetworkMask);
        JSON_ADD_STRING(rJson, "lowerIP",     pServer, LowerIP);
        JSON_ADD_STRING(rJson, "upperIP",     pServer, UpperIP);

        ComPtr<IDHCPGlobalConfig> pGlobal;
        CHECK_ERROR2I_RET(pServer, COMGETTER(GlobalConfig)(pGlobal.asOutParam()), hrcCheck);
        rJson.beginObject("globalConfig");
        HRESULT hrc = jsonAddDhcpConfigMembers(rJson, pGlobal);
        if (FAILED(hrc))
            return hrc;
        rJson.endObject();

        com::SafeIfaceArray<IDHCPGroupConfig> aGroups;
        CHECK_ERROR2I_RET(pServer, COMGETTER(GroupConfigs)(ComSafeArrayAsOutParam(aGroups)), hrcCheck);
        rJson.beginArray("groupConfigs");
        for (size_t j = 0; j < aGroups.size(); j++)
        {
            ComPtr<IDHCPGroupConfig> pGroup = aGroups[j];
            rJson.beginObject();
            JSON_ADD_STRING(rJson, "name", pGroup, Name);
            com::SafeIfaceArray<IDHCPGroupCondition> aConditions;
            CHECK_ERROR2I_RET(pGroup, COMGETTER(Conditions)(ComSafeArrayAsOutParam(aConditions)), hrcCheck);
            rJson.beginArray("conditions");
            for (size_t k = 0; k < aConditions.size(); k++)
            {
                ComPtr<IDHCPGroupCondition> pCondition = aConditions[k];
                rJson.beginObject();
                JSON_ADD_BOOL(  rJson, "inclusive", pCondition, Inclusive);
                JSON_ADD_ENUM(  rJson, "type",      pCondition, Type, DHCPGroupConditionType);
                JSON_ADD_STRING(rJson, "value",     pCondition, Value);
                rJson.endObject();
            }
            rJson.endArray();
            hrc = jsonAddDhcpConfigMembers(rJson, pGroup);
            if (FAILED(hrc))
                return hrc;
            rJson.endObject();
        }
        rJson.endArray();

        com::SafeIfaceArray<IDHCPIndividualConfig> aHosts;
        CHECK_ERROR2I_RET(pServer, COMGETTER(IndividualConfigs)(ComSafeArrayAsOutParam(aHosts)), hrcCheck);
        rJson.beginArray("individualConfigs");
        for (size_t j = 0; j < aHosts.size(); j++)
        {
            ComPtr<IDHCPIndividualConfig> pHost = aHosts[j];
            DHCPConfigScope_T enmScope = DHCPConfigScope_MAC;
            CHECK_ERROR2I_RET(pHost, COMGETTER(Scope)(&enmScope), hrcCheck);

            rJson.beginObject();
            rJson.addString("scope", stringifyDHCPConfigScope(enmScope));
            Bstr bstrMACAddress; /* This fails if the VM or NIC is gone, so no error reporting. */
            hrc = pHost->COMGETTER(MACAddress)(bstrMACAddress.asOutParam());
            rJson.addBstrOrNull("MACAddress", SUCCEEDED(hrc) ? bstrMACAddress.raw() : NULL);
            if (enmScope == DHCPConfigScope_MachineNIC)
            {
                JSON_ADD_STRING(rJson, "machineId", pHost, MachineId);
                JSON_ADD_ULONG( rJson, "slot",      pHost, Slot);
            }
            else
            {
                rJson.addNull("machineId");
                rJson.addNull("slot");
            }
            JSON_ADD_STRING_OR_NULL(rJson, "fixedAddress", pHost, FixedAddress);
            hrc = jsonAddDhcpConfigMembers(rJson, pHost);
            if (FAILED(hrc))
                return hrc;
            rJson.endObject();
        }
        rJson.endArray();
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list extpacks
 */
HRESULT jsonListExtensionPacks(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<IExtPackManager> pManager;
    CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(ExtensionPackManager)(pManager.asOutParam()), hrcCheck);
    com::SafeIfaceArray<IExtPack> aExtPacks;
    CHECK_ERROR2I_RET(pManager, COMGETTER(InstalledExtPacks)(ComSafeArrayAsOutParam(aExtPacks)), hrcCheck);

    rJson.beginArray();
    for (size_t i = 0; i < aExtPacks.size(); i++)
    {
        ComPtr<IExtPack> pExtPack = aExtPacks[i];
        rJson.beginObject();
        JSON_ADD_STRING(        rJson, "name",         pExtPack, Name);
        JSON_ADD_STRING(        rJson, "description",  pExtPack, Description);
        JSON_ADD_STRING(        rJson, "version",      pExtPack, Version);
        JSON_ADD_ULONG(         rJson, "revision",     pExtPack, Revision);
        JSON_ADD_STRING(        rJson, "edition",      pExtPack, Edition);
        JSON_ADD_STRING_OR_NULL(rJson, "VRDEModule",   pExtPack, VRDEModule);
        JSON_ADD_STRING_OR_NULL(rJson, "CryptoModule", pExtPack, CryptoModule);
        JSON_ADD_BOOL(          rJson, "usable",       pExtPack, Usable);
        JSON_ADD_STRING_OR_NULL(rJson, "whyUnusable",  pExtPack, WhyUnusable);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list groups
 */
HRESULT jsonListGroups(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    JSON_ADD_STRING_ARRAY(rJson, NULL, pVirtualBox, MachineGroups);
    return S_OK;
}


/**
 * list natnets
 */
HRESULT jsonListNATNetworks(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fSorted)
{
    com::SafeIfaceArray<INATNetwork> aNetworks;
    CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(NATNetworks)(ComSafeArrayAsOutParam(aNetworks)), hrcCheck);

    std::vector<size_t> const vecOrder = jsonGetOrder(aNetworks, fSorted, jsonGetNATNetworkName);
    rJson.beginArray();
    for (size_t i = 0; i < vecOrder.size(); i++)
    {
        ComPtr<INATNetwork> pNetwork = aNetworks[vecOrder[i]];
        rJson.beginObject();
        JSON_ADD_STRING(      rJson, "networkName",                      pNetwork, NetworkName);
        JSON_ADD_BOOL(        rJson, "enabled",                          pNetwork, Enabled);
        JSON_ADD_STRING(      rJson, "network",                          pNetwork, Network);
        JSON_ADD_STRING(      rJson, "gateway",                          pNetwork, Gateway);
        JSON_ADD_BOOL(        rJson, "needDhcpServer",                   pNetwork, NeedDhcpServer);
        JSON_ADD_BOOL(        rJson, "IPv6Enabled",                      pNetwork, IPv6Enabled);
        JSON_ADD_STRING(      rJson, "IPv6Prefix",                       pNetwork, IPv6Prefix);
        JSON_ADD_BOOL(        rJson, "advertiseDefaultIPv6RouteEnabled", pNetwork, AdvertiseDefaultIPv6RouteEnabled);
        JSON_ADD_STRING_ARRAY(rJson, "portForwardRules4",                pNetwork, PortForwardRules4);
        JSON_ADD_STRING_ARRAY(rJson, "portForwardRules6",                pNetwork, PortForwardRules6);
        JSON_ADD_STRING_ARRAY(rJson, "localMappings",                    pNetwork, LocalMappings);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list webcams
 */
HRESULT jsonListVideoInputDevices(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<IHost> pHost;
    HRESULT hrc = jsonGetHost(pVirtualBox, pHost);
    if (FAILED(hrc))
        return hrc;
    com::SafeIfaceArray<IHostVideoInputDevice> aDevices;
    CHECK_ERROR2I_RET(pHost, COMGETTER(VideoInputDevices)(ComSafeArrayAsOutParam(aDevices)), hrcCheck);

    rJson.beginArray();
    for (size_t i = 0; i < aDevices.size(); i++)
    {
        ComPtr<IHostVideoInputDevice> pDevice = aDevices[i];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "alias", pDevice, Alias);
        JSON_ADD_STRING(rJson, "name",  pDevice, Name);
        JSON_ADD_STRING(rJson, "path",  pDevice, Path);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list screenshotformats
 */
HRESULT jsonListScreenShotFormats(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<ISystemProperties> pSysProps;
    HRESULT hrc = jsonGetSystemProperties(pVirtualBox, pSysProps);
    if (FAILED(hrc))
        return hrc;
    JSON_ADD_ENUM_ARRAY(rJson, NULL, pSysProps, ScreenShotFormats, BitmapFormat);
    return S_OK;
}


/**
 * Gets the available cloud providers.
 */
static HRESULT jsonGetCloudProviders(const ComPtr<IVirtualBox> &pVirtualBox, com::SafeIfaceArray<ICloudProvider> &raProviders)
{
    ComPtr<ICloudProviderManager> pManager;
    CHECK_ERROR2I_RET(pVirtualBox, COMGETTER(CloudProviderManager)(pManager.asOutParam()), hrcCheck);
    CHECK_ERROR2I_RET(pManager, COMGETTER(Providers)(ComSafeArrayAsOutParam(raProviders)), hrcCheck);
    return S_OK;
}


/**
 * list cloudproviders
 */
HRESULT jsonListCloudProviders(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    com::SafeIfaceArray<ICloudProvider> aProviders;
    HRESULT hrc = jsonGetCloudProviders(pVirtualBox, aProviders);
    if (FAILED(hrc))
        return hrc;

    rJson.beginArray();
    for (size_t i = 0; i < aProviders.size(); i++)
    {
        ComPtr<ICloudProvider> pProvider = aProviders[i];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "name",      pProvider, Name);
        JSON_ADD_STRING(rJson, "shortName", pProvider, ShortName);
        JSON_ADD_STRING(rJson, "id",        pProvider, Id);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list cloudprofiles
 *
 * The properties can be sensitive, so they are only included when @a fLong is set.
 */
HRESULT jsonListCloudProfiles(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fLong)
{
    com::SafeIfaceArray<ICloudProvider> aProviders;
    HRESULT hrc = jsonGetCloudProviders(pVirtualBox, aProviders);
    if (FAILED(hrc))
        return hrc;

    rJson.beginArray();
    for (size_t i = 0; i < aProviders.size(); i++)
    {
        com::SafeIfaceArray<ICloudProfile> aProfiles;
        CHECK_ERROR2I_RET(aProviders[i], COMGETTER(Profiles)(ComSafeArrayAsOutParam(aProfiles)), hrcCheck);
        for (size_t j = 0; j < aProfiles.size(); j++)
        {
            ComPtr<ICloudProfile> pProfile = aProfiles[j];
            rJson.beginObject();
            JSON_ADD_STRING(rJson, "name",       pProfile, Name);
            JSON_ADD_STRING(rJson, "providerId", pProfile, ProviderId);
            if (fLong)
            {
                com::SafeArray<BSTR> aNames;
                com::SafeArray<BSTR> aValues;
                CHECK_ERROR2I_RET(pProfile, GetProperties(Bstr().raw(), ComSafeArrayAsOutParam(aNames),
                                                          ComSafeArrayAsOutParam(aValues)), hrcCheck);
                jsonAddStringMap(rJson, "properties", aNames, aValues);
            }
            rJson.endObject();
        }
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list cpu-profiles
 */
HRESULT jsonListCPUProfiles(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fSorted)
{
    ComPtr<ISystemProperties> pSysProps;
    HRESULT hrc = jsonGetSystemProperties(pVirtualBox, pSysProps);
    if (FAILED(hrc))
        return hrc;
    com::SafeIfaceArray<ICPUProfile> aProfiles;
    CHECK_ERROR2I_RET(pSysProps, GetCPUProfiles(CPUArchitecture_Any, Bstr().raw(), ComSafeArrayAsOutParam(aProfiles)), hrcCheck);

    std::vector<size_t> const vecOrder = jsonGetOrder(aProfiles, fSorted, jsonGetCPUProfileName);
    rJson.beginArray();
    for (size_t i = 0; i < vecOrder.size(); i++)
    {
        ComPtr<ICPUProfile> pProfile = aProfiles[vecOrder[i]];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "name",         pProfile, Name);
        JSON_ADD_STRING(rJson, "fullName",     pProfile, FullName);
        JSON_ADD_ENUM(  rJson, "architecture", pProfile, Architecture, CPUArchitecture);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list hostdrives
 */
HRESULT jsonListHostDrives(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<IHost> pHost;
    HRESULT hrc = jsonGetHost(pVirtualBox, pHost);
    if (FAILED(hrc))
        return hrc;
    com::SafeIfaceArray<IHostDrive> aDrives;
    CHECK_ERROR2I_RET(pHost, COMGETTER(HostDrives)(ComSafeArrayAsOutParam(aDrives)), hrcCheck);

    rJson.beginArray();
    for (size_t i = 0; i < aDrives.size(); i++)
    {
        ComPtr<IHostDrive> pDrive = aDrives[i];
        rJson.beginObject();
        JSON_ADD_STRING(        rJson, "drivePath", pDrive, DrivePath);
        JSON_ADD_STRING_OR_NULL(rJson, "model",     pDrive, Model);

        /* The other attributes fail with E_ACCESSDENIED if the user cannot read the drive. */
        Bstr bstrUuid;
        hrc = pDrive->COMGETTER(Uuid)(bstrUuid.asOutParam());
        rJson.addBool("accessible", hrc != E_ACCESSDENIED);
        if (hrc == E_ACCESSDENIED)
        {
            rJson.endObject();
            continue;
        }
        if (FAILED(hrc))
        {
            com::GlueHandleComError(pDrive, "COMGETTER(Uuid)", hrc, __FILE__, __LINE__);
            return hrc;
        }
        rJson.addBstrOrNull("uuid", Guid(bstrUuid).isZero() ? NULL : bstrUuid.raw());
        JSON_ADD_LONG64(rJson, "size",       pDrive, Size);
        JSON_ADD_ULONG( rJson, "sectorSize", pDrive, SectorSize);
        PartitioningType_T enmPartitioning = PartitioningType_MBR;
        CHECK_ERROR2I_RET(pDrive, COMGETTER(PartitioningType)(&enmPartitioning), hrcCheck);
        rJson.addString("partitioningType", stringifyPartitioningType(enmPartitioning));

        com::SafeIfaceArray<IHostDrivePartition> aPartitions;
        CHECK_ERROR2I_RET(pDrive, COMGETTER(Partitions)(ComSafeArrayAsOutParam(aPartitions)), hrcCheck);
        rJson.beginArray("partitions");
        for (size_t j = 0; j < aPartitions.size(); j++)
        {
            ComPtr<IHostDrivePartition> pPartition = aPartitions[j];
            rJson.beginObject();
            JSON_ADD_ULONG( rJson, "number", pPartition, Number);
            JSON_ADD_ENUM(  rJson, "type",   pPartition, Type, PartitionType);
            JSON_ADD_LONG64(rJson, "start",  pPartition, Start);
            JSON_ADD_LONG64(rJson, "size",   pPartition, Size);
            JSON_ADD_BOOL(  rJson, "active", pPartition, Active);
            if (enmPartitioning == PartitioningType_MBR)
            {
                JSON_ADD_ULONG(rJson, "typeMBR",       pPartition, TypeMBR);
                JSON_ADD_ULONG(rJson, "startCylinder", pPartition, StartCylinder);
                JSON_ADD_ULONG(rJson, "startHead",     pPartition, StartHead);
                JSON_ADD_ULONG(rJson, "startSector",   pPartition, StartSector);
                JSON_ADD_ULONG(rJson, "endCylinder",   pPartition, EndCylinder);
                JSON_ADD_ULONG(rJson, "endHead",       pPartition, EndHead);
                JSON_ADD_ULONG(rJson, "endSector",     pPartition, EndSector);
            }
            else
            {
                JSON_ADD_STRING(rJson, "typeUuid", pPartition, TypeUuid);
                JSON_ADD_STRING(rJson, "uuid",     pPartition, Uuid);
                JSON_ADD_STRING(rJson, "name",     pPartition, Name);
            }
            rJson.endObject();
        }
        rJson.endArray();
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list execution-engines
 */
HRESULT jsonListExecutionEngines(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox)
{
    ComPtr<IHost> pHost;
    HRESULT hrc = jsonGetHost(pVirtualBox, pHost);
    if (FAILED(hrc))
        return hrc;
    ComPtr<ISystemProperties> pSysProps;
    hrc = jsonGetSystemProperties(pVirtualBox, pSysProps);
    if (FAILED(hrc))
        return hrc;

    static CPUArchitecture_T const s_aenmArchs[] =
    {
        CPUArchitecture_x86, CPUArchitecture_AMD64, CPUArchitecture_ARMv8_32, CPUArchitecture_ARMv8_64
    };
    rJson.beginArray();
    for (size_t i = 0; i < RT_ELEMENTS(s_aenmArchs); i++)
    {
        com::SafeArray<VMExecutionEngine_T> aenmEngines;
        CHECK_ERROR2I_RET(pSysProps, GetExecutionEnginesForVmCpuArchitecture(s_aenmArchs[i], ComSafeArrayAsOutParam(aenmEngines)),
                          hrcCheck);
        if (aenmEngines.size() == 0) /* Architecture not supported by this build. */
            continue;

        rJson.beginObject();
        rJson.addString("architecture", stringifyCPUArchitecture(s_aenmArchs[i]));
        rJson.beginArray("executionEngines");
        for (size_t j = 0; j < aenmEngines.size(); j++)
        {
            BOOL fSupported = FALSE;
            CHECK_ERROR2I_RET(pHost, IsExecutionEngineSupported(s_aenmArchs[i], aenmEngines[j], &fSupported), hrcCheck);
            if (fSupported)
                rJson.addString(NULL, stringifyVMExecutionEngine(aenmEngines[j]));
        }
        rJson.endArray();
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * list hostpcidevices
 *
 * Devices that cannot be passed thru are only included when @a fLong is set.
 */
HRESULT jsonListHostPciDevices(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fLong)
{
    ComPtr<IHost> pHost;
    HRESULT hrc = jsonGetHost(pVirtualBox, pHost);
    if (FAILED(hrc))
        return hrc;
    com::SafeIfaceArray<IHostPCIDevice> aDevices;
    CHECK_ERROR2I_RET(pHost, COMGETTER(PCIDevices)(ComSafeArrayAsOutParam(aDevices)), hrcCheck);

    rJson.beginArray();
    for (size_t i = 0; i < aDevices.size(); i++)
    {
        ComPtr<IHostPCIDevice> pDevice = aDevices[i];
        PCIDeviceState_T enmState = PCIDeviceState_NotSupported;
        CHECK_ERROR2I_RET(pDevice, COMGETTER(State)(&enmState), hrcCheck);
        if (enmState == PCIDeviceState_NotSupported && !fLong)
            continue;

        rJson.beginObject();
        JSON_ADD_STRING(rJson, "address",      pDevice, Address);
        JSON_ADD_USHORT(rJson, "domain",       pDevice, Domain);
        JSON_ADD_USHORT(rJson, "bus",          pDevice, Bus);
        JSON_ADD_USHORT(rJson, "device",       pDevice, Device);
        JSON_ADD_USHORT(rJson, "devFunction",  pDevice, DevFunction);
        rJson.addString("state", stringifyPCIDeviceState(enmState));
        JSON_ADD_USHORT(rJson, "vendorId",     pDevice, VendorId);
        JSON_ADD_USHORT(rJson, "deviceId",     pDevice, DeviceId);
        JSON_ADD_USHORT(rJson, "revisionId",   pDevice, RevisionId);
        JSON_ADD_ULONG( rJson, "deviceClass",  pDevice, DeviceClass);
        JSON_ADD_STRING_OR_NULL(rJson, "manufacturer", pDevice, Manufacturer);
        JSON_ADD_STRING_OR_NULL(rJson, "product",      pDevice, Product);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}

/* vi: set tabstop=4 shiftwidth=4 expandtab: */
