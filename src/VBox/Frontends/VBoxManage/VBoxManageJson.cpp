/* $Id$ */
/** @file
 * VBoxManage - JSON document writer.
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
#include "VBoxManageJson.h"

#include <iprt/assert.h>
#include <iprt/errcore.h>
#include <iprt/stream.h>
#include <iprt/string.h>
#include <iprt/time.h>
#include <iprt/utf16.h>


JsonWriter::JsonWriter()
    : m_pszNextKey(NULL)
{
}


/**
 * Appends raw document text.
 */
void JsonWriter::append(const char *pch, size_t cch)
{
    /* RTCString grows in small fixed steps, so do larger ones here as the document can get big. */
    size_t const cbNeeded = m_strDoc.length() + cch + 1;
    if (cbNeeded > m_strDoc.capacity())
        m_strDoc.reserve(RT_MAX(cbNeeded, m_strDoc.capacity() * 2));
    m_strDoc.append(pch, cch);
}


/**
 * Starts a new line, indenting it according to the current nesting level.
 */
void JsonWriter::newLine()
{
    append(RT_STR_TUPLE("\n"));
    for (size_t i = 0; i < m_vecHasContent.size(); i++)
        append(RT_STR_TUPLE("  "));
}


/**
 * Appends one code point of a string value, escaping it if necessary.
 *
 * Everything outside the printable ASCII range is escaped, because standard output
 * is subject to conversion to the codeset of the current locale or console.  JSON
 * must be UTF-8, and sticking to ASCII yields the same valid document everywhere.
 */
void JsonWriter::appendCodePoint(RTUNICP uc)
{
    /* IPRT decodes 5 and 6 byte UTF-8 sequences too, but these cannot be expressed in JSON. */
    if (uc > 0x10ffff || (uc >= 0xd800 && uc <= 0xdfff))
        uc = 0xfffd;

    char szTmp[16];
    switch (uc)
    {
        case '"':  append(RT_STR_TUPLE("\\\"")); return;
        case '\\': append(RT_STR_TUPLE("\\\\")); return;
        case '\n': append(RT_STR_TUPLE("\\n")); return;
        case '\r': append(RT_STR_TUPLE("\\r")); return;
        case '\t': append(RT_STR_TUPLE("\\t")); return;
        default: break;
    }

    size_t cch;
    if (uc >= 0x20 && uc < 0x7f)
    {
        szTmp[0] = (char)uc;
        cch = 1;
    }
    else if (uc <= 0xffff)
        cch = RTStrPrintf(szTmp, sizeof(szTmp), "\\u%04x", uc);
    else
        cch = RTStrPrintf(szTmp, sizeof(szTmp), "\\u%04x\\u%04x",
                          0xd800 + ((uc - 0x10000) >> 10), 0xdc00 + ((uc - 0x10000) & 0x3ff));
    append(szTmp, cch);
}


/**
 * Appends a quoted string, replacing invalid UTF-8 sequences by U+FFFD.
 */
void JsonWriter::appendQuotedUtf8(const char *psz)
{
    append(RT_STR_TUPLE("\""));
    while (*psz)
    {
        RTUNICP uc;
        int vrc = RTStrGetCpEx(&psz, &uc); /* Advances on failure too. */
        appendCodePoint(RT_SUCCESS(vrc) ? uc : 0xfffd);
    }
    append(RT_STR_TUPLE("\""));
}


/**
 * Does the separator, indentation and member name bits for a new value.
 */
void JsonWriter::beginValue(const char *pszKey)
{
    if (!pszKey)
        pszKey = m_pszNextKey;
    m_pszNextKey = NULL;

    if (m_vecHasContent.size() > 0)
    {
        if (m_vecHasContent.back())
            append(RT_STR_TUPLE(","));
        m_vecHasContent.back() = true;
        newLine();
    }

    if (pszKey)
    {
        appendQuotedUtf8(pszKey);
        append(RT_STR_TUPLE(": "));
    }
}


void JsonWriter::beginContainer(const char *pszKey, char chOpen)
{
    beginValue(pszKey);
    append(&chOpen, 1);
    m_vecHasContent.push_back(false);
}


void JsonWriter::endContainer(char chClose)
{
    AssertReturnVoid(m_vecHasContent.size() > 0);
    bool const fHasContent = m_vecHasContent.back();
    m_vecHasContent.pop_back();
    if (fHasContent)
        newLine();
    append(&chClose, 1);
}


void JsonWriter::beginObject(const char *pszKey /*= NULL*/)
{
    beginContainer(pszKey, '{');
}


void JsonWriter::endObject()
{
    endContainer('}');
}


void JsonWriter::beginArray(const char *pszKey /*= NULL*/)
{
    beginContainer(pszKey, '[');
}


void JsonWriter::endArray()
{
    endContainer(']');
}


void JsonWriter::addNull(const char *pszKey)
{
    beginValue(pszKey);
    append(RT_STR_TUPLE("null"));
}


