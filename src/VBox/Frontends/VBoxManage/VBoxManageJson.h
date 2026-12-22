/* $Id$ */
/** @file
 * VBoxManageJson.h - JSON output for VBoxManage.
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

#ifndef VBOX_INCLUDED_SRC_VBoxManage_VBoxManageJson_h
#define VBOX_INCLUDED_SRC_VBoxManage_VBoxManageJson_h
#ifndef RT_WITHOUT_PRAGMA_ONCE
# pragma once
#endif

#include <VBox/com/com.h>
#include <VBox/com/array.h>
#include <VBox/com/errorprint.h>
#include <VBox/com/ptr.h>
#include <VBox/com/string.h>
#include <VBox/com/VirtualBox.h>

#include <iprt/cpp/ministring.h>

#include <vector>


/** @page pg_vboxmanage_json    VBoxManage JSON output
 *
 * The rules for the output of the --json option:
 *  -# Object member names are the attribute names used by VirtualBox.xidl
 *     whenever the value stems from an API attribute.
 *  -# Enum values are the untranslated value names used by VirtualBox.xidl, see
 *     StringifyEnums.h.
 *  -# API numbers are JSON numbers in the unit used by the API, and API booleans
 *     are JSON booleans.
 *  -# Timestamps are ISO-8601 strings in UTC.
 *  -# Values which do not apply or are not available are null.
 *  -# Nothing is translated.
 *  -# Nothing but the document is written to standard output, and only when all of
 *     the information could be retrieved.  Errors go to standard error.
 *
 * Adding object members is a compatible change.  Renaming, removing or changing
 * the type of existing ones is not, as scripts depend on them.
 */


/**
 * Simple JSON document writer.
 *
 * The document is collected in memory so that a failure half way through won't
 * leave the consumer with a truncated document, see writeToStdOut().
 *
 * The @a pszKey parameters give the member name when adding to an object and must
 * be NULL when adding to an array.
 */
class JsonWriter
{
public:
    JsonWriter();

    void beginObject(const char *pszKey = NULL);
    void endObject();
    void beginArray(const char *pszKey = NULL);
    void endArray();

    void addNull(const char *pszKey);
    void addBool(const char *pszKey, bool fValue);
    void addSigned(const char *pszKey, int64_t iValue);
    void addUnsigned(const char *pszKey, uint64_t uValue);
    void addString(const char *pszKey, const char *pszValue);
    void addBstr(const char *pszKey, CBSTR pwszValue);
    void addBstrOrNull(const char *pszKey, CBSTR pwszValue);
    void addTimeMs(const char *pszKey, int64_t cMsSinceEpoch);

    /**
     * Sets the member name to use for the next value that is added without one.
     *
     * This is for embedding the output of a function producing a complete value.
     *
     * @param   pszKey      The member name. Must remain valid till it's used.
     */
    void setNextKey(const char *pszKey) { m_pszNextKey = pszKey; }

    int  writeToStdOut();

private:
    void beginValue(const char *pszKey);
    void beginContainer(const char *pszKey, char chOpen);
    void endContainer(char chClose);
    void newLine();
    void append(const char *pch, size_t cch);
    void appendCodePoint(RTUNICP uc);
    void appendQuotedUtf8(const char *psz);

    /** The document. */
    RTCString         m_strDoc;
    /** Stack with one entry per open container, set if it has any content. */
    std::vector<bool> m_vecHasContent;
    /** See setNextKey(). */
    const char       *m_pszNextKey;

    /* Not copyable. */
    JsonWriter(const JsonWriter &);
    JsonWriter &operator=(const JsonWriter &);
};


/** @name JSON_ADD_XXX - Adds a COM attribute, returning the status on failure.
 * @{ */
#define JSON_ADD_PROP_WORKER(a_pObj, a_Prop, a_Type, a_AddStmt) \
    do { \
        a_Type Value = (a_Type)0; \
        CHECK_ERROR2I_RET(a_pObj, COMGETTER(a_Prop)(&Value), hrcCheck); \
        a_AddStmt; \
    } while (0)
#define JSON_ADD_BOOL(a_rJson, a_pszKey, a_pObj, a_Prop) \
    JSON_ADD_PROP_WORKER(a_pObj, a_Prop, BOOL, (a_rJson).addBool(a_pszKey, Value != FALSE))
#define JSON_ADD_USHORT(a_rJson, a_pszKey, a_pObj, a_Prop) \
    JSON_ADD_PROP_WORKER(a_pObj, a_Prop, USHORT, (a_rJson).addUnsigned(a_pszKey, Value))
#define JSON_ADD_ULONG(a_rJson, a_pszKey, a_pObj, a_Prop) \
    JSON_ADD_PROP_WORKER(a_pObj, a_Prop, ULONG, (a_rJson).addUnsigned(a_pszKey, Value))
#define JSON_ADD_LONG(a_rJson, a_pszKey, a_pObj, a_Prop) \
    JSON_ADD_PROP_WORKER(a_pObj, a_Prop, LONG, (a_rJson).addSigned(a_pszKey, Value))
#define JSON_ADD_LONG64(a_rJson, a_pszKey, a_pObj, a_Prop) \
    JSON_ADD_PROP_WORKER(a_pObj, a_Prop, LONG64, (a_rJson).addSigned(a_pszKey, Value))
/** LONG64 attribute holding milliseconds since the unix epoch. */
#define JSON_ADD_TIME(a_rJson, a_pszKey, a_pObj, a_Prop) \
    JSON_ADD_PROP_WORKER(a_pObj, a_Prop, LONG64, (a_rJson).addTimeMs(a_pszKey, Value))
