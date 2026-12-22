/* $Id$ */
/** @file
 * VBoxManage - The 'showvminfo' command, JSON output.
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

#include <VBox/pci.h>

#include <iprt/string.h>

#include "VBoxManage.h"
#include "VBoxManageJson.h"
#include "VBoxManageUtils.h"
#include "StringifyEnums.h"

using namespace com;


/**
 * Adds the 'encryption' member, null if not encrypted.
 */
template<class ObjectType>
static void jsonAddEncryption(JsonWriter &rJson, const ComPtr<ObjectType> &pObject)
{
    /* This fails if the object isn't encrypted, so no error reporting. */
    Bstr    bstrCipher;
    Bstr    bstrPasswordId;
    HRESULT hrc = pObject->GetEncryptionSettings(bstrCipher.asOutParam(), bstrPasswordId.asOutParam());
    if (SUCCEEDED(hrc))
    {
        rJson.beginObject("encryption");
        rJson.addBstr("cipher", bstrCipher.raw());
        rJson.addBstr("passwordId", bstrPasswordId.raw());
        rJson.endObject();
    }
    else
        rJson.addNull("encryption");
}


/**
 * Adds the members describing why a machine isn't accessible.
 */
static HRESULT jsonAddInaccessibleMachine(JsonWriter &rJson, const ComPtr<IMachine> &pMachine)
{
    JSON_ADD_STRING(rJson, "settingsFilePath", pMachine, SettingsFilePath);
    jsonAddEncryption(rJson, pMachine);

    ComPtr<IVirtualBoxErrorInfo> pAccessError;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(AccessError)(pAccessError.asOutParam()), hrcCheck);
    if (pAccessError.isNotNull())
    {
        rJson.beginObject("accessError");
        JSON_ADD_STRING(rJson, "component", pAccessError, Component);
        JSON_ADD_STRING(rJson, "text",      pAccessError, Text);
        rJson.endObject();
    }
    else
        rJson.addNull("accessError");
    return S_OK;
}


/**
 * Adds the x86 specific platform settings.
 */
static HRESULT jsonAddPlatformX86(JsonWriter &rJson, const ComPtr<IPlatform> &pPlatform)
{
    ComPtr<IPlatformX86> pX86;
    CHECK_ERROR2I_RET(pPlatform, COMGETTER(X86)(pX86.asOutParam()), hrcCheck);

    rJson.beginObject("x86");
    JSON_ADD_BOOL(rJson, "HPETEnabled", pX86, HPETEnabled);

    static CPUPropertyTypeX86_T const s_aenmCpuProps[] =
    {
        CPUPropertyTypeX86_PAE,  CPUPropertyTypeX86_LongMode, CPUPropertyTypeX86_TripleFaultReset,
        CPUPropertyTypeX86_APIC, CPUPropertyTypeX86_X2APIC,   CPUPropertyTypeX86_HWVirt,
    };
    rJson.beginObject("CPUProperties");
    for (size_t i = 0; i < RT_ELEMENTS(s_aenmCpuProps); i++)
    {
        BOOL fValue = FALSE;
        CHECK_ERROR2I_RET(pX86, GetCPUProperty(s_aenmCpuProps[i], &fValue), hrcCheck);
        rJson.addBool(stringifyCPUPropertyTypeX86(s_aenmCpuProps[i]), fValue != FALSE);
    }
    rJson.endObject();

    static HWVirtExPropertyType_T const s_aenmHwVirtProps[] =
    {
        HWVirtExPropertyType_Enabled, HWVirtExPropertyType_NestedPaging,          HWVirtExPropertyType_LargePages,
        HWVirtExPropertyType_VPID,    HWVirtExPropertyType_UnrestrictedExecution, HWVirtExPropertyType_VirtVmsaveVmload,
    };
    rJson.beginObject("HWVirtExProperties");
    for (size_t i = 0; i < RT_ELEMENTS(s_aenmHwVirtProps); i++)
    {
        BOOL fValue = FALSE;
        CHECK_ERROR2I_RET(pX86, GetHWVirtExProperty(s_aenmHwVirtProps[i], &fValue), hrcCheck);
        rJson.addBool(stringifyHWVirtExPropertyType(s_aenmHwVirtProps[i]), fValue != FALSE);
    }
    rJson.endObject();

    rJson.beginArray("CPUIDLeaves");
    for (ULONG uOrdinal = 0; uOrdinal < _4K; uOrdinal++)
    {
        ULONG   uLeaf, uSubLeaf, uEax, uEbx, uEcx, uEdx;
        HRESULT hrc = pX86->GetCPUIDLeafByOrdinal(uOrdinal, &uLeaf, &uSubLeaf, &uEax, &uEbx, &uEcx, &uEdx);
        if (hrc == E_INVALIDARG) /* No more leaves. */
            break;
        if (FAILED(hrc))
        {
            com::GlueHandleComError(pX86, "GetCPUIDLeafByOrdinal", hrc, __FILE__, __LINE__);
            return hrc;
        }
        rJson.beginObject();
        rJson.addUnsigned("leaf", uLeaf);
        rJson.addUnsigned("subLeaf", uSubLeaf);
        rJson.addUnsigned("eax", uEax);
        rJson.addUnsigned("ebx", uEbx);
        rJson.addUnsigned("ecx", uEcx);
        rJson.addUnsigned("edx", uEdx);
        rJson.endObject();
    }
    rJson.endArray();

    rJson.endObject();
    return S_OK;
}


/**
 * Adds the ARM specific platform settings.
 */
static HRESULT jsonAddPlatformARM(JsonWriter &rJson, const ComPtr<IPlatform> &pPlatform)
{
    ComPtr<IPlatformARM> pArm;
    CHECK_ERROR2I_RET(pPlatform, COMGETTER(ARM)(pArm.asOutParam()), hrcCheck);

    rJson.beginObject("ARM");
    rJson.beginObject("CPUProperties");
    BOOL fValue = FALSE;
    CHECK_ERROR2I_RET(pArm, GetCPUProperty(CPUPropertyTypeARM_GICITS, &fValue), hrcCheck);
    rJson.addBool(stringifyCPUPropertyTypeARM(CPUPropertyTypeARM_GICITS), fValue != FALSE);
    rJson.endObject();
    rJson.endObject();
    return S_OK;
}


/**
 * Adds the platform, firmware, NVRAM and boot order settings.
 */
