#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# $Id$
"""
Testcase for the VirtualBox MCP server.

Uses a fake Main API, so neither VirtualBox nor its bindings are needed.
"""

__copyright__ = \
"""
Copyright (C) 2026 Oracle and/or its affiliates.

This file is part of VirtualBox base platform packages, as
available from https://www.virtualbox.org.

This program is free software; you can redistribute it and/or
modify it under the terms of the GNU General Public License
as published by the Free Software Foundation, in version 3 of the
License.

This program is distributed in the hope that it will be useful, but
WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program; if not, see <https://www.gnu.org/licenses>.

SPDX-License-Identifier: GPL-3.0-only
"""

# Standard Python imports.
import io
import json
import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
import vboxmcp # pylint: disable=wrong-import-position


g_ksIdOne    = '11111111-1111-1111-1111-111111111111'
g_ksIdTwo    = '22222222-2222-2222-2222-222222222222'
g_ksIdBroken = '33333333-3333-3333-3333-333333333333'

g_dModernMeta = { vboxmcp.g_ksMetaVersion: '2026-07-28', vboxmcp.g_ksMetaClientCaps: {} }


class FakeObj(object):
    """ An object with the given attributes. """
    def __init__(self, **dAttribs):
        self.__dict__.update(dAttribs)


class FakeConstants(object):
    """ The few constants needed, including the pseudo-states. """
    ddEnums = {
        'MachineState': { 'PoweredOff': 1, 'Running': 6, 'FirstOnline': 6, 'Paused': 7, 'LastOnline': 19 },
        'SessionType': { 'WriteLock': 1, 'Shared': 3 },
        'GuestMonitorStatus': { 'Disabled': 0, 'Enabled': 1 },
        'BitmapFormat': { 'PNG': 0x20474e50 },
    }

    def __getattr__(self, sName):
        sEnum, sValue = sName.split('_')
        return self.ddEnums[sEnum][sValue]

    def all_values(self, sEnum): # pylint: disable=invalid-name
        """ See VirtualBoxReflectionInfo. """
        return self.ddEnums[sEnum]


class FakeSession(object):
    """ ISession """
    def __init__(self, iType, oDisplay):
        self.type      = iType
        self.console   = FakeObj(display = oDisplay)
        self.cUnlocked = 0

    def unlockMachine(self):
        """ See API. """
        self.cUnlocked += 1


class FakeDisplay(object):
    """ IDisplay """
    tResolution = (1920, 1080, 32, 0, 0, 1)

    def getScreenResolution(self, _iScreen):
        """ See API. """
        return self.tResolution

    def takeScreenShotToArray(self, _iScreen, cx, cy, _enmFormat):
        """ See API. """
        return b'PNG %dx%d' % (cx, cy)


class FakeMachine(object):
    """ IMachine """
    OSTypeId        = 'Debian_64'
    graphicsAdapter = FakeObj(monitorCount = 1)

    def __init__(self, sId, sName, iState = 1, abLog = b''):
        self.id         = sId
        self.name       = sName
        self.state      = iState
        self.abLog      = abLog
        self.accessible = sName is not None
        self.accessError = FakeObj(text = 'Broken settings')

    def queryLogFilename(self, iLog):
        """ See API. """
        return 'VBox.log' if iLog == 0 else ''

    def readLog(self, _iLog, offLog, cb):
        """ See API. """
        return self.abLog[offLog : offLog + min(cb, 1000)]


class FakeManager(object):
    """ vboxapi.VirtualBoxManager """
    def __init__(self, aoMachines):
        self.constants  = FakeConstants()
        self.aoMachines = aoMachines
        self.oSession   = FakeSession(3, FakeDisplay())

    def getVirtualBox(self):
        """ See VirtualBoxManager. """
        return self

    def findMachine(self, sVm):
        """ IVirtualBox::findMachine """
        return [oMachine for oMachine in self.aoMachines if sVm in (oMachine.id, oMachine.name)][0]

    def getArray(self, _oObj, _sAttrib):
        """ See VirtualBoxManager. """
        return self.aoMachines

    def openMachineSession(self, _oMachine, fPermitSharing):
        """ See VirtualBoxManager. """
        assert fPermitSharing
        return self.oSession

    def xcptIsOurXcptKind(self, _oXcpt):
        """ See VirtualBoxManager. """
        return False