/** The caller must include StringifyEnums.h. */
#define JSON_ADD_ENUM(a_rJson, a_pszKey, a_pObj, a_Prop, a_Enum) \
    JSON_ADD_PROP_WORKER(a_pObj, a_Prop, RT_CONCAT(a_Enum,_T), \
                         (a_rJson).addString(a_pszKey, RT_CONCAT(stringify,a_Enum)(Value)))
#define JSON_ADD_STRING(a_rJson, a_pszKey, a_pObj, a_Prop) \
    do { \
        com::Bstr bstrValue; \
        CHECK_ERROR2I_RET(a_pObj, COMGETTER(a_Prop)(bstrValue.asOutParam()), hrcCheck); \
        (a_rJson).addBstr(a_pszKey, bstrValue.raw()); \
    } while (0)
/** String attribute where an empty string means not set. */
#define JSON_ADD_STRING_OR_NULL(a_rJson, a_pszKey, a_pObj, a_Prop) \
    do { \
        com::Bstr bstrValue; \
        CHECK_ERROR2I_RET(a_pObj, COMGETTER(a_Prop)(bstrValue.asOutParam()), hrcCheck); \
        (a_rJson).addBstrOrNull(a_pszKey, bstrValue.raw()); \
    } while (0)
#define JSON_ADD_STRING_ARRAY(a_rJson, a_pszKey, a_pObj, a_Prop) \
    do { \
        com::SafeArray<BSTR> aValues; \
        CHECK_ERROR2I_RET(a_pObj, COMGETTER(a_Prop)(ComSafeArrayAsOutParam(aValues)), hrcCheck); \
        jsonAddStringArray(a_rJson, a_pszKey, aValues); \
    } while (0)
/** Array of enum values.  Zero entries are skipped, as that's how unset flags are
 * returned by attributes like IMedium::variant.
 * The caller must include StringifyEnums.h. */
#define JSON_ADD_ENUM_ARRAY(a_rJson, a_pszKey, a_pObj, a_Prop, a_Enum) \
    do { \
        com::SafeArray<RT_CONCAT(a_Enum,_T)> aValues; \
        CHECK_ERROR2I_RET(a_pObj, COMGETTER(a_Prop)(ComSafeArrayAsOutParam(aValues)), hrcCheck); \
        (a_rJson).beginArray(a_pszKey); \
        for (size_t iValue = 0; iValue < aValues.size(); iValue++) \
            if ((int)aValues[iValue] != 0) \
                (a_rJson).addString(NULL, RT_CONCAT(stringify,a_Enum)(aValues[iValue])); \
        (a_rJson).endArray(); \
    } while (0)
/** @} */

/* VBoxManageJson.cpp */
void    jsonAddStringArray(JsonWriter &rJson, const char *pszKey, const com::SafeArray<BSTR> &aValues);
void    jsonAddStringMap(JsonWriter &rJson, const char *pszKey, const com::SafeArray<BSTR> &aNames,
                         const com::SafeArray<BSTR> &aValues);

/* VBoxManageInfoJson.cpp */
HRESULT jsonVMInfo(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, const ComPtr<IMachine> &pMachine,
                   const ComPtr<ISession> &pSession, bool fLong);

/** Adds the members common to IUSBDeviceFilter and IHostUSBDeviceFilter. */
template<class FilterType>
HRESULT jsonAddUsbFilterMembers(JsonWriter &rJson, const ComPtr<FilterType> &pFilter)
{
    JSON_ADD_STRING(rJson, "name",         pFilter, Name);
    JSON_ADD_BOOL(  rJson, "active",       pFilter, Active);
    JSON_ADD_STRING(rJson, "vendorId",     pFilter, VendorId);
    JSON_ADD_STRING(rJson, "productId",    pFilter, ProductId);
    JSON_ADD_STRING(rJson, "revision",     pFilter, Revision);
    JSON_ADD_STRING(rJson, "manufacturer", pFilter, Manufacturer);
    JSON_ADD_STRING(rJson, "product",      pFilter, Product);
    JSON_ADD_STRING(rJson, "serialNumber", pFilter, SerialNumber);
    JSON_ADD_STRING(rJson, "port",         pFilter, Port);
    return S_OK;
}

/* VBoxManageListJson.cpp */
HRESULT jsonListVMs(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fRunningOnly, bool fLong, bool fSorted);
HRESULT jsonListGuestOSTypes(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fSorted,
                             PlatformArchitecture_T enmFilterByPlatformArch);
HRESULT jsonListGuestOSSubtypes(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListHostOpticalAndFloppyDrives(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, DeviceType_T enmType);
HRESULT jsonListInternalNetworks(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListNetworkInterfaces(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fBridged);
#ifdef VBOX_WITH_VMNET
HRESULT jsonListHostOnlyNetworks(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
#endif
#ifdef VBOX_WITH_CLOUD_NET
HRESULT jsonListCloudNetworks(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
#endif
HRESULT jsonListHostInfo(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListHostCpuIDs(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListHddBackends(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListMedia(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, DeviceType_T enmType);
HRESULT jsonListUsbHost(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListUsbFilters(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListSystemProperties(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
#ifdef VBOX_WITH_UPDATE_AGENT
HRESULT jsonListUpdateAgents(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
#endif
HRESULT jsonListDhcpServers(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListExtensionPacks(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListGroups(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListNATNetworks(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fSorted);
HRESULT jsonListVideoInputDevices(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListScreenShotFormats(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListCloudProviders(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListCloudProfiles(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fLong);
HRESULT jsonListCPUProfiles(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fSorted);
HRESULT jsonListHostDrives(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListExecutionEngines(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox);
HRESULT jsonListHostPciDevices(JsonWriter &rJson, const ComPtr<IVirtualBox> &pVirtualBox, bool fLong);

#endif /* !VBOX_INCLUDED_SRC_VBoxManage_VBoxManageJson_h */