void JsonWriter::addBool(const char *pszKey, bool fValue)
{
    beginValue(pszKey);
    if (fValue)
        append(RT_STR_TUPLE("true"));
    else
        append(RT_STR_TUPLE("false"));
}


void JsonWriter::addSigned(const char *pszKey, int64_t iValue)
{
    beginValue(pszKey);
    char szTmp[32];
    append(szTmp, RTStrPrintf(szTmp, sizeof(szTmp), "%RI64", iValue));
}


void JsonWriter::addUnsigned(const char *pszKey, uint64_t uValue)
{
    beginValue(pszKey);
    char szTmp[32];
    append(szTmp, RTStrPrintf(szTmp, sizeof(szTmp), "%RU64", uValue));
}


/**
 * Adds an UTF-8 string value.
 *
 * @param   pszKey      The member name, NULL if array.
 * @param   pszValue    The string.  NULL is turned into a JSON null.
 */
void JsonWriter::addString(const char *pszKey, const char *pszValue)
{
    if (!pszValue)
        addNull(pszKey);
    else
    {
        beginValue(pszKey);
        appendQuotedUtf8(pszValue);
    }
}


/**
 * Adds an API string value, replacing invalid UTF-16 sequences by U+FFFD.
 *
 * @param   pszKey      The member name, NULL if array.
 * @param   pwszValue   The string.  NULL is the same as an empty string.
 */
void JsonWriter::addBstr(const char *pszKey, CBSTR pwszValue)
{
    beginValue(pszKey);
    append(RT_STR_TUPLE("\""));
    if (pwszValue)
    {
        PCRTUTF16 pwsz = (PCRTUTF16)pwszValue;
        while (*pwsz)
        {
            RTUNICP uc;
            int vrc = RTUtf16GetCpEx(&pwsz, &uc); /* Advances on failure too. */
            appendCodePoint(RT_SUCCESS(vrc) ? uc : 0xfffd);
        }
    }
    append(RT_STR_TUPLE("\""));
}


/**
 * Adds an API string value where an empty string means not set.
 *
 * @param   pszKey      The member name, NULL if array.
 * @param   pwszValue   The string.  NULL and empty strings are turned into a JSON
 *                      null.
 */
void JsonWriter::addBstrOrNull(const char *pszKey, CBSTR pwszValue)
{
    if (pwszValue && *pwszValue)
        addBstr(pszKey, pwszValue);
    else
        addNull(pszKey);
}


/**
 * Adds a timestamp as an ISO-8601 string (UTC).
 *
 * @param   pszKey          The member name, NULL if array.
 * @param   cMsSinceEpoch   Milliseconds since the unix epoch.  Zero means not set
 *                          and is turned into a JSON null.
 */
void JsonWriter::addTimeMs(const char *pszKey, int64_t cMsSinceEpoch)
{
    char       szTmp[RTTIME_STR_LEN];
    RTTIMESPEC TimeSpec;
    if (   cMsSinceEpoch != 0
        && RTTimeSpecToString(RTTimeSpecSetMilli(&TimeSpec, cMsSinceEpoch), szTmp, sizeof(szTmp)))
        addString(pszKey, szTmp);
    else
        addNull(pszKey);
}


/**
 * Writes the completed document to standard output.
 *
 * @returns VBox status code.
 */
int JsonWriter::writeToStdOut()
{
    AssertReturn(m_vecHasContent.size() == 0, VERR_WRONG_ORDER);
    append(RT_STR_TUPLE("\n"));
    int vrc = RTStrmWrite(g_pStdOut, m_strDoc.c_str(), m_strDoc.length());
    if (RT_SUCCESS(vrc))
        vrc = RTStrmFlush(g_pStdOut);
    return vrc;
}


/**
 * Adds an array of strings.
 *
 * @param   rJson       The JSON writer.
 * @param   pszKey      The member name, NULL if array.
 * @param   aValues     The strings.
 */
void jsonAddStringArray(JsonWriter &rJson, const char *pszKey, const com::SafeArray<BSTR> &aValues)
{
    rJson.beginArray(pszKey);
    for (size_t i = 0; i < aValues.size(); i++)
        rJson.addBstr(NULL, aValues[i]);
    rJson.endArray();
}


/**
 * Adds an object made from the name and value arrays typically returned by
 * GetProperties() methods.
 *
 * @param   rJson       The JSON writer.
 * @param   pszKey      The member name, NULL if array.
 * @param   aNames      The property names.
 * @param   aValues     The property values.  Missing ones are turned into null.
 */
void jsonAddStringMap(JsonWriter &rJson, const char *pszKey, const com::SafeArray<BSTR> &aNames,
                      const com::SafeArray<BSTR> &aValues)
{
    rJson.beginObject(pszKey);
    for (size_t i = 0; i < aNames.size(); i++)
    {
        com::Utf8Str const strName(aNames[i]);
        if (i < aValues.size())
            rJson.addBstr(strName.c_str(), aValues[i]);
        else
            rJson.addNull(strName.c_str());
    }
    rJson.endObject();
}

/* vi: set tabstop=4 shiftwidth=4 expandtab: */
