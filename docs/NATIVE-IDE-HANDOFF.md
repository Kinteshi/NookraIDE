# Native IDE (Track B) — handoff

Last updated: 2026-12-06 (UTC). Read this first when resuming. The batch plan and its status are in [NATIVE-IDE-BATCHES.md](NATIVE-IDE-BATCHES.md). Scope decisions are in
[NATIVE-ANDROID-IDE-SPEC.md](NATIVE-ANDROID-IDE-SPEC.md) under "Scope reset (2026-10-23)". How work is done here (Material You,
the engine seam, batches, testing on the device) is in [CONTRIBUTING.md](../CONTRIBUTING.md). For agents: how to work with the maintainer, the device's hard rules and the lessons so far are in [AGENT-GUIDE.md](AGENT-GUIDE.md).

## Current state (2026-12-06)

* **Rebrand and publication:** Nookra IDE replaces QuireCode, with the Collected fragments icon. Batch 87 changed the
  app ID, daemon command and configuration path. The sanitized `Kinteshi/NookraIDE` repository is public; the
  `Kinteshi/NookraIDE-private-archive` remains private. The new app is a separate Android installation; its old private
  data does not transfer automatically. The maintainer confirmed trademark clearance on 11-22.
* **Progress:** **batches 90–92** moved to Aardink 0.12.1 with the Git change lane, improved transport and notebook image
  responsiveness, and added native Plotly charts. **Batch 93** rechecked Compose 1.13 on the tablet: all five golden
  and accessibility scenarios passed. Remaining physical or guest-specific checks are tracked under A21 and A22.
  **Batch 94** added native Markdown file previews and full-screen native Plotly with PNG export; **batch 95** moved
  the single-file Git diff dialog to Aardink; **batch 96** requests visible semantic tokens from servers with range support.
  The tablet's Dev app passed the Markdown routing, PNG sharing, Git hunk navigation and staging, range-only LSP,
  and A19 hover checks using a disposable host daemon. **Batch 97** added a saved-output Plotly sample and completed
  A22's paired renderer comparison under one verified guest load: p95 was 12 ms native and 13 ms plotly.js, while
  PSS was 290,015 KB and 314,733 KB respectively. This short single-device run is indicative, not a general
  performance claim. **Batch 98** researched native Plotly follow-ups and registered G47-G55. **Batch 99** implements
  G50/G47: native compatibility reasons are surfaced beside the plotly.js fallback, supported static/scroll/drag
  configuration and fixed axes are respected, and chart state is shared between inline and expanded views using output
  identity, `uirevision` and trace `uid`. The expanded viewer has an on-demand zoom/pan/box-zoom/autoscale/reset menu;
  ordinary inline dragging remains notebook scrolling. **Batch 100** implements G48 hover modes, trace-specific
  hover-info, common hover templates/customdata and bounded numeric/date formatting. **Batch 101** implements G49
  native bar/heatmap/scatter/pie labels, generated `text_auto` templates, placement, formatting, contrast and fit
  policy; unsupported label semantics retain plotly.js with an explanation. **Batch 102** implements G52 scientific
  fidelity: explicit axis ticks and units, linear equal-aspect geometry, shared colour normalization, per-point
  scatter marker sizing/symbols/opacity, and scatter error bars, with explicit fallback for unsupported combinations.
  **Batch 103** implements G51: expanded scatter click/box/lasso selection with source trace/point identities,
  add/remove/clear behavior, and selected-point styling; widget callbacks remain out of scope. The tablet UI was not
  checked for batches 100–103. G53 is delivered in parts: **batch 104** draws shapes (reference lines and regions)
  and annotations natively; **batch 105** draws secondary and free overlaying axes with per-axis ranges, grouping,
  gestures and hover; **batch 106** draws subplots and facets with matched axes, turned facet labels and legend
  groups; **batch 107** draws the x range slider and range-selector buttons, completing G53. Anything not yet drawn
  keeps plotly.js with a reason. The tablet UI was not checked for 104–107, and current local changes have no
  matching CI run. **Next: a tablet UI check of the G53 charts**, then a G55 follow-up or G54 assessment. Widget callbacks and eventual
  library extraction remain separate scopes.
* **What's open:** [Open backlog](NATIVE-IDE-BATCHES.md#open-backlog-11-08), in two lists: the remaining general
  backlog and the Aardink switch's, which replaces this file's old "Remaining" list.