static HRESULT jsonAddPlatformAndFirmware(JsonWriter &rJson, const ComPtr<IMachine> &pMachine,
                                          const ComPtr<IPlatform> &pPlatform, const ComPtr<IPlatformProperties> &pPlatformProps)
{
    /* Platform. */
    PlatformArchitecture_T enmArch = PlatformArchitecture_None;
    CHECK_ERROR2I_RET(pPlatform, COMGETTER(Architecture)(&enmArch), hrcCheck);

    rJson.beginObject("platform");
    rJson.addString("architecture", stringifyPlatformArchitecture(enmArch));
    JSON_ADD_ENUM(rJson, "chipsetType", pPlatform, ChipsetType, ChipsetType);
    JSON_ADD_ENUM(rJson, "iommuType",   pPlatform, IommuType,   IommuType);
    JSON_ADD_BOOL(rJson, "RTCUseUTC",   pPlatform, RTCUseUTC);
    HRESULT hrc = S_OK;
    if (enmArch == PlatformArchitecture_x86)
        hrc = jsonAddPlatformX86(rJson, pPlatform);
    else if (enmArch == PlatformArchitecture_ARM)
        hrc = jsonAddPlatformARM(rJson, pPlatform);
    if (FAILED(hrc))
        return hrc;
    rJson.endObject();

    /* Firmware. */
    ComPtr<IFirmwareSettings> pFirmware;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(FirmwareSettings)(pFirmware.asOutParam()), hrcCheck);
    FirmwareType_T enmFirmwareType = FirmwareType_BIOS;
    CHECK_ERROR2I_RET(pFirmware, COMGETTER(FirmwareType)(&enmFirmwareType), hrcCheck);

    rJson.beginObject("firmwareSettings");
    rJson.addString("firmwareType", stringifyFirmwareType(enmFirmwareType));
    JSON_ADD_ENUM(  rJson, "bootMenuMode",  pFirmware, BootMenuMode, FirmwareBootMenuMode);
    JSON_ADD_BOOL(  rJson, "ACPIEnabled",   pFirmware, ACPIEnabled);
    JSON_ADD_BOOL(  rJson, "IOAPICEnabled", pFirmware, IOAPICEnabled);
    JSON_ADD_ENUM(  rJson, "APICMode",      pFirmware, APICMode, APICMode);
    JSON_ADD_LONG64(rJson, "timeOffset",    pFirmware, TimeOffset);
    rJson.endObject();

    /* NVRAM. */
    ComPtr<INvramStore> pNvram;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(NonVolatileStore)(pNvram.asOutParam()), hrcCheck);
    rJson.beginObject("nonVolatileStore");
    JSON_ADD_STRING_OR_NULL(rJson, "nonVolatileStorageFile", pNvram, NonVolatileStorageFile);
    ComPtr<IUefiVariableStore> pUefiVars;
    if (   enmFirmwareType != FirmwareType_BIOS
        && SUCCEEDED(pNvram->COMGETTER(UefiVariableStore)(pUefiVars.asOutParam())) /* Fails if not initialized yet. */
        && pUefiVars.isNotNull())
        JSON_ADD_BOOL(rJson, "secureBootEnabled", pUefiVars, SecureBootEnabled);
    else
        rJson.addNull("secureBootEnabled");
    rJson.endObject();

    /* Boot order. */
    ULONG cBootPositions = 0;
    CHECK_ERROR2I_RET(pPlatformProps, COMGETTER(MaxBootPosition)(&cBootPositions), hrcCheck);
    rJson.beginArray("bootOrder");
    for (ULONG i = 1; i <= cBootPositions; i++)
    {
        DeviceType_T enmDevice = DeviceType_Null;
        CHECK_ERROR2I_RET(pMachine, GetBootOrder(i, &enmDevice), hrcCheck);
        rJson.addString(NULL, stringifyDeviceType(enmDevice));
    }
    rJson.endArray();
    return S_OK;
}


/**
 * Adds the name of the bandwidth group of an attachment or adapter, null if none.
 */
template<class ObjectType>
static HRESULT jsonAddBandwidthGroupName(JsonWriter &rJson, const ComPtr<ObjectType> &pObject)
{
    ComPtr<IBandwidthGroup> pGroup;
    CHECK_ERROR2I_RET(pObject, COMGETTER(BandwidthGroup)(pGroup.asOutParam()), hrcCheck);
    if (pGroup.isNotNull())
        JSON_ADD_STRING(rJson, "bandwidthGroup", pGroup, Name);
    else
        rJson.addNull("bandwidthGroup");
    return S_OK;
}


/**
 * Adds the storage controllers and what's attached to them.
 */