class TestBase(unittest.TestCase):
    """ Common setup. """

    def setUp(self):
        vboxmcp.logMsg = lambda _sMsg: None
        abLog = b''.join(b'line %d\r\n' % (i,) for i in range(5000)) + b'evil \x1b[31m\xff tail'
        self.oMgr = FakeManager([FakeMachine(g_ksIdOne, 'one', 6, abLog), FakeMachine(g_ksIdTwo, 'two'),
                                 FakeMachine(g_ksIdBroken, None)])
        self.startServer(None)

    def startServer(self, asVmIds):
        """ Creates a new server instance. """
        oBackend = vboxmcp.VBoxBackend(self.oMgr, asVmIds)
        self.oServer = vboxmcp.McpServer(vboxmcp.createTools(oBackend), oBackend.errorText)

    def send(self, *aoMsgs):
        """ Sends messages (bytes or JSON) and returns the responses. """
        abInput = b''.join((oMsg if isinstance(oMsg, bytes) else json.dumps(oMsg).encode()) + b'\n' for oMsg in aoMsgs)
        oOutput = io.BytesIO()
        self.oServer.run(io.BytesIO(abInput), oOutput)
        return [json.loads(abLine) for abLine in oOutput.getvalue().splitlines()]

    def request(self, sMethod, dParams = None, dMeta = None):
        """ Does a request following the stateless protocol, returns the response. """
        dParams = dict(dParams or {}, _meta = g_dModernMeta if dMeta is None else dMeta)
        return self.send({ 'jsonrpc': '2.0', 'id': 1, 'method': sMethod, 'params': dParams })[0]

    def call(self, sTool, **dArgs):
        """ Calls a tool, returns the result. """
        return self.request('tools/call', { 'name': sTool, 'arguments': dArgs })['result']

    def callFails(self, sExpect, sTool, **dArgs):
        """ Calls a tool, expecting it to fail with the given text in the error message. """
        dResult = self.call(sTool, **dArgs)
        self.assertTrue(dResult.get('isError'))
        self.assertIn(sExpect, dResult['content'][0]['text'])


class TestProtocol(TestBase):
    """ Protocol tests. """

    def testDiscover(self):
        """ Stateless protocol discovery. """
        dResult = self.request('server/discover')['result']
        self.assertEqual(dResult['supportedVersions'], ['2026-07-28'])
        self.assertEqual(dResult['resultType'], 'complete')
        self.assertIn('ttlMs', dResult)
        self.assertIn('cacheScope', dResult)

    def testToolsListIsReadOnly(self):
        """ All the tools must be marked read-only. """
        dResult = self.request('tools/list')['result']
        self.assertEqual([dTool['name'] for dTool in dResult['tools']], ['vm_list', 'vm_info', 'vm_screenshot', 'vm_log'])
        for dTool in dResult['tools']:
            self.assertTrue(dTool['annotations']['readOnlyHint'])

    def testVersionErrors(self):
        """ Bad or missing version info. """
        dError = self.request('tools/list', dMeta = dict(g_dModernMeta, **{ vboxmcp.g_ksMetaVersion: '1900-01-01' }))['error']
        self.assertEqual((dError['code'], dError['data']),
                         (-32022, { 'supported': ['2026-07-28'], 'requested': '1900-01-01' }))
        self.assertEqual(self.request('tools/list', dMeta = {})['error']['code'], -32602)
        self.assertEqual(self.request('tools/list', dMeta = { vboxmcp.g_ksMetaVersion: '2026-07-28' })['error']['code'], -32602)

    def testLegacyClient(self):
        """ The older initialize handshake. """
        aoResponses = self.send(
            { 'jsonrpc': '2.0', 'id': 'a', 'method': 'initialize', 'params': { 'protocolVersion': '2025-06-18' } },
            { 'jsonrpc': '2.0', 'method': 'notifications/initialized' },
            { 'jsonrpc': '2.0', 'id': 'b', 'method': 'tools/list' },
            { 'jsonrpc': '2.0', 'id': 'c', 'method': 'ping' })
        self.assertEqual([dResponse['id'] for dResponse in aoResponses], ['a', 'b', 'c'])
        self.assertEqual(aoResponses[0]['result']['protocolVersion'], '2025-06-18')
        self.assertEqual(list(aoResponses[1]['result']), ['tools'])
        self.assertEqual(aoResponses[2]['result'], {})

    def testLegacyUnknownVersion(self):
        """ An unknown version in the initialize handshake gets the newest we support. """
        dResult = self.send({ 'jsonrpc': '2.0', 'id': 1, 'method': 'initialize', 'params': { 'protocolVersion': '1' } })[0]
        self.assertEqual(dResult['result']['protocolVersion'], '2025-11-25')

    def testBadMessages(self):
        """ Bad messages are answered with errors and don't stop the server. """
        aoResponses = self.send(b'{', b'\xff', b'[' * 100000, b'[]', b'', b'x' * (vboxmcp.g_kcbMaxMessage * 2),
                                { 'jsonrpc': '2.0', 'id': None, 'method': 'ping' },
                                { 'jsonrpc': '2.0', 'id': True, 'method': 'ping' },
                                { 'jsonrpc': '2.0', 'id': 1, 'method': 'ping', 'params': [] },
                                { 'jsonrpc': '2.0', 'id': 2, 'method': 'ping' })
        self.assertEqual([dResponse.get('error', {}).get('code') for dResponse in aoResponses],
                         [-32700, -32700, -32700, -32600, -32700, -32600, -32600, -32602, None])

    def testUnknownToolAndMethod(self):
        """ Unknown names are protocol errors. """
        self.assertEqual(self.request('tools/call', { 'name': 'vm_delete' })['error']['code'], -32602)
        self.assertEqual(self.request('tools/call', { 'name': 'vm_list', 'arguments': [] })['error']['code'], -32602)
        self.assertEqual(self.request('resources/list')['error']['code'], -32601)

    def testBadArguments(self):
        """ Bad arguments are tool errors. """
        self.callFails('Missing required argument: vm', 'vm_info')
        self.callFails('Unknown argument: force', 'vm_info', vm = 'one', force = True)
        self.callFails('must be a string', 'vm_info', vm = 1)
        self.callFails('must be an integer', 'vm_log', vm = 'one', lines = True)
        self.callFails('must be between 1 and 2000', 'vm_log', vm = 'one', lines = 2001)