* **Release 0.1.0:** the public [v0.1.0 release](https://github.com/Kinteshi/NookraIDE/releases/tag/v0.1.0) was
  published from tag `v0.1.0` at `96c7950`. CI passed on that commit (run 45084584532), the signed release dry run
  passed on the same commit (run 45085352367), and the tag-triggered release workflow passed (run 45086131354),
  including the expected signing-certificate check. The release contains the signed APK, ARM64 and x86_64 daemons,
  installer and checksums. Trademark clearance was confirmed by the maintainer, and `main` is protected.
* **Offline & remote features (batches 62–75):** file sharing/import/export (group 9, batch 62), Tailscale daemon hardening (batch 63), device folder workspaces without a guest (batch 64), paired device management UI (batch 65), guest folders kept offline with sync, offline Explorer, Quick Open, and offline search (batch 66), offline/device-only previews, images, hex view, snippets, and kernel-less notebook editing (batch 67, completing G29), and Troubleshoot port-vs-daemon probing + Tailscale split-tunneling guidance, Cloudflare Tunnel (`--tunnel`, public TLS), and router port forwarding (batch 68, completing G30 and G31); batch 69 fixed issues from review. Batch 70 implements and verifies G33/G34 (connection kinds and ordering, Recent origins and connection-scoped workspace/cache state). Batch 71 implements and verifies G39/G38 (workspace-first launch/offline recovery, explicit Reconnect, Work offline, workspace-switch confirmation, route-aware Troubleshoot, and TCP-probe-backed forwarding checks). Batch 74 implements and verifies G35/G36 (guided Add a connection wizard, live Tailscale status, copy/share host commands, daemon QR output, CameraX+ZXing scanner, and clipboard offer). Batch 75 implements and verifies G37/G32 (multi-route profiles, automatic route failover, `pair --all`, per-profile preferred route in Settings, and encrypted Cloudflare Access service token headers).
* **The switch to Aardink:** [AARDINK-SWITCH-PLAN.md](AARDINK-SWITCH-PLAN.md). All phases are done (batches 42 to 57), now pinned to Aardink 0.12.1 (batch 90: `compileSdk` 37.1, Compose 1.13, the Git change lane; tablet rechecks are A21), after 0.10.0 (batch 72) with native `0.10.0` features adopted (batch 73), `A7` concluded (11-17), and `aardink-languages:0.10.0` prioritized ahead of `tm4e` (batch 76): **Aardink is the editor**; sora-editor was removed in batch 57, and `tm4e` serves as fallback for languages beyond Aardink's 20 built-ins. The workbench's own Material You cards are drawn over Aardink from its geometry (batch 54). Review each Aardink release against the plan (its "Release reviews"). Requests to Aardink are drafted or listed, not filed.
* **Tablet:** on 11-22, the old guest configuration and service were migrated to `~/.config/nookra` and `nookra.service`; the old `quirecode.service` was disabled. The installer refreshed the guest tools with the maintainer's approval. After an approved Terminal restart restored port forwarding, the Android-side `/health` probe returned HTTP 200 and Nookra IDE Dev paired successfully. The approved golden run passed all five scenarios; the app was paired again afterward and left on the empty `~/Projects/b88` test workspace. For batch 97, Dev remains paired and connected to the guest with the user-requested sample open at `~/Projects/nookra-plotly-a22-20261205`; its first chart is back on the native renderer. The sample and saved connection are intentionally retained. The temporary load worker and screenshots were removed; the guest was not reset and user project files were not opened.

## Where things are

* **Branch:** `main` of public `github.com/Kinteshi/NookraIDE`. Since 11-08 it's the only branch: the earlier trials were deleted after a backup (`~/backups/AVFStudio-before-rewrite-2026-11-08.bundle`), and the history's authors rewritten to `Kinteshi <36821534+Kinteshi@users.noreply.github.com>`, the identity commits use from now. The original repository remains private as `Kinteshi/NookraIDE-private-archive`. `main` is protected: pull requests and up-to-date `Daemon tests` and `App tests, debug build, notices` checks are required; conversation resolution is required; admins are included; force-pushes and deletion are blocked. Approvals are optional. The untracked top-level `android/` folder holds build leftovers from Track A, so ignore it.
* **App:** `apps/native-android-ide`, app id and package `io.github.kinteshi.nookraide` (formerly `io.github.kinteshi.quirecode`).
  Debug builds are a separate app, `io.github.kinteshi.nookraide.dev` ("Nookra IDE Dev"), so testing on the tablet never
  replaces the release-signed app (signed builds come only from CI, whose key's password never enters a session). The
  dev app pairs with the guest like any client (`nookra-daemon pair` after updating the guest); it stays installed beside the release app (user, 11-09); remove test files when a batch's checks end. It
  looks different on purpose (batch 60): an orange palette by default, a DEV badge by its name, its own launcher icon.
* **Guest daemon:** `crates/avf-daemon` with protocol `crates/avf-protocol`. The guest tool catalog is `guest/tools/catalog.json`, and the Jupyter bridge is `guest/tools/avf-jupyter-bridge.py`; the daemon embeds both.
* **Guest install script:** `scripts/install-native-daemon.sh`.

## Build and test

```sh
# App (Android SDK at /root/Android/sdk; local.properties is git-ignored)
./apps/native-android-ide/gradlew -p apps/native-android-ide :app:testDebugUnitTest :app:assembleDebug
# Daemon tests, then the ARM64 build for the guest (cargo-zigbuild lives in ~/.cargo/bin)
cargo test -p avf-daemon -p avf-protocol
PATH=$HOME/.cargo/bin:$PATH cargo zigbuild --release -p avf-daemon --target aarch64-unknown-linux-gnu.2.28
```

At last code run (batch 99): 482 app unit tests (480 passed and 2 opt-in live-host/device tests skipped when unset),
156 daemon/protocol tests, `assembleDebug`, and Clippy (four pre-existing warnings). Release assemble and ARM64
`zigbuild` last ran in batch 88. Batch 93 passed all five accessibility/golden scenarios on `SM-X930` with zero unlabeled
clickables; the largest mean delta was `0.08` and the largest max delta was `11`. CI passed on `958917b` (run
45087494277); later local batches have no matching GitHub Actions run. Both the signed release dry run (45085352367)
and tag-triggered release workflow (45086131354) passed on `96c7950`.

## Reference tablet (Galaxy Tab S11 Ultra, SM-X930)

* **adb:** wireless; ask the user for the current address and port.
* **Guest services:**
  * Track A Supervisor on 19860.
  * Track B daemon `nookra.service` on **19870**, binary `~/.local/bin/nookra-daemon`, configuration under `~/.config/nookra`, workspace root `~/Projects` (migrated from `quirecode.service` during batch 89).
  * A system code-server on 8080, which is not ours.
* **Running guest commands:** push a script to `/sdcard/Download`, bring Linux Terminal to the front, and type `bash /mnt/shared/Download/x.sh`. Write results to `/mnt/shared/Download/*.log` and read them back with adb.
* **Never send Back to Linux Terminal.** It shuts the VM down and the app then kills it forcibly. After a VM stop, "Preparando o terminal" is just the boot (about a minute).
* **Don't start many processes in any app while the guest matters.** Android allows 32 phantom processes across the device, and the VM takes 6. Going over and then changing the foreground app trims processes of any app, including Terminal's `virtmgr` (backlog item 69).
* **Check that the VM is really up:** `adb shell ps -A | grep crosvm_debian`. A `virtmgr` alone doesn't mean it is. Opening Terminal boots it again.
* **Guest reset:** at 13:46 on 2026-10-23 the Debian image was reset from Terminal → Settings → Recovery (not by automation), which wiped the whole guest, Track A and the system code-server included. To re-provision Track B, push the arm64 daemon and run `scripts/install-native-daemon.sh` (it now bootstraps a pinned, checksum-verified uv 0.13.0 and no longer needs openssl). Then enter the new token in the app and accept port 19870 in the notification shade.
* **Port forwarding after a reboot:** forwards can be missing even though the port is detected and enabled. In batch 89, toggling 19870 off/on did not restore forwarding and no acceptance notification appeared; after an approved force-stop/reopen of Linux Terminal, the Android-side `/health` probe returned HTTP 200. Adding 19870 manually was rejected as a duplicate. The force-stop restarted the guest without resetting its data; ask before repeating it.
* **Hosting on a computer (batch 8):** see [HOSTING-THE-DAEMON.md](HOSTING-THE-DAEMON.md).
* **Pairing (batch 4):** the app's Connect → "Set up or pair…" shows the setup command. On a migrated guest, `nookra-daemon pair` prints a one-time code; keep it private and use it in the tablet guest setup flow. The new app profile is stored encrypted.
* **The token:** never print it. To fill the app's Connect dialog, have a guest script copy the value to `/sdcard/Download`, type it on the device in 4-character chunks with `sleep 0.3` between them (8-character chunks still dropped characters), then delete the copy. The app saves the profile encrypted, so this is a one-time step per guest.
* **Updating the daemon:** the new installer migrates the former configuration and service. On an unmigrated guest the
  service is still `quirecode`; afterwards use `systemctl --user stop nookra; sleep 3; systemctl --user start nookra`
  (never `restart`). Do not install guest packages without the maintainer's permission.
* **The tablet still panics:** a sixth host kernel panic happened at 13:06 on 2026-10-23 with the VM running (dropbox `SYSTEM_LAST_KMSG_10_20261023_130718_KP`). The log is truncated before the panic line.

## Done

### Guest (daemon)
* **Tool catalog:**
  * Python language servers: ty (default), ruff and basedpyright (opt-in).
  * Copilot: `copilot-language-server` and `copilot` (the CLI, used for ACP chat). Both are pinned per-architecture npm tarballs with SHA-256 checks, so no Node is needed.
  * Jupyter: `jupyter`, the bundled bridge, installed by the new `script` install method.
* **Idle language servers:** a detached server stops after 60 s instead of 30 min.
* **New `Kernel` RPC kind** for the Jupyter bridge: newline-delimited JSON-RPC, like ACP.
* **Terminals:** PTY shells get `TERM=xterm-256color` and `COLORTERM=truecolor`.
* **Jupyter bridge:** runs under `uv run --script` with `jupyter_client`. It finds kernels in conda prefixes and envs, venvs and system Python, and lists environments that lack ipykernel. It uses IPC sockets and runs one kernel per notebook.

### App
* **Architecture:** all logic moved from the 3,500-line composable into `WorkbenchController`. The UI is split across:
  * `NativeWorkbench` (the shell)
  * `EditorPane`
  * `SidePanes`
  * `PanelArea` (terminal, problems, output)
  * `CopilotChatPane`
  * `NotebookEditor`
  * `SettingsScreen`
  * `WorkbenchDialogs`
  * `WorkbenchTheme`
* **Material You:** dynamic colour, light/dark/system, an optional pure-black mode, a navigation rail, rounded panes, and a bottom navigation bar on phones.
* **Syntax colouring:** VS Code's MagicPython grammar plus Dark+/Light+ themes (MIT; licence in `assets/textmate/VSCODE-LICENSE.txt`). They follow the app theme, and an imported VSIX theme overrides them.
* **Settings page:** writes VS Code-style keys to `settings.json` (`editor.*`, `files.autoSave`, `terminal.integrated.fontSize`, `avf.*`). Dotted keys are accepted, and a raw JSON editor is still available.
* **Shortcuts:** VS Code defaults, including Ctrl+`, Ctrl+Shift+`, Ctrl+B, Ctrl+J, Ctrl+Shift+E/M/O/U, Ctrl+PageUp/Down, Ctrl+K Ctrl+S, Ctrl+F5 (run file), and Ctrl+= / Ctrl+-. Some still work while the terminal has focus (`EditorCommands.global`).
* **Terminal:** ConnectBot `termlib` 0.3.14 (Apache-2.0) over the daemon's PTY. Supports multiple sessions, reattach after a reconnect, and theme colours.
* **Notebooks:** open `.ipynb`; edit code and Markdown cells; run with Shift/Ctrl/Alt+Enter; run all, interrupt, restart, clear, save. Outputs show stream text, errors and PNG/JPEG images. A kernel picker includes an "Install ipykernel" option that runs pip in a terminal.
* **Copilot:**
  * Inline suggestions appear as ghost text at the cursor (Tab accepts, Esc dismisses). Copilot stays off until sign-in succeeds. The status-bar item turns suggestions off when the status is Normal; in any other state (signed out, error) it starts sign-in instead. Toggling it while signed out was what silently switched Copilot off before.
  * Chat sits in the right-hand pane, over ACP. **Sign-in** runs `copilot login --device-code && exit` in a terminal; the app reads the one-time code from the output and shows it in a chat card with *Copy code and open GitHub* and *Cancel*. The guest runs a display server, so a plain `copilot login` picks the browser flow with a loopback callback on guest port 37733; the device flow needs no forwarding. With no keyring in the guest, the CLI stores its token under `~/.copilot/`, where the daemon-launched `copilot --acp` (same user) reads it.
* **Terminal links** (plain URLs and OSC 8) open in the Android browser; only http(s).
* **Quick Open:** recursive workspace index.
* **Syntax colouring after edits** (was "turned white"): the bracket/semantic colorizer ran on a background thread and could read sora's placeholder spans (`[0:TEXT_NORMAL]`, returned when the analyzer holds the span lock) and write them back. It now runs on the UI thread from `NativeCodeEditor.setStyles/updateStyles`, skips the pass when any line read is a placeholder, and invalidates sora's cached line renders (`updateStyles` with a `SequenceUpdateRange`) after writing. Semantic tokens are also requested when switching tabs.
* **Fixes:**
  * `file:///` URIs
  * LSP `shutdown`/`exit` sent without params
  * Python language servers started on demand and stopped when idle; scratch files are ignored
  * close codes 1005/1006 handled
  * semantic-token ContentModified errors silenced

### Keyboard and files (round 2)
* **Shortcuts route at the window level.** They used to depend on Compose focus (a root `onPreviewKeyEvent`), so after launch, a dialog, or a notebook run nothing reached them. `MainActivity` now wraps the content in a layout whose `dispatchKeyEventPreIme` calls `KeyRouter` (before Gboard, which manages the Book Cover's BR layout), with `Activity.dispatchKeyEvent` as the fallback; `WorkbenchController.routeHardwareKey` dedupes. In the code editor, plain Tab/Enter/Escape stay with sora (completion popup, Copilot ghost text).
* **Terminal:** unbound Ctrl+letter is written to the PTY as a control byte (Ctrl+C = 0x03), so the IME can't swallow it.
* **Notebooks:** Shift/Ctrl/Alt+Enter and Ctrl+Shift+Enter are keybindings (`EditorCommands.notebook`); the list scrolls to the selected cell, which takes focus (also after a kernel starts). Up on a cell's first line / Down on its last moves between cells; notebook buttons are out of the arrow-key path (`noKeyFocus`) so Enter can't hit Delete. "Install ipykernel" runs `pip … && exit` and starts the new kernel when pip succeeds.
* **Focus areas:** Editor, Terminal, Notebook, Chat, Other decide which bindings apply (Shift+Enter in chat stays a newline).
* **Removed unimplemented bindings** (breakpoint, folding) and implemented Next/Previous Problem (F8), Undo Cursor Move (Ctrl+U), Block Comment (Shift+Alt+A); Ctrl+/ now toggles every selected line. ABNT2's `/` key (`KEYCODE_RO`) also counts as `/`.
* **Files:** Explorer header has New File / New Folder (one tap; names used as typed, `dir/name` creates folders); long-press or right-click an entry for Rename / Delete (to the daemon's trash). Open files follow a rename. Ctrl+N makes a plain `Untitled-N`; Save on it, and Save As (Ctrl+Shift+S), ask for a guest path and never overwrite. `GuestVfsClient` gained `create`, `rename`, `delete`.
* **Debug logging:** `routeHardwareKey` still logs routed Ctrl/Alt keys under the `AVFKEY` tag, to confirm the Book Cover keyboard; remove it once confirmed.
* **Guest:** Miniconda `py313_26.9.3` (checksum-verified) in `~/miniconda3`, `conda init bash` (terminals start in `(base)`), ipykernel installed into base by the app's install flow. Anaconda's channel Terms of Service were not accepted.
* **Testing keys like a real keyboard:** Android's `hid` tool registers a USB HID keyboard through `/dev/uhid` (`adb shell hid file.jsonl`); `sendevent` to the Book Cover is denied. Under the BR layout the HID `/` key types `;`.

### Verified on the tablet
* Connect, Explorer, open files, ty and Ruff diagnostics, and the servers stopping when idle.
* Terminal: commands, colours, resize.
* Ctrl+` and the command palette shortcut.
* Notebook: kernel picker, run all, stdout and results, an inline matplotlib image, restart.
* Copilot inline suggestions: signed in, status Normal.
* Chat sign-in up to GitHub's Device Activation page: the code card, copy-and-open into the browser, and Cancel. Approving the device was left to the user.
* Colours stay correct when opening a file, on edit bursts, and on new lines (`~/Projects/hl_test.py`).
* Measured memory (earlier build): daemon 7 MB, ty 41 MB, ruff 18 MB, Copilot language server 283 MB, `copilot --acp` 288 MB.

## Remaining

See the [Open backlog](NATIVE-IDE-BATCHES.md#open-backlog-11-08). One decision from the old list has no entry there: whether to merge daemon changes with Track A's Supervisor branch. The two branches' `lib.rs` have diverged, and Track A's guest install was lost in the 10-23 reset.

## Device leftovers to clean up

Recorded on 10-23 after the 13:46 guest reset, and not rechecked since:
* `~/Projects/hl_test.py` (highlighting test file; the user also edited it), `~/Projects/notes` (empty, from the rename test), and `~/Projects/avf-tests/` (`keys.ipynb`, `comments.py`, `Untitled-1`, plus a `welcome.py` the user saved there with Ctrl+S). The app also keeps an unsaved draft of it with test edits, and test lines in the `welcome.py` scratch file; close both without saving.