static HRESULT jsonAddStorageControllers(JsonWriter &rJson, const ComPtr<IMachine> &pMachine)
{
    com::SafeIfaceArray<IStorageController> aControllers;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(StorageControllers)(ComSafeArrayAsOutParam(aControllers)), hrcCheck);

    rJson.beginArray("storageControllers");
    for (size_t i = 0; i < aControllers.size(); i++)
    {
        ComPtr<IStorageController> pController = aControllers[i];
        Bstr bstrName;
        CHECK_ERROR2I_RET(pController, COMGETTER(Name)(bstrName.asOutParam()), hrcCheck);

        rJson.beginObject();
        rJson.addBstr("name", bstrName.raw());
        JSON_ADD_ENUM( rJson, "bus",                    pController, Bus,            StorageBus);
        JSON_ADD_ENUM( rJson, "controllerType",         pController, ControllerType, StorageControllerType);
        JSON_ADD_ULONG(rJson, "instance",               pController, Instance);
        JSON_ADD_ULONG(rJson, "portCount",              pController, PortCount);
        JSON_ADD_ULONG(rJson, "maxPortCount",           pController, MaxPortCount);
        JSON_ADD_ULONG(rJson, "maxDevicesPerPortCount", pController, MaxDevicesPerPortCount);
        JSON_ADD_BOOL( rJson, "useHostIOCache",         pController, UseHostIOCache);
        JSON_ADD_BOOL( rJson, "bootable",               pController, Bootable);

        com::SafeIfaceArray<IMediumAttachment> aAttachments;
        CHECK_ERROR2I_RET(pMachine, GetMediumAttachmentsOfController(bstrName.raw(), ComSafeArrayAsOutParam(aAttachments)),
                          hrcCheck);
        rJson.beginArray("mediumAttachments");
        for (size_t j = 0; j < aAttachments.size(); j++)
        {
            ComPtr<IMediumAttachment> pAttachment = aAttachments[j];
            rJson.beginObject();
            JSON_ADD_LONG(rJson, "port",           pAttachment, Port);
            JSON_ADD_LONG(rJson, "device",         pAttachment, Device);
            JSON_ADD_ENUM(rJson, "type",           pAttachment, Type, DeviceType);
            JSON_ADD_BOOL(rJson, "passthrough",    pAttachment, Passthrough);
            JSON_ADD_BOOL(rJson, "temporaryEject", pAttachment, TemporaryEject);
            JSON_ADD_BOOL(rJson, "isEjected",      pAttachment, IsEjected);
            JSON_ADD_BOOL(rJson, "nonRotational",  pAttachment, NonRotational);
            JSON_ADD_BOOL(rJson, "discard",        pAttachment, Discard);
            JSON_ADD_BOOL(rJson, "hotPluggable",   pAttachment, HotPluggable);
            HRESULT hrc = jsonAddBandwidthGroupName(rJson, pAttachment);
            if (FAILED(hrc))
                return hrc;

            ComPtr<IMedium> pMedium;
            CHECK_ERROR2I_RET(pAttachment, COMGETTER(Medium)(pMedium.asOutParam()), hrcCheck);
            if (pMedium.isNotNull())
            {
                rJson.beginObject("medium");
                JSON_ADD_STRING(rJson, "id",        pMedium, Id);
                JSON_ADD_STRING(rJson, "location",  pMedium, Location);
                JSON_ADD_BOOL(  rJson, "hostDrive", pMedium, HostDrive);
                rJson.endObject();
            }
            else /* Empty drive. */
                rJson.addNull("medium");
            rJson.endObject();
        }
        rJson.endArray();
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * Adds the NAT engine settings of a network adapter.
 */
static HRESULT jsonAddNATEngine(JsonWriter &rJson, const ComPtr<INetworkAdapter> &pAdapter)
{
    ComPtr<INATEngine> pEngine;
    CHECK_ERROR2I_RET(pAdapter, COMGETTER(NATEngine)(pEngine.asOutParam()), hrcCheck);

    rJson.beginObject("NATEngine");
    JSON_ADD_STRING_OR_NULL(rJson, "network",     pEngine, Network);
    JSON_ADD_STRING_OR_NULL(rJson, "hostIP",      pEngine, HostIP);
    JSON_ADD_BOOL(rJson, "DNSPassDomain",         pEngine, DNSPassDomain);
    JSON_ADD_BOOL(rJson, "DNSProxy",              pEngine, DNSProxy);
    JSON_ADD_BOOL(rJson, "DNSUseHostResolver",    pEngine, DNSUseHostResolver);
    JSON_ADD_BOOL(rJson, "localhostReachable",    pEngine, LocalhostReachable);
    JSON_ADD_BOOL(rJson, "forwardBroadcast",      pEngine, ForwardBroadcast);
    JSON_ADD_BOOL(rJson, "enableTFTP",            pEngine, EnableTFTP);

    ULONG cbMtu = 0, cbSockSnd = 0, cbSockRcv = 0, cbTcpWndSnd = 0, cbTcpWndRcv = 0;
    CHECK_ERROR2I_RET(pEngine, GetNetworkSettings(&cbMtu, &cbSockSnd, &cbSockRcv, &cbTcpWndSnd, &cbTcpWndRcv), hrcCheck);
    rJson.beginObject("networkSettings");
    rJson.addUnsigned("mtu", cbMtu);
    rJson.addUnsigned("sockSnd", cbSockSnd);
    rJson.addUnsigned("sockRcv", cbSockRcv);
    rJson.addUnsigned("TcpWndSnd", cbTcpWndSnd);
    rJson.addUnsigned("TcpWndRcv", cbTcpWndRcv);
    rJson.endObject();

    /* The rules are on the form: name,protocol number,host ip,host port,guest ip,guest port */
    com::SafeArray<BSTR> aRules;
    CHECK_ERROR2I_RET(pEngine, COMGETTER(Redirects)(ComSafeArrayAsOutParam(aRules)), hrcCheck);
    rJson.beginArray("redirects");
    for (size_t i = 0; i < aRules.size(); i++)
    {
        Utf8Str const strRule(aRules[i]);
        RTCList<RTCString, RTCString *> const lstFields = strRule.split(",", RTCString::KeepEmptyParts);
        if (lstFields.size() != 6)
        {
            RTMsgError("Malformed NAT port forwarding rule: %s", strRule.c_str());
            return E_UNEXPECTED;
        }
        rJson.beginObject();
        rJson.addString(  "name",      lstFields[0].c_str());
        rJson.addString(  "proto",     stringifyNATProtocol((NATProtocol_T)lstFields[1].toUInt32()));
        rJson.addString(  "hostIP",    lstFields[2].c_str());
        rJson.addUnsigned("hostPort",  lstFields[3].toUInt32());
        rJson.addString(  "guestIP",   lstFields[4].c_str());
        rJson.addUnsigned("guestPort", lstFields[5].toUInt32());
        rJson.endObject();
    }
    rJson.endArray();
    rJson.endObject();
    return S_OK;
}


/**
 * Adds the network adapters.
 */
static HRESULT jsonAddNetworkAdapters(JsonWriter &rJson, const ComPtr<IMachine> &pMachine)
{
    ULONG const cAdapters = getMaxNics(pMachine);
    rJson.beginArray("networkAdapters");
    for (ULONG iSlot = 0; iSlot < cAdapters; iSlot++)
    {
        ComPtr<INetworkAdapter> pAdapter;
        CHECK_ERROR2I_RET(pMachine, GetNetworkAdapter(iSlot, pAdapter.asOutParam()), hrcCheck);
        BOOL fEnabled = FALSE;
        CHECK_ERROR2I_RET(pAdapter, COMGETTER(Enabled)(&fEnabled), hrcCheck);

        rJson.beginObject();
        rJson.addUnsigned("slot", iSlot);
        rJson.addBool("enabled", fEnabled != FALSE);
        if (fEnabled)
        {
            NetworkAttachmentType_T enmAttachment = NetworkAttachmentType_Null;
            CHECK_ERROR2I_RET(pAdapter, COMGETTER(AttachmentType)(&enmAttachment), hrcCheck);

            JSON_ADD_ENUM(  rJson, "adapterType",               pAdapter, AdapterType, NetworkAdapterType);
            JSON_ADD_STRING(rJson, "MACAddress",                pAdapter, MACAddress);
            JSON_ADD_BOOL(  rJson, "cableConnected",            pAdapter, CableConnected);
            JSON_ADD_ULONG( rJson, "lineSpeed",                 pAdapter, LineSpeed);
            JSON_ADD_ULONG( rJson, "bootPriority",              pAdapter, BootPriority);
            JSON_ADD_ENUM(  rJson, "promiscModePolicy",         pAdapter, PromiscModePolicy, NetworkAdapterPromiscModePolicy);
            JSON_ADD_BOOL(  rJson, "traceEnabled",              pAdapter, TraceEnabled);
            JSON_ADD_STRING_OR_NULL(rJson, "traceFile",         pAdapter, TraceFile);
            HRESULT hrc = jsonAddBandwidthGroupName(rJson, pAdapter);
            if (FAILED(hrc))
                return hrc;

            rJson.addString("attachmentType", stringifyNetworkAttachmentType(enmAttachment));
            JSON_ADD_STRING_OR_NULL(rJson, "bridgedInterface",  pAdapter, BridgedInterface);
            JSON_ADD_STRING_OR_NULL(rJson, "hostOnlyInterface", pAdapter, HostOnlyInterface);
#ifdef VBOX_WITH_VMNET
            JSON_ADD_STRING_OR_NULL(rJson, "hostOnlyNetwork",   pAdapter, HostOnlyNetwork);
#endif
            JSON_ADD_STRING_OR_NULL(rJson, "internalNetwork",   pAdapter, InternalNetwork);
            JSON_ADD_STRING_OR_NULL(rJson, "NATNetwork",        pAdapter, NATNetwork);
#ifdef VBOX_WITH_CLOUD_NET
            JSON_ADD_STRING_OR_NULL(rJson, "cloudNetwork",      pAdapter, CloudNetwork);
#endif
            JSON_ADD_STRING_OR_NULL(rJson, "genericDriver",     pAdapter, GenericDriver);

            com::SafeArray<BSTR> aNames;
            com::SafeArray<BSTR> aValues;
            CHECK_ERROR2I_RET(pAdapter, GetProperties(Bstr().raw(), ComSafeArrayAsOutParam(aNames),
                                                      ComSafeArrayAsOutParam(aValues)), hrcCheck);
            jsonAddStringMap(rJson, "properties", aNames, aValues);

            if (enmAttachment == NetworkAttachmentType_NAT)
            {
                hrc = jsonAddNATEngine(rJson, pAdapter);
                if (FAILED(hrc))
                    return hrc;
            }
            else
                rJson.addNull("NATEngine");
        }
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * Adds the serial and parallel ports.
 */
static HRESULT jsonAddPorts(JsonWriter &rJson, const ComPtr<IMachine> &pMachine,
                            const ComPtr<IPlatformProperties> &pPlatformProps)
{
    ULONG cPorts = 0;
    CHECK_ERROR2I_RET(pPlatformProps, COMGETTER(SerialPortCount)(&cPorts), hrcCheck);
    rJson.beginArray("serialPorts");
    for (ULONG iSlot = 0; iSlot < cPorts; iSlot++)
    {
        ComPtr<ISerialPort> pPort;
        CHECK_ERROR2I_RET(pMachine, GetSerialPort(iSlot, pPort.asOutParam()), hrcCheck);
        BOOL fEnabled = FALSE;
        CHECK_ERROR2I_RET(pPort, COMGETTER(Enabled)(&fEnabled), hrcCheck);

        rJson.beginObject();
        rJson.addUnsigned("slot", iSlot);
        rJson.addBool("enabled", fEnabled != FALSE);
        if (fEnabled)
        {
            JSON_ADD_ULONG(rJson, "IOAddress", pPort, IOAddress);
            JSON_ADD_ULONG(rJson, "IRQ",       pPort, IRQ);
            JSON_ADD_ENUM( rJson, "uartType",  pPort, UartType, UartType);
            JSON_ADD_ENUM( rJson, "hostMode",  pPort, HostMode, PortMode);
            JSON_ADD_BOOL( rJson, "server",    pPort, Server);
            JSON_ADD_STRING_OR_NULL(rJson, "path", pPort, Path);
        }
        rJson.endObject();
    }
    rJson.endArray();

    cPorts = 0;
    CHECK_ERROR2I_RET(pPlatformProps, COMGETTER(ParallelPortCount)(&cPorts), hrcCheck);
    rJson.beginArray("parallelPorts");
    for (ULONG iSlot = 0; iSlot < cPorts; iSlot++)
    {
        ComPtr<IParallelPort> pPort;
        CHECK_ERROR2I_RET(pMachine, GetParallelPort(iSlot, pPort.asOutParam()), hrcCheck);
        BOOL fEnabled = FALSE;
        CHECK_ERROR2I_RET(pPort, COMGETTER(Enabled)(&fEnabled), hrcCheck);

        rJson.beginObject();
        rJson.addUnsigned("slot", iSlot);
        rJson.addBool("enabled", fEnabled != FALSE);
        if (fEnabled)
        {
            JSON_ADD_ULONG(rJson, "IOBase", pPort, IOBase);
            JSON_ADD_ULONG(rJson, "IRQ",    pPort, IRQ);
            JSON_ADD_STRING_OR_NULL(rJson, "path", pPort, Path);
        }
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * Adds audio, clipboard, drag and drop, and remote desktop settings.
 */
static HRESULT jsonAddAudioClipboardAndVrde(JsonWriter &rJson, const ComPtr<IMachine> &pMachine)
{
    ComPtr<IAudioSettings> pAudioSettings;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(AudioSettings)(pAudioSettings.asOutParam()), hrcCheck);
    ComPtr<IAudioAdapter> pAudioAdapter;
    CHECK_ERROR2I_RET(pAudioSettings, COMGETTER(Adapter)(pAudioAdapter.asOutParam()), hrcCheck);
    rJson.beginObject("audioAdapter");
    JSON_ADD_BOOL(rJson, "enabled",         pAudioAdapter, Enabled);
    JSON_ADD_BOOL(rJson, "enabledIn",       pAudioAdapter, EnabledIn);
    JSON_ADD_BOOL(rJson, "enabledOut",      pAudioAdapter, EnabledOut);
    JSON_ADD_ENUM(rJson, "audioDriver",     pAudioAdapter, AudioDriver,     AudioDriverType);
    JSON_ADD_ENUM(rJson, "audioController", pAudioAdapter, AudioController, AudioControllerType);
    JSON_ADD_ENUM(rJson, "audioCodec",      pAudioAdapter, AudioCodec,      AudioCodecType);
    rJson.endObject();

    ComPtr<IClipboardSettings> pClipboard;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(Clipboard)(pClipboard.asOutParam()), hrcCheck);
    rJson.beginObject("clipboard");
    JSON_ADD_ENUM(rJson, "mode", pClipboard, Mode, ClipboardMode);
#ifdef VBOX_WITH_SHARED_CLIPBOARD_TRANSFERS
    JSON_ADD_BOOL(rJson, "fileTransfersEnabled", pClipboard, FileTransfersEnabled);
#endif
    rJson.endObject();
    JSON_ADD_ENUM(rJson, "dnDMode", pMachine, DnDMode, DnDMode);

    ComPtr<IVRDEServer> pVrde;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(VRDEServer)(pVrde.asOutParam()), hrcCheck);
    if (pVrde.isNull())
    {
        rJson.addNull("VRDEServer");
        return S_OK;
    }
    rJson.beginObject("VRDEServer");
    JSON_ADD_BOOL(rJson, "enabled",               pVrde, Enabled);
    JSON_ADD_ENUM(rJson, "authType",              pVrde, AuthType, AuthType);
    JSON_ADD_BOOL(rJson, "allowMultiConnection",  pVrde, AllowMultiConnection);
    JSON_ADD_BOOL(rJson, "reuseSingleConnection", pVrde, ReuseSingleConnection);
    JSON_ADD_STRING_OR_NULL(rJson, "VRDEExtPack", pVrde, VRDEExtPack);

    /* The property names come from the VRDE module, so this fails if there is none. */
    com::SafeArray<BSTR> aNames;
    rJson.beginObject("VRDEProperties");
    if (SUCCEEDED(pVrde->COMGETTER(VRDEProperties)(ComSafeArrayAsOutParam(aNames))))
        for (size_t i = 0; i < aNames.size(); i++)
        {
            Bstr bstrValue;
            CHECK_ERROR2I_RET(pVrde, GetVRDEProperty(aNames[i], bstrValue.asOutParam()), hrcCheck);
            rJson.addBstrOrNull(Utf8Str(aNames[i]).c_str(), bstrValue.raw());
        }
    rJson.endObject();
    rJson.endObject();
    return S_OK;
}


/**
 * Adds an array of USB devices.
 */
template<class DeviceType>
static HRESULT jsonAddUsbDevices(JsonWriter &rJson, const char *pszKey, const com::SafeIfaceArray<DeviceType> &aDevices)
{
    rJson.beginArray(pszKey);
    for (size_t i = 0; i < aDevices.size(); i++)
    {
        ComPtr<DeviceType> pDevice = aDevices[i];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "id",        pDevice, Id);
        JSON_ADD_USHORT(rJson, "vendorId",  pDevice, VendorId);
        JSON_ADD_USHORT(rJson, "productId", pDevice, ProductId);
        JSON_ADD_USHORT(rJson, "revision",  pDevice, Revision);
        JSON_ADD_STRING_OR_NULL(rJson, "manufacturer", pDevice, Manufacturer);
        JSON_ADD_STRING_OR_NULL(rJson, "product",      pDevice, Product);
        JSON_ADD_STRING_OR_NULL(rJson, "serialNumber", pDevice, SerialNumber);
        JSON_ADD_STRING_OR_NULL(rJson, "address",      pDevice, Address);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * Adds the USB controllers and filters, and the passed thru host PCI devices.
 */
static HRESULT jsonAddUsbAndPci(JsonWriter &rJson, const ComPtr<IMachine> &pMachine)
{
    com::SafeIfaceArray<IUSBController> aControllers;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(USBControllers)(ComSafeArrayAsOutParam(aControllers)), hrcCheck);
    rJson.beginArray("USBControllers");
    for (size_t i = 0; i < aControllers.size(); i++)
    {
        ComPtr<IUSBController> pController = aControllers[i];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "name", pController, Name);
        JSON_ADD_ENUM(  rJson, "type", pController, Type, USBControllerType);
        rJson.endObject();
    }
    rJson.endArray();

    ComPtr<IUSBDeviceFilters> pFilters;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(USBDeviceFilters)(pFilters.asOutParam()), hrcCheck);
    com::SafeIfaceArray<IUSBDeviceFilter> aFilters;
    CHECK_ERROR2I_RET(pFilters, COMGETTER(DeviceFilters)(ComSafeArrayAsOutParam(aFilters)), hrcCheck);
    rJson.beginArray("USBDeviceFilters");
    for (size_t i = 0; i < aFilters.size(); i++)
    {
        ComPtr<IUSBDeviceFilter> pFilter = aFilters[i];
        rJson.beginObject();
        HRESULT hrc = jsonAddUsbFilterMembers(rJson, pFilter);
        if (FAILED(hrc))
            return hrc;
        JSON_ADD_STRING(rJson, "remote",           pFilter, Remote);
        JSON_ADD_ULONG( rJson, "maskedInterfaces", pFilter, MaskedInterfaces);
        rJson.endObject();
    }
    rJson.endArray();

    com::SafeIfaceArray<IPCIDeviceAttachment> aPciDevices;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(PCIDeviceAssignments)(ComSafeArrayAsOutParam(aPciDevices)), hrcCheck);
    rJson.beginArray("PCIDeviceAssignments");
    for (size_t i = 0; i < aPciDevices.size(); i++)
    {
        ComPtr<IPCIDeviceAttachment> pDevice = aPciDevices[i];
        ULONG uHostAddress = 0;
        CHECK_ERROR2I_RET(pDevice, COMGETTER(HostAddress)(&uHostAddress), hrcCheck);
        ULONG uGuestAddress = 0;
        CHECK_ERROR2I_RET(pDevice, COMGETTER(GuestAddress)(&uGuestAddress), hrcCheck);

        char szAddress[32];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "name", pDevice, Name);
        PCIBusAddress().fromLong(uHostAddress).format(szAddress, sizeof(szAddress));
        rJson.addString("hostAddress", szAddress);
        PCIBusAddress().fromLong(uGuestAddress).format(szAddress, sizeof(szAddress));
        rJson.addString("guestAddress", szAddress);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * Adds the bandwidth groups.
 */