class TestTools(TestBase):
    """ Tool tests. """

    def testList(self):
        """ The list includes inaccessible VMs and uses real state names. """
        adVms = self.call('vm_list')['structuredContent']['vms']
        self.assertEqual([dVm['id'] for dVm in adVms], [g_ksIdOne, g_ksIdTwo, g_ksIdBroken])
        self.assertEqual(adVms[0]['state'], 'Running')
        self.assertEqual(adVms[2]['error'], 'Broken settings')

    def testAllowList(self):
        """ VMs not on the list are indistinguishable from ones which don't exist. """
        self.startServer(vboxmcp.VBoxBackend.resolveAllowedVms(self.oMgr, ['two']))
        self.assertEqual([dVm['name'] for dVm in self.call('vm_list')['structuredContent']['vms']], ['two'])
        for sVm in ('one', g_ksIdOne, 'nonexisting'):
            for sTool in ('vm_info', 'vm_screenshot', 'vm_log'):
                self.callFails('No such VM, or access to it is not allowed: ' + sVm, sTool, vm = sVm)

    def testAllowListSticksToUuid(self):
        """ Renaming another VM to an allowed name doesn't give access to it. """
        self.startServer(vboxmcp.VBoxBackend.resolveAllowedVms(self.oMgr, ['two']))
        self.oMgr.aoMachines[0].name, self.oMgr.aoMachines[1].name = 'two', 'renamed'
        self.callFails('No such VM', 'vm_log', vm = 'two')
        self.assertNotIn('isError', self.call('vm_log', vm = 'renamed'))

    def testLog(self):
        """ Tailing, filtering and cleaning up of logs. """
        self.assertEqual(self.call('vm_log', vm = 'one', lines = 2)['content'][1]['text'], 'line 4999\nevil [31m\ufffd tail')
        dResult = self.call('vm_log', vm = 'one', lines = 3, contains = 'LINE 12')
        self.assertIn('last 3 of 111 matching lines', dResult['content'][0]['text'])
        self.assertEqual(dResult['content'][1]['text'], 'line 1297\nline 1298\nline 1299')
        self.callFails('no log file number 1', 'vm_log', vm = 'one', log = 1)

    def testLogLimits(self):
        """ Long lines are truncated, and the newest lines are kept if there's too much. """
        self.oMgr.aoMachines[0].abLog = b''.join(b'%04d' % (i,) + b'x' * 5000 + b'\n' for i in range(200))
        asLines = self.call('vm_log', vm = 'one', lines = 200)['content'][1]['text'].split('\n')
        self.assertTrue(asLines[-1].startswith('0199') and asLines[-1].endswith('[line truncated]'))
        self.assertLessEqual(sum(len(sLine) + 1 for sLine in asLines), vboxmcp.g_kcchLogMaxOutput)

    def testScreenshot(self):
        """ Screenshots are scaled and the session is closed. """
        dResult = self.call('vm_screenshot', vm = 'one', max_size = 960)
        self.assertEqual(dResult['content'][1], { 'type': 'image', 'mimeType': 'image/png', 'data': 'UE5HIDk2MHg1NDA=' })
        self.assertEqual(self.oMgr.oSession.cUnlocked, 1)

    def testScreenshotErrors(self):
        """ Various screenshot problems, none of which may leak the session. """
        self.callFails('not running (state: PoweredOff)', 'vm_screenshot', vm = 'two')
        self.callFails('numbered from 0', 'vm_screenshot', vm = 'one', screen = 1)
        self.assertEqual(self.oMgr.oSession.cUnlocked, 0)
        self.oMgr.oSession.console.display.tResolution = (0, 0, 0, 0, 0, 1)
        self.callFails('currently off', 'vm_screenshot', vm = 'one')
        self.assertEqual(self.oMgr.oSession.cUnlocked, 1)

    def testServiceGone(self):
        """ The API returns None instead of IVirtualBox after VBoxSVC died. """
        self.oMgr.getVirtualBox = lambda: None
        self.callFails('restart this MCP server', 'vm_list')

    def testNoWriteLock(self):
        """ When getting the write lock because the VM just stopped, it must be dropped. """
        self.oMgr.oSession.type = 1
        self.callFails('not running', 'vm_screenshot', vm = 'one')
        self.assertEqual(self.oMgr.oSession.cUnlocked, 1)


if __name__ == '__main__':
    unittest.main()
