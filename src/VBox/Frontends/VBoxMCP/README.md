# VBoxMCP: an MCP server for VirtualBox (read-only prototype)

`vboxmcp.py` lets AI agents and other [Model Context Protocol](https://modelcontextprotocol.io)
clients look at VirtualBox VMs. It is an ordinary Main API client, like
VBoxManage, and is started by the MCP client, talking to it over stdin/stdout.
It does not listen on the network.

## Tools

| Tool            | What it does                                                             |
|-----------------|--------------------------------------------------------------------------|
| `vm_list`       | Lists the VMs the server may access, with their state                    |
| `vm_info`       | Shows configuration, storage, network, snapshots, Guest Additions status |
| `vm_screenshot` | Takes a PNG screenshot of a running or paused VM, scaled down if needed  |
| `vm_log`        | Reads the last lines of a VM log, optionally filtered by text            |

## Running it

Say which VMs the client may access, either with `--vm <name|uuid>` (can be
repeated) or with `--all-vms`. There is no default. Names are translated to
UUIDs once at startup, so renaming another VM later doesn't give access to it.

Python 3 and the VirtualBox Python bindings are needed, nothing else. Point
`VBOX_PROGRAM_PATH` at the VirtualBox directory if the bindings aren't installed
as a Python package, e.g. when running from a build tree. Example for Claude Code:

```bash
claude mcp add virtualbox -e VBOX_PROGRAM_PATH=$PWD/out/linux.amd64/release/bin -- python3 $PWD/src/VBox/Frontends/VBoxMCP/vboxmcp.py --vm my-vm
```

With `VBOX_PROGRAM_PATH` set, the bindings in its `sdk` directory are used in
preference to installed ones, so that the versions match. Each tool call is logged to stderr.

## Building and testing

The script is only installed by the build when `VBOX_WITH_VBOXMCP=1` is set,
e.g. in `LocalConfig.kmk`. It is not part of any installer.

The testcase uses a fake Main API and runs anywhere:

```bash
python3 src/VBox/Frontends/VBoxMCP/testcase/tstvboxmcp.py
```

## Security notes

- **Guests are hostile.** A guest controls what is on its screen and can
  influence its log, and may try to use this to give the AI model instructions
  (prompt injection). The tool descriptions tell the model not to follow them,
  but that is not a guarantee. What limits the damage is that the tools are
  read-only and restricted to the VMs you selected. Take into account what
  *other* tools the same agent has.
- Screenshots and logs are sent to the MCP client, and from there usually to an
  AI service. Screens may show confidential data, and logs contain host details
  such as paths and hardware information.
- Only the VM selection is enforced here. The server runs as the user and does not
  protect VMs against an agent which can also run commands such as VBoxManage.
- `vm_screenshot` and `vm_info` briefly take a shared session lock on a running
  VM, as VBoxManage does.

## Limitations

- Requests are handled one at a time, so a hanging VM process blocks the server.
- VBoxSVC keeps running for as long as the server does.
- If VBoxSVC dies, the MCP server has to be restarted. XPCOM clients cannot
  reconnect.
- Only tested on Linux. Windows (COM) and macOS are untested.
- Supports MCP revisions 2026-07-28, 2025-11-25 and 2025-06-18.