static HRESULT jsonAddBandwidthGroups(JsonWriter &rJson, const ComPtr<IMachine> &pMachine)
{
    ComPtr<IBandwidthControl> pControl;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(BandwidthControl)(pControl.asOutParam()), hrcCheck);
    com::SafeIfaceArray<IBandwidthGroup> aGroups;
    CHECK_ERROR2I_RET(pControl, GetAllBandwidthGroups(ComSafeArrayAsOutParam(aGroups)), hrcCheck);

    rJson.beginArray("bandwidthGroups");
    for (size_t i = 0; i < aGroups.size(); i++)
    {
        ComPtr<IBandwidthGroup> pGroup = aGroups[i];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "name",           pGroup, Name);
        JSON_ADD_ENUM(  rJson, "type",           pGroup, Type, BandwidthGroupType);
        JSON_ADD_LONG64(rJson, "maxBytesPerSec", pGroup, MaxBytesPerSec);
        rJson.endObject();
    }
    rJson.endArray();
    return S_OK;
}


/**
 * Adds the shared folders of the given owner to the current array.
 */
template<class OwnerType>
static HRESULT jsonAddSharedFoldersOf(JsonWriter &rJson, const ComPtr<OwnerType> &pOwner, const char *pszScope)
{
    com::SafeIfaceArray<ISharedFolder> aFolders;
    CHECK_ERROR2I_RET(pOwner, COMGETTER(SharedFolders)(ComSafeArrayAsOutParam(aFolders)), hrcCheck);
    for (size_t i = 0; i < aFolders.size(); i++)
    {
        ComPtr<ISharedFolder> pFolder = aFolders[i];
        rJson.beginObject();
        rJson.addString("scope", pszScope);
        JSON_ADD_STRING(rJson, "name",                   pFolder, Name);
        JSON_ADD_STRING(rJson, "hostPath",               pFolder, HostPath);
        JSON_ADD_BOOL(  rJson, "writable",               pFolder, Writable);
        JSON_ADD_BOOL(  rJson, "autoMount",              pFolder, AutoMount);
        JSON_ADD_STRING_OR_NULL(rJson, "autoMountPoint", pFolder, AutoMountPoint);
        JSON_ADD_ENUM(  rJson, "symlinkPolicy",          pFolder, SymlinkPolicy, SymlinkPolicy);
        rJson.endObject();
    }
    return S_OK;
}


#ifdef VBOX_WITH_RECORDING
/**
 * Adds the recording settings.
 */
static HRESULT jsonAddRecordingSettings(JsonWriter &rJson, const ComPtr<IMachine> &pMachine)
{
    ComPtr<IRecordingSettings> pSettings;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(RecordingSettings)(pSettings.asOutParam()), hrcCheck);

    /* There is only a progress object when recording has been started. */
    BOOL              fCompleted = TRUE;
    ComPtr<IProgress> pProgress;
    HRESULT hrc = pSettings->COMGETTER(Progress)(pProgress.asOutParam());
    if (SUCCEEDED(hrc) && pProgress.isNotNull())
    {
        CHECK_ERROR2I_RET(pProgress, COMGETTER(Completed)(&fCompleted), hrcCheck);
    }

    rJson.beginObject("recordingSettings");
    JSON_ADD_BOOL(rJson, "enabled", pSettings, Enabled);
    rJson.addBool("started", !fCompleted);

    com::SafeIfaceArray<IRecordingScreenSettings> aScreens;
    CHECK_ERROR2I_RET(pSettings, COMGETTER(Screens)(ComSafeArrayAsOutParam(aScreens)), hrcCheck);
    rJson.beginArray("screens");
    for (size_t i = 0; i < aScreens.size(); i++)
    {
        ComPtr<IRecordingScreenSettings> pScreen = aScreens[i];
        rJson.beginObject();
        JSON_ADD_ULONG(     rJson, "id",          pScreen, Id);
        JSON_ADD_BOOL(      rJson, "enabled",     pScreen, Enabled);
        JSON_ADD_ENUM_ARRAY(rJson, "features",    pScreen, Features, RecordingFeature);
        JSON_ADD_ENUM(      rJson, "destination", pScreen, Destination, RecordingDestination);
        JSON_ADD_STRING_OR_NULL(rJson, "filename", pScreen, Filename);
        JSON_ADD_STRING_OR_NULL(rJson, "options", pScreen, Options);
        JSON_ADD_ULONG(     rJson, "videoWidth",  pScreen, VideoWidth);
        JSON_ADD_ULONG(     rJson, "videoHeight", pScreen, VideoHeight);
        JSON_ADD_ULONG(     rJson, "videoRate",   pScreen, VideoRate);
        JSON_ADD_ULONG(     rJson, "videoFPS",    pScreen, VideoFPS);
        rJson.endObject();
    }
    rJson.endArray();
    rJson.endObject();
    return S_OK;
}
#endif /* VBOX_WITH_RECORDING */


/**
 * Adds a snapshot and (recursively) its children to the current array.
 */
static HRESULT jsonAddSnapshot(JsonWriter &rJson, const ComPtr<ISnapshot> &pSnapshot)
{
    rJson.beginObject();
    JSON_ADD_STRING(rJson, "id",          pSnapshot, Id);
    JSON_ADD_STRING(rJson, "name",        pSnapshot, Name);
    JSON_ADD_STRING(rJson, "description", pSnapshot, Description);
    JSON_ADD_TIME(  rJson, "timeStamp",   pSnapshot, TimeStamp);
    JSON_ADD_BOOL(  rJson, "online",      pSnapshot, Online);

    com::SafeIfaceArray<ISnapshot> aChildren;
    CHECK_ERROR2I_RET(pSnapshot, COMGETTER(Children)(ComSafeArrayAsOutParam(aChildren)), hrcCheck);
    rJson.beginArray("children");
    for (size_t i = 0; i < aChildren.size(); i++)
    {
        HRESULT hrc = jsonAddSnapshot(rJson, aChildren[i]);
        if (FAILED(hrc))
            return hrc;
    }
    rJson.endArray();
    rJson.endObject();
    return S_OK;
}


/**
 * Adds the snapshot tree and the ID of the current snapshot.
 */
static HRESULT jsonAddSnapshots(JsonWriter &rJson, const ComPtr<IMachine> &pMachine)
{
    ULONG cSnapshots = 0;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(SnapshotCount)(&cSnapshots), hrcCheck);
    if (cSnapshots == 0)
    {
        rJson.addNull("currentSnapshot");
        rJson.beginArray("snapshots");
        rJson.endArray();
        return S_OK;
    }

    ComPtr<ISnapshot> pCurrent;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(CurrentSnapshot)(pCurrent.asOutParam()), hrcCheck);
    if (pCurrent.isNotNull())
        JSON_ADD_STRING(rJson, "currentSnapshot", pCurrent, Id);
    else
        rJson.addNull("currentSnapshot");

    ComPtr<ISnapshot> pRoot;
    CHECK_ERROR2I_RET(pMachine, FindSnapshot(Bstr().raw(), pRoot.asOutParam()), hrcCheck);
    rJson.beginArray("snapshots");
    HRESULT hrc = jsonAddSnapshot(rJson, pRoot);
    rJson.endArray();
    return hrc;
}


/**
 * Adds the resolution of the first guest screen, null if the VM isn't running.
 */
static HRESULT jsonAddDisplay(JsonWriter &rJson, const ComPtr<IConsole> &pConsole)
{
    ComPtr<IDisplay> pDisplay;
    HRESULT hrc = pConsole->COMGETTER(Display)(pDisplay.asOutParam());
    if (SUCCEEDED(hrc) && pDisplay.isNotNull())
    {
        ULONG cx = 0, cy = 0, cBits = 0;
        LONG  x = 0, y = 0;
        GuestMonitorStatus_T enmStatus = GuestMonitorStatus_Disabled;
        hrc = pDisplay->GetScreenResolution(0, &cx, &cy, &cBits, &x, &y, &enmStatus);
        if (SUCCEEDED(hrc))
        {
            rJson.beginObject("display");
            rJson.addUnsigned("width", cx);
            rJson.addUnsigned("height", cy);
            rJson.addUnsigned("bitsPerPixel", cBits);
            rJson.addSigned("xOrigin", x);
            rJson.addSigned("yOrigin", y);
            rJson.addString("guestMonitorStatus", stringifyGuestMonitorStatus(enmStatus));
            rJson.endObject();
            return S_OK;
        }
    }
    if (FAILED(hrc) && hrc != E_ACCESSDENIED) /* E_ACCESSDENIED: VM not powered up. */
    {
        com::GlueHandleComError(pConsole, "GetScreenResolution", hrc, __FILE__, __LINE__);
        return hrc;
    }
    rJson.addNull("display");
    return S_OK;
}


/**
 * Adds the runtime information on remote desktop connections.
 */
static HRESULT jsonAddVrdeServerInfo(JsonWriter &rJson, const ComPtr<IConsole> &pConsole)
{
    ComPtr<IVRDEServerInfo> pInfo;
    CHECK_ERROR2I_RET(pConsole, COMGETTER(VRDEServerInfo)(pInfo.asOutParam()), hrcCheck);
    if (pInfo.isNull())
    {
        rJson.addNull("VRDEServerInfo");
        return S_OK;
    }

    rJson.beginObject("VRDEServerInfo");
    LONG    iPort = -1;
    HRESULT hrc = pInfo->COMGETTER(Port)(&iPort);
    if (SUCCEEDED(hrc) && iPort > 0)
        rJson.addSigned("port", iPort);
    else
        rJson.addNull("port"); /* Not listening, or VM not powered up. */
    JSON_ADD_BOOL(  rJson, "active",                 pInfo, Active);
    JSON_ADD_ULONG( rJson, "numberOfClients",        pInfo, NumberOfClients);
    JSON_ADD_TIME(  rJson, "beginTime",              pInfo, BeginTime);
    JSON_ADD_TIME(  rJson, "endTime",                pInfo, EndTime);
    JSON_ADD_LONG64(rJson, "bytesSent",              pInfo, BytesSent);
    JSON_ADD_LONG64(rJson, "bytesSentTotal",         pInfo, BytesSentTotal);
    JSON_ADD_LONG64(rJson, "bytesReceived",          pInfo, BytesReceived);
    JSON_ADD_LONG64(rJson, "bytesReceivedTotal",     pInfo, BytesReceivedTotal);
    JSON_ADD_STRING_OR_NULL(rJson, "user",           pInfo, User);
    JSON_ADD_STRING_OR_NULL(rJson, "domain",         pInfo, Domain);
    JSON_ADD_STRING_OR_NULL(rJson, "clientName",     pInfo, ClientName);
    JSON_ADD_STRING_OR_NULL(rJson, "clientIP",       pInfo, ClientIP);
    JSON_ADD_ULONG( rJson, "clientVersion",          pInfo, ClientVersion);
    JSON_ADD_ULONG( rJson, "encryptionStyle",        pInfo, EncryptionStyle);
    rJson.endObject();
    return S_OK;
}


/**
 * Adds what the Guest Additions have reported.
 *
 * Note! The strings are guest controlled.  The JSON writer deals with that.
 */
static HRESULT jsonAddGuest(JsonWriter &rJson, const ComPtr<IConsole> &pConsole)
{
    ComPtr<IGuest> pGuest;
    HRESULT hrc = pConsole->COMGETTER(Guest)(pGuest.asOutParam());
    if (FAILED(hrc) || pGuest.isNull())
    {
        rJson.addNull("guest");
        return S_OK;
    }

    rJson.beginObject("guest");
    JSON_ADD_STRING_OR_NULL(rJson, "OSTypeId",         pGuest, OSTypeId);
    JSON_ADD_ENUM( rJson, "additionsRunLevel",         pGuest, AdditionsRunLevel, AdditionsRunLevelType);
    JSON_ADD_STRING_OR_NULL(rJson, "additionsVersion", pGuest, AdditionsVersion);
    JSON_ADD_ULONG(rJson, "additionsRevision",         pGuest, AdditionsRevision);

    com::SafeIfaceArray<IAdditionsFacility> aFacilities;
    CHECK_ERROR2I_RET(pGuest, COMGETTER(Facilities)(ComSafeArrayAsOutParam(aFacilities)), hrcCheck);
    rJson.beginArray("facilities");
    for (size_t i = 0; i < aFacilities.size(); i++)
    {
        ComPtr<IAdditionsFacility> pFacility = aFacilities[i];
        rJson.beginObject();
        JSON_ADD_STRING(rJson, "name",        pFacility, Name);
        JSON_ADD_ENUM(  rJson, "type",        pFacility, Type,   AdditionsFacilityType);
        JSON_ADD_ENUM(  rJson, "status",      pFacility, Status, AdditionsFacilityStatus);
        JSON_ADD_TIME(  rJson, "lastUpdated", pFacility, LastUpdated);
        rJson.endObject();
    }
    rJson.endArray();
    rJson.endObject();
    return S_OK;
}


/**
 * Adds the 'console' member with the information that requires a session.
 */
static HRESULT jsonAddConsole(JsonWriter &rJson, const ComPtr<ISession> &pSession)
{
    ComPtr<IConsole> pConsole;
    if (pSession.isNotNull())
        pSession->COMGETTER(Console)(pConsole.asOutParam());
    if (pConsole.isNull())
    {
        rJson.addNull("console");
        return S_OK;
    }

    rJson.beginObject("console");
    HRESULT hrc = jsonAddDisplay(rJson, pConsole);
    if (SUCCEEDED(hrc))
        hrc = jsonAddVrdeServerInfo(rJson, pConsole);
    if (SUCCEEDED(hrc))
    {
        com::SafeIfaceArray<IUSBDevice> aDevices;
        CHECK_ERROR2I_RET(pConsole, COMGETTER(USBDevices)(ComSafeArrayAsOutParam(aDevices)), hrcCheck);
        hrc = jsonAddUsbDevices(rJson, "USBDevices", aDevices);
    }
    if (SUCCEEDED(hrc))
    {
        com::SafeIfaceArray<IHostUSBDevice> aDevices;
        CHECK_ERROR2I_RET(pConsole, COMGETTER(RemoteUSBDevices)(ComSafeArrayAsOutParam(aDevices)), hrcCheck);
        hrc = jsonAddUsbDevices(rJson, "remoteUSBDevices", aDevices);
    }
    if (SUCCEEDED(hrc))
        hrc = jsonAddGuest(rJson, pConsole);
    rJson.endObject();
    return hrc;
}


/**
 * Produces the JSON object for a virtual machine.
 *
 * @returns S_OK or some COM error code that has been reported in full.
 * @param   rJson           The JSON writer.
 * @param   pVirtualBox     Reference to the IVirtualBox smart pointer.
 * @param   pMachine        The machine to describe.
 * @param   pSession        Session for the machine.  Optional, without it the
 *                          'console' member will be null.
 * @param   fLong           Whether to include all the settings (@c true) or just
 *                          what identifies the machine and its state.
 */
HRESULT jsonVMInfo(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, const ComPtr<IMachine> &pMachine,
                   const ComPtr<ISession> &pSession, bool fLong)
{
    BOOL fAccessible = FALSE;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(Accessible)(&fAccessible), hrcCheck);

    rJson.beginObject();
    JSON_ADD_STRING(rJson, "id", pMachine, Id);
    if (!fAccessible)
    {
        rJson.addNull("name");
        rJson.addBool("accessible", false);
        rJson.addNull("state");
        HRESULT hrc = jsonAddInaccessibleMachine(rJson, pMachine);
        rJson.endObject();
        return hrc;
    }
    JSON_ADD_STRING(rJson, "name", pMachine, Name);
    rJson.addBool("accessible", true);
    JSON_ADD_ENUM(rJson, "state", pMachine, State, MachineState);
    if (!fLong)
    {
        rJson.endObject();
        return S_OK;
    }

    /*
     * General.
     */
    JSON_ADD_TIME(          rJson, "lastStateChange",       pMachine, LastStateChange);
    JSON_ADD_STRING_OR_NULL(rJson, "stateFilePath",         pMachine, StateFilePath);
    JSON_ADD_STRING_OR_NULL(rJson, "sessionName",           pMachine, SessionName);
    JSON_ADD_STRING(        rJson, "description",           pMachine, Description);
    JSON_ADD_STRING_ARRAY(  rJson, "groups",                pMachine, Groups);
    Bstr bstrOSTypeId;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(OSTypeId)(bstrOSTypeId.asOutParam()), hrcCheck);
    rJson.addBstr("OSTypeId", bstrOSTypeId.raw());
    ComPtr<IGuestOSType> pOSType;
    pVirtualBox->GetGuestOSType(bstrOSTypeId.raw(), pOSType.asOutParam()); /* Fails if the type isn't known. */
    if (pOSType.isNotNull())
        JSON_ADD_STRING(    rJson, "OSTypeDescription",     pOSType,  Description);
    else
        rJson.addNull("OSTypeDescription");
    JSON_ADD_STRING(        rJson, "hardwareUUID",          pMachine, HardwareUUID);
    JSON_ADD_STRING(        rJson, "settingsFilePath",      pMachine, SettingsFilePath);
    JSON_ADD_STRING(        rJson, "snapshotFolder",        pMachine, SnapshotFolder);
    JSON_ADD_STRING(        rJson, "logFolder",             pMachine, LogFolder);
    jsonAddEncryption(rJson, pMachine);

    /*
     * System.
     */
    JSON_ADD_ULONG(         rJson, "memorySize",            pMachine, MemorySize);
    JSON_ADD_ULONG(         rJson, "memoryBalloonSize",     pMachine, MemoryBalloonSize);
    JSON_ADD_BOOL(          rJson, "pageFusionEnabled",     pMachine, PageFusionEnabled);
    JSON_ADD_ULONG(         rJson, "CPUCount",              pMachine, CPUCount);
    JSON_ADD_ULONG(         rJson, "CPUExecutionCap",       pMachine, CPUExecutionCap);
    JSON_ADD_STRING(        rJson, "CPUProfile",            pMachine, CPUProfile);
    JSON_ADD_ULONG(         rJson, "CPUIDPortabilityLevel", pMachine, CPUIDPortabilityLevel);
    JSON_ADD_ENUM(          rJson, "paravirtProvider",      pMachine, ParavirtProvider, ParavirtProvider);
    ParavirtProvider_T enmEffParavirtProvider = ParavirtProvider_None;
    CHECK_ERROR2I_RET(pMachine, GetEffectiveParavirtProvider(&enmEffParavirtProvider), hrcCheck);
    rJson.addString("effectiveParavirtProvider", stringifyParavirtProvider(enmEffParavirtProvider));
    JSON_ADD_STRING_OR_NULL(rJson, "paravirtDebug",         pMachine, ParavirtDebug);
    JSON_ADD_ENUM(          rJson, "pointingHIDType",       pMachine, PointingHIDType,   PointingHIDType);
    JSON_ADD_ENUM(          rJson, "keyboardHIDType",       pMachine, KeyboardHIDType,   KeyboardHIDType);
    JSON_ADD_ENUM(          rJson, "VMProcessPriority",     pMachine, VMProcessPriority, VMProcPriority);
    JSON_ADD_STRING_OR_NULL(rJson, "defaultFrontend",       pMachine, DefaultFrontend);
    JSON_ADD_BOOL(          rJson, "autostartEnabled",      pMachine, AutostartEnabled);
    JSON_ADD_ULONG(         rJson, "autostartDelay",        pMachine, AutostartDelay);
    JSON_ADD_BOOL(          rJson, "teleporterEnabled",     pMachine, TeleporterEnabled);
    JSON_ADD_ULONG(         rJson, "teleporterPort",        pMachine, TeleporterPort);
    JSON_ADD_STRING_OR_NULL(rJson, "teleporterAddress",     pMachine, TeleporterAddress);
    JSON_ADD_STRING_OR_NULL(rJson, "teleporterPassword",    pMachine, TeleporterPassword);
    JSON_ADD_BOOL(          rJson, "tracingEnabled",        pMachine, TracingEnabled);
    JSON_ADD_STRING_OR_NULL(rJson, "tracingConfig",         pMachine, TracingConfig);
    JSON_ADD_BOOL(          rJson, "allowTracingToAccessVM", pMachine, AllowTracingToAccessVM);

    ComPtr<IPlatform> pPlatform;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(Platform)(pPlatform.asOutParam()), hrcCheck);
    ComPtr<IPlatformProperties> pPlatformProps;
    CHECK_ERROR2I_RET(pPlatform, COMGETTER(Properties)(pPlatformProps.asOutParam()), hrcCheck);
    HRESULT hrc = jsonAddPlatformAndFirmware(rJson, pMachine, pPlatform, pPlatformProps);
    if (FAILED(hrc))
        return hrc;

    ComPtr<IGraphicsAdapter> pGraphics;
    CHECK_ERROR2I_RET(pMachine, COMGETTER(GraphicsAdapter)(pGraphics.asOutParam()), hrcCheck);
    BOOL fAccelerate3D = FALSE;
    CHECK_ERROR2I_RET(pGraphics, IsFeatureEnabled(GraphicsFeature_Acceleration3D, &fAccelerate3D), hrcCheck);
    rJson.beginObject("graphicsAdapter");
    JSON_ADD_ENUM( rJson, "graphicsControllerType", pGraphics, GraphicsControllerType, GraphicsControllerType);
    JSON_ADD_ULONG(rJson, "VRAMSize",               pGraphics, VRAMSize);
    JSON_ADD_ULONG(rJson, "monitorCount",           pGraphics, MonitorCount);
    rJson.addBool("acceleration3D", fAccelerate3D != FALSE);
    rJson.endObject();

    /*
     * Devices and the rest.
     */
    hrc = jsonAddStorageControllers(rJson, pMachine);
    if (SUCCEEDED(hrc))
        hrc = jsonAddNetworkAdapters(rJson, pMachine);
    if (SUCCEEDED(hrc))
        hrc = jsonAddPorts(rJson, pMachine, pPlatformProps);
    if (SUCCEEDED(hrc))
        hrc = jsonAddAudioClipboardAndVrde(rJson, pMachine);
    if (SUCCEEDED(hrc))
        hrc = jsonAddUsbAndPci(rJson, pMachine);
    if (SUCCEEDED(hrc))
        hrc = jsonAddBandwidthGroups(rJson, pMachine);

    if (SUCCEEDED(hrc))
    {
        rJson.beginArray("sharedFolders");
        hrc = jsonAddSharedFoldersOf(rJson, pVirtualBox, "global");
        if (SUCCEEDED(hrc))
            hrc = jsonAddSharedFoldersOf(rJson, pMachine, "machine");
        ComPtr<IConsole> pConsole;
        if (SUCCEEDED(hrc) && pSession.isNotNull())
            pSession->COMGETTER(Console)(pConsole.asOutParam());
        if (SUCCEEDED(hrc) && pConsole.isNotNull())
            hrc = jsonAddSharedFoldersOf(rJson, pConsole, "transient");
        rJson.endArray();
    }

#ifdef VBOX_WITH_RECORDING
    if (SUCCEEDED(hrc))
        hrc = jsonAddRecordingSettings(rJson, pMachine);
#endif
    if (SUCCEEDED(hrc))
        hrc = jsonAddSnapshots(rJson, pMachine);
    if (SUCCEEDED(hrc))
        hrc = jsonAddConsole(rJson, pSession);

    rJson.endObject();
    return hrc;
}

/* vi: set tabstop=4 shiftwidth=4 expandtab: */
