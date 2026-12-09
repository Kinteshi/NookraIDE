# Native IDE (Track B): work batches

Privacy note: real device and tailnet addresses, device names and private notebook filenames in historical entries were
replaced with documentation examples. Commit IDs recorded before the history rewrite refer to the former history.

This is the plan of record for Track B. Each batch is recorded in a commit on `main`.
Device procedures, build commands and the details of finished work are in
[NATIVE-IDE-HANDOFF.md](NATIVE-IDE-HANDOFF.md).

Status values: **done** (committed), **in progress**, **planned**.

| # | Batch | Status | Commit |
|---|-------|--------|--------|
| 1 | Workbench rewrite: Material You, terminal, Jupyter, Copilot | done | `1f6c146` |
| 2 | Keyboard routing, file operations, notebook keys, comments | done | `e35af13` |
| 3 | Notebook arrow navigation; Copilot chat references | done (tablet check pending) | `c3903da` |
| 4 | Setup from the app, pairing code, reset detection, resume session | done (tablet check pending) | `a01e688` |
| 5 | Search across files | done (tablet check pending) | `526768d` |
| 6 | Git | done (tablet check pending) | `2566e2e` |
| 7 | Debugging (DAP with debugpy) | done (tablet check pending) | `2746b65` |
| 8 | Daemon hosted on Linux and Windows (WSL2) machines, with a connection guide | done (host install not run) | see `git log` |

This table stops at batch 8. From batch 9 on, each section's heading gives its status. The latest
is [41](#41-backlog-additions-and-vscodroid-explored-11-04-no-app-change), and what's still open is in
[Open backlog](#open-backlog-11-08).

## 1. Workbench rewrite (done)
Material You shell, settings page, VS Code shortcuts, ConnectBot terminal over daemon PTYs,
Jupyter notebooks through `avf-jupyter-bridge`, Copilot inline suggestions and ACP chat,
ty + ruff language servers. Details: handoff, sections "Done" and "Verified on the tablet".

## 2. Keyboard routing and files (done)
* Shortcuts route at the window level (`KeyRouter`, before the IME, independent of focus).
* Terminal Ctrl+letter goes to the PTY as a control byte.
* Notebook cell keys are keybindings; focus follows the selected cell, also after a kernel starts.
* New File / New Folder / Rename / Delete in the Explorer; Ctrl+N untitled files and Save As
  with guest paths; names never get an assumed extension.
* Removed unimplemented bindings; added F8/Shift+F8, Ctrl+U, Shift+Alt+A, multi-line Ctrl+/.
* Guest: Miniconda in `~/miniconda3`, ipykernel in base.

## 3. Notebook arrows and chat references (done; checked on the tablet)
* **Bug:** arrow keys inside a cell jump to other cells instead of moving the cursor. Up/Down
  must move line by line (visual lines when wrapped) and only leave the cell from its first or
  last line; Left/Right must never move focus out of a cell.
* **Chat references:** attach the active file, the selection (or current notebook cell), or any
  workspace file to a Copilot chat message. Files are ACP `resource_link` blocks; excerpts are
  embedded `resource` blocks when the agent supports `embeddedContext`, else fenced snippets.
  Chips above the input; the Explorer menu has "Add to Copilot chat"; Ctrl+Alt+L adds the selection.
* Accept: unit tests for the prompt blocks; on the tablet, a wrapped multi-line cell navigates
  line by line; attached chips appear and are sent.
* Implemented: Up/Down use the text layout's visual rows (`visualRow`), Left/Right are consumed
  at the cell edges. Chat: `ChatReference` + `acpPromptBlocks`, attach menu and chips in
  `CopilotChatPane`, Quick Open "attach" mode, Explorer item, commands
  `github.copilot.chat.attachFile` / `attachSelection` (Ctrl+Alt+L).
* Still to check on the tablet (it went offline): the arrows test notebook
  `~/Projects/avf-tests/arrows.ipynb` (a wrapped cell) and sending a message with chips.

## 4. Setup and host reset (done; tablet check pending)
* The APK ships the arm64 daemon and the installer; "Set up guest" writes them to shared
  Downloads and shows one command to run in Linux Terminal (copy + open Terminal buttons).
* Pairing: the installer prints a short one-time code (expires, limited attempts); the app sends
  it in a `Pair` handshake and receives the token, so nobody types 64 hex characters.
* Reset detection: refused connections or `InvalidToken` offer "Set up again".
* Resume: reconnect on launch with the saved profile; reopen the tabs and Explorer folder.
* Accept: a reset guest is back in use with the command plus the code; app restart reconnects and
  restores tabs.
* Implemented:
  * Daemon: `pairing.rs` (code record with SHA-256, 10-minute expiry, 5 attempts, 0600, in
    `~/.config/avf-native/pairing.json` or `%APPDATA%\avf-native`), `avf-daemon pair [--minutes N]`,
    protocol `SystemMessage::Pair`/`Paired`, `RejectReason::PairingUnavailable`/`PairingFailed`.
    Tests: 4 unit + 1 end-to-end over WebSocket.
  * Installer: finds the daemon next to itself and ends with `avf-native-daemon pair`.
  * App: Gradle task `guestBundle` packs `target/aarch64-unknown-linux-gnu/release/avf-daemon` and
    the installer into `assets/guest/` (build the daemon with `scripts/build-guest-bundle.sh`).
    `GuestSetup.kt` exports them to `Download/avf-studio/setup-<time>/` and builds the command;
    the "Set up the Linux guest" dialog has Copy, Open Linux Terminal and the pairing code field.
    `GuestRejectedException` separates a rejected token (opens setup with an explanation) from an
    unreachable guest (banner: Open Terminal, Retry, Set up again).
  * Resume: settings `avf.connection.autoConnect` and `avf.session.restore` (both on) reconnect
    at launch and reopen the saved tabs and Explorer folder.
* Still to check on the tablet: the full flow on a reset guest (or with `avf-native-daemon pair`
  on the current one), the banner when Linux Terminal is closed, and restart → reconnect → tabs.

## 5. Search (done; checked on the tablet)
The daemon already implements `SearchMessage` (`search.rs`). Build the app codec, a Search side
view (query, regex/case/word, include/exclude globs), streamed results grouped by file, opening
at the match, and Ctrl+Shift+F.
* Implemented: ripgrep 15.2.0 joins the tool catalog (pinned per-arch downloads; catalog
  artifacts may now override `archive_member`) and the installer. App: `SearchQuery`/`SearchEvent`,
  codec (UTF-8 byte columns converted to chars), `GuestVfsClient.search`/`cancelSearch`, the
  Search view (debounced as you type, toggles, globs, grouped results, highlight) and rail entry.
* On the current tablet guest run `avf-native-daemon tools install ripgrep` (the daemon there
  predates the catalog entry, so reinstall the daemon first via "Set up or pair…").

## 6. Git (done; checked on the tablet)
The daemon already implements `GitMessage`/`GitOp` (`git.rs`). Build a Source Control view: status
with stage/unstage/discard, commit message and commit, branch picker and checkout, pull/push/fetch
with credential prompts (askpass), a diff view, and gutter change markers. Ctrl+Shift+G.
* Implemented: `GitModels.kt` (operations, results, events; externally tagged MessagePack),
  `GuestVfsClient.git`/`answerGitPrompt`, Source Control view (`SourceControlPane.kt`): branch
  button → branch picker with "create branch", Publish/Sync, Pull/Push/Fetch/Clone menu, commit box
  (Ctrl+Enter; "Commit all" when nothing is staged), staged and changed sections with stage,
  unstage and confirmed discard, diff dialog; credential prompt dialog; Init/Clone when the
  workspace isn't a repository; rail badge with the change count; `git.*` palette commands.
  Status refreshes on connect, after saves and after each operation.
* Wire compatibility is pinned both ways: the app's `WireFixturesTest` and the protocol's
  `app_encoded_requests_decode` / `daemon_encoded_replies_are_stable` share hex fixtures
  (Git, search, pairing).
* The installer installs git with `sudo -n apt-get` when it is missing.
* Not done: editor gutter change markers, a log/history view, stash and merge-conflict tools.

## 7. Debugging (done; checked on the tablet)
DAP over the daemon's `Dap` bridge with debugpy (in the tool catalog): launch the active Python
file, breakpoints in the gutter (F9), continue/step/stop (F5, F10, F11, Shift+F11, Shift+F5), call
stack, variables, debug console. Restore the F9 binding when it works.
* Adapter: `guest/tools/avf-debugpy.py`, a `uv run --script` wrapper pinning debugpy 1.8.22 (no
  apt/sudo); catalog tool `debugpy` now installs it as `avf-debugpy`. Verified on this machine with
  a scripted DAP session (initialize → launch → initialized → setBreakpoints →
  configurationDone → stopped → stackTrace/scopes/variables/evaluate → continue → terminated).
  debugpy answers `launch` only after `configurationDone`; the adapter needs its bridge stopped.
* App: `debug/DapClient.kt` (seq/request_seq, events, refuses reverse requests),
  `debug/DebugModels.kt` (+ tests from recorded debugpy payloads), controller session logic,
  Debug panel tab (`DebugPanel.kt`: controls, call stack, lazy variables tree, console with
  evaluate), gutter breakpoints (tap the line numbers or F9; red dots via `LineSideIcon`), paused
  line highlight (`LineBackground`), breakpoints persisted. Interpreter: `python.defaultInterpreterPath`,
  chosen with "Python: Select Interpreter" from the Jupyter bridge's discovery (which now reports
  each kernel's interpreter); F5 asks the first time.
* Not done: breakpoints don't move with edits; conditional breakpoints, watch expressions,
  `integratedTerminal` console (stdin for `input()`), launch.json configurations.

## 8. Daemon on Linux and Windows hosts (done; host install not run)
* Portability: the Git askpass helper (Unix sockets), home and token paths, default shell, tool
  catalog artifacts per OS, file permissions.
* Remote access: loopback stays the default. Opting in to a LAN address requires TLS with a
  self-signed certificate; the pairing string carries host, port, certificate fingerprint and the
  one-time code, and the app pins the fingerprint.
* Installers: a Linux systemd user unit and a Windows logon task; release builds for
  x86_64/aarch64 Linux and x86_64 Windows.
* A guide: install, pair, connect over LAN or VPN, firewall notes.
* Implemented:
  * Daemon `tls.rs`: self-signed certificate (rcgen, ring) in `~/.config/avf-native/tls/`, served
    with axum-server/rustls when `AVF_TLS=1`; non-loopback binds require it.
    `avf-daemon pair --remote HOST[:PORT]` prints `avf://HOST:PORT?fp=<sha256>&code=<code>`.
    Checked locally: the served certificate matches the printed fingerprint; `/health` over TLS.
  * App: `PinnedTls.kt` (connection-string parser, a trust manager that accepts only the pinned
    certificate), profiles store the pin, "Pair with a computer" in the setup dialog. The opt-in
    `RemoteHostIntegrationTest` (env `AVF_TEST_CONNECTION`) passed against a live TLS daemon:
    pairing, pinned connect and roots, and a wrong fingerprint refused.
  * Installer `--remote [--port] [--address]` (TLS unit on `0.0.0.0`, lingering, prints the
    connection string); `scripts/install-host-daemon-wsl.ps1` for Windows (WSL2 + systemd,
    firewall, Hyper-V rule or port proxy, logon task); guide `docs/HOSTING-THE-DAEMON.md`.
* Decision: Windows through WSL2, not a native port (POSIX paths in daemon and app, Unix-socket
  askpass, Linux tool artifacts). A native Windows daemon would be its own batch.
* Not run: the remote installer and the PowerShell script on a real host (they change services
  and firewall rules); the PowerShell script was only parse-checked.

## 9. Guest resources, reconnect, setup on the tablet (done; checked on the tablet)
* Status-bar chip "Guest x GB · y%" (what the guest costs the tablet: total − free − balloon) and
  a panel: programs / cache / free / returned-to-Android bar, ten-minute graph, the tools the app
  runs in the guest, "Stop idle tools". Also "Guest: Show Memory and CPU" in the palette, since
  touch taps on the bottom 44 px land in Android's gesture zone on the tablet.
* Daemon `Pong` adds `mem_free_mb`, `mem_cached_mb`, `mem_balloon_mb` (`/proc/vmstat`
  balloon_inflate − balloon_deflate); older daemons fall back to used memory.
* Reconnect: backoff (2 s … 60 s, ten tries) after a lost connection, after "Open Terminal", and
  on returning to the app after an "unreachable" failure. "Open Terminal" uses the launcher intent
  (brings the running Terminal forward) and needs a `<queries>` entry for package visibility.
* Daemon tool listing skips `.download-*` staging directories (Copilot reported "Invalid tool
  name" while the installer was downloading).
* Checked on the tablet: unreachable banner → Open Terminal → Retry; the full setup flow (copy,
  paste in Terminal, pairing code, connect) twice; the panel against the new daemon.
* Removed: dropping the guest's page cache. Root units (`drop_caches` + `compact_memory` every
  10 minutes and on request) corrupted file pages on the AVF guest: programs crashed with SIGSEGV
  and SIGILL, ext4 reported I/O errors and remounted read-only. Reproduced on the second attempt
  with Terminal in the background; a single `drop_caches` or `compact_memory` alone did not show
  it. After a VM restart fsck found nothing to fix and `dpkg --verify` was clean. The installer
  now removes those units. Don't bring back cache trimming without a reproducer outside the
  user's guest.
* Tablet round (same day), all on the device: notebook Up/Down by visual row in a wrapped cell and
  leaving only from the first/last row, Left/Right staying in the cell; search and opening a
  result; Git view, stage/unstage; a debug session (breakpoint by tapping the gutter, interpreter
  picker, stack, locals, continue, F9, exit code); chat chips for the active file and Ctrl+Alt+L;
  automatic reconnect after a daemon restart; tabs restored on launch.
* Fixed in that round: unstaging failed before the first commit (`restore --staged` needs HEAD;
  now `rm --cached`); the branch name was squeezed to "…" in the Source Control header (Publish is
  an icon now); the debug console split `print("a", b)` across lines; Copilot retries once.

## 10. Guest safety, editing keys, notebooks, plotly (code done; tablet check partly pending)
* Guest memory corruption, third time, without any cache trimming: about 30 s after Linux
  Terminal deflated the balloon while the tablet was out of memory (lmkd "low watermark is
  breached"), ext4 read directory blocks that failed checksum and remounted read-only. After a
  restart, fsck had nothing to fix. Suspected: AVF/crosvm under host memory pressure (balloon
  and free-page reporting). Unconfirmed; no public report found.
  * The user chose "disable the balloon too", but unbinding `virtio_balloon` makes crosvm reset
    and Android stops the VM (tried once; the unit file was lost in the crash, so no boot loop).
    The installer instead adds `avf-page-reporting.service`, which sets `page_reporting_order=10`
    (the most the kernel accepts) so only whole free 4 MiB blocks are reported.
* sudo in the app's terminal: the daemon unit no longer sets `NoNewPrivileges` (sudo refuses
  to run under it). Checked on the guest: `NoNewPrivileges=no`.
* Tab in the editor: VS Code behaviour (spaces to the next tab stop, or indent the selected lines),
  from `editor.tabSize` / `editor.insertSpaces`. sora's `indentSelection()` did nothing without a
  selection.
* Notebook cells (Compose text fields, not the code editor):
  * Tab/Shift+Tab indent and outdent; Enter keeps the indentation (one level more after `:`).
  * Up/Down keep the horizontal position when moving between cells. Checked on the tablet with
    the `AVFNB` cursor log (`setprop log.tag.AVFNB DEBUG`): every press across a wrapped cell and
    a three-line cell, both ways, and Left/Right at the edges.
  * Copilot: cells are mirrored to Copilot as one `# %%` Python document
    (`<notebook>.avf-copilot.py`); the suggestion is mapped back to the focused cell and drawn as
    ghost text. Tab accepts, Esc dismisses. `setprop log.tag.AVFCOP DEBUG` logs every request and
    reply (main editor too).
* Kernels: the bridge resolves a kernelspec's bare `python` (ipykernel's own `python3` spec) to
  its environment's interpreter; under `uv run` it pointed at the bridge's Python, so notebooks
  naming `python3` (as Copilot writes them) failed to start. If the notebook's own kernel fails,
  the picker opens. Dismissing the picker no longer leaves runs pending, which had stopped the
  picker from ever opening again.
* Plotly: kernels start with `PLOTLY_RENDERER=plotly_mimetype` (unless set), and cells draw
  `application/vnd.plotly.v1+json` in a sandboxed WebView with plotly.js 4.1.1 (what plotly.py 7.1
  bundles) from cdn.plot.ly; the first plot needs a connection.
* Status bar: padded above Android's bottom gesture zone, where taps were lost.
* Checked on the tablet (round 2): the installer adds the reporting unit (`page_reporting_order`
  reads 10 after a reboot) and bridge-2; `sudo whoami` in the app terminal prints root; editor Tab
  (Col 1→5, `ab` then Tab → Col 9), Tab/Shift+Tab on a two-line selection; the status bar sits
  above the gesture zone; Copilot in the main editor (AVFCOP log: request, reply, ghost text).
* Fixed in round 2:
  * Enter in the editor didn't indent (the TextMate grammar has no indentation rules): it now
    keeps the line's indentation, one level more after `:` or an open bracket, unless the
    completion popup is open.
  * The editor crashed (sora `LineBreakLayout.afterInsert`, ArrayIndexOutOfBounds) when the
    keyboard committed text right after select-all + delete: every recomposition re-applied the
    text size and tab width, and sora rebuilds and re-measures its layout in the background even
    for unchanged values. Settings are now applied only when they differ.
  * The draft cache wasn't flushed before its rename; after the tablet rebooted mid-write a draft
    came back empty and opening failed ("Value of type String cannot be converted to
    JSONObject"). Drafts are fsynced now, and an unreadable draft is dropped instead of failing.
  * After that reboot the app's settings were back to defaults (theme) and the open tabs were
    gone, which is consistent with the same unflushed writes.
* Round 3:
  * The user felt the tablet restarted too soon after the reporting change. The installer now
    removes `avf-page-reporting.service` and restores order 9 (done by hand on the guest too).
    Restart history (`persist.sys.boot.reason.history`): 10-23 18:09 and 23:02, 10-24 11:28,
    11:50 and ~12:25. The three today each came within two minutes of an `adb install` while the
    VM, the guest tools and the app were running (load average ~23); installs (dex2oat) under that
    pressure are the likelier trigger. Packages and app data written just before were lost
    (the app was missing after two of the restarts; settings were reset).
  * New strategy: detect instead of tune. Pong carries `disk_problem` (root mounted read-only, or
    an ext4 `last_error_time` since boot), and the app shows a banner with App info (Force stop
    restarts the guest).
  * Checked on the tablet: auto-reconnect after Open Terminal from the banner; the daemon swap
    from the app terminal via `systemd-run`; no crash on select-all, delete and typing; Enter
    indents after `def …:` (4) and `if …:` (8).
  * Found: Copilot ghost text after an auto-indented Enter is drawn about 8 columns right of the
    caret. The AVFCOP reply log now includes the range and text to find out why; not fixed yet.
  * A terminal whose shell died with the daemon now says so instead of "unknown terminal session".
* Round 4 (port 41991):
  * Checked on the tablet: Tab/Shift+Tab (+4/−4) and Enter (after `if x:` → 4 spaces) in cells;
    Copilot in a cell (mirror request/reply mapped, ghost text, Tab accepts); a notebook naming
    `python3` starts that kernel now (bridge-2); the picker switches to `Python (fourteen)`; a
    plotly bar chart renders interactively in the cell.
  * Fixed: Copilot ghost text after Enter. The log showed the request at column 12, not 8: sora's
    `commitText` applied its own auto-indent on top of ours (now `commitText(text, false)`), and
    Copilot's reply replaced columns 0–12 with 8 spaces + code, which the ghost drew whole. When
    only indentation is typed, the ghost now shows the code part (`ghostAfterTyped`).
  * Fixed: Up/Down in cells now go by visual row toward a sticky column kept across short lines,
    empty cells and Markdown cells (before, the column fell to 0 after an empty cell). Cells
    without a layout yet fall back to logical lines.
  * Fixed: opening the kernel picker no longer shows "No kernel" while one runs.
  * Fixed: unsaved notebook edits had no draft (only Save updated the document text), so a
    restart lost them; cell edits now write a draft after 500 ms, and a restored draft shows as
    unsaved.
  * The tablet restarted again (~12:55) with no install in progress, while the VM and the app
    were running; load sits around 23 even before the VM starts. Next: read the restart reason
    from `adb shell dumpsys dropbox` (SYSTEM_RESTART, watchdog, kernel panic entries).
  * Not yet checked on the tablet: the ghost fix, the sticky column, notebook drafts.
* Round 5 (10-27, port 36033):
  * Restart reasons: `persist.sys.boot.reason.history` only says "reboot" (10-24 11:28, 11:50,
    12:22, 12:54), then "cold,powerkey" (10-27 15:00, before this session). The dropbox kept only
    today's entries; its SYSTEM_LAST_KMSG is the new boot's log (`reset_reason = 9`, Samsung code,
    meaning unknown). No crash or watchdog record survived, so the cause is still unproven.
  * The guest was reset and set up again between sessions (`~/Projects` holds only the user's
    `main.ipynb`; Copilot is signed out). Test files go in `~/Projects/avf-tests/` and are removed
    at the end.
  * Left/Right focus loss: not reproduced on the installed build with plain, Shift and Ctrl arrows
    at both cell edges, Shift/Ctrl+Up/Down, or a 60 ms burst crossing cells. Guard added anyway:
    a cell consumes any arrow or Tab its text field leaves unhandled (`onKeyEvent`), so Compose
    focus navigation can't move focus out of the notebook.
  * Settings for this batch's features: `editor.autoIndent` (Auto-indent; "none" turns it off),
    `avf.copilot.notebooks`, `avf.notebook.plotly` (Draw Plotly figures; off shows the text
    fallback), `avf.statusBar.guestResources`. The disk-problem banner has no toggle (data safety).
  * Reproduced focus loss on the new build: Down from the end of `a = 1` through the Markdown and
    empty cells reached cell 3 at column 5 (sticky column works), then the next Down did nothing
    and the Git button in the activity bar had focus. Likely the entered cell's single
    `requestFocus()` ran before it could take focus. It now retries for up to 10 frames, and
    focus gains/losses are logged under AVFNB.
  * Checked after the fix: the same Down/Up walk hands focus cell to cell (`focus=false` then
    `focus=true`) with the sticky column (5 → 13 → empty → 5 → 11 → 16 and back); a 60 ms burst of
    19 keys mixing crossings and Left/Right kept focus in the cells throughout.
  * Checked: a notebook edit survives a force-stop (draft restored: `a = 1 + 2`); the four new
    Settings rows are present.
  * Found and fixed: closing a tab with unsaved changes (X or Ctrl+W) closed it silently, keeping
    a stale draft. It now asks Save / Don't save / Cancel as VS Code does; Save closes once the
    save (or the offline queue) went through, Don't save drops the draft. "Close other editors"
    still closes without asking. Checked on the tablet: Ctrl+W on the unsaved scratch file shows
    the prompt; Cancel keeps the tab.
  * Three installs this round, each with the app backgrounded first, `sync`, and a minute's wait:
    no restart. Test folder `~/Projects/avf-tests` removed; the app is left installed.
  * Not checked this round: Copilot ghost text after Enter (Copilot is signed out in the reset
    guest).
* Round 6 (10-27): the user still sees the notebook arrow bug and suspects the Book Cover
  keyboard. Added `AVFKEYS` logging (every hardware key at the window: key code, scan code,
  meta, device and its name, source, whether the router took it) and per-cell key/unhandled logs
  under AVFNB, to compare that keyboard with the test HID keyboard while the user reproduces it.
  * Guest storage: Pong carries `disk_used_mb`/`disk_total_mb` (statvfs of the home filesystem);
    the status chip shows used/total GB and the resources panel a storage bar. The existing
    status-bar toggle covers it (renamed "Guest resources in the status bar"). Checked on the
    tablet: "Guest 1,1 GB · 0% · 2/431 GB".
  * Root cause of the notebook arrow bug, from the user's recording: the Book Cover Keyboard
    (EF-DX935) reports `KEYBOARD | DPAD` (source 0x301); the test HID keyboard is keyboard only
    (0x101), which is why it never reproduced. Compose text fields send arrows from D-pad devices
    to focus navigation (`interceptDPadAndMoveFocus`): Right in the middle of a cell moved focus to
    the terminal panel's + button. Up/Down and edge Left/Right worked only because the cell's own
    handler takes them first. Fix: MainActivity re-issues arrows from such keyboards as virtual
    keyboard arrows (`asPlainKeyboardArrow`), which fixes every Compose text field (cells, search,
    palette, chat), not just notebooks. Confirmed by the user on the tablet ("beautifully
    fixed"); the second recording shows Right moving the caret (19 → 20) with focus kept.
* All batch 10 items are checked on the tablet (rounds 3–6), except the Copilot ghost text after
  Enter, which waits for Copilot sign-in in the reset guest.

## 11. Copilot, auto-save, notebooks, cleanups (10-27; paused by the user, mostly checked)
* Copilot: model picker for chat (and inline completions if the server allows it); one GitHub
  sign-in for inline suggestions and chat (research first: which tokens each accepts), and Git
  credentials in the same pass if feasible; else listed under "Mapped for later". Check the ghost
  text fix now that the user signed in again. Stop the language server while signed out.
* Auto-save: `files.autoSave` off / afterDelay / onFocusChange / onWindowChange, picker in
  Settings.
* Notebooks: HTML outputs (pandas tables) with a Settings toggle; kernel completions in cells
  (Ctrl+Space, list) if time allows.
* Cleanups: drop the `AVFKEY` routing log, "Close other editors" asks about unsaved changes,
  memory probes (app PSS, guest tools).
* Later (user): new AI assistants (Claude Code, Gemini).
* Done (code, unit tests; tablet check pending):
  * `files.autoSave` is a mode: Off / After delay / Focus change / Leaving app (segmented picker).
    After delay now covers notebooks too; focus change saves on leaving the editor or notebook
    (focus area change), on switching tabs (activePath setter), and on leaving the app; leaving
    app saves all on ON_STOP. Scratch files are never auto-saved.
  * Close Other Editors goes through the same Save / Don't save / Cancel prompt, one unsaved tab
    at a time; Cancel stops.
  * The `AVFKEY` routing log is gone (`AVFKEYS` covers it, gated by setprop).
* Research (probe of the guest, read-only, no token values printed):
  * Chat agent (Copilot CLI 1.0.104, ACP v1): `session/new` returns `configOptions` (select):
    `mode` (Agent / Plan / Autopilot), `model` (here only "Auto"), `allow_all` (tool approvals),
    plus the older `models`/`modes`. ACP v1 changes them with `session/set_config_option`
    {sessionId, configId, value} and returns the updated options; clients should prefer
    configOptions over modes. `authMethods` is only `copilot-login` (run `copilot login`).
  * Auth stores: the language server keeps its login in `~/.config/github-copilot/auth.db`;
    `~/.copilot/config.json` is empty; no `gh`, no git credential helper.
  * Copilot CLI token order (GitHub Docs): COPILOT_GITHUB_TOKEN, GH_TOKEN, GITHUB_TOKEN, stored
    login, then `gh auth token`; OAuth `gho_` and fine-grained PATs work, classic PATs don't.
  * Plan from that: one "Sign in to GitHub" through `gh auth login` covers chat (CLI falls back to
    gh's token) and Git (`gh auth setup-git`, user.name/email from the account). The inline
    language server documents no way to take a token, so it keeps its own sign-in: two flows
    instead of three. Sharing one token with the language server is listed for later.
* Chat option picker (code, unit test; tablet check pending): `AcpClient` reads `configOptions`
  (select type; duplicate choices folded), sets them with `session/set_config_option`, follows
  `config_option_update`/`current_mode_update`, and clears them when the agent stops. The chat
  pane shows a chip per option (Model, Mode, Allow All) above the input; before any session the
  chips show the remembered choice and a tap opens a session to list them. Model and mode are
  remembered and re-applied to new sessions (Autopilot is not); "Allow all" asks first and is
  never remembered. No Settings row: the list comes from the agent, the chips are the picker.
* GitHub sign-in (code, unit test; tablet check pending): "Sign in to GitHub" (chat pane, Settings,
  palette `github.signIn`) runs `GITHUB_SIGN_IN_COMMAND` in a terminal: installs `gh` 2.102.0
  (catalog, pinned with GitHub's checksums, installed on first use only), `gh auth login --web`
  with GH_BROWSER=true (the app answers gh's "Press Enter" and shows the code as a chat card),
  `gh auth setup-git`, then Git user.name/email from the account when unset (noreply address).
  Copilot chat uses gh's token through its documented fallback. `copilot login` stays as the
  palette command "Copilot: Sign In to Chat with copilot login".
  * Tablet: `gh` installed through the daemon, but `gh auth login` failed ("error connecting to
    github.com"): Go's resolver timed out (`lookup github.com: i/o timeout`). The guest image
    ships `/etc/resolv.conf` from its build machine (nameserver 169.254.169.254, Google Cloud
    search domains), which doesn't answer; glibc works through systemd-resolved (`nss-resolve`),
    but Go reads the file directly. Not EDNS0
    (`GODEBUG=netedns0=0`), post-quantum TLS (`tlsmlkem=0`), HTTP/2, or parallel A/AAAA
    (`single-request`, tested with the file restored afterwards).
  * Fix, with the user's OK: `/etc/resolv.conf` → `/run/systemd/resolve/stub-resolv.conf`
    (backup `/etc/resolv.conf.avf-backup`); gh then gets a device code at once. The installer
    does the same on AVF guests with systemd-resolved running and a plain resolv.conf. The app
    also answers gh's "Authenticate Git with your GitHub credentials?" with its default (Yes).
  * The reset guest had no git ("unable to find git executable"): the sign-in now installs it
    with apt when missing, and skips `gh auth login` when gh already has a login.
  * Checked on the tablet: the user approved the code once; the rerun installed git and printed
    "Signed in to GitHub as Kinteshi-dev; Copilot chat and Git use this account" (exit 0). Chat
    then answered a prompt. Chips: Mode / Model / Allow All load on tap; switching Mode to Plan
    and back works (agent confirms). Copilot CLI 1.0.104 lists only "Auto" as a model through
    ACP, before and after sign-in, so the Model picker has one choice for now.
  * HTML outputs checked: the user's `df.head()` renders as a styled table.
  * Git after the sign-in: `credential.https://github.com.helper` = `gh auth git-credential`,
    user.name Kinteshi-dev, noreply email; gh scopes gist, read:org, repo, workflow.
* Memory probe (10-27 18:5x): app PSS 251 MB at rest → 320 MB with two HTML outputs and chat
  open (native +42 MB, graphics +19 MB: about 35 MB per WebView); swap 81 MB → 0 after use.
  Guest: copilot-language-server 257 MB, Copilot CLI (chat) 245 MB, ty 20 MB, ruff 15 MB,
  weston 82 MB. Later: draw HTML tables without one WebView each (many tables add up).
* Seen: after gh/apt exit, their cursor-position replies (`;1R;120R…`) land on the shell
  prompt; harmless, cleared by Ctrl+C. The "terminal ended" notice prints twice per lost tab.
* Checked on the tablet: Copilot ghost text after Enter (request at 2:8, reply replaces 0–8 with
  8 spaces + `return n`, ghost drawn at the caret, Tab accepts); Auto save "Focus change" saved
  the test file on switching tabs (then set back to Off, the user's setting); the stale-draft
  conflict dialog appeared for an old test draft and "Load guest copy" resolved it.
* Found: the reset guest has no conda; the kernel picker offered only "Install ipykernel in Python
  (system)", which fails on Debian 13 (PEP 668, externally managed). For system Python the app now
  offers "Create ~/.venv with ipykernel" (installs python3-venv if needed; the bridge discovers
  ~/.venv as kernel `avf--venv`).
* Paused here at the user's request (10-27 ~19:00). Open for the next pass:
  * Kernel completions untested on the tablet: the guest has no kernel; the user will decide on
    creating `~/.venv` (the picker's new option) in a follow-up.
  * Bug: the app's terminal emulator types `;1R;120R;56R` (cursor-position replies) into the
    shell when a terminal tab is switched to or tapped.
  * Bug: "this terminal ended…" prints twice per lost tab.
  * The Auto save picker cuts "Focus change" to "Focus" at tablet width.
  * HTML outputs cost ~35 MB per WebView; draw tables natively or share one WebView.
  * Ctrl+Z didn't undo text typed through the keyboard IME path (seen once on a scratch file);
    check sora's undo grouping for commitText.
  * Copilot CLI offers only "Auto" as a model over ACP; recheck with newer CLI versions.
  * Test files removed (`~/Projects/avf-tests`); the app is left installed.
* Copilot memory: when the language server reports "not signed in", the app remembers it and
  stops the server after 30 s (~280 MB in the guest); later launches don't start it, the status
  bar says "Copilot · Signed out", and tapping it starts the server and signs in.
* Notebook HTML outputs: `text/html` renders in a WebView with theme-following styles (tables
  readable in dark mode), JavaScript and network loads off; outputs containing `<script>` show
  their text form instead. Setting `avf.notebook.htmlOutputs` ("HTML outputs"). Gap: script-based
  outputs (widgets, bokeh, altair) still don't render.
* Kernel completions in cells: Ctrl+Space, or Tab right after a name or a dot (Jupyter's rule,
  setting `avf.notebook.tabCompletion`), asks the running kernel (`complete` now returns
  cursor_start/end); a non-focusable popup under the cell lists matches, typing narrows them,
  Up/Down choose, Enter/Tab accept, Esc closes. Without a kernel, Tab indents.

## 12. Guided dependency setup, open tests and bugs (10-27 22:45–23:30; done, mostly checked)
Progress (unit tests pass; checked on the tablet where noted):
* Daemon: Welcome now lists `features` (`probe_commands`); new `ProbeCommands` /
  `CommandsProbed` say which commands the guest has (daemon PATH plus ~/.local/bin and the
  conda installers' default prefixes; bare names only, 32 per request). Older daemons close the
  connection on an unknown packet, so the app only asks when Welcome lists the feature.
* uv joins the tool catalog (0.13.0, same pins as the installer), so the app can install it with
  `avf-native-daemon tools install uv`.
* App: `GuestDependency` (Git, GitHub CLI, uv, Conda via Miniforge 26.7.2-0 checksum-verified,
  Jupyter bridge, ripgrep). The app checks on connect; `offerInstall` shows what is installed,
  from where, and the exact command, then runs it in a visible terminal and checks again.
  * Kernel picker: "Install Conda (Miniforge) for conda environments" when conda is missing; a
    missing Jupyter bridge offers its install instead of a status line. "Create ~/.venv" uses
    uv when present (no python3-venv needed); pip installs fall back to `uv pip`.
  * Python interpreter picker: "Create ~/.venv with ipykernel" when there is none, and
    Miniforge when conda is missing.
  * Source Control: "Git isn't installed in the guest" with Install Git / Check again.
  * Search: an Install button when ripgrep is missing.
  * Settings → Guest tools: each tool with its path or "not installed" and an Install button;
    "Check guest tools again". No on/off toggle: prompts appear only where a feature already
    failed, and the list in Settings is the picker.
  * GitHub CLI: the sign-in command already installs gh (and git) itself.
  * Keyring: not offered. A secret service in the headless guest needs gnome-keyring plus a
    D-Bus session and an unlock on every boot; gh's plain-text file is mode 0600 in a
    single-user VM whose disk lives in app-private storage. Revisit if a tool needs one.
* Checked on the tablet (23:00–23:07): the new daemon installed from Linux Terminal (token
  kept); Settings → Guest tools found every tool, including the user's own ~/miniconda3. With
  `rg` moved aside, Search said "needs ripgrep" with Install; the confirmation showed the
  catalog command; the terminal installed it and exited 0; the app checked again and re-ran
  the search (14 results). The kernel picker listed miniconda3 and its `fourteen` env as
  "Install ipykernel" rows and no Miniforge row (conda present); closed without choosing.
  * Fixed from that: ipykernel goes into conda environments with `conda install -p` (not pip);
    the Conda row no longer says "Miniforge, ~/miniforge3" for another conda; the dialog only
    mentions sudo when the command uses it.
* Terminal fixes: "terminal ended" prints once per lost terminal (each key or resize sent to a
  dead shell used to print it again); the Auto save choices get the row's full width (two-line
  labels if needed) instead of cutting "Focus change".
* Fixed and checked on the tablet: the terminal typing `;1R` (cursor-position answers) into the
  shell. Cause: every reconnect reattaches the guest's shells, and the daemon replays their
  recent output; old queries in it (gh and others ask for the cursor position) were answered
  again into the shell. For 3 s after a reattach the app now drops the emulator's automatic
  answers (cursor position, status, device attributes, OSC colours), never keys. Reproduced with
  `printf '\033[6n'` plus an app relaunch (a fresh `;1R` at the prompt), gone after the fix
  over two relaunches.
* Ctrl+Z after IME-typed text: works on the tablet now (typed "hello world" through the IME into
  an untitled file; Ctrl+Z removed " world", then the rest); the earlier miss didn't repeat.
  Found alongside: undoing back to the saved text still asked "Save changes?"; documents now
  remember the saved text and editing back to it clears the unsaved mark, as in VS Code.
* Checked on the tablet: Close Other Editors closes clean tabs and asks for each unsaved one in
  turn (Untitled-1, then Untitled-2; "Don't save" moves on); an untitled file undone back to
  empty closed without asking. The chat option menus open aligned under their chips (Mode,
  Model, Allow All); the model list still has only "Auto".
  * Fixed from that: before the agent started, the Mode chip said "Autopilot" (the name was saved
    even though Autopilot is never re-applied); names are now kept only with a value that will be
    re-applied.
* Not testable now: the Copilot server staying stopped while signed out (the user is signed in).
* Python interpreter picker on the tablet: miniconda3, `fourteen`, system, daemon PATH, then
  "Create ~/.venv with ipykernel"; no Miniforge row (conda present). Closed without choosing.
  Its status line kept saying "Looking for Python environments…"; it now says "Choose a Python
  interpreter" (code only; the tablet build predates this one-line change).
* Still open after batch 12:
  * Kernel completions on the tablet: needs ipykernel in one of the user's conda envs (the
    picker offers it with `conda install -p`); not installed without the user.
  * Copilot server staying stopped while signed out.
  * Untested paths of the setup: Source Control's "Install Git" (git is present), Miniforge's
    install (conda is present), "Create ~/.venv" via uv.
  * Copilot CLI model list ("Auto" only) with a newer CLI.
  * The user's guest prompt starts with `port CONDA_SHLVL=0port PATH` in both Linux Terminal
    and the app; most likely from the guest's shell startup files (conda init), not checked.
* HTML outputs: cells are a lazy list, so only on-screen outputs hold a WebView; kept as is.
* Copilot CLI over ACP still offers only "Auto" on 1.0.103; 1.0.105 came out hours ago, so the
  catalog stays on 1.0.103 for now (recheck later).
* Connecting after a guest boot: Linux Terminal didn't report port 19870 until it was
  force-stopped and relaunched (then `reportVmActivePorts: [19870]` after 16 s).
* Tablet restart at 19:22 (`rescueparty_by_bootchecker`) after SystemUI crashed in its GC
  (19:19 tombstone); nothing from this work was running. The adb pairing was lost and redone.

Registered list (10-27):
* **Guided dependency setup (user's priority; large).** The IDE relies on guest tools that a
  fresh or reset guest may lack. Detect what's missing and offer to install it where it's
  needed, instead of failing:
  * Python environments (conda or uv, venv, ipykernel) in the kernel picker and the Python
    interpreter / environment picker. Today a reset guest only gets "Create ~/.venv with
    ipykernel" (batch 11) and conda is not offered.
  * git in the Source Control view (the GitHub sign-in installs it, but the Git view itself
    should offer it); the GitHub CLI where sign-in is offered.
  * A keyring / secret service where tools want one (e.g. gh warns "Authentication
    credentials saved in plain text").
  * Others found along the way (clipboard utilities gh looks for, python3-venv, ...).
  Each prompt says what will be installed and how (apt, uv, the daemon's tool catalog), runs in
  a visible terminal, and rechecks afterwards. Decide per dependency whether it belongs in the
  installer, an on-demand prompt, or both; keep app scope minimal.
* Tablet tests still open: kernel completions (needs a kernel; tie in with the item above),
  Close Other Editors' unsaved-changes prompt, the Copilot server staying stopped while signed
  out, the option menus' alignment fix.
* Open bugs from batch 11: terminal types `;1R;120R;56R` into the shell when a tab is switched
  to or tapped; "terminal ended" notice prints twice; Auto save picker truncates "Focus change";
  one WebView per HTML output (~35 MB each); Ctrl+Z after IME-typed text (check sora undo);
  Copilot CLI lists only "Auto" over ACP.

## 13. Material polish, ended terminals, forwarding hint (10-28 00:15–00:45; done, checked)
* Ended terminals: when the active terminal has ended, its area becomes a focus target (a tap,
  watched in the Initial pointer pass so scrolling still works, takes the keyboard from the
  editor) and a tonal bar says "This terminal ended (exit code N)" with "New terminal".
  Checked: after `exit`, with welcome.py focused, a tap on the ended terminal and a key went
  nowhere (welcome.py unchanged).
* Forwarding hint: two connection refusals in a row switch the banner to "Still can't reach the
  guest daemon. If Linux Terminal is already open, it may have stopped forwarding the
  connection: Force stop it in App info (this restarts the guest), then open it again." with a
  tonal App info button; cleared on connect. Checked by stopping the daemon with a 45 s restart
  timer: the hint appeared after two refusals and the app reconnected by itself (next backoff
  step, ~2 min) and cleared the banner.
* Material pass: one ProblemBanner for the connection and disk banners (leading icon, large
  shape, actions wrap below the text when narrow); the install dialog gets the dialog icon, a
  filled Install button and the command in a surfaceContainerHighest code block; picker setup
  rows get leading icons (+ to create, download to install); Settings → Guest tools uses a
  tonal Install button. The rest of the chrome already used Material 3 parts (filter chips,
  tonal containers, M3 dialogs, segmented buttons) and keeps its slim AMOLED look.
* Found on the way: interpreter picker labels were cut at the first " (" ("Python 3
  (ipykernel)" showed as "Python"); now at the last.

## 12b. Guest disk space and kernel completions (10-27 23:40 – 10-28 00:10; done, checked)
* **"No space left on device" in the guest when installing libraries (user): investigated and
  fixed 10-27 23:50.** The disk was fine (6.2 of 432 GB, inodes 1%, no ext4 errors). /tmp is a
  2 GB tmpfs in the guest's 3.9 GB of RAM, TMPDIR was unset, and the failing command was
  `pip install jupyter plotly pandas torchvision` in the user's `fourteen` env: PyPI's
  Linux aarch64 torch wheels are CUDA builds that pull several GB of nvidia-* wheels (1.6 GB
  sat in pip's cache), unpacked through /tmp. Linux Terminal's StorageBalloonWorker
  (`setStorageBalloon 401888899072`) only mirrors the tablet's free space; not the cause.
  * Fix in `install-native-daemon.sh`: the daemon unit sets `TMPDIR=%h/.cache/tmp` (disk), so
    the app's terminals, kernels and language servers inherit it; a user tmpfiles rule clears
    files there older than 7 days. Verified in the running daemon's environment.
  * With the user's permission: installed CPU-only torch 2.14.1 + torchvision 0.29.1 from
    download.pytorch.org/whl/cpu (159 MB instead of GBs of CUDA), plus plotly, pandas and
    nbformat (plotly's notebook renderer needs it), into `fourteen`, with TMPDIR on disk; /tmp
    stayed empty. ipykernel 7.3.0 was already there (the user ran the picker's conda
    install). The Anaconda terms were already accepted, so nothing was agreed to.
  * Made automatic (user, 10-28): the daemon checks /proc/self/mounts at startup and, when /tmp
    is a tmpfs and TMPDIR is unset, uses ~/.cache/tmp for everything it starts (set before the
    tokio runtime spawns threads). The installer does the same check: only then it writes the
    unit's TMPDIR, the tmpfiles rule and, in the guest only (not `--remote` hosts),
    /etc/profile.d/avf-tmpdir.sh for login shells such as Linux Terminal's (via sudo -n; a note
    otherwise). No Settings step needed. Checked on the tablet 10-28 00:07: profile.d written,
    a fresh login shell and the daemon both have TMPDIR=/home/droid/.cache/tmp.
  * 10-28 00:05: the VM stopped while nothing of ours ran in it (Android had just reclaimed
    Firefox for memory; Linux Terminal was relaunched and the VM force-killed 8 s later, which
    matches its window being closed). Restarted with force-stop + launch.
* **Kernel completions checked on the tablet (10-27 23:53).** A test notebook asking for
  `python3` started the `fourteen` kernel on its own; `import torch` ran; typing `x.su` + Tab
  opened the kernel's list (sub, sub_, subtract, subtract_, sum, sum_to_size); Down x4 + Enter
  accepted `sum`; the cell ran (`tensor(3.)`). Copilot's ghost text showed alongside the popup.
* Incidents in this check: Linux Terminal crashed (NullPointerException in its
  TerminalTabFragment page callback) when brought to the front after the app had lost the
  daemon, and Android killed the VM forcibly; the next boot's ext4 journal recovery was clean.
  Then a cleanup command typed for the app's terminal landed in the user's notebook (its
  terminals had ended with the daemon restart, so focus stayed in a cell); removed character
  by character, the file on disk was never changed (grep), and the tab was reopened from disk.
  Fixed in batch 13: tapping an ended terminal takes the keyboard from the editor.

## 14. MaterialCode name and icon; key log removed (10-28 00:55; installed and checked 00:58)
* The app is called MaterialCode (launcher label, top bar, welcome screen, notification,
  dialogs, the daemon's pairing instructions, the installer's notes and unit description). The
  package id stays com.avfstudio.nativeide so the tablet build updates in place and keeps its
  settings, token and drafts; internal names (avf-native-daemon, crates, repo) are unchanged.
* Icon: "< / >" in Material 3 tones (lavender #D0BCFF chevrons, mint #7DDBC4 slash) on #1C1B1F.
  Adaptive icon for Android 8+ (vector foreground, colour background, monochrome layer for
  Android 13 themed icons) and PNG fallbacks for Android 7 rendered from
  `docs/branding/materialcode-icon.svg` (512 px preview next to it).
* Backlog item 15 done: the AVFKEYS routing log is gone (KeyRouter.route is one line again).
* Installed 00:56 with the user's go-ahead: the taskbar and the window caption show the new
  icon, the top bar says MaterialCode. The scratch welcome.py keeps its saved text ("Welcome to
  AVF Native IDE"); only a fresh install gets the new header.
* The guest had stopped at 00:56:10, before the install (Linux Terminal was opened from the app
  list at 00:55:19 and the VM stopped normally ~50 s later, likely the user closing Terminal or
  starting the reset they planned); left alone.

## 15. Next-pass tests, editor bugs, Material You syntax colours (10-28 12:30–13:06; done, checked)
Guest not reset (the user's conda base and Copilot sign-in were still there); tested on it.
* Bug 6 fixed, checked on the tablet: Backspace in leading spaces goes back to the previous tab
  stop (VS Code's `editor.useTabStops`, default on, Settings → Editor → "Backspace by
  indentation level"), in the code editor (NativeCodeEditor.deleteText) and notebook cells.
  After `if x:` + Enter (column 8), one Backspace put the cursor at column 4.
* Bug 7 fixed, checked: LSP edits are applied with sora's `Content.replace` instead of
  `setText`, so choosing a Ctrl+Space completion leaves the cursor after the inserted text
  (`os.pa` → `os.path`, typing continued at Ln 6 Col 20) and undo keeps the history; format
  and workspace edits use the same path.
* Item 11 done, checked: `avf.theme.syntaxColors` (Settings → Appearance → Syntax colours:
  Classic / Material You). Material You generates a TextMate theme and semantic-token colours
  from the scheme: keywords primary, strings tertiary, numbers/functions/types/constants the
  primary hue turned 300/120/180/240° at the scheme's accent lightness, comments and operators
  from onSurfaceVariant. Notebook cells use the same palette. An imported VS Code theme still
  wins. Unit tests check distinct hues and contrast ≥ 3 on the surface in light and dark. Left on
  Material You on the tablet for the user to see.
* Item 3 done, checked: while the app is in front, reconnect attempts are at most 10 s apart
  and don't stop after ten; coming back to the app retries at once instead of waiting for a
  backoff scheduled in the background. Timed by stopping the daemon for 30 s (from a
  `systemd-run --user` transient unit, so the stop doesn't kill the script): the daemon was back
  at 13:04:35 and the app showed Connected by 13:04:43 (before: ~50 s).
* Item 1 checked: GitHub Copilot: Sign Out → "Copilot off". Turning Copilot on from the status
  bar opened the sign-in code (the server said "not signed into GitHub"); Cancel stopped the
  server at once. Toggle Inline Suggestions while signed out → "Copilot · Signed out" without
  starting the server (the signed-out state was remembered), and after force-stopping and
  reopening the app the status bar said "Copilot · Signed out" and no copilot-language-server
  ran in the guest. The user has to sign in again (tap the status bar, enter the code).
* Item 2, setup paths:
  * "Create ~/.venv with ipykernel" via uv: ran in a new terminal, exit 0; the picker reopened
    listing Python (.venv) first and no setup row. (No confirmation dialog for this one.)
  * Install Git: with git removed (`apt-get remove git`, only git itself), Source Control showed
    "Git isn't installed", Install Git → confirmation → apt in a terminal, exit 0, "Git
    installed", the view reloaded. Git 2.47.3 is back.
  * Miniforge: not offered in the UI (miniconda3 counts as conda), so its exact command was run
    in a script: download, checksum, `-b -p ~/miniforge3`, `conda install ipykernel` all
    passed (ipykernel 7.4.0, Python 3.14.7) but it takes 816 MB, not ~400: the dialog text now
    says about 800 MB. The test install and its environments.txt line were removed.
* Item 4: the guest's Copilot CLI had updated itself to 1.0.105 (catalog pins 1.0.103). An ACP
  probe (initialize + session/new, then 25 s of updates) shows the CLI itself offers only
  "auto" (listed twice; one with copilotEnablement "enabled"), and no later model update. So it
  is the account's model availability, not the app or the CLI version: models are enabled per
  account in GitHub's Copilot settings (or limited by an organisation policy). The app already
  shows the duplicate once.
* Item 5, the `port CONDA_SHLVL=0port PATH` prompt prefix: found. Linux Terminal installs a
  DEBUG trap `echo -ne "\e]0;$BASH_COMMAND\007"` (window title per command). `echo -e` turns the
  backslash in conda's hook lines `\export CONDA_SHLVL=0` and `\export PATH` into an ESC, which
  ends the title sequence early, so the rest prints as text. Harmless. Fix (not applied: editing
  ~/.bashrc was blocked by the permission check, waiting for the user): at the top of ~/.bashrc,
  replace that trap with `trap 'printf "\e]0;%s\a" "${BASH_COMMAND//[[:cntrl:]]/ }"' DEBUG`.
* Cleanup: ~/Projects/avf-tests, the test ~/.venv, the 1.0.105 probe copy and the staging files
  in Downloads are removed; git is installed again. The app is left installed and connected.

## 16. XS/S candidates: prompt fix, Plotly updates, /tmp option, effort, measurements (10-28 13:10–13:37; done, checked)
* Prompt prefix fixed (user's permission): the title trap is set in Linux Terminal's
  `~/.bash_aliases` (`trap 'echo -ne "\e]0;$BASH_COMMAND\007"' DEBUG`). ~/.bashrc now replaces
  it, just before conda's block, with `trap - DEBUG` then a `printf "\e]0;%s\a"` trap (the test
  and removal contain no backslashes, since the old trap still runs for them). Backup at
  `~/.bashrc.before-materialcode`. A fresh terminal shows `(base) droid@debian:~/Projects$`.
* Plotly in place (bridge-3 + app): display_data keeps `transient.display_id`;
  update_display_data becomes an `update_display` notification and the app replaces every
  output shown with that id (NotebookDisplays); `clear_output(wait=True)` clears at the cell's
  next output; Plotly redraws with Plotly.react in the loaded page (no reload). Checked: a
  raw-bundle figure updated 5 times stayed one figure ("update 5"), a text display one line,
  the clear_output loop left only "step 3".
  * Finding for the user's mnist notebook: `display(fig, display_id=True)` with a plotly Figure
    can't work in any front end: the Figure's `_ipython_display_` publishes its own output
    without the id, and `handle.update(fig)` does the same, so each epoch adds a figure (seen
    here before the change too). Fix in the notebook: publish the bundle, e.g.
    `plot_handle = display({"application/vnd.plotly.v1+json": fig.to_plotly_json()}, raw=True, display_id=True)`
    and `plot_handle.update({...same...}, raw=True)`. Not edited (the user's file).
* /tmp on disk (Settings → Guest tools → Temp files): the daemon's stats now report
  `tmp_in_memory` and `tmp_mount_masked`; the row shows In memory / Moves to disk when the
  guest restarts / On disk (moved by MaterialCode) / On disk, with Move to disk, Undo or Back
  to memory (confirmed `sudo systemctl mask|unmask tmp.mount` in a terminal). Checked the whole
  loop with one guest restart (force-stop + relaunch of Linux Terminal); then unmasked again, so
  /tmp returns to memory at the next restart (the user's default kept).
* Chat reasoning effort: Copilot CLI 1.0.105 has no ACP option for it, only
  `--reasoning-effort none|minimal|low|medium|high|xhigh|max` at launch. New setting
  `avf.copilot.chatReasoningEffort` (Settings → GitHub Copilot, Default/Low/Medium/High) and an
  "Effort" chip in the chat beside Model and Mode; changing it ends a running agent so the next
  message starts with it. Checked: the CLI opens an ACP session with `--reasoning-effort low`;
  the chip shows. Not checked: a full chat turn (Copilot signed out of suggestions; no quota
  spent).
* Daemon/bridge deployed without the full installer (it would reinstall Copilot CLI 1.0.103
  over the self-updated 1.0.105): new binary in ~/.local/bin, `tools install jupyter`, restart
  through a `systemd-run --user` unit.
* Measurements:
  * App PSS: 209 MB fresh with a notebook open (10-27: 251 MB at rest); 323 MB after two
    Plotly notebooks (graphics 94 MB, native 55 MB: about 45-55 MB per Plotly WebView).
  * TypeScript 7.0.2 (typescript-go, `tsc --lsp --stdio`, 26 MB native binary, no Node): 48 MB
    RSS after hover + completion on a small project, ready in ~2 s. vtsls (catalog today) needs
    Node + tsserver, typically a few hundred MB: switching the catalog is a candidate.
  * Compact layout (window resized to ~570 dp): bottom navigation Files / Editor / Terminal /
    Chat / More works and the notebook fits. Gaps: no way to reach Source Control, Search across
    files, Debug, Output or more terminals (More has Problems, Outline, References, Settings;
    the compact Terminal has no tab strip or +).
* Seen: the chat's Mode placeholder (before a session) reads "Autopilot", though autopilot is
  never re-applied; check `rememberedChatChoice`.
* Cleanup: test notebooks, ~/Projects/avf-tests, TS7 and Copilot probe copies, staging files in
  Downloads removed. App installed and connected.

## 17. Candidates 1-7 (10-28 13:40–14:26; done, checked except 1)
* 1, the mnist notebook's two lines: not applied. Editing the user's notebook was blocked by the
  permission check; candidate 4 makes the notebook work unchanged instead (checked below).
* 2, chat Mode placeholder: it read "Autopilot" for the saved Agent mode (the stored name came
  from a different value). Names are now saved with the value they name
  (`chat-option-<id>-name-of`) and refreshed from the agent's choices each session; a stale or
  missing name falls back to the value's last segment. Checked: "Mode: Agent".
* 3, effort with a real message: Effort Low → "Reply with just the word OK" → "OK"; the guest
  ran `copilot --acp --stdio --reasoning-effort low`. Set back to Default afterwards (the
  agent stopped, as designed).
* 4, `avf.notebook.plotlyDisplayIds` (default on; Settings → Terminal and Jupyter → "Plotly
  figures update in place"): bridge-4 runs a silent snippet in fresh and restarted Python
  kernels that removes plotly's `BaseFigure._ipython_display_` (only if plotly is installed),
  so IPython uses the figure's mime bundle and keeps the display id. Checked with the user's
  exact pattern (`display(fig, display_id=True)`, `handle.update(fig)`): one figure ending at
  "update 5".
* 5, TypeScript 7: catalog entry `typescript` 7.0.2 (npm @typescript/typescript-linux-<arch>,
  sha256 pinned, verified against npm's sha512). New download option `keep_directory` puts the
  package's lib folder in the tool's folder (tsc needs its lib.*.d.ts) behind a `tsgo` launcher;
  Rust test included. Added to the daemon's LSP table and the installer's tool list. Setting
  `avf.typescript.languageServer` (TypeScript 7 / vtsls) in Settings → Language servers; Guest
  tools row; the app offers the install when it's missing. Fixes found on the tablet:
  JSON-RPC now keeps nulls (`processId: null`, which tsgo requires) and the client pulls
  diagnostics (`textDocument/diagnostic`) for servers that don't publish. Checked: "typescript
  ready", completions after `items.` (length, push, …), errors "Type 'string' is not
  assignable to type 'number'" and "Identifier expected".
* 6, compact layout: Terminal has Terminal / Debug / Output chips and New terminal; More adds
  Search and Source Control (chips scroll); starting a debug session opens the Terminal
  destination's Debug tab. Checked at ~570 dp: Source Control lists changes and the branch.
* 7, Python environment chip: status bar "Python: <env>" for .py files (or "Select Python"),
  opening the interpreter picker. ty gets the environment at start (CONDA_PREFIX for conda,
  VIRTUAL_ENV for venvs; allowlisted in ty's catalog entry; RPC starts now carry env),
  basedpyright gets `python.pythonPath` unless set; changing it restarts the server. Checked:
  miniconda3 → "Cannot resolve imported module `torch`"; fourteen → the error is gone.
* Seen: the interpreter picker still listed ~/.venv after it was deleted (cached discovery);
  Linux Terminal and Settings came to the front twice during tests (stray taps outside the app's
  window after resizes).
* Guest: daemon updated twice, bridge-4, ty reinstalled for its allowlist (needs uv on PATH:
  run `tools install` with ~/.local/bin on PATH), typescript 7.0.2 installed. Test files
  removed; the app is left installed and connected.

## 18. Stale environments, problems in the outline (10-28 15:10–15:28; done, checked)
* Stale environments in the pickers: the bridge generated a kernelspec per environment it found
  (`~/.local/share/avf-studio/kernels/avf-*`) and never removed them; `avf--venv` outlived the
  deleted ~/.venv. Bridge-5 prunes its own specs whose interpreter is gone, and hides (doesn't
  delete) any other spec naming a missing interpreter. Checked: the picker lists fourteen,
  miniconda3, system and python3, and offers "Create ~/.venv" again.
* Problems in the outline (setting `outline.problems.enabled`, Settings → Editor, on): each
  Outline entry shows a count badge in its worst problem's colour, counting problems that start
  inside the symbol (a class counts its methods'); a "Problems only · N" filter keeps those
  symbols. The Problems list groups by file (foldable header with a count; errors first, then
  by line). Checked on a test file: Store 3, add 2, helper 2, size and clean none; the filter
  left Store, add, helper; the Problems list showed otest.py · 5.
* Backlog: AI chat session history and management (user).
* Test file removed; the app left installed and connected.

## 19. Problems in the editor, untitled files, Explorer tree, Copilot restart, chat history (10-28 16:10–20:20; done, checked)
User's pick from the backlog list: 1-4 and 6 (5, custom keybindings, skipped for now).
* (1) Problems in the editor, with sora's diagnostics support:
  * Wavy underlines in the problem's colour (the Problems list's colours, `problemColor`). A tap,
    or a mouse hover, shows a tooltip with the message, `source code` and "Quick fix…".
  * Unused code is faded and deprecated code struck through (LSP tags; `tagSupport` advertised).
    The span overlay restyles copies of the analyzer's spans and restores the originals.
  * Marks beside the scrollbar; a tap moves the cursor to that problem.
  * Settings → Editor: `editor.renderValidationDecorations`, `editor.showUnused`,
    `editor.showDeprecated`.
  * More linting (Settings → Language servers):
    * `avf.python.lintRules`: Default / Extended (B, UP, SIM, I, C4, RUF) / All. It becomes Ruff's
      `lint.extendSelect`, sent as `initializationOptions.settings`.
    * `avf.python.typeChecking`: Default / Off / Strict. It sets basedpyright's `typeCheckingMode`
      and ty's `ty.configuration.rules.all`.
    * Checked locally with ty 0.0.94 / Ruff 0.17.3 over LSP. `all = "error"` turns on
      possibly-unresolved-reference and raises warnings to errors; `"ignore"` leaves none.
      Ruff's "ALL" adds D100, ANN001 and others.
  * Code actions now come from every server of the file (ty and Ruff for Python). Each server
    gets back only its own diagnostics at the cursor, with their `data`, which Ruff builds its
    fixes from. Ruff's "Remove unused import" and "Organize imports" now show.
  * Fixed: workspace edits (quick fixes, rename) on the open file replaced its whole text, which
    sent the cursor to line 1 and dropped the colours. They are now applied in place.
  * Fixed: restarting a server (interpreter, server or lint picker) did nothing. `close()` marks
    the server stopped only after shutdown finishes, and the restart ran before that. It now
    waits for `LanguageClient.stop()` and drops that server's old problems.
  * Checked on the tablet: underlines and faded `os`; the tooltip on `undefined_name` ("Ruff
    F821", Quick fix… lists ty's ignore action); Ruff's quick fix removed `import os` with the
    cursor kept; type checking Off hid ty's problems; switching back restarted ty, whose problems
    returned.
* (3) Untitled files get completion and lint:
  * Servers see them as `<workspace>/.untitled/<name>`, never created on disk (ty and Ruff accept
    it). Diagnostics, locations and workspace edits map back to the `scratch:` document.
  * The status-bar language of an untitled file opens a picker (Plain text, Python, TypeScript,
    JavaScript, TSX, JSX), which gives the file that extension.
  * Copilot inline suggestions stay with saved files.
  * Fixed on the way: the first build crashed at launch. Before a workspace exists,
    `scratch:/welcome.py` has no virtual path; `lspDocumentUri` now keeps such URIs as they are.
  * Checked: Untitled-1 → Python → underlines, faded `sys`, problems listed under
    Untitled-1.py; welcome.py reports 4 problems after a restart.
  * Once, on the first launch after install, welcome.py showed none until the next edit. That
    didn't happen again after three restarts. The new `AVFLSP` log tag (`setprop
    log.tag.AVFLSP DEBUG`) logs didOpen and the diagnostics received.
* (4) Explorer tree (`avf.explorer.tree`, Settings, on; off keeps one folder at a time):
  * Folders open in place, indented, with VS Code's chevrons. The open-folder icon was too close
    to the closed one at this size.
  * A Collapse folders button, and "Show only this folder" in a folder's menu.
  * Open folders are remembered across launches and reloaded after file changes.
  * Checked: data → MNIST → raw, Collapse, and data still open after an app restart.
* (2) Copilot exiting after a daemon restart: not reproduced. Five restarts from a transient unit
  each came back to Copilot · Normal within about 6 s. No leftover servers: `KillMode=control-group`,
  and one ty, Ruff and Copilot under the new daemon. The journal had nothing, because the daemon
  logged server exits at debug. Changes:
  * The daemon logs exits and kills at info, with the last 20 stderr lines. The new daemon is
    installed in the guest, with the old binary kept as `avf-native-daemon.previous`.
  * The app retries the start three times (3, 6 and 12 s) instead of once.
* (6) AI chat history. Copilot CLI 1.0.105 keeps its sessions and offers `session/list`,
  `loadSession` and `session/close` over ACP, so the app stores nothing itself:
  * "Past chats" (history icon in the chat header): this workspace's chats, newest first, with
    their age. Tap one to replay it into the pane and continue it.
  * "New chat" (+) starts an empty chat; the previous one stays in the history.
  * A chat's menu offers Rename and Remove from list. ACP has neither, so the name is the app's
    own and removing hides the chat; Copilot keeps its files under `~/.copilot/session-state`.
  * The chat shown continues after the agent stops (idle, reconnect, effort change, Stop): the
    next message reloads its session quietly, without showing the replay again. Setting
    `avf.copilot.chatResume` (on).
  * Checked: the list showed the four chats; the temp-partition chat replayed; Stop, then "What
    word did you reply with before?" got "pong" in the same session (now "Just now", no new
    entry); a rename stayed; a removed chat stayed gone after reloading.
  * Small gap: the header's Stop button can miss that the agent started for the list, until the
    pane recomposes.
* Tests: 155 app tests and all daemon tests pass. The tablet was left with welcome.py as it was,
  the test file deleted, type checking back to Default, and the app installed and connected.

## 20. Chat Stop button, Copilot in untitled files, margin problem dots, editor-neutral controller (10-28 21:20–22:25; done, checked)
User's pick: 1-3 and 5 of the list after batch 19. Also registered: sticky notebook cell
headers and toolbar.
* (1) The chat header's Stop button followed `AcpClient.isStarted`, which Compose can't
  observe. The client now reports start, stop, exit and disconnect through `runningListener`,
  into `chatAgentRunning`. Checked: Stop shows once Past chats starts the agent, and goes away
  when tapped.
* (2) Copilot inline suggestions in untitled files. The scratch gates are gone, and
  `CopilotClient` maps `scratch:` paths to the same `.untitled/` URIs as the language servers
  (`lspDocumentUri`). Checked: Untitled-1.py → `def fibonacci(n):` got a ghost-text body; Tab
  inserted all 13 lines with the cursor at the end.
* (3) Problem dots in the line-number margin: a dot in the line's worst problem colour; a
  breakpoint wins on the same line. It follows `editor.renderValidationDecorations` (the
  setting's text now says so). Fixed on the way: sora keeps line styles in the order they're
  added and looks them up by line, so they're added in line order; line 1's dot was missing
  before. Checked: a warning dot on `import os`, an error dot on `x = missing`; line 1's dot
  turned red when indenting made it a syntax error.
* (5) The controller no longer knows sora. It talks to `EditorSurface`, which gained the cursor,
  offsets and positions, insert/delete, outdent, select all, undo/redo, focus, editor settings
  (`EditorConfig`), line marks (`LineMarks`), problems and the ghost-text flag. The defaults
  work from the text alone, so another engine only overrides what it does faster.
  * `SoraEditorSurface` (workbench) holds all sora calls the workbench used, including the
    problem drawing and the settings application.
  * The neutral problem model moved to `editor/EditorProblems.kt`.
  * `EditorLineCommands` (line moves, bracket jump, Tab indent) take a surface.
  * sora is now only in the adapter, the editor pane (its view, theme and ghost text) and the
    TextMate theme and grammar code: the pieces an Aardink switch replaces.
  * New `EditorSurfaceDefaultsTest`: offsets, insert, outdent, select all, Tab indent.
  * Checked on the tablet: Select All + Tab indented both lines and kept the selection,
    Shift+Tab undid it, Find selected the match, and quick fix and completion still place the
    cursor.
* 159 tests pass. The test untitled file was closed without saving; the app is left installed.

## 21. Sticky cell header, cell run statistics, native notebook outputs (10-29 08:50–09:10; done, checked)
User's pick: 1, 2 and 4 of the backlog list after batch 20 (port 36601).
* (1) Sticky cell header (`avf.notebook.stickyCellHeader`, on). When a cell taller than three
  headers has its top scrolled away, a header stays at the top of the notebook. It shows Run (or
  the spinner), the cell's first line (a tap goes back to the cell's top), its run status and,
  on the selected cell, its actions. The cell's end pushes it out, like a sticky list header.
  The choice is the pure `stickyCell` (NotebookSticky.kt). Checked: the tall cell's header
  stayed with its spinner and live timer while it ran, and shows Run on the output-heavy cells.
* (2) Cell run statistics (`avf.notebook.cellStatistics`, on). The gutter under `[n]` shows a
  live timer while the cell runs, "queued" while it waits, then a check or a cross with the run
  time. A tap puts the finish time in the status bar.
  * Timing comes from the bridge's "busy" notice. It runs executes one at a time in the order
    sent, so each notice starts the oldest waiting cell (`NotebookSession.executing`). The
    bridge needed no change. This also fixes which cell shows the spinner when cells run out of
    notebook order.
  * Results: an `error` reply (an exception or an interrupt) is failed; `aborted` (skipped after
    an earlier error) clears the mark; a kernel exit fails the running cell. Clearing outputs
    clears the marks, as VS Code does.
  * `avf.notebook.recordTiming` (off) saves each run's start and end in the cell's
    `metadata.execution`, as JupyterLab's recordTiming does. Timings saved by either show
    again on reopen. A new run drops a stale timing, as JupyterLab does.
  * Checked: ✓ 1.9s, ✓ 4.0s for the tall cell, ✗ for `1 / 0`. With the setting on, the
    marks were back after closing and reopening. The setting was turned off again afterwards.
* (4) Native notebook outputs (NotebookOutputs.kt):
  * DataFrames (pandas and polars `<table class="dataframe">`, parsed by `OutputTable.kt`)
    draw as native tables in theme colours: header rows stay while the rows scroll, numbers
    align right, rows are striped and the index is shaded. MultiIndex spans are blank as in
    pandas, and filled in once sorted. A tap on a header sorts ascending, then descending, then
    off; missing values stay last. The caption keeps pandas' "rows × columns" or polars' shape.
    `avf.notebook.nativeTables` (on); off shows the HTML as before.
  * The gutter beside the outputs folds them away. This is saved as JupyterLab's
    `jupyter.outputs_hidden` plus classic `collapsed`, and both are read.
  * On the selected cell, each output has a menu:
    * Copy: the table as TSV in its sort order, or the text.
    * Show as table, HTML, plain text, image or Markdown (whatever the output has); Settings
      pick the default.
    * Clear this output, or clear the cell's outputs.
  * Text outputs longer than `notebook.output.textLineLimit` lines (VS Code's key, 30) scroll in
    a box, with "Show all N lines". While the cell runs, the box follows the newest line unless
    you scroll up.
  * What stays a WebView: Plotly, and HTML that isn't a DataFrame (Stylers, rich HTML).
  * Checked: the 25-row frame drew as a table, sorted by score both ways, and copied ("Output
    copied"). Show as HTML switched it back. The MultiIndex frame drew with its spans. The
    120-line loop scrolled after 30 lines. Folding saved `outputs_hidden` and survived a reopen.
* 172 tests pass. New tests: OutputTableTest (pandas, MultiIndex, polars, other HTML, sorting,
  TSV), CellRunsTest (JupyterLab timing, recording, folding keys, durations) and
  NotebookViewTest (sticky choice, views per Settings, copy text, headlines). The test notebook
  `~/Projects/batch21.ipynb` stays in the guest for trying these; the app is left installed.

## 21b. Output menu on hover; why the daemon "dies", and the fix (10-29 09:15–10:05)
* The output menu (⋮ beside each output) now also shows while a mouse or touchpad pointer
  rests over the output, not only on the selected cell. Its open state is kept by the output
  row, because the open menu takes the pointer and ends the hover. Checked on the tablet: the
  selected cell still shows it. Not checked with a real pointer: the `hid` virtual mouse
  registered but moved no pointer on this tablet.
* Investigation (user: the daemon stops during various tasks; reopening the guest fixes it).
  **The daemon never died.** The guest journal shows no unexpected exit, no OOM kill and no
  restart of `avf-native.service`.
  * What fails is Linux Terminal's port forwarder in the guest,
    `forwarder-guest-launcher.service` (`/usr/bin/forwarder_guest_launcher`, root). It reads
    `/usr/sbin/tcpstates-libbpf` (package libbpf-tools), which prints
    `SKADDR PID COMM LADDR LPORT RADDR RPORT OLDSTATE -> NEWSTATE MS`, and splits each line
    on whitespace.
  * When a process or thread name (COMM) has a space, LPORT shifts onto text and the launcher
    exits: `Error: Invalid LPORT format / invalid digit found in string`. systemd restarts it
    in a second, and it reports 19870 as "already opened". But the host never forwards it again
    (no `executing forwarder_guest` afterwards), so the app can't reach a daemon that is still
    running. Only a guest restart recovers.
  * Seen mid-session on 10-28 00:01, 02:38, 10-29 03:13 and 03:16 UTC. The last two were when
    the user reopened the guest.
  * Names with spaces are common now. Python 3.14 copies thread names to the OS (`Thread-2
    (_watc`, ipykernel's `Shell channel`), so Django's dev server threads, a notebook's
    threads and others trigger it. The 03:16 crash came seconds after Django's port 8000 was
    used.
  * Reproduced on 10-29 12:25 UTC: one `listen()` from a Python thread named `name with space`
    crashed the launcher and cut the forward (`/health` stopped answering). Stopping and
    starting the daemon did not bring it back; a guest restart did.
  * Fix (user's pick: a Settings row, and apply it; done and checked the same morning):
    * The wrapper is `guest/tools/tcpstates-space-safe.pl`. It runs the real tool through
      `stdbuf -oL` and joins a spaced COMM with `_`.
    * The daemon embeds the wrapper. `sudo avf-native-daemon guest fix-port-forwarding [--undo]`
      (forwarder.rs) diverts the tool with `dpkg-divert --local --rename` and installs the
      wrapper in its place; undo reverses both. It doesn't restart the forwarder, since a
      restart is what loses the forwards, so the fix applies from the next guest start. The
      subcommand runs before any daemon set-up, so as root it creates nothing.
    * The stats report `forwarder_fix_installed` / `forwarder_fix_active`. Active means a
      process runs `tcpstates-libbpf.real`, i.e. the forwarder started through the wrapper.
    * Settings → Guest tools → Port forwarding fix shows Off with Apply, then "takes effect when
      the guest restarts", then On, with Undo. It runs in a visible terminal, like /tmp.
    * `scripts/install-native-daemon.sh` applies it on new guests when sudo works without a
      password.
    * Checked on the tablet: Apply ran in the terminal, and the diversion was added. After a
      guest restart the row reads "On (installed by MaterialCode)". The reproduction then used
      threads named `name with space` and `Thread-9 (serve)`. The forwarder didn't restart and
      logged no error, `/health` still answered through the forward, and the forwarder logged
      the ports as `name_with` and `Thread-9_(` in real time.
  * Upstream report draft: [docs/upstream/terminal-port-forwarder-space-in-name.md](upstream/terminal-port-forwarder-space-in-name.md),
    not filed yet. Its dependency-free reproduction (`nc` copied to `/tmp/my nc`) was checked:
    the column read as LPORT holds `127.0.0.1`.

## 22. Open folders and recent ones, outputs with scripts, app clean-up (10-29 10:10–10:50; done, checked)
User's pick: 2 and 3 of the backlog list after 21b, and "clean up the behaviour of the app
(welcome.py always open, for example)".
* (2) Open Folder and Open Recent.
  * File > Open Folder (Ctrl+K Ctrl+O; also in the ⋮ menu, from a tap on the workspace name in
    the top bar, and on the empty editor) opens a dialog:
    * Recent folders, each removable, then the guest's roots as chips.
    * A folder browser: up stays inside the roots, hidden folders come last, and a new folder can
      be made in place.
  * Opening a folder makes it the workspace, as VS Code does in its window:
    * Tabs close with their drafts kept (hot exit), and come back with that folder.
    * Language servers, Copilot and the chat agent restart in the new folder, and Explorer, Search,
      Quick Open, Git and Problems reset. Terminals keep running.
    * The app reopens the last folder on the next connect, or the guest's first root if the
      folder is gone.
  * Sessions are saved per folder (`session:<path>`); the old single session is read once as a
    fallback. Recent folders: `recent-workspaces`, at most 10.
  * The Explorer treats the open folder as its top, even when the daemon serves folders above it.
  * Quick Open no longer walks hidden folders (except `.github`, `.vscode`, `.devcontainer`) or
    conda installs, so a home folder stays fast.
  * Daemon: a local guest now serves `~/Projects:~` (`AVF_WORKSPACE_ROOTS`, installer); a LAN
    host still serves only its workspace. The tablet's unit was updated (the old one is kept as
    `avf-native.service.before-home-root`).
  * Checked: Projects → django_example (tabs closed, README.md from the old session) → app
    restart (django_example came back) → Open Recent → Projects (all five tabs and the expanded
    folders back).
* (3) Outputs with scripts (`avf.notebook.scriptOutputs`, on). As in VS Code, they run in their
  own WebView: JavaScript and network on, no bridge into the app, no file or content access, and
  the view grows with its content.
  * Vega and Vega-Lite types (`application/vnd.vega(lite).vN+json`) draw with vega-embed from
    jsDelivr (v6 specs get the 6.x libraries).
  * HTML with scripts runs: Altair's HTML renderer (what Altair emits outside JupyterLab), folium
    and pyvis.
  * Bokeh 3 splits a plot into an HTML `<div>` and a JavaScript-only output with
    `bokehjs_exec`. A JavaScript-only output now runs inside the HTML output before it. The
    loader from `output_notebook()` runs first; without one, BokehJS loads from Bokeh's CDN at
    the output's version.
  * Live ipywidgets need the kernel's comm messages, which the bridge doesn't carry. They show
    their text form and a note, and are a new backlog item.
  * Checked with `~/Projects/batch22.ipynb`, made by nbclient in a throwaway `uv run` environment
    (altair, bokeh 3.10.1, ipywidgets; the user's environments untouched): the Altair bar chart,
    "BokehJS 3.10.1 successfully loaded", the Bokeh line plot with its toolbar, the Altair HTML
    chart, and the slider's text with the note. nbclient's timing showed as run marks, which
    also confirms reading saved timings.
* Clean-up:
  * No scratch welcome.py any more. Nothing opens by default. The empty editor offers Open
    folder (or Connect), New untitled file and the last five folders.
  * Untitled files come back after a restart with their text, as VS Code's hot exit does
    (`session-untitled`). Checked: Untitled-1 survived a force-stop.
  * The side bar view, the panel (shown, and its tab) and the chat pane come back on the next
    launch, under `avf.session.restore`.
  * Status bar messages clear after 10 seconds, as VS Code's do; Output keeps them all.
  * A notebook that names its kernel shows it ("Python 3 · Not started") until it starts,
    instead of "Select kernel".
  * Settings toggles: script outputs got one; the rest follow `avf.session.restore` or need none
    (Output keeps the status history).
* 176 tests pass (new: script outputs and Bokeh pairing, per-folder sessions). The app is left
  installed.

## 23. Parameter hints, symbol highlights, save clean-ups and format on paste (10-29 11:00–11:55; done, checked)
User's pick: 6, 7 and 11 of the list after batch 22 (spec candidates 1, 2 and 6).
* Parameter hints (`editor.parameterHints.enabled`, on; Ctrl+Shift+Space shows them):
  * The client now advertises signatureHelp (context, label offsets, active parameter) and keeps
    the server's trigger and retrigger characters.
  * Typing a trigger (`(`, `,` for ty) asks for hints. While they show, any edit or cursor move
    asks again, as a retrigger carrying the hints shown, so the bold parameter follows and the
    card goes when the cursor leaves the call.
  * The card sits above the cursor's line (below it on the first lines). It shows the signature
    with the current parameter in bold in the theme's primary colour, its documentation (or the
    signature's), and "1/3" for overloads. Escape closes it; switching files closes it too.
  * Checked with ty: `result = scale(` showed `(values: list[float], factor: float = ..., *,
    offset: float = ...) -> list[float]` with `values` in bold and the docstring under it.
    After `x,` the bold moved to `factor`; Escape closed it.
* Symbol highlights (`editor.occurrencesHighlight`, on; "off" or false turns it off):
  * `textDocument/documentHighlight` runs 250 ms after the cursor rests, with an empty
    selection. The uses get a background through the span overlay (a new background colour id in
    the style bits); writes are stronger (VS Code's wordHighlightStrongBackground).
  * Dark+/Light+ colours by default; Material themes use the primary for reads and the tertiary
    for writes. An edit clears them until the next answer, and a stale answer is dropped.
  * Checked: the cursor on `total` marked its four uses, with the two assignments lighter.
* Save clean-ups, VS Code's keys, all off by default: `files.trimTrailingWhitespace` (Markdown
  is left alone, since two spaces are a line break there), `files.insertFinalNewline` and
  `files.trimFinalNewlines`.
  * They run on every save, the auto ones included. An auto save leaves the cursor's line
    untrimmed, as VS Code does. The open editor gets them as edits (so they undo); a file saved
    in the background gets them in its text.
  * The edits come from a pure function (`saveCleanupEdits`), which keeps `\r` of CRLF breaks.
  * Checked: `notes23.txt` (trailing spaces, a tab, three blank lines at the end) saved as
    exactly `line one\nline two\nlast line\n`.
* Format on paste (`editor.formatOnPaste`, off): range formatting of what was pasted, when the
  formatter offers it (Ruff does). It applies only if nothing was typed since the paste. Pastes
  from sora's own menu and selection handles now go through the workbench too.
  * Checked: pasting `y=[1,2 ,3]` gave `y = [1, 2, 3]`; the original line stayed.
* Fixed while checking: opening Settings with an unsaved file and auto save on focus change
  crashed. The auto save ran after the editor pane had gone, and the clean-up edits went to a
  closed editor ("Document is not open"). `TextEditorHost.isOpen` now sends them to the text
  instead. Checked: the same steps no longer crash.
* The four new save and paste settings were switched back off after the checks. Test files
  `~/Projects/batch23.py` and `notes23.txt` stay in the guest. 183 tests pass (new:
  SignatureHelpTest, SaveCleanupsTest).

## 24. Claude Code and Gemini, offline mode, inlay hints, Markdown preview, pinch to zoom (10-29 21:20–22:30; done, checked except pinch)
User's pick: 3, 5, 7, 13 and 11 of the list after batch 23 (port 36601).
* Chat agents (`avf.chat.agent`: copilot, claude-code or gemini; a picker in the chat's title and
  in Settings → Chat, plus "Chat: Use …" commands):
  * Catalog tools `claude-code` and `gemini` (ACP agents). Both install through one bundled guest
    script, `avf-node-agent`, which fetches Node.js 24.22.0 (official tarball, SHA-256 pinned)
    and the pinned npm package into ~/.local/share/materialcode: Claude Code's ACP adapter
    `@agentclientprotocol/claude-agent-acp@0.91.0` (it carries the Claude Code CLI) and
    `@google/gemini-cli@0.64.0` (`gemini --acp`). Nothing is global; `claude-agent-acp`,
    `claude` and `gemini` commands are written to ~/.local/bin unless the user has their own.
  * Daemon: script installs can name `setup` arguments, which the installed script runs once
    (output in the installer's terminal); a failing setup fails the install.
  * Not installed: the first message says so and offers the install (Guest dependencies rows
    too). Sign-in: both answer -32000 "Authentication required" like Copilot; the pane's Sign in
    runs `avf-node-agent login <agent>` in a terminal and lifts the sign-in link into a chat card
    with "Open sign-in page" and a code field that types into the waiting login. Gemini then
    needs `/quit`, which the card's Done sends. Gemini also takes `GEMINI_API_KEY` in
    ~/.gemini/.env.
  * Each agent keeps its own model and mode choices; the reasoning-effort chip is Copilot-only
    (Claude Code lists effort as a session option). Switching agents starts an empty chat.
  * Checked on the tablet (aarch64): both installed from the chat's offer (Claude Code ~330 MB,
    Gemini ~100 MB, Node.js 205 MB shared), started, listed their options (Claude Code: Mode
    Manual, Model, Effort, Fast mode) and asked for a sign-in; the cards showed the claude.com
    and accounts.google.com links and the terminals waited for the code. Sign-in itself needs
    the user's accounts and was left to the user (both cancelled). Running: Claude Code 312 MB
    (Node 94 + CLI 217), Gemini 375 MB (it restarts itself as a second Node process).
  * Fixed while checking: Gemini's login chose Google sign-in in a new ~/.gemini/settings.json;
    after a cancelled sign-in, `gemini --acp` then printed its sign-in prompt into the protocol
    stream and read the app's first request as the code. The login now takes that choice back
    when no credentials were saved (and the tablet's stray file was removed).
* Offline mode (`avf.offline.openLastFolder`, on):
  * Without a guest (auto-connect fails, or no connection set up), the last folder opens from
    this device's copies (the encrypted document cache): its tabs as they were, editable. Saves
    queue as before ("Saved locally; queued until guest reconnects") and go to the guest on
    reconnect; clean tabs that changed in the guest meanwhile are read again.
  * Explorer offline lists the folder's files this device has a copy of (opened since, plus the
    session's tabs); the start page lists recent folders to open offline.
  * Files on the device: "Open from device…" (start page) and "File: Open File from Device..."
    use Android's file picker. They open and save through their content URI (persisted
    permission), come back after a restart, and have no language servers or Copilot (path
    `device:/<encoded URI>/<name>`; the crumb reads "This device").
  * Checked: with the daemon stopped and the app restarted, the tabs and the offline Explorer
    came back; an edit to batch24.py saved locally and was written to the guest after Retry
    ("Reconnected and saved …"). `device24.txt` from Downloads opened, survived a restart, and
    its edit landed in the file on the device.
  * Fixed while checking: a device file crashed the app (its path went into a `file://` URI for
    the problem list). `lspDocumentUri` now keeps anything but absolute guest paths as is. Also
    quieted the "Connect to a guest to use Git" message from background refreshes.
* Inlay hints (`editor.inlayHints.enabled`, on; off/offUnlessPressed turn it off):
  `textDocument/inlayHint` for the visible lines ±100 (again on scrolling past them, on edits
  after 400 ms, on `workspace/inlayHint/refresh`). sora 0.23.6 has inlay-hint classes but no
  renderer and can't open a gap in a line, so the hints are chips at the line's end, each with
  its code: `total: int`, `values=data`. Checked with ty on batch24.py. Fixed: a problem dot
  widened the gutter and left the chips over the code until the next scroll.
* Markdown preview (Ctrl+K V to the side, Ctrl+Shift+V instead of the editor; two buttons at the
  breadcrumbs' end): commonmark-java 0.30.1 with GitHub tables, strikethrough, task lists and
  autolinks, in a WebView in the app's colours. Raw HTML passes as in VS Code, but a content
  security policy lets only the page's own script run. Relative images come from the guest,
  links to files open them, web links the browser. It scrolls with the editor
  (`markdown.preview.scrollPreviewWithEditor`, on) through each block's source line. Checked:
  table, tasks, code, the local PNG, and the `<script>` in the quote did not run. Fixed: the
  side layout's new editor lost its events (the old view's cleanup closed the new binding), so
  scroll sync, inlay hints and LSP changes stopped; `TextEditorHost.close(uri, surface)`.
* Pinch to zoom (`avf.editor.pinchToZoom`, on): sora's own pinch, bounded to 8–40, and the size
  is saved as `editor.fontSize` 600 ms after the fingers stop. Not checked: adb can't inject two
  fingers here (`sendevent` is denied on the touchscreen).
* Guest lesson: `cp` from /mnt/shared made crosvm's virtio-fs panic and killed the VM (the new
  daemon was left at 0 bytes); updates now read the share with `cat`.
* Test files `~/Projects/batch24.{py,md,png}` and `/sdcard/Download/device24.txt` stay. The chat
  is back on Copilot. 198 tests pass (new: InlayHintsTest, ChatAgentsTest, MarkdownRendererTest,
  device and offline repository tests), plus 2 daemon tests.

## 25. Keyboard shortcuts, Quick Open modes, image viewer, Ports, preview and pinned tabs (10-31 20:40–21:25; done, checked except pinch)
User's pick: 1, 5, 7, 8, 13 and 11 of the list after batch 24 (port 39891).
* Custom keyboard shortcuts (`keybindings.json`, VS Code's format, kept on the device like user
  settings): Keyboard Shortcuts (Ctrl+K Ctrl+S) lists every command with its keys; a tap opens a
  recorder that takes one stroke or a two-stroke chord from the keyboard (Enter saves, Escape
  cancels), warns about keys another command has, and offers Remove and Reset. It writes rules
  as VS Code does: the new key, plus `-command` rules that drop the defaults. "Edit as JSON"
  ("Open Keyboard Shortcuts (JSON)") takes comments and trailing commas; rules for unknown
  commands or keys no keyboard here sends (cmd/meta) are skipped and named. `when` clauses are
  kept but not evaluated: a rule works where its command works (editor-only commands in the
  editor). No setting: the file is the setting. Checked: recorded Ctrl+Alt+K for Toggle Word
  Wrap, which then wrapped the editor while Alt+Z did nothing; the JSON matched; Reset brought
  Alt+Z back.
* Quick Open modes by prefix, as in VS Code: `>` commands (Ctrl+Shift+P is now Quick Open with
  `>`), `@` symbols in the file (Ctrl+Shift+O; the Outline view moved to "Show Outline" and the
  rail), `#` workspace symbols (Ctrl+T; `workspace/symbol` from the Python and TypeScript
  servers, 200 ms after typing), `:` line and column (Ctrl+G; the status bar's Ln/Col still opens
  the number-pad dialog), `?` the list of modes. Checked with ty: `@` listed batch23.py's
  symbols with kind and line, `#sca` found `scale` in batch23.py and batch24.py and opened it,
  `:3:12` went to line 3 (an empty line, so column 1).
* Code folding: not possible with sora 0.23.6. It has a `FoldingRegion` class that nothing uses,
  and no way to hide lines. Folding comes with the Aardink switch (it has folding built in).
* Image viewer: PNG, JPEG, GIF (first frame), WebP, BMP, ICO, HEIC and AVIF open in a viewer
  tab instead of failing as binary, from the guest or the device (up to 16 MB; sides over 4096 px
  are subsampled). Pinch and Ctrl+wheel zoom around the fingers, drag or wheel pans, a double tap
  switches fit/actual size, and a toolbar has zoom out/in, the percentage (tap for 100%) and fit;
  Ctrl+= and Ctrl+- zoom the image. Actual size is one image pixel per dp; zoomed in past 2×,
  pixels stay square. Transparent parts show a checkerboard. SVG files open drawn by AndroidSVG
  1.4 (Apache-2.0; no scripts, nothing fetched), vector-sharp at any zoom, with the Markdown
  preview's two buttons to show the source beside it or alone; edits redraw it
  (`avf.svg.openAsImage`, on; off opens SVG as text). Checked: batch24.png (120×60) at 100%,
  fitted (696%) and back; batch25.svg drawn, sharp when fitted, and side by side with its
  source. Not checked: pinch (adb can't inject two fingers) and a double tap (two adb taps are
  too far apart).
* Ports (a panel tab, and "Show Ports"): the daemon's port scan (it already sent ports opening
  and closing) now carries the command line of the process holding each port, found through
  `/proc/<pid>/fd` socket links for new ports only. The view lists port, command and
  `localhost:<port>`, with Open in browser and Copy address. Hidden unless asked: the daemon's
  port, Jupyter kernels', the app's bridges and other users' services (ssh 22, DNS 53, Linux
  Terminal's ttyd 7681). A server starting in the guest is announced in the status bar
  (`remote.autoForwardPortsNotify`, on). Checked: `python3 -m http.server 8765` showed up with
  its command and the status message; Open in browser opened Firefox at localhost:8765, which
  loaded once Linux Terminal's "open a new port" notification was accepted; stopping the
  server removed the row. The guest daemon was updated (sha256 1c783243…ce0f, copied with
  `cat`).
* Preview and pinned tabs (`workbench.editor.enablePreview`, on): a single tap in Explorer or on
  a search match opens an italic preview tab that the next one replaces; editing it, a second
  tap within 500 ms, a double tap on the tab, Pin, or Keep Editor Open (Ctrl+K Enter) keeps it.
  Notebooks never open as preview (closing one would stop its kernel). A long press on a tab
  opens Pin/Unpin, Keep open, Close, Close others and Copy path. Pinned tabs (Ctrl+K
  Shift+Enter toggles) go first, show a pin instead of the close button (tap it to unpin), and
  stay on Close Other Editors. Both are saved with the folder's session. Checked: previews
  replaced each other, two quick taps kept batch23.py, Pin moved it first, and after a restart
  it was still pinned and the SVG still a preview.
* Also: the status bar hides line, encoding and language for an image.
* Test file `~/Projects/batch25.svg` stays (with batch24's). 209 tests pass (new:
  KeybindingsTest, QuickOpenTest, the port packet test), plus the daemon's port tests (one new:
  finding a socket's process).

## 26. Variable explorer (10-31 21:25–21:35; done, checked)
User's pick: 12 of the list after batch 25.
* Variables (a panel tab; the notebook toolbar's `{}` button; "Jupyter: Show Variables"), as
  VS Code's Jupyter Variables: the notebook's kernel's names with type, size (rows × columns,
  length) and a short value; modules, functions, classes, `_` names and IPython's own are left
  out (first 500 names). A filter field and a refresh button; a tap on a plain row shows its
  whole value. It follows the active notebook (or the last one shown) and refreshes after each
  run while the tab is open; a closed tab asks the kernel nothing, so no setting.
* DataFrames, Series and 1–2 dimensional arrays open in a data viewer: their first 1,000 rows
  in the notebook's native table (index first, numbers right-aligned, tap a column to sort).
* Bridge: `variables` and `table` requests go through the same queue as cell runs (one at a
  time, after the cells before them). Each one is a silent execute (no history, no execution
  count) that defines a small helper and reads its JSON back as a user expression. Other kernels
  than Python say the view is for Python. The guest daemon was updated (sha256 82ab7469…d85f)
  and the bridge reinstalled with `tools install jupyter`.
* Checked with batch25.ipynb on Python (fourteen): after Run all the view listed arr (3 × 4),
  config, df (DataFrame 500 × 3), ratio, rng, summary (Series), total and words; df opened in
  the viewer (500 rows) and sorted by radius descending; arr opened as a 3 × 4 table; a new cell
  `extra = 7` ran as [3] (the silent looks took no counts) and `extra` appeared.
* Test file `~/Projects/batch25.ipynb` stays. 211 tests pass (new: KernelVariablesTest).

## 27. Syntax colours on demand, replace in files, Explorer marks, conflicts and side-by-side diff, terminal find and links, coloured outputs, launcher shortcuts and Open with (10-31 21:40–22:20; done, checked)
User's pick: 1, 6, 7, 8, 9, 10 and 14 of the list after batch 26 (port 39891).
* Syntax colours on demand (`avf.languages.download`: ask, always, never; Settings → Languages):
  a file with no grammar whose type one of VS Code's 46 built-in language extensions covers
  (SQL, Rust, Go, YAML, shell, C/C++, Dockerfile, Makefile…) gets a bar above the editor:
  Download, Not now, Never. The pack comes from Open VSX (`vscode` namespace, 1.95.3, 10–60
  KB), pinned by version and SHA-256 in the app (`assets/LanguagePacks.kt`, generated from
  open-vsx.org on 10-31), installed with the existing .vsix installer, and the open editors are
  made again with the colours. Exact names (Dockerfile, Makefile) now count as well as
  extensions. Settings lists the installed ones (Remove) and "Get colours for a language…" picks
  any pack. Checked: batch27.sql offered "vscode.sql 1.95.3", downloaded and was coloured.
* Replace across files (Search's chevron opens a replace field): each match previews the old
  text struck through and the new beside it; a button per match, per file, and Replace All
  (asks first with the count). Regex replacements take `$1`, `${name}`, `$0`/`$&`. Matching is
  per line, like ripgrep. Open files change in their editor and stay unsaved; closed files are
  read, changed and saved (a conflict leaves them alone and says so). Checked: one match, then
  Replace All (case-insensitive) in a closed file, confirmed with `cat`.
  * Found while checking (from batch 9): search columns were one to the right. The daemon sends
    ripgrep's 1-based column and the app took it as 0-based, so highlights were shifted and a
    tapped result landed one column late. Fixed in the codec; the protocol field is documented.
* Explorer marks (`git.decorations.enabled`, `problems.decorations.enabled`, both on): changed
  files in VS Code's Git colours with their letter (M, U, A, D, R, ! for a conflict), files with
  problems in red/yellow with their count, and folders take the most important colour below
  them with a dot. Git status refreshes when Explorer opens and with its refresh button.
  Checked: untracked files green with U, data/ and django_example/ with a dot, batch27_err.py
  yellow with 1.
* Merge conflicts: each conflict is tinted as in VS Code (current green, incoming blue, markers
  stronger) with Accept Current / Incoming / Both on the `<<<<<<<` line; commands for the one at
  the cursor, all current/incoming, next/previous. A conflicted file in Source Control opens in
  the editor. Checked: Accept Incoming then Accept Both on batch27_conflict.py ("No conflicts
  left …; save it and stage it").
* Side-by-side diff in Source Control's diff dialog (default where the screen is ≥ 700 dp wide;
  Inline beside it): old left, new right, line numbers, a changed line's changed part marked.
  Checked on a throwaway repository (created in ~/Projects/b27repo and removed afterwards).
* Terminal: Ctrl+F in a terminal (and a search button) opens a find bar that lists the matching
  lines of its output, matches marked, following new output; a tap opens a link in the line
  (else copies it). "Terminal: Open Detected Link…" (link button) lists web addresses and
  file:line references (Python frames, `path:12:5`) newest first; files open at their line
  (relative ones from the workspace). Web addresses in the terminal were already tappable
  (the library's own detection). The library can't scroll its view to a line, so find lists
  the lines instead of jumping. Each terminal keeps a plain-text copy of its output for this
  (up to 10,000 lines). Checked with batch27_err.py's output: 4 links, frame :10 opened at line
  10, `batch27_words.txt:2:5` at Ln 2, Col 5.
  * Found while checking (from batch 12): jumping into a file that wasn't open yet ran before
    its text was in the editor; a column then crashed the app (sora throws past a line's end).
    The jump now waits for the text, and the editor clamps positions it is given.
* Notebook outputs keep their ANSI colours (16, 256 and RGB, bold, italic, underline, inverse;
  the terminal's palette) instead of stripping them, so IPython tracebacks look as in VS Code.
  Traceback references are links: `Cell In[2], line 4` selects that cell, `File ~/x.py:12` and
  `File "x.py", line 12` open the file at the line. Checked with batch27.ipynb.
* Launcher shortcuts (`avf.launcher.recentFolders`, on): long-pressing the app icon lists the
  last four folders; one opens that folder (now, or once the guest connects). "Open with": text
  and code files (text/*, JSON, JS/TS, XML, YAML, TOML, shell, Python, SQL, ipynb) from other
  apps open as device files (saved back when the app granted write). The activity is
  singleTask now, so these reuse the open window. Checked: the shortcuts registered, the
  OPEN_FOLDER intent switched the workspace, and a VIEW intent for Downloads/device24.txt
  opened it.
* Test files `~/Projects/batch27.{sql,ipynb}`, `batch27_conflict.py` (resolved),
  `batch27_err.py`, `batch27_words.txt` stay. 227 tests pass (new: LanguagePacksTest,
  SearchReplaceTest, DiffModelsTest, ExplorerDecorationsTest, TerminalTextTest, AnsiTextTest).

## Next pass (registered 10-27 23:35, updated 10-28 13:06)
* Batch 15 did the carried-over tests (Copilot signed out, the setup paths, reconnect cap,
  Copilot model list, prompt prefix). Left over:
  * Miniforge's Install row from the UI on a guest without conda (its command is verified).
  * Copilot models beyond "Auto" depend on the user's GitHub Copilot settings; nothing to do in
    the app unless the account offers more and the picker still shows one.

## Mapped for later (user, 10-27)
* Chat adjustments beyond the model/mode picker (batch 11). (Reasoning effort done in batch 16.)
* (Done in batch 24.) Claude Code and Gemini support alongside Copilot (chat agents; ACP where they speak it).
* (Done in batch 19.) AI chat session history and management (user, 10-28): keep past conversations (title, date,
  workspace), reopen one (ACP `session/load` where the agent supports it, else read-only
  history), rename and delete them, start a new one beside the current; check what Copilot CLI
  keeps itself (it lists sessions in its own store) before storing anything in the app.
* (Done in batch 11: auto-save modes after a delay, on focus change and on window change.)
* (Done in batch 24.) Offline experience: the editor alone when no guest is reachable (open/edit local and cached
  files, no tools).

## 28. Output types, cell drag and undo, Interactive window, key bar, next edit suggestions (11-01 11:00–11:50; done, checked)
User's pick: 2, 5, 6, 7 and 8 of the backlog list after batch 27 (port 39891), then a backlog
review against the spec.
* (5) More output types. `image/svg+xml` is drawn natively (AndroidSVG) at its own size, up to the
  output's width. `text/latex` (SymPy, IPython's `Math()`/`Latex()`) is drawn with KaTeX 0.16.11
  from jsDelivr in the isolated script WebView; offline it shows the source. `application/json`
  (IPython's `JSON()`) is a tree: tap an object or array to open it, 200 children at most per
  node, then "… N more". Each is in the output menu's "Show as", and Copy gives the SVG, the
  LaTeX or indented JSON. Setting: "Draw LaTeX" (`avf.notebook.latex`); SVG and JSON need none
  (plain text stays one tap away in the menu). Checked with batch28.ipynb: the SVG at 240×90,
  ∫x²dx = 1/3, the tree opened at `items`. Found on the tablet: the SVG first filled the width.
* (6) Cells move by a drag handle in the selected cell's gutter (the list scrolls at its edges;
  a cell swaps once it passes its neighbour's middle, so tall and short cells don't flicker).
  Delete leaves "Cell deleted · Undo" for 10 seconds; "Notebook: Undo Delete Cell" brings back
  the last 20, with their outputs, where they were. New commands: Move Cell Up/Down (Alt+Up,
  Alt+Down, as VS Code), Delete Cell, Undo Delete Cell. No setting: the handle shows only on the
  selected cell. Checked: third dragged above first, deleted, Undo put it back with its run
  mark, Alt+Up moved it above the JSON cell.
* (7) Interactive window for `# %%` cells of .py files (also `# In[ ]`, `# <codecell>`;
  `# %% [markdown]` cells never run). The editor draws a rule above each marker and Run Cell,
  Run Above, Run Below after it (setting `jupyter.interactiveWindow.codeLens.enable`).
  Ctrl+Enter runs the cell at the cursor and Shift+Enter runs it and moves to the next, only in
  a file with cells. Palette: Run All Cells, Run Cells Above, Run Current Cell and Below, Run
  Selection/Line in Interactive Window, Create Interactive Window. The panel's new Interactive
  tab shows each run's code (file and line above it) and outputs, with its own kernel (picker,
  interrupt, restart, clear, Variables, export as a notebook next to the file, close), and a box
  to type more code (Shift+Enter). It's a hidden notebook session per file, so outputs,
  Variables and the data viewer work as in notebooks. `Cell In[3], line 2` in a traceback opens
  the .py file at that line. Code above the first marker is in no cell, as in VS Code. Checked
  with batch28.py: Run Cell, Run Below (three runs), the NameError's link opened line 16, the
  input box ran `import math`, Ctrl+Enter drew √42 ≈ 6.481, Shift+Enter moved to line 19,
  Variables listed x and y. Not checked: export (it now picks `name-2.ipynb` when `name.ipynb`
  exists, as here).
* (8) Key bar above the on-screen keyboard (setting "Key bar", `avf.keyBar.enabled`): Esc, Tab,
  Ctrl, Alt, Shift, arrows (repeat while held), Home, End, PgUp, PgDn, sent as a keyboard's keys.
  Ctrl, Alt and Shift latch for the next key (tap twice to lock); with Ctrl or Alt latched, the
  next letter typed on the on-screen keyboard becomes the shortcut: in the terminal a control
  character (Ctrl then C is ^C) or Escape first for Alt, in the code editor and notebook cells
  the key combination (Ctrl then S saves). It shows only while the on-screen keyboard does.
  Checked with `show_ime_with_hard_keyboard` on for the test (restored to 0): Ctrl+L cleared
  the terminal, ↑ recalled the last command, Ctrl+U cleared the line, Ctrl+A selected all in
  the editor and in a cell. Found on the tablet: Samsung's keyboard resends the word being
  typed ("matha" after "math", from `setComposingRegion`), so the editor's connection now
  tracks that word and takes the new letter; ← drew lower than the other arrows (icons now).
* (2) Next edit suggestions (setting "Next edit suggestions",
  `github.copilot.nextEditSuggestions.enabled`, on). 600 ms after an edit (or the suggestion
  delay, if longer) the app asks Copilot's language server (1.560.0) with
  `textDocument/copilotInlineEdit`; an edit for the current document version is shown and
  reported with `textDocument/didShowInlineEdit`, and accepting it runs its command (Copilot's
  acceptance telemetry). The editor tints and strikes through what goes, and a card under the
  edit shows the lines as they'd read, with what's new in green. An edit off screen gets a chip at
  the top or bottom ("↓ Copilot's next edit at line 40"). Tab goes to the edit when the cursor is
  more than a line away, then accepts it; Esc dismisses; a ghost-text suggestion at the cursor
  takes Tab first. Palette: "Copilot: Accept Next Edit Suggestion", "Copilot: Suggest the Next
  Edit". A server without the method says so once and isn't asked again until it restarts.
  Checked on batch28_nes.py: after renaming `self.x` to `self.xpos` in two places Copilot
  proposed line 10, Tab went there, Tab accepted; renaming `self.y` then chained lines 7, 10 and
  14 with Tab, Tab each. The first rename alone got no suggestion. Found on the tablet: an edit
  on the last line crashed the app (the card's position read the line after the file's end);
  fixed. Not checked: the off-screen chip. Known: a problem tooltip at the cursor can cover the
  card until the cursor moves.
* Test files `~/Projects/batch28.{py,ipynb}`, `batch28_nes.py`.

## 29. Completion while typing, find widget, Markdown cells, plot viewer (11-01 12:00–13:50; done, checked)
User's pick: 6, 7, 20 and 23 of the backlog list after batch 28 (spec-review items 1, 2, 15, 18).
* (6) Completion while typing. The language server's completions now fill sora's suggest popup
  at the cursor (the palette dialog is gone; Ctrl+Space opens the popup). A `Language` wrapper
  (`SoraCompletionLanguage`) asks on sora's completion thread after each typed letter or trigger
  character (`.` for Python; TypeScript's own set), posting the request to the main thread so it
  follows the edit's didChange, and keeps one list per word being typed, filtering it as the word
  grows (fuzzy, prefix and word-boundary first, then the server's `sortText`); it asks again only
  when the server marked the list incomplete. Not in a line comment, not after a digit. Items show
  their kind, `labelDetails` and module; the edit runs from the item's insert range (or the word)
  to the cursor; `additionalTextEdits` (auto-imports) are applied in the same undo step, and for
  servers that send them only on `completionItem/resolve` after the insert. Snippet text loses its
  placeholders (snippets are backlog 3). Client capabilities now announce labelDetails,
  insert/replace, resolve and itemDefaults. Files without a server keep the grammar's word
  completion. Setting "Suggestions while typing" (`editor.quickSuggestions`). Checked with ty on
  batch29.py: `counter.mos` offered `most_common` (method, signature), Enter took it;
  `defaultdic` offered `DefaultDict (import typing)`, `collections.defaultdict` and Django names,
  and Enter inserted `DefaultDict` and `from typing import DefaultDict` on line 1. Found on the
  tablet, all fixed: a problem's tooltip at the cursor covered the popup (it now waits while the
  popup shows); sora leaves no item selected, so Enter typed a new line (the first item is now
  selected after each refresh); Samsung's keyboard ends the word it composes on Enter, which
  closed the popup before the key arrived (Enter, Tab, ↑, ↓, Esc now go to the popup before the
  keyboard app); a list from a request a newer key had replaced could still show and then
  accept nothing (checked before publishing, and accepted at the cursor if it shows anyway);
  sora drops the popup when keys come within 70 ms (off: the kept list makes each key cheap);
  Replace All's edit opened the popup (only edits while the editor has focus ask now); the
  first request after the app starts can take seconds while ty indexes, so the wait is 15 s.
* (7) Find widget at the top right of the editor, replacing the Find dialog: match case, whole
  word and regex beside the query, "3 of 12" (20,000 matches at most, then "20000+"), previous
  and next, Find in Selection (its offsets follow edits inside it), close; the chevron opens
  Replace with Preserve Case, Replace and Replace All (one edit, one Undo). Regex `^`/`$` work
  per line and a match may cross lines; `$1`, `${name}`, `\n`, `\t` in the replacement. All
  matches get a background, the current one stronger (theme colours, VS Code's in imported
  themes). Typing searches from where the cursor was. Keys as VS Code: Enter/Shift+Enter, F3/
  Shift+F3, Alt+C/W/R/P/L, Ctrl+Shift+1, Ctrl+Alt+Enter, Ctrl+H, Escape (in the widget or the
  editor). The query starts from the selection or the word at the cursor, selected so typing
  replaces it; setting "Find starts with" (`editor.find.seedSearchStringFromSelection`: word at
  cursor, selection, last search). Checked on batch29.py: DefaultDict seeded "? of 2", Next
  "1 of 2", Replace All with OrderedDict ("Replaced 2 occurrences"), `tot` incremental "1 of 4",
  Enter, Enter "4 of 4", Escape closed it. Found on the tablet, fixed: sora's selection call takes
  focus, so after the first match the next keys went into the code (matches are now selected
  without taking focus or showing the cut/copy/paste bar); the keyboard app turns Enter in a
  one-line box into an action, so Enter didn't move (the box's search action is Next, the
  replace box's is Replace).
* (20) Markdown cells (and `text/markdown` outputs) drawn natively from CommonMark: headings
  (h1/h2 underlined), paragraphs with bold, italic, strikethrough, inline code and links (they
  open like the Markdown preview's: workspace files in the editor, web links in the browser),
  bullet and numbered lists nested, task lists, quotes, code blocks (Python coloured), tables
  (each column as wide as its widest cell, scrolling sideways), rules, and images from the
  notebook's folder, `attachment:` (cell attachments), `data:` or the web, SVG too. A cell with
  math (when "Draw LaTeX" is on) or raw HTML is drawn as a small page sized to its content, with
  the preview's styles; its math is taken out before Markdown and put back for KaTeX (Jupyter's
  way), so `\` and `_` survive and "$5 and $10" stays text. Checked with batch29.ipynb: every
  element above, the local image, $E = mc^2$ and a display sum, the HTML block. Found on the
  tablet, fixed: page cells took the view's whole height (now they measure their content); KaTeX's
  auto-render still turned "$5 and $10" into math (only the formulas found are drawn now).
* (23) Plot viewer: a tap on an image or SVG output (setting "Open plots with a tap",
  `avf.notebook.plotViewerOnTap`), the output menu's "Open in plot viewer" or "Jupyter: Show Plot
  Viewer" opens it full screen: zoom and pan as the image viewer (pinch, double tap, Ctrl and
  the wheel, fit), ← → or the side arrows through the notebook's (or Interactive window's)
  plots, "Plot 2 of 2 · batch29.ipynb · cell [2] · SVG". Save beside the notebook
  (`name-plot-1.png`, the next free number), save to Pictures/MaterialCode, copy the image, share
  (Android's share sheet through a FileProvider; an SVG goes as a PNG at twice its size).
  Checked: tap opened plot two, fit (536%), back to plot one (PNG 120×60), saved
  batch29-plot-1.svg and a PNG in Pictures/MaterialCode, the share sheet ("1 imagem", closed
  without sharing), "Plot copied". Found on the tablet, fixed: the bar sat under the window's
  caption.
* Test files `~/Projects/batch29.{py,ipynb}`, `batch29-plot-1.svg`, and
  `Pictures/MaterialCode/batch29-plot-*.png` on the tablet.

## 30. Edit commands, LSP extras, indentation, Explorer, notebook find and outline, data viewer, device extras (11-01 14:10–20:20; done, checked)
User's pick: 2, 3, 4, 11, 12, 16, 17, 21 of the backlog list after batch 29 (spec-review items 4, 5, 6,
11, 12, 17, 19, 21). 275 unit tests pass. The guest daemon was rebuilt (it carries the Jupyter
bridge) and installed on the tablet (`~/.local/bin/avf-native-daemon.previous` kept; "Installed
jupyter bridge-5").
* (4) Indentation detection (`editor.detectIndentation`, setting "Detect indentation", on): each
  file's indentation is guessed when it opens, as VS Code does (tabs or spaces by which more lines
  start with; the tab size from the most common step between neighbouring lines, docstrings left
  out). The status bar shows "Spaces: 4" / "Tab Size: 4" and opens a picker: spaces or tabs and the
  size (this file only), Detect from content, Convert to tabs/spaces. Tab, Shift+Tab, Enter,
  Format Document/Selection, format on paste and Copilot use it. Palette: Indent Using
  Spaces/Tabs, Detect Indentation from Content, Convert Indentation to Spaces/Tabs. Checked: a
  2-space file showed "Spaces: 2"; Convert to tabs gave "Tab Size: 2".
* (2) Edit commands, in the palette with VS Code's ids: Join Lines, Transpose Characters, Sort
  Lines Ascending/Descending (the selected lines, or the file), Delete Duplicate Lines, Trim
  Trailing Whitespace (Ctrl+K Ctrl+X), Transform to Uppercase/Lowercase/Title/Snake/Kebab Case (the
  selection or the word at the cursor), Expand/Shrink Selection (Shift+Alt+→/←: the server's
  `selectionRange`, ty has it, together with words, strings, brackets, lines and indented blocks),
  Format Selection (Ctrl+K Ctrl+F, range formatting of the selected lines). One edit each (one
  Undo). Checked: Transform to Uppercase on `zeta`; Expand twice (statement, then the file) and
  Shrink back. The rest by unit tests only.
* (3) Language-server extras. Reference counts (code lens, setting "Reference counts",
  `editor.codeLens`): the server's own lenses when it has them (vtsls, asked for with
  `typescript.referencesCodeLens.enabled`), else `textDocument/references` for each class,
  function and method in the outline, 16 at a time, shown at the end of the line ("1 reference"),
  a tap lists them in References. Found on the tablet: ty sends flat symbols whose range starts at
  `def`, and references asked there are empty; the name's column is now looked up. Linked editing
  (setting "Linked editing", on): typing or deleting in an HTML/XML/JSX tag's name changes its
  partner (nesting counted, self-closing and half-typed tags left alone, an emptied name stays
  linked); done in the editor, no server needed. `$/progress` from servers shows in the status bar
  with a spinner ("ty: Indexing 40%"); not seen on the tablet (ty finished too fast). Checked: lens
  counts in batch28.py and b30/indent.py, a tap opened References; `<div>` → `<divxy>` renamed the
  outer `</div>` and not the inner one, and back.
* (11) Undo after a delete: the daemon already kept trashed entries 10 s; the app reads the trash
  id from the delete's Ack and shows "Deleted x · Undo" for 9.5 s, restoring the entries and
  reopening their tabs. "Confirm before deleting" (`explorer.confirmDelete`, on as in VS Code).
  Checked: delete one.txt, Undo, "Restored one.txt". (A first try ran past the window while I took
  screenshots; two test files stayed deleted.)
* (12) Explorer: multi-select (Ctrl+tap, Shift+tap a range, or Select in a row's menu, then taps
  toggle; a bar with Move to…, Delete and Clear), drag to move (long-press and drag onto a folder
  or ".."; the list scrolls near its edges; a long press that doesn't move opens the menu; setting
  "Drag to move in Explorer"), Move to… (a folder in the workspace, created if new), Undo for
  moves, Open Editors above the files (setting "Open editors in Explorer"), compact folders
  (`explorer.compactFolders`: a folder holding one folder opens through and shows as `a/b/c`),
  `files.exclude` (VS Code's defaults; `**`, `*`, `?`, `{a,b}`, `[…]`; Explorer and Quick Open;
  Settings → Hidden files opens settings.json). Checked: deep/nested/inner as one row, drag of
  one.txt onto target and Undo, menu on a still long press, Select + tap, Delete 2 items with the
  dialog. Found on the tablet: Open Editors inside the file list was pushed above the rows the
  list keeps in view; it is now its own section. Not checked: Ctrl/Shift+tap (no keyboard),
  files.exclude edits.
* (16) Notebook find and outline. Ctrl+F (and Ctrl+H, F3, Alt+L…) in a notebook open the same
  find widget over every cell's source: matches highlighted in the cells, "3 of 8", Enter moves
  through cells (a Markdown cell opens its source to show it) while the keys stay in the find box;
  Find in Selection means the selected cell; Replace and Replace All work cell by cell; closing
  leaves the match selected in its cell. Outline for notebooks: Markdown headings by level, and
  code cells under them with the "Code cells" chip; a tap selects the cell. Checked: "price"
  8 matches, Enter 8 → 1 → 2, outline taps. Not checked: Replace in notebooks.
* (17) Data viewer: a filter (text in any column, or a pandas query such as `price > 1150 and
  city == "Oslo"`; a query that fails is matched as text, with the error shown), 500 rows a page
  with first/previous/next/last, and sorting by a column over all rows (the kernel sorts). The
  bridge's `_avf_table` takes offset, query, sort and order; an older bridge still shows the
  first rows, with a note. Checked on a 1,200-row DataFrame: rows 1,001–1,200 on the last page,
  the query gave 16 rows "filtered from 1.200", price descending. Typing with adb garbled the
  first word (it types faster than a person; one letter at a time was fine); a fixed dialog size
  came out of chasing it.
* (21) Share target, tile, haptics. MaterialCode is in the share sheet: text opens as a new
  untitled file; files are saved into a workspace folder you choose (a taken name gets " (2)"),
  or one file opens without saving. Quick Settings tile "MaterialCode": a tap opens the app; lit
  while connected. Haptics (`avf.haptics`, setting "Haptic feedback"): breakpoints, latched key-bar
  modifiers, Explorer selection and drag, Undo offered. Checked: shared text → Untitled-1; a plot
  shared from the plot viewer → MaterialCode → saved in b30 and opened; the tile (added with
  `cmd statusbar add-tile`, removed afterwards) lit, and a tap from the home screen brought the
  app back. Haptics not felt (adb). An adb share of a MediaStore file fails with a clear message
  (the shell can't grant the read).
* Found on the way (batch 29): a shared or copied SVG plot drew at its own size in a bitmap twice
  as large (a quarter filled); AndroidSVG now scales it to the bitmap. The Undo snackbar's button
  uses the inverse primary colour (it was hard to read).
* Test files in the guest: ~/Projects/b30 (indent.py, page.html, notebook.ipynb, one.txt,
  deep/nested/inner/leaf.txt, target/, batch29-plot-20261101-201541.png). Untitled-1 holds the
  shared text, unsaved.

## 31. Code folding, Settings by category with icons, Seti file icons (11-01 20:30–21:10; done, checked)
User's pick (11-01): backlog 7 (folding, "go for it already"), Settings reorganized by sections with
icons, and a default file icon theme in Explorer. 279 unit tests pass.
* (7) Code folding on sora 0.23.6, which has none (still none up to 0.24.7, its newest): sora
  draws, hit-tests and moves the cursor through its `Layout`, so `FoldingLayout` (the line-break
  layout with folded lines left out of its rows, in sora's package to reach it) gives real
  folding without a fork. A folded line answers with its fold's first row; Up/Down skip folds; a
  cursor that lands in a fold (arrows, find, go to definition) opens it, as VS Code does; an edit
  inside a fold or on its first line's line break opens it; folds below an edit move with it.
  While anything is folded, sora's hardware line cache and indent guides (they assume a row per
  line) rest. Regions: the language server's `textDocument/foldingRange` (one per first line,
  the outermost), else indentation (VS Code's fallback; trailing blank lines and closing braces
  stay out). Arrows beside the line numbers (down open, right folded; always shown, there's no
  hover), "⋯" after a folded line (tap opens), commands Fold (Ctrl+Shift+[), Unfold
  (Ctrl+Shift+]), Toggle Fold (Ctrl+K Ctrl+L), Fold All (Ctrl+K Ctrl+0), Unfold All (Ctrl+K
  Ctrl+J). Setting "Folding" (`editor.folding`). Word wrap turns folding off (its layout is
  sora's own). Checked on b30/indent.py: fold `def outer` (lines 2-6 hidden, numbers skip), "⋯"
  opened it, Fold All folded nested regions, Down went 1 → 7 → 8 → 9.
* Settings by category: Appearance, Editor, Code intelligence, Saving and formatting, Files and
  Explorer, Languages, Notebooks, Terminal, Copilot and Chat, Guest, Keyboard and device, each
  with its icon. On the tablet the list sits left of the page (title, summary, sections); in a
  narrow window the list comes first and Back returns to it. Every row has an icon; the same
  settings as before, regrouped (Find starts with and Linked editing under Editor, hints and
  problems under Code intelligence, save clean-ups under Saving…).
* File icons: VS Code's default theme, Seti (extensions/theme-seti, MIT; notices in
  assets/icon-themes), in Explorer, Open Editors and the tabs: by file name, extension (longest
  first), then language id, with the light theme's colours in light mode. Its font is WOFF,
  which Android can't load, so it is converted to TTF (res/font/seti.ttf, 57 KB). Setting "File
  icons" (`workbench.iconTheme`: Seti or plain). Folders keep the tree's arrows, as in VS Code.

## 32. Pinch fixes, tooltips and hover, go to type/implementation, hex view, notebook intelligence, icon themes, terminal, leftovers (11-02 10:00–11:05; done, checked)
User's pick (11-02): backlog 1, 3, 5, 6, 8, 9, 17 of the 11-01 table (spec-review items 3, 7, 9,
10, 14, 25, 24), and "pinch to zoom is not working". 290 unit tests pass (daemon 90, protocol 22).
* Pinch to zoom. A touchscreen pinch did zoom the editor (checked with a virtual HID touchscreen:
  14 → 39); what failed:
  * The Book Cover's touchpad: Android 14+ sends a touchpad pinch as a mouse gesture
    (`CLASSIFICATION_PINCH`, two fake fingers), and Compose doesn't hand it to the views inside
    it, so sora never saw it. The activity now routes touchpad pinches to the editor or
    notebook under the pointer. The pinch's scale axis reads 0 on this tablet (its touchpads
    don't declare it), so the scale comes from the span between the two pointers.
  * Notebooks and the Interactive window had no pinch at all; two fingers (screen or touchpad)
    now zoom them, live, saved as `editor.fontSize` when the fingers lift.
  * Ctrl + mouse wheel zooms the editor and notebooks (`editor.mouseWheelZoom`, on by default;
    Settings → Editor).
  * Checked with a virtual HID touchpad (same Android mapper as the Book Cover's): editor 16 →
    25 and back; notebook 16 → 20; touchscreen pinch in the notebook 20 → 16.
* (25 → backlog 9) Tooltips: Material plain tooltips on 80 icon buttons, the find widget, the
  activity bar ("Explorer (Ctrl+Shift+E)") and the status bar ("Select Indentation"), with the
  command's key where the button runs one. They show when a mouse, touchpad or stylus pointer
  rests 0.5 s, and on a long press (which doesn't also press the button). The touchpad's pointer
  arrives as a hovering finger, which Material's own tooltips ignore, so the hover is detected
  for any pointer. Setting "Tooltips" (`avf.workbench.tooltips`, Keyboard and device). Checked:
  long press on Run all, and "Toggle side bar (Ctrl+B)" from a resting touchpad pointer.
* Editor hover: a mouse or touchpad pointer resting on code shows a card above the word with the
  problems there (icon, message, source(code)) and the language server's hover as Markdown;
  Ctrl+K Ctrl+I shows the same card at the cursor (it was a dialog). It stays while the pointer
  is on the word or the card, and closes on another word, leaving the editor (0.5 s), a click,
  typing, scrolling or Escape. Settings "Hover" (`editor.hover.enabled`) and "Hover delay"
  (`editor.hover.delay`, 300 ms) under Code intelligence. Checked: "class Greeter()" from a
  resting touchpad pointer, "def outer(values) -> Unknown" from Ctrl+K Ctrl+I.
  `adb shell setprop log.tag.AVFPTR DEBUG` logs where a hovering pointer is.
* (3 → backlog 1) Go to Type Definition, Go to Implementations (Ctrl+F12), Go to Declaration and
  their Peek commands; Peek Definition (Alt+F12) and Go to References (Shift+F12) open a peek
  under the line (above it near the bottom): the file around the location with its lines
  marked, and a list by file when there are several (tap shows, double tap or Open goes there;
  Escape closes). Several definitions open the peek, as VS Code does. Find All References moved
  to Shift+Alt+F12 and the References view lists each reference's line. A reference count (code
  lens) opens the peek. Call hierarchy (Shift+Alt+H, Show Incoming/Outgoing Calls) in the side
  bar: incoming or outgoing, expanded level by level; a tap goes to the call. Checked with ty:
  peek of `greet`, References (2) of `Greeter` with the list, Peek Type Definition of `ZETA`
  (builtins.pyi `class int`), incoming calls of `greet`. ty has no Go to Implementations (the
  status bar says so).
* (7 → backlog 3) Hex view: a binary file (NUL bytes) opens read-only in hex instead of failing:
  offset, 16 bytes, text; 64 KB pages read as they scroll in; Go to offset (decimal, 0x… or …h);
  tapping a byte shows it decoded (uint8 to float64, binary). Checked on /bin/ls (199,576 bytes):
  the ELF header, and 0x20010 in the third page.
* (10 → backlog 6) Icon themes from VSIX packs: Settings → Appearance → Import icon theme, then
  pick it under File icons (an imported theme is used right away, as VS Code offers). Font
  themes (TTF, OTF; WOFF converted to TTF on the device) and picture themes (SVG through
  AndroidSVG, PNG), folder icons by name and open/closed in the Explorer tree, light variants.
  Checked with Material Icon Theme 5.40 from Open VSX (1,283 files): Python, Jupyter, Markdown,
  image, SVG, SQL and folder icons in Explorer, Open Editors and the tabs. Switched back to
  Seti afterwards; Material Icon Theme stays installed.
* (14 → backlog 8) Terminal:
  * Profiles: bash, zsh, fish, sh, tmux (`new-session -A -s main`) and the user's own
    (`terminal.integrated.profiles.linux`), from the arrow beside + or Terminal: Create New
    Terminal (With Profile); the default one in Settings → Terminal
    (`terminal.integrated.defaultProfile.linux`). The daemon now takes a shell's arguments.
    A missing program says so: "tmux isn't installed in the guest: sudo apt install tmux" (the
    guest has none of zsh, fish, tmux today).
  * Split (Ctrl+Shift+5): two terminals side by side, either active; Unsplit in the arrow's
    menu. Rename… (the name selected, so typing replaces it); Kill terminal.
  * Shell integration (`terminal.integrated.shellIntegration.enabled`): the daemon starts bash
    (`--init-file`, after ~/.bashrc) and zsh (`ZDOTDIR`) with OSC 133 prompt/command/exit marks
    and OSC 633;E command lines. The tab shows the last exit status (a dot in the primary or
    error colour); Commands lists the recent ones with ✓ or the exit code, a tap scrolls the
    terminal to it, with Copy output and Run again; Ctrl+Up / Ctrl+Down step through them;
    Terminal: Copy Last Command Output. termlib keeps its scroll controller internal; a small
    bridge file reaches it.
  * Copy on selection (`terminal.integrated.copyOnSelection`, off as in VS Code).
  * Checked: `false` (exit 1) and `ls` listed, the ls output copied, a tap on `ls` scrolled its
    prompt to the top past `seq 1 100`, the split, rename, the tmux message. Copy on selection
    wasn't checked on the tablet.
  * The guest daemon was updated (b32-update, from a transient unit).
* (9 → backlog 5) Language intelligence in notebook cells (`avf.notebook.languageServer`,
  Settings → Notebooks): the Python server (ty) gets the notebook as one hidden file of its
  cells (`notebook.ipynb.avf-cells.py`; magics and `!` lines as comments; IPython's names and
  top-level await not reported). Problems under each code cell (wavy lines in the text, the first
  three listed below with their line; a tap goes there), hover from a resting pointer or Ctrl+K
  Ctrl+I, and F12 to the definition in another cell or a file. Checked: "Cannot resolve imported
  module `pandas`" on cell 1, F12 on `sales` in cell 2 put the caret on its assignment in cell 1,
  the hover card in the cell. ty resolves imports with the interpreter chosen for the workspace
  (django here, without pandas), not the notebook's kernel: see the backlog.
* (24 → backlog 17) Batch 28 leftovers: sora's problem tooltip no longer covers the next-edit
  card, the hover card or the peek (it waits, and closes when one opens). The Interactive window's
  export wrote a 0-byte notebook: it wrote without the daemon's flush; fixed (and the plot
  viewer's "save beside the notebook", same bug). Checked: cells-2.ipynb with both cells and
  their outputs. The next-edit off-screen chip is still unchecked (Copilot didn't propose one).
* Test files left in ~/Projects/b30: ls.bin, cells.py, cells.ipynb (the empty one from before the
  fix), cells-2.ipynb; in /sdcard/Download: avf-daemon-b32, b32.sh, b32-update.log,
  b32-cells.py, material-icon-theme-5.40.0.vsix.

## 33. Notebook problems with the kernel's Python, terminals kept across restarts, installing a missing shell (11-02 11:15–11:35; done, checked)
User's pick (11-02): backlog 26, 27, 28 (found in batch 32), "to round them up". 290 unit tests pass.
* (26) A notebook's cells are checked with its kernel's Python: when that differs from the
  workspace's interpreter, a second Python server (ty) starts with the kernel's environment for
  the notebooks that need it (one at a time; it restarts for another Python, and stops when no
  notebook uses it). The kernelspec's Python is remembered on the device when a kernel starts,
  so after reopening, imports resolve before the kernel runs. The idle stop no longer closes the
  Python server while only notebooks use it. Hovers ask for Markdown (ty sent plain text, which
  drew a line over `---` as a heading); plain-text hovers show preformatted. Checked:
  "Cannot resolve imported module `pandas`" (django) went away once the Python 3 kernel ran, and
  stayed away after the app restarted with the kernel stopped; hover on `DataFrame` shows pandas'
  docs with the signature as Python.
* (27) Terminals the guest keeps running get their name and profile back after the app
  restarts (kept on the device by session id; the guest knows only their folder), and their
  exit-status mark from the replayed output. Checked: renamed one "build", force-stopped the
  app, reopened: "build" with its mark.
* (28) A built-in shell that isn't installed (zsh, fish, tmux) offers to install it from Debian
  in a new terminal, then opens it. Checked the offer for zsh and dismissed it (nothing was
  installed in the guest).

## 34. Pointer fixes, terminal find, snippets, language servers on demand, Source Control extras (11-02 15:20–16:25, finished 21:25–22:10; done, checked)
User's pick (11-02): backlog 1-10 of the 11-02 table (items 31, 32, 33, 29, 30, the 14/24
leftovers, 16 and 5 of the reviews, 8 and 13 of the 11-01 review). 299 app unit tests, 95
daemon and the protocol tests pass. The guest runs the new daemon (`.previous` is batch 32's).
* (31) Hover card blinking: the card's pointer tracking covered the whole editor (its `layout`
  reported the pane's size), and Compose re-sends the last hover event when the layout changes;
  the editor then saw the pointer "leave" and "rest" again. The card now tracks only its own
  bounds, and the editor ignores re-sent hover moves (same event time). Checked with a
  simulated touchpad: the card stays until the pointer leaves.
* (32) Pointer shape: sora already asks for the I-beam over text for mouse and touchpad
  pointers (logged `PointerIcon type=TEXT` for source 0x2002); the editor now also answers for
  other pointer sources (stylus), and the terminal shows the I-beam. Not seen on screen
  (screencap doesn't draw the touchpad's pointer): **to confirm with the user's pointer**.
* (33) Double click, hold and drag selects by whole words; a triple click selects the line and
  dragging extends by lines (VS Code). Checked with a simulated touchpad.
* Tooltips no longer open on keyboard focus (with a keyboard attached, the first toolbar
  button kept focus and its tooltip stuck after launch); hover and our own long press (whose
  release doesn't click) show them. Checked: no stuck tooltip after launch.
* (29) Terminal find: a tap on a match, or Enter / Shift+Enter in the field, scrolls the
  terminal to it (middle of the view) and marks it; a long press opens a link or copies the
  line. Checked with "250" in `seq 1 400`.
* (30) Find in selection shades the range it searches. Checked.
* (14/24 leftovers) Copy on select checked (long press in a terminal: "Copied the selection").
  The next-edit off-screen chip is **still unchecked**.
* (16) Raw cells: the cell toolbar's kind is a menu (Code, Markdown, Raw), and the palette has
  Notebook: Change Cell to Code/Markdown/Raw. Checked both ways.
* (5) Snippets: VS Code snippet syntax (tab stops, defaults, nested stops, choices, mirrors,
  variables such as TM_FILENAME, CLIPBOARD, CURRENT_YEAR, regex transforms); Tab/Shift+Tab move
  between fields, the active one is outlined, Escape or leaving the snippet ends it. Sources:
  imported packs' `contributes.snippets`, the workspace's `.vscode/*.code-snippets` (reloaded
  on save) and language-server snippet completions. Palette: Snippets: Insert Snippet and
  Configure Workspace Snippets. Setting: Code intelligence → Snippets in suggestions
  (`editor.snippetSuggestions`). Checked: a workspace snippet offered as "prr", its two `name`
  fields typed together, Tab to the end. The outlines lagged a character behind typing; a
  redraw after layout was added (**not rechecked**). Server snippet completions not tried.
* (8) Language servers for other languages (`avf.languageServers.others`, Settings → Guest):
  Go (gopls), C/C++ (clangd), Rust (rust-analyzer) from Debian; Bash, YAML, JSON, HTML, CSS,
  Dockerfile and SQL from npm on MaterialCode's own Node.js (avf-node-agent, pinned versions);
  TOML (Taplo 0.10.0) and Markdown (Marksman 2026-02-08) as pinned, checksum-verified downloads
  (the daemon learned single-file and gzipped downloads). Each starts with its files and is
  offered for install once a session when missing; workspace symbols ask every running server.
  Checked: Cargo.toml offered Taplo, which installed (**it stays in the guest**), and its
  folding and an error underline showed. **Not tried on the tablet**: the apt and npm servers,
  Marksman.
* (13) Source Control: Stage / Unstage / Discard per hunk in the diff (daemon `ApplyPatch`);
  Stash, Stash (include untracked), Pop latest, Stashes… (Apply, Pop, Drop with a confirming
  second tap); a History section (a tap shows the commit); File history of the active file;
  Git blame on the cursor's line (`git.blame.editorDecoration.enabled`, off by default).
  Fixed on the way: `git stash -u` left the untracked files (the daemon's literal pathspecs
  broke stash's own cleanup), and a commit's `---` and file headers were coloured as removals.
  All checked on a scratch repository (since deleted).
* Left on the device: Taplo in ~/.local/bin; copy on select back off; the AVFPTR log property
  cleared; staged files removed. The pointer debug logs stay, gated by `log.tag.AVFPTR`.

Finishing the batch (11-02 evening; the user confirmed the I-beam and the hover card on their
touchpad; backlog 34-37). 299 app unit tests and 95 daemon tests pass; the guest runs this
daemon (it carries the new avf-node-agent).
* (User) The hover card closed as soon as the pointer left the word, so it couldn't be reached
  to scroll it. It now stays for VS Code's hiding delay (`editor.hover.hidingDelay`, 300 ms,
  Settings → Code intelligence → Hover hiding delay) after the pointer leaves its word, the
  editor or the card itself, and a new word's card cancels the pending close. **To confirm with
  the user's touchpad** (scrolling a long card).
* (35) Snippet field outlines lagged a character: the overlay's draw lambda captured nothing
  that changed, so Compose kept it and never redrew it after an edit; the revision (and the
  scroll tick) are now read while drawing. Same fix for the find-in-selection shading, which
  stayed put on scroll. Snippet fields are selected as search does, so sora doesn't open its
  copy/paste bar on them. Checked: "prr" inserted, both `name` fields outlined around "total"
  as it was typed, Tab to the end.
* (35) Language-server snippets: the client told servers it had no snippet support, so they
  sent none. It says it has now; the CSS server's `color: $0;` inserted with the cursor before
  the `;`, then value suggestions. Checked.
* Suggestions while typing didn't open on a fresh line, or at all in a file without a grammar
  (CSS before its grammar was downloaded): sora refuses when no highlight span covers the
  cursor. Only a span marked "no completion" (a comment, a string) stops it now. Checked in CSS
  and Python. A gated debug log for the suggest requests: `log.tag.AVFSUG`.
* (36) Language servers, all installed through the daemon and opened on a file each:
  * Go, C/C++ and Rust start but need their toolchains (`go list` fails, `stdio.h` isn't found,
    "Failed to load workspaces" without cargo). When one runs without its toolchain, the app
    offers it once a session (Go toolchain `golang-go`, about 530 MB; C/C++ compiler and
    headers `build-essential`, about 290 MB; Rust `cargo`, about 970 MB), then restarts the
    server. Checked: all three offers appear. **Not checked**: the servers with their
    toolchains installed (installing them in the guest was blocked in this session).
  * clangd answered (references, an inlay hint, problems); Bash and Marksman show reference
    counts; YAML, HTML, Dockerfile start.
  * JSON showed no problems: VS Code's server checks nothing until `json.validate.enable`; the
    app now sends VS Code's defaults for JSON and YAML. Checked: "Trailing comma".
  * sql-language-server 1.7.1 exited at start: npm resolves its `vscode-languageserver-protocol`
    range to 3.18, which no longer exports a file it imports. avf-node-agent pins 3.16.0 with an
    npm override for that range only (its vscode-languageserver keeps its own 3.17 copy) and
    reinstalls from scratch once. Checked: sqlint's problems show (it prints timings on stdout,
    which the daemon's line-based header reader skips).
  * Reopening the app started every restored tab's server at once (twelve here) and they all
    timed out on initialize. Restored tabs now open in the background, and a file's servers
    start when it is shown (VS Code loads restored editors then too). Checked: only the active
    file's server started; data.json's started on switching to it.
* (37) The next-edit chip: after renaming `self.y`, Copilot proposed line 7; scrolled away, the
  chip read "↑ Copilot's next edit at line 7 · Tab go to it · Esc dismiss", Tab went there,
  Tab accepted. Checked.
* Found on the way: after a fling, the overlays over the text (fold arrows, inlay hints, ghost
  text) stayed where it began. sora sends one ScrollEvent when a fling starts and moves the
  text in `computeScroll` without more; the editor now reports offset changes from there.
  Checked: fold arrows aligned after a fling and a slow drag.
* Left on the device: nothing from this round. The test folder, its snippet file
  (~/Projects/.vscode, created for the test), the npm servers, Marksman and the apt packages
  (gopls, clangd, rust-analyzer and what they pulled in) were removed; the AVFSUG and AVFCOP
  log properties cleared; tabs back to the user's four. Taplo stays from earlier.

## 35. Restored tab order, SQL style rules as warnings, debugging: conditional breakpoints, logpoints, watch, launch.json, Set Value, inline values, attach, Node.js (11-02 22:25–23:05; done, checked)
User's pick (11-02): backlog 41, 42 and the two debugging items (10-29 #25, 11-01 #20); 38 was
confirmed by the user (the hover card can be reached and scrolled). 306 app unit tests and 95
daemon tests pass; the guest runs this daemon.
* (41) Restored tabs keep the saved order: each takes its place as its file loads (they load in
  any order), and the active one is still the one shown. Checked across restarts.
* (42) sqlint's layout rules (a line break after SELECT, upper-case keywords, aligned columns)
  report as warnings: the app sends `sqlLanguageServer.lint.rules` with all eight rules at the
  chosen level. Setting: Guest → SQL style rules (`avf.sql.styleRules`: Warnings, Errors, Off);
  the user's own `sqlLanguageServer.lint` wins. Checked: a lower-case query shows warnings.
* Debugging (10-29 #25):
  * Conditional breakpoints, hit counts and logpoints: a long press on the gutter (or Debug: Add
    Conditional Breakpoint… / Add Logpoint… / Edit Breakpoint) opens a dialog with the
    expression, hit count and log message, plus Remove. Marks as VS Code draws them: a dot with
    "=" for a condition or hit count, a diamond for a logpoint. Kept with the breakpoints.
    Checked: `n == 4` stopped once with n = 4; a logpoint wrote "n is 1…3" without stopping.
    Hit counts not tried on the tablet.
  * Watch: a Watch section above Variables (+, remove per row, errors in red), evaluated in the
    selected frame on each pause; kept across sessions; Debug: Add to Watch takes the selection
    or the name at the cursor (the command wasn't tried on the tablet). Checked: `total * 2` = 12,
    a NameError in red in another program.
  * launch.json: the Debug panel picks a configuration (launch.json's, then the built-in Python:
    Current File, Node.js: Current File and Python: Attach (port 5678)); kept per workspace.
    Add Configuration… writes `.vscode/launch.json` from a template; it is read at connect and on
    save (comments and trailing commas allowed). VS Code's variables (`${file}`,
    `${workspaceFolder}`, `${fileDirname}`, `${relativeFile}`, `${command:python.interpreterPath}`…)
    are resolved; output always goes to the Debug console (no terminal to hand programs to).
    Checked: the template's configurations listed, "Current File with Arguments" ran.
* Debugging (11-01 #20):
  * Set Value: a long press or double click on a variable (setVariable). Checked: `total` set to
    100, the watch and the program followed (the loop went on from 104).
  * Inline values (`debug.inlineValues`, Settings → Debugging): the paused function's locals at
    the end of its lines, up to the paused one. Checked in Python and JavaScript.
  * Attach: a program started with `python -m debugpy --listen 5678 --wait-for-client` runs its
    own adapter as a DAP server, so attaching connects to it directly (VS Code's way); avf-debugpy
    gained `--connect host port`, a stdio bridge. Stop disconnects and leaves an attached program
    running. Checked: attached, paused in `tick`, disconnected, the ticks went on. Attaching to a
    process id (debugpy needs gdb) isn't offered.
  * Node.js: VS Code's js-debug 1.140.0 (its DAP server, a GitHub release, checksum-verified,
    about 3 MB) on MaterialCode's Node.js, set up by avf-node-agent and offered for install on the
    first Node.js debug. js-debug is a TCP server that gives each program a session of its own
    (`startDebugging`): the app picks a port, the first session runs `js-debug serve PORT`, the
    program's runs `js-debug connect PORT`. Checked: install offer, breakpoint in `greet`, step
    over, the return value, console.log output in the Debug console.
* Found on the tablet and fixed:
  * Android's regex engine (ICU) rejected an unescaped `}` the JVM accepted: the Debug panel
    crashed the app on opening.
  * A first gutter mark (a breakpoint, a problem dot) widens the gutter and moves the text, but
    the overlays (inlay hints, ghost text) stayed: they now follow when the marks change.
  * Files without a grammar had no styles, so breakpoints and problem dots weren't drawn there.
  * "Paused on Paused on breakpoint" (js-debug's description already says Paused); saved watch
    expressions only listed after the first pause; "Debug session ended" twice after Stop
    (built, not rechecked); inline values were dark on a dark chip (now the tertiary colour).
* Left on the device: nothing from this batch. The test folder, the launch.json it made (and its
  `.vscode` folder), the attach test program, js-debug and the SQL server were removed, with
  their tool registry entries; batch 34's cleanup had left the removed servers' registry entries
  (the app then saw them as installed but failing), removed too. avf-debugpy and avf-node-agent
  are the new versions. Tabs back to the user's four; no terminal open.

## 36. Toolchains, snippets at once, removing guest tools, CodeLLDB, breakpoints that move, output apart, welcome page overlays (11-03 10:00–11:30; done, checked)
User's pick (11-03): backlog 39, 40, 43–48. 313 app unit tests and 126 daemon tests pass; the
guest runs this daemon.
* (39) Go, C/C++ and Rust with their toolchains, through the app's own offers: opening main.go
  offered gopls, then the Go toolchain (golang-go also brought gcc and g++, so C needed no
  toolchain offer); hello.c offered clangd; main.rs offered rust-analyzer, then cargo. Checked:
  gopls completes `strings.Rep` (Repeat, Replace…) and marks errors; clangd has no error on
  `#include <stdio.h>`, shows references and inlay hints; rust-analyzer shows types (`q: Point`).
  rust-analyzer only finds a Cargo.toml in the workspace root or a folder one level down: a crate
  at b36/rs gave "Failed to discover workspace" (VS Code says the same; see backlog 49). Everything
  was removed afterwards (85 packages, about 1.5 GB; the package list matches the morning's).
* (40) Snippets show at once: when the server hasn't answered, the matching snippets show first
  and the server's items join them in the same order as when all arrive together
  (`editor.snippetSuggestions`: top, bottom, inline). Checked: right after a restart a workspace
  snippet (`ptotal`) showed within 0.3 s while ty still hadn't answered 11 s later.
* (43) Removing a guest tool: `avf-native-daemon tools remove <name>` undoes the install (the
  package manager's uninstall, the download's file, or the script's `remove`) and drops the
  registry entry; a launcher shared by several tools (avf-node-agent) stays until the last of
  them goes; avf-node-agent removes a server's folder (the shared vscode-langservers with the
  last of JSON/HTML/CSS) and Node.js with the last tool. Settings → Guest tools has Remove beside
  each installed catalog tool (confirmation, then a terminal); apt packages, Miniforge and uv (the
  daemon's installer puts it in place, outside the registry, and ty, ruff and the Jupyter bridge
  run on it) are left out. A server of the removed tool is stopped, and the next file offers it
  again. Checked: CodeLLDB (a script tool) and gopls (apt) removed from Settings, the rows went
  back to Install.
* (44) C, C++ and Rust debugging with CodeLLDB 1.12.3 (GitHub release, checksum-verified, about
  55 MB, 170 MB unpacked with its own LLDB), set up by a new bundled launcher avf-codelldb (the
  adapter speaks DAP over TCP only; the launcher listens and has it `--connect`, as VS Code's
  extension does, and joins stdio; `sourceLanguages` goes in the adapter's `--settings`). Offered
  for install on the first C/C++/Rust debug. Built-in configurations: "C/C++: Build and Debug
  Current File" (gcc/g++ `-g -O0` beside the file, in a terminal first, as VS Code's pre-launch
  task) and "Rust: Build and Debug Cargo Project" (`cargo build` in the active file's crate, then
  its `target/debug/<package>`). launch.json's `lldb` configurations work too. Inline values find
  C function starts. Checked: hello.c paused in `square` (x = 1), the call stack down to `_start`,
  the loop's output and exit; the Rust crate built, paused in `scale` (p = {x:1, y:2}, k = 1), and
  printed its lines. With Debian's rustc CodeLLDB warns "Could not find LLDB data formatters in
  your Rust toolchain" (Vec and String show raw), as VS Code would with that toolchain.
* (45) Breakpoints move with the text as VS Code moves them: lines added or removed above move
  them; Enter at the first column of a breakpoint's line pushes it down with its code; a line
  joined into the one above takes its breakpoint along. Conditions and log messages move too.
  The adapter hears of the new lines when the file is saved (VS Code's behaviour: the running
  program still has the old code). Checked: all three on the tablet.
* (46) The Debug console keeps output categories apart: only the program's stdout and stderr
  continue an unfinished line; a logpoint or debugger message is a whole line of its own.
  Checked: "n is 1", "n is 2" on lines of their own (debugpy delivers them after the program's
  own prints of the same iterations).
* (47) Checked on the tablet: hit count 3 stopped at n = 3; Debug: Add to Watch on a selection;
  an existing breakpoint's dialog (it opens on the log message for a logpoint) and its Remove;
  Settings → Languages → Inline values off shows none; Stop prints "Debug session ended" once.
* (48) The welcome page (every tab closed) no longer shows the last editor's code lenses, fold
  arrows and inlay hints: the editor overlays are drawn only with a file open. Checked.
* Found and fixed on the tablet:
  * Enter at the end of an unindented line followed by another did nothing but move the cursor
    (an old bug): the "type over a closer" rule took the inserted line break for a closer to skip,
    because the character already there was a line break too. It applies to closing brackets and quotes only now;
    the pairing rules also compare with the text after a full replacement (reload, server edit).
  * The CodeLLDB install offer never came: the set of offered debuggers was a top-level property
    in the file whose enum entries call a top-level function, so it was built while the entries
    were still null. It lives in the enum's companion now.
  * "Semantic highlighting failed: trying to get AST for non-added document" (clangd) after a
    restart: semantic tokens are asked for only once the server has the file open.
  * "Process exited with code 0" twice with CodeLLDB (it says so itself).
  * Close All Editors (Ctrl+K Ctrl+W; pinned tabs stay) was missing from the palette; added (not
    tried on the tablet).

## 37. Deep Rust crates, suggestions close, server restarts, live ipywidgets, the spec's budgets measured (11-03 16:00–17:05; done, checked except 49 on the tablet)
User's pick (11-03): backlog 49, 50, 51, live ipywidgets, 10-29 #24 (budgets). 318 app unit tests
and 124 daemon tests pass; the guest runs this daemon and jupyter bridge-6.
* (49) rust-analyzer links crates its discovery misses: an open .rs file's Cargo.toml (the closest
  up to the workspace root) joins `rust-analyzer.linkedProjects` when it is two or more folders
  down, with every other open crate (linking turns discovery off); sent with the server's
  settings, so rust-analyzer reloads its projects. The user's own `linkedProjects` wins. Unit
  tested; not checked on the tablet (the Rust toolchain and rust-analyzer, about 1 GB, were
  removed after batch 36).
* (50) The suggest list closes when the typed word is deleted (VS Code's behaviour), unless
  Ctrl+Space asked or a trigger character is right before. Checked: `imp` listed 127 items,
  Backspace three times closed it.
* (51) Restart commands, named as the VS Code extensions name them: Python: Restart Language
  Server, Ruff: Restart Server, TypeScript: Restart TS Server, Go: Restart Language Server,
  clangd: Restart language server, rust-analyzer: Restart server, and Restart Language Servers of
  the Active File. A server not running starts for the active file. Checked: "Restarting ty",
  then "ty ready".
* Live ipywidgets (setting Notebooks → Interactive widgets, `avf.notebook.widgets`, on; off shows
  the text form): the bridge (bridge-6) reads every iopub message in one thread and forwards the
  kernel's widget comms (comm_open, comm_msg, comm_close, with binary buffers as base64); a
  widget's change goes back as comm_msg. Outputs an Output widget captures (its `msg_id`, as
  JupyterLab does) go to the widget, also those of callbacks after the cell finished (interact()
  reruns, button clicks). The app keeps the models per notebook and draws them natively:
  Int/Float/FloatLog sliders, range sliders, Dropdown, Select, RadioButtons, ToggleButtons,
  Checkbox, ToggleButton, Button (styles), Text, Password, Textarea, Combobox, Int/Float text,
  Label, HTML, progress bars, Valid, VBox, HBox, Box, GridBox, Tab, Accordion, Stack and Output
  (drawn as a cell's outputs); others show "[name widget: not drawn here yet]". Checked with
  ipywidgets 8.1.9: `@interact(n=(1, 10))` drew a slider and "3 squared is 9", dragging to 8
  gave "8 squared is 64"; a Dropdown set to blue and a Button printing into an Output widget
  ("clicked with blue"), `pick.value` then 'blue'; a checkbox ticked, text typed, a progress bar.
  Setting off: the text form and a note. Not done: widgets with binary data (ipycanvas, bqplot),
  third-party widget libraries, and widgets drawn from a saved notebook's `metadata.widgets`
  before its kernel runs.
* (10-29 #24) The spec's budgets (section 11) measured on the tablet, with a probe (`adb shell
  setprop log.tag.AVFPERF DEBUG`: cold start, file open, search, key to frame in logcat):
  | Budget | Measured | |
  |---|---|---|
  | Cold start to editable file ≤ 1.5 s | 1.49–1.71 s (3 runs; Android's launch 0.87–1.1 s, then connecting and restoring 3 tabs) | borderline |
  | RSS ≤ 250 MB (5 files, 2 terminals, LSP) | 420–504 MB RSS, 308–393 MB PSS | over |
  | Keystroke to frame ≤ 16 ms p95 | median 18.7 ms, p95 24.3 ms (61 injected keys; key event time to the end of its frame) | over |
  | 120 Hz scrolling, 15 000-line file | 4 094 frames, 0 late, 0 missed vsync (after the fix below) | met |
  | 50 MB log, first screen ≤ 1 s | 225 ms (3.6 s the first time, while the guest started servers) | met |
  | Search, 100 000 files, first results ≤ 300 ms | 71 ms first result, 386 ms done (after the fix below) | met |
  | 200 cells, 50 images: open ≤ 2 s, smooth scroll | 0.4 s to content at startup, 2.7 s from Quick Open (see backlog 54); 1 late frame in 2 438 | open over from Quick Open; scroll met |
  | APK ≤ 60 MB | 52.8 MB (debug) | met |
* Found and fixed on the tablet:
  * Search over 100 000 files ran for minutes with all 8 vCPUs in the kernel: ripgrep's default
    of a thread per CPU collapses in the AVF guest (1 000 files: 5.7 s and 45 s of kernel time
    with 8 threads, 0.015 s with 1; 100 000 files: 0.5 s with 2). The daemon runs it with 2.
  * ty stopped answering ("input queue is full") while indexing that workspace, for the same
    reason: the daemon now starts its tools with `TY_MAX_PARALLELISM=2` and
    `RAYON_NUM_THREADS=2` (unless set in its own environment). ty then answered in 1.8 s.
  * Scrolling a large Python file dropped a third of its frames (p95 150 ms): the `# %%` cell
    overlay and the merge-conflict overlay parsed the whole text on every frame. Both are cached
    per text now.
  * The app crashed ("Could not atomically persist the document cache") when a draft and a save
    of one file ran at once: both wrote the same temporary file. Each write has its own now and
    the renames take turns; a failed draft write is logged instead of crashing.
  * After that crash the restarted app joined the ty the dead connection still held, already
    initialized ("ty: Unknown request: initialize"), and the restart command couldn't free it.
    The app pings every 20 s (OkHttp's WebSocket pings), the daemon drops a pinging client after
    60 s of silence, and the app tries again a minute later when a server says it is initialized.
  * The probe logged a "cold start" for the first editor of an old process; it logs only within
    30 s of the process start.
* Test files (~/Projects/b37: a 15 000-line Python file, a 50 MB log, a 200-cell notebook, 100 000
  small files, a uv venv with ipywidgets and its kernel spec) were removed; the guest's package
  list is unchanged. uv's cache keeps the ipywidgets wheels.

## 38. UI and behaviour pass: chat, tables, panes, Quick Open, one look for empty panes (11-03 23:05–23:55; done, checked except as noted)
User's request (11-03): make the UI and general behaviour more polished and coherent, icons where
appropriate, tables that fit their content, chat output and controls stable and easier to read.
322 app unit tests pass (4 new in ChatPaneTest); no daemon change.
* Chat:
  * The list follows the newest text until scrolled up, and again once scrolled to the end, with
    a button to go to the newest message. It used to animate to the top of the last item at every
    chunk, so a long reply jumped and pulled back anyone reading above.
  * Replies are the notebook's native Markdown (headings, lists, inline code, tables, links),
    with smaller headings and code blocks with their language and a Copy button; never a page,
    which would reload at each chunk. Agent text sits flat on the pane; only the user's is a bubble.
  * Tool calls are one line with a spinner, check or error (a tap shows a long title); thoughts are
    their first line without `**` (a tap shows all); an answered permission shrinks to one line;
    Deny is readable on the card's colour; buttons wrap in a narrow chat.
  * Model, mode and effort are one line that scrolls sideways, each with an icon, in the same
    order before and after a session lists them. They used to wrap to two lines and swap places.
    The progress strip keeps its place when idle, and Stop the agent sits left of the header's
    buttons so they don't move. What's typed stays when the chat closes.
* Tables: the data viewer sizes itself to the table (columns up to 480 dp, rows up to 72% of the
  screen), from the unfiltered size and only ever wider, so typing a filter doesn't resize the
  window (that restarts the keyboard's input). Checked with 3 rows x 2 columns, 12 x 24 and
  5 000 x 4. The pager shows only with more than one page. Notebook and viewer tables draw thin
  scrollbars, so a cut-off table shows there is more.
* Panes: the side bar, chat and bottom panel resize by dragging the gaps between them, keep their
  size when closed and across starts, and always leave the editor room; "View: Reset Pane Sizes"
  goes back. No Settings toggle: nothing changes until dragged. The panel's tabs have icons and
  scroll when narrow, so its actions are never pushed out (with the chat open they were).
* Quick Open and the command palette: a fixed box near the top (its window no longer resizes with
  the results), file icons, a highlighted row that the arrow keys move and Enter picks. Whole words
  now rank before scattered letters: "Reset" found Configure Workspace Snippets first.
* One look for empty panes (`EmptyState`, CommonUi.kt): icon, what's missing, what to do, in
  Terminal, Ports, Variables, Interactive, Problems, Outline, References, Call Hierarchy, Git,
  Explorer, Chat and Past chats. The Welcome page has the app's logo, and its actions now do what
  they say (they were plain text); its buttons and recent folders have icons.
* Status bar: branch and error and warning counts, each a tap from its view; Ln and Col from the
  start, so the items beside them don't move at the first tap.
* Fixes found on the way:
  * Explorer missed files made outside the app until Refresh. It now lists again when it opens,
    when the app comes back, and after a terminal command ends (shell integration); Refresh also
    reloads open folders.
  * Settings' two-way and three-way buttons wrapped ("Follow system") or clipped ("Material You"):
    the row stops at the longest word, so it now gets its width from the longest label.
  * Open Editors cut the fifth row by a few pixels; it fits six and shows half of a seventh.
  * The Open Folder dialog changed height with each folder; its list has one height.
  * Search files' ripple was a rectangle on the rounded box.
  * The workspace root's row showed a back arrow that goes nowhere; it shows a folder.
  * The tab menu has icons and Close all.
* Removed: the terminal and chat buttons of the top bar, which repeated the rail's (and said
  "Copilot chat" for any agent). Compact layout has its own navigation and keeps working.
* Checked on the tablet at full size and at phone width: chat with a real Copilot reply (Markdown,
  tools, permissions, scrolling up), data viewer, Quick Open, palette, Settings, pane drags and
  restart, Welcome page.
* Not fully checked: holding position while a reply arrives, because Copilot delivered these
  replies in bulk (scrolled up after the reply, the position held); filter typing with the new
  data viewer size; ipywidgets were not exercised (not changed; the kernel had no ipywidgets).
* Test files (~/Projects/b38, and a .vscode/workspace.code-snippets a mistaken command created) were
  removed; the guest's package list is unchanged; uv's cache keeps pandas and ipywidgets wheels. The
  three test chats left Past chats (Copilot keeps their files under ~/.copilot/session-state).

## 39. Notebook hover card, Quick Open on large folders, deleted files in tabs, frozen table index (11-04 00:15–00:55; done, checked)
User's pick (11-04): the notebook's hover card, which "simply disappears as the editor's did
before", and backlog 54, 57, 58, 59, 60. 328 app unit tests pass (QuickOpenWalkTest is new); no daemon change.
* (User) Notebook hover card. It closed as soon as the pointer left the word, with no hiding delay, so
  it couldn't be reached. It now works as the editor's: `editor.hover.hidingDelay` after the
  pointer leaves its word or cell, kept while the pointer is on the card, and closed after the
  delay once it leaves the card; resting on another word replaces it. The card starts at the
  word instead of the character under the pointer, as in VS Code, so straight up lands on it (it
  used to miss by a few pixels). The card is a window of its own, so the cell's Exit can arrive
  after the card's Enter (9 ms later in the log): that case must not start a hide. Checked with a
  virtual touchpad, finger down: rest on `greet`, slide onto the card (still there 3 s later),
  slide off (gone); and off the word without touching the card (gone).
* (54) Quick Open no longer slows the guest. It listed every folder at once; with 1 000 folders
  that is the burst the AVF guest collapses under. It now lists two at a time, nearest first.
  Opening a 200-cell notebook while indexing 100 000 files: **7.2 s before, 0.12 s after** (three runs).
  * Typing finds files while indexing (the first index of a folder shows what it has so far), and
    a redraw no longer repeats the matching. Batch 38's ranking built a regular expression per file
    at each key; it's a plain scan now.
  * The index holds 20 000 files (was 5 000), and the box says when a folder has more. Top-level
    folders take turns, so one huge folder doesn't use up the limit before small ones are seen.
* (60) Lost keys: none in eight runs typing "mod0420" on a test keyboard as the box opened during
  indexing. Batch 38's fixed window had left one: a key typed before the box had focus went to the
  editor or terminal (seen once, in the terminal). Those keys now go in the box.
* (57) Checked what batch 38 couldn't: with a temporary command streaming a line every 150 ms
  through the chat's real path (not committed), the list follows the newest line; scrolled up,
  frames 2.5 s apart are pixel-identical while lines keep arriving; the arrow jumps to the newest
  and follows again. The data viewer's filter typed on a test keyboard with results reloading mid-word:
  text intact, the dialog neither moved nor resized, 111 of 5 000 rows. The on-screen keyboard was
  not tried (a hardware keyboard is attached), and that's the case the fixed size is for.
* (59) Tabs of deleted files: struck through, red, "(deleted)", also in Open Editors, with a banner
  (Save, Close). Checked when a tab is restored and the file is gone (the user's launch.json and
  cells.py show it), and when a command deletes a file or its whole folder while it's open
  (marked in about 2 s). Save puts the file back with its folders; auto-save doesn't, as it
  would undo the deletion. No Settings toggle: it only reports a fact.
* (58) A table's index stays while the columns scroll, in notebooks and the data viewer, with a line at
  its edge once columns are under it; MultiIndex and two-row headers stay aligned. It scrolls
  with the rest if it would take over 40% of the width. No Settings toggle: it only shows when it helps.
* Fixes found on the way:
  * **Batch 38's report was wrong**: Explorer did not refresh after a terminal command. The check compared
    the number of commands, which changes when one starts, not when it ends. It counts finished ones now.
  * Explorer and the tabs also refresh when an agent's tool finishes.
  * The top bar's chip said "Connecting…" while opening a file (it read the general busy flag).
* Seen once and not explained: after Save on the restored gone.py, its tab kept the unsaved dot. Three
  more tries (x.py, q.py, r.py, including a restored tab with a formatting change) stayed clean.
* Test files (~/Projects/b39: 100 000 files, notebooks) were removed; the guest's package list is unchanged.

## 40. Terminal toolbar on its own row, the app's icon in the status bar (11-04 00:55; done, checked at full size)
User's request (11-04). 328 app unit tests pass.
* The terminal's actions left the panel's tab row: the panel's tabs are alone there, and below them
  a row holds the terminal tabs on the left and the actions (slimmer, 36 dp) on the right, where they
  stay while the tabs scroll (the user's choice, after trying them the other way round). The menu
  of more actions has the three dots used elsewhere: its down arrow looked like the panel's hide
  button above it. The terminal tab now shows for a single terminal too, so closing one is always
  a tap away. Not looked at in the phone-width layout, which draws the same view.
* The connection notification's status bar icon was Android's Bluetooth symbol. It's the launcher
  icon's `</>` now (res/drawable/ic_notification.xml). Checked in the status bar and with `dumpsys notification`.

## 41. Backlog additions and VSCodroid explored (11-04; no app change)
User's requests (11-04): register items 64–68, then look at VSCodroid, which was installed on the tablet
from Play, and use it to think about working without Terminal. Only this file changed (`a3217e7`, `7c8b172`,
`7c293b2`, `ffbd715`, `d13a00a`), so batch 40's 328 app tests still stand. Findings are in items 65 and 67–70.
* AVF without Terminal (68): not for a store install. The tablet's permission table limits both VM
  permissions; an adb grant on this tablet alone may work, not tried.
* VSCodroid is unrelated to 68: it uses no VM. It's VS Code's server on Node with a WebView, built on Android's
  own libc. Editor, terminal, Git and light notebooks work; torch, scikit-learn and catboost have no Android wheel.
* The phantom process limit can stop the guest (69). Found by accident, in a test of 40 processes that also killed
  Terminal's `virtmgr`. The VM was already off (no `crosvm` at 16:15, before the test; cause unknown), so nothing
  running was lost to it. Opening Terminal to check booted the VM at 16:47; the app then showed Connected.
* Stopped by a permission, not by a result: glibc in the sandbox (70 d). Claude Code's permission system
  blocked running a patched copy of a downloaded loader. **Waiting on the user** to allow it or drop it.
* Left on the tablet: VSCodroid stopped, its `~/vdprobe` and pip cache removed, its `.ipython` folder and
  shell history remain; the adb redirect and test keyboard are gone; the guest is running.

## 42. Aardink switch, phase 0 (11-04 to 11-05; done, except filing the requests to Aardink)
User's go-ahead (11-04) on the [plan](AARDINK-SWITCH-PLAN.md). 329 app unit tests pass.
* `minSdk` 34, Android 14, up from 24 (user: raise it, devices without AVF don't matter). 34 is the first with AVF's
  system feature, and it keeps Android 14 tablets usable against a daemon on a computer. The 17 version checks this
  made dead are gone, including the Android 10 setup error and the "Needs Android 12" note in Settings.
* The controller no longer touches sora: snippets, hover reset and touchpad pinch go through `EditorSurface`
  (`indentUnit`, `selectedText`, `insertSnippet`, `resetPointerRest`, `touchpadPinch`). The rest of the 24 direct
  uses are sora-only code by nature: `EditorPane`, `SoraCompletion`, and `PeekOverlay`, which needs positions (phase 5).
* Checked on the tablet: starts, connects, foreground service and notification. **Not** checked by hand:
  Insert Snippet and touchpad pinch after the move; they join phase 1's tablet pass.
* The TextMate adapter works, in the lab (`aardink-lab/.../TextMateTokenizer.kt`): 7 tests on the tablet, including random
  edits checked against a full pass, and sora's colours. It answers the memory question: the peak before the first scroll
  was Aardink's declarative tokenizer. With the adapter at 10,000 lines, 77-79 MB against sora's 107-115, and 500-line files
  61 against 72. Scrolling large files spikes for a moment and settles below sora. Tabs don't accumulate. The hitch at
  each gesture's start stays. Numbers: `docs/native-editor-evaluation.md`, "Switch phase 0".
* The lab takes `lines`, `tabs` and `grammar` extras and has a release build; its tests run on the device, because Aardink's
  classes are Java 21 bytecode and Gradle here runs Java 17.
* tm4e has no official Maven package and leaves with sora, so phase 2 carries it as a module.

## 43. Aardink switch, phase 1: a working editor behind a setting (11-05 to 11-08; done, except checks only the user can do)
User's go-ahead (11-05), with leave to install toolchains: Java 21 now sits beside 17 (Arch's `jdk21-openjdk`;
17 stays the default), and the app's JVM tests run on 21, which Aardink's classes need. 337 app unit tests pass.
* Settings → Editor → **Editor engine**: `avf.editor.engine`, sora (default) or Aardink, marked experimental. Aardink
  0.8.0 behind `EditorSurface` (`AardinkEditorSurface`, `AardinkEditorPane`): text, selection, undo, edits applied as one
  step, events to the workbench (content, selection, focus, viewport, zoom), font size, wrap, line numbers, tab size, Material
  You colours for the chrome. One live editor, made again per tab, as with sora. No syntax colours, problems, completion,
  folding or overlays yet (phases 2 to 5).
* Checked on the tablet with a virtual ABNT2 keyboard, in a scratch tab: typing, dead keys (ã, é), Enter, Tab, arrows,
  Home/End, Shift and Ctrl+Shift selection both ways and across lines, Backspace/Delete, select all, undo/redo,
  zoom, tapping to place the cursor, tabs keeping their text. The editor takes focus when a file opens (it didn't at first).
* Found: Aardink 0.8.0 with Samsung's keyboard (`honeyboard`) loses the cursor on a hardware Enter (the line breaks, the
  cursor stays before it) and the direction of a keyboard selection (Shift+Left twice selected one character, then nothing).
  The lab shows the first too, so it isn't the app. Logged: each keyboard selection comes back at once as the same range
  turned round, an input method's `setSelection(start, end)`. Worked around in the app: Enter and the moving keys skip the
  input method for this editor (`KeyRouter.bypassesIme`), and that echo is turned back once per key (`turnedRound`).
  Text keys still go through it, which dead keys need. Backlog 73 asks upstream.
* Not checked: the user's Book Cover itself (attached, so the on-screen keyboard stays hidden, by Android's setting),
  the on-screen keyboard, selection handles, saving to the guest (it was off). The cursor isn't kept per tab, as with sora.
* Left on the tablet: the scratch tab closed without saving. (Batch 45 said the engine only went back to sora
  offline; that was wrong, see batch 46. The user switched to Aardink to try it.)

## 44. Aardink switch, phase 2: syntax colours (11-08; done, semantic colours not seen on the tablet)
User's go-ahead (11-08). 343 app unit tests pass (6 new for the tokenizer, on Java 21).
* The lab's TextMate adapter is now the app's (`editor/TextMateTokenizer.kt`), with two additions: a language server's
  semantic colours drawn over the grammar's (`semantic`; Aardink's decorations can't colour text), and the same text
  coloured again without a new scan when only those change.
* `AardinkSyntax`: a tm4e registry of the Aardink editor's own, fed from the same files as sora's: the Python grammar,
  grammar packs by scope (`AssetPackGrammarLoader.grammarFile`, so a grammar's embedded languages resolve), and the theme
  in effect (an imported VS Code theme with its background, else Material You's generated one, else the built-in light or
  dark). Bracket pair and semantic colours are the app's (`semanticColorsByKind`, shared with sora's colorizer). A new theme
  or grammar swaps the tokenizer and keeps the text and undo. A theme tm4e can't read leaves the code plain, not a crash.
* Checked on the tablet, offline: `example.py` coloured as sora colours it (Material You), Classic after switching
  Syntax colours, the Markdown and SQL packs (`b34/README.md`, `b34/q.sql`). The first build crashed on opening the editor:
  tm4e reads a theme's format from its name, and Material You's had no `.json`; fixed, and guarded.
* Not checked: semantic colours on the tablet (they need the guest's language server; the guest was off), an imported VS
  Code theme. Different from sora: Aardink's lines are taller at the same font size.
* tm4e still comes inside sora's `language-textmate`. Upstream 0.18.0 builds with Java 21, now installed, so phase 7 can carry it.
* Left on the tablet: Material You colours, the two test tabs closed; the engine as in batch 43's correction.

## 45. Aardink 0.9.0 reviewed and adopted (11-08; done)
User's request (11-08): update the Aardink backlog for 0.9, and make it a habit with every release (now a section of the
[plan](AARDINK-SWITCH-PLAN.md), "Release reviews"). 344 app unit tests pass.
* Pinned to 0.9.0 in the app and the lab; it built with no source change. One contract was new: a tokenizer asked with an
  empty `previousTokens` must answer for those lines and keep nothing (0.9's code fences ask that way). Ours rescanned
  the whole document and kept it; now it scans aside (`standalone`), with a test.
* Lab, release build, guest running: the Samsung keyboard issue is still there (Enter, Shift+Left; backlog 73). The gesture
  hitch is unchanged (23-24 missed of about 2,000 frames, 24 swipes); p99 16 ms, from 18-19; memory as before.
* App: semantic colours seen at last, with the guest's language server (`pandas`, `pd`, `DataFrame`), closing batch 44's gap.
* (Wrong, corrected in batch 46.) "The engine setting changed offline never reached the guest": settings are kept on the
  device only, and the changes were the user's own, trying Aardink as batch 43 suggested. Backlog 74 is withdrawn.
* What 0.9 changes for the switch: requests 3 and 4 delivered, request 1 narrowed to two overlays, phase 3 smaller,
  phase 5 unblocked but for those two; details in the plan.

## 46. Aardink switch, phase 3: language features (11-08; done, but suggestions can't be chosen from a keyboard yet)
User's pick: A1. 359 app unit tests pass.
* `AardinkLanguageService`: completion from the app's language servers and the file's snippets (sorted as the server
  sorts, snippets placed as `editor.snippetSuggestions` says), resolved on demand for documentation and auto-import edits;
  hover and signature help as Markdown; the controller keeps definition, rename, code actions and format. Problems,
  occurrence and find highlights go to Aardink as diagnostics and decorations; folding from the workbench's ranges with the
  fold commands; snippets as VS Code syntax for Aardink's own engine; Ctrl+Space.
* `LanguageRules`: our reader of `language-configuration.json` (Enter rules, indentation rules, closing and surrounding pairs,
  comments, `notIn`), the app's own for Python and a pack's for its languages. **Aardink 0.9's `LanguageConfiguration` can't
  load on Android**: a regex in its class initializer (`\{\d+(,\d*)?}`) is refused by Android's regex engine (the JVM takes
  it), so the tests passed and the tablet failed. Backlog 75.
* Pairs with a hardware keyboard are done before the input method (`typePairKey`): closing, surrounding a selection, and
  typing over a closer auto-closing inserted (`ClosingOvertype`; Aardink has no type-over, backlog 76). Aardink tells its
  listeners about an edit after making it, which first made the closers' bookkeeping wrong; closers are now announced first.
* Checked on the tablet, guest running, in a throwaway `~/Projects/b46/t.py` (deleted after): problems and their counts,
  occurrence highlights, signature help (`print(`), indentation after `def` and nested `if`, pairs and type-over for `()`,
  `[]`, quotes (none in a comment), find with its highlights, folding.
* **Suggestions show only as Aardink's touch strip under the editor**, never as a list at the caret: on Android its
  `PlatformInfo.hasSoftKeyboard` is fixed at true, and the keys for the list (arrows, Enter, Tab) only work at the caret. So
  with the Book Cover a suggestion can be tapped but not chosen from the keyboard. Backlog 77; the switch can't flip until then.
* Not done: `else:` moving back a level as it's typed (VS Code re-indents on typing; ours does it at Enter only). Not checked
  on the tablet: hover (needs a pointer resting), snippets (unit tests only), the on-screen keyboard's pairs (Aardink's path).
* Corrected: batch 45's offline-settings finding was wrong (settings are on the device; the user switched to Aardink); G19 is
  withdrawn. The engine stays on Aardink, the user's choice.

## 47. Aardink switch, phase 4: decorations (11-08; built and unit-tested, tablet check in batch 52)
User's pick: A2, with A3, A4, A8, A16 and A17 after it.
* Breakpoints as a bar in Aardink's gutter, a colour per kind (plain red, conditional amber, logpoint violet) and in the overview
  ruler: Aardink has no gutter icons or taps yet (request 2, A10). Toggled by F9 as before, and by Toggle Breakpoint and Edit
  Breakpoint… in Aardink's right-click and touch menus. They move with edits as sora's do (from Aardink's content changes).
* The paused line tinted across with a yellow gutter bar; merge conflicts' sides tinted as VS Code does (markers stronger, and in
  the ruler); each `# %%` line faintly tinted where sora drew a rule above it; find in selection's scope shaded. All are
  decorations, so they follow the text between updates.
* Aardink's overview ruler on (problems, find matches, a symbol's uses, breakpoints; a tap goes there), in place of the app's
  problem marks beside the scrollbar, which stay for sora.
* The large-file view pages through a read-only Aardink editor when the engine is Aardink.
* The peek needs a position on screen, so it moved to A4 with Next Edit's card.

## 48. Aardink switch, phase 5: ghost text, inlay hints, code lenses (11-08; built and unit-tested, tablet check in batch 52)
User's pick: A3.
* Copilot's ghost text through Aardink's `InlineCompletionProvider`: Aardink asks once typing pauses, the request goes out as
  the workbench's do (same version and position), and Aardink draws it in the line, with Tab, Alt+] and Alt+[, and Esc. Alt+\\
  and the inline-suggest commands go to Aardink's. The workbench's own timer and overlay stay for sora.
* Inlay hints from the language server through `LanguageService.inlayHints`, at their place in the line (sora could only list
  them at the line's end), with the Inlay Hints setting.
* Code lenses in a row above their lines through `codeLenses`: a Python file's cells (Run Cell, Run Above, Run Below, with the
  Interactive window's setting), merge conflicts' Accept Current, Incoming and Both, and the server's (reference counts, or
  counted from the outline) with the Code Lens setting; a tap finds the cell or conflict again in the text as it is then.
  The workbench's lens collection is shared with sora's, and Aardink is told to ask again when a server starts or says its
  hints changed (`languageFeaturesRevision`).
* Inline values while paused, and git blame for the cursor's line, as text after the line's end (decorations).
* Parameter hints, hover and fold markers were Aardink's own from phase 3; snippet stops are its own snippet engine's.

## 49. Aardink switch: Next Edit's card and the peek, without text positions (11-08; built and unit-tested, tablet check in batch 52)
User's pick: A4, by a design on decorations rather than waiting on request 1 (A9).
* Copilot's next edit in the text: what it takes out tinted red and underlined, what it puts in after it in green on the same
  row (line breaks as ⏎), and a mark in the overview ruler. The whole of the new lines is in a card docked at the editor's
  bottom edge, or the top when the edit is in the lower half of the view, with ↑ or ↓ when it's off screen, and Tab accept /
  Tab go to it and Esc dismiss as before (taps too). Tab reaches the workbench while one is shown.
* The peek (definition, references, a code lens's count) docks at the edge away from its line, at the same height as sora's.
* Show Hover (Ctrl+K Ctrl+I) opens Aardink's own hover at the cursor.
* Request 1 would put both under their line; it's still worth filing, but nothing waits on it now.

## 50. Aardink switch: line height, `else:` moving back as typed (11-08; built and unit-tested, tablet check in batch 52)
User's pick: A8 and A16.
* Line height: Aardink's rows were about a fifth taller than sora's at the same size (its default is 20 sp at 14 sp). They're
  now as tall as the monospace font, as sora's are, following pinch and the font size setting. No setting of its own: VS
  Code's `editor.lineHeight` could come later if wanted.
* `else:`, `elif …:`, `except …:` and `finally:` move back a level as their `:` is typed on a hardware keyboard, from the
  language configuration's decrease-indent rule, as VS Code re-indents while typing: one edit, one undo, before the input
  method (as pairs are). Only a line still where Enter put it moves; one placed by hand stays. With the on-screen keyboard it
  still happens at Enter only (the input method's path; an edit behind its back is what made Samsung's keyboard drift).

## 51. Aardink switch: our own suggestion list for hardware keyboards (11-08; built and unit-tested, tablet check in batch 52)
User's pick: A17, until Aardink shows its list at the caret with a keyboard (request 8, A13). 373 app unit tests pass.
* While a hardware keyboard is attached (`Configuration.keyboard` QWERTY, not hidden), suggestions show in our list
  (`KeyboardSuggestions`, `AardinkSuggestionList`) instead of Aardink's touch strip: asked for as a word is typed or after a
  trigger character (`.`), filtered as VS Code filters (in order, from word starts, prefixes first) or asked again when the
  server says its answer is incomplete; Up, Down, Page Up and Down, Enter and Tab to accept, Escape to close; taps too.
  Accepting replaces the word (the server's range, stretched by what was typed since), a snippet through Aardink's snippet
  engine, then the item's other edits (an import), once resolved. The selected item's detail and documentation beside it.
* Docked at the editor's bottom edge, or the top when the caret is in the lower half of the view: there's no caret position
  to put it under (request 1).
* Settings → Editor → "Suggestion list with a keyboard" (shown with the Aardink engine; on by default): off gives Aardink's
  strip back. Ctrl+Space opens ours while it's in charge. Without a keyboard, Aardink's strip as before.
* Goes when an Aardink release has request 8: the backlog's A17 says so.

## 52. Aardink switch: batches 47 to 51 on the tablet, and what that fixed (11-08; done)
375 app unit tests pass. The engine had been set back to sora by the user; it was switched to Aardink for the check and back
to sora after. Checked with the Book Cover attached and the test keyboard, guest running, in a throwaway `~/Projects/b52`
(deleted after, with the staged scripts; breakpoints cleared):
* Code lenses (Run Cell, Run Above, Run Below; "1 reference"), inlay hints in the line (`: Unknown`, `width=`), cell
  markers tinted, problem dots and the overview ruler. Rows as tall as sora's.
* Copilot's ghost text, accepted with Tab; the next edit in the text (green, `⏎` on one row) with its card docked at the top;
  both at once, Tab takes the ghost text first.
* `else:` moving back to the `if` as its colon is typed. Breakpoints by F9 as red bars, moving with a line inserted above and
  back with undo. The merge conflict's tints and lens row; Accept Incoming resolved it. The peek from the reference lens.
* Our suggestion list: asked as a word is typed, Down and Enter accept, the documentation resolved beside it.

Fixed on the way:
* **The list never opened at first: Samsung's keyboard composes words even from the Book Cover**, so a letter comes as the
  word replaced by itself plus the letter (`pr` → `pri`), not as one character typed. Such an edit now counts as typing.
* Enter and Tab didn't reach the list: the workbench leaves them to the editor, and the list's keys were looked at after that.
* Accepting an item opened the list again (its own edit looked like typing); our edits are now ignored.
* Ranking: what's typed in its own case first, then items needing no import (`print` before `PrinceEdwardIsland`).
* Tab and Escape didn't reach Copilot's next edit in Aardink (sora's view routes them itself); they do now.
* The peek docked at the top over its own line: its height was set before it was placed. It docks away from the line now.

Not checked on the tablet: the paused line and inline values (no debug session), blame (off in the user's settings), the
right-click and touch menus' breakpoint items, the large-file view, the on-screen keyboard. Seen in sora, not new: its
inlay hint chip at a line's end sits half a row low (loose ends).

## 53. Aardink: coloured code in hover, Backspace back a tab stop (11-08; done, checked on the tablet)
From the user's checks. 376 app unit tests pass.
* Code in Aardink's hover, signature help and a suggestion's details is coloured by its fence's language, as in sora's hover
  card: Aardink asks the host for a tokenizer per language (`LocalCodeFenceTokenizers`), which we hadn't given it. The app's
  grammars now answer (Python and the grammar packs, by language id or extension). Not an Aardink limitation.
* Backspace in a line's leading spaces goes back to the previous tab stop, as VS Code's `editor.useTabStops` (the app's
  setting, on by default) does; Aardink deletes one space. On a hardware keyboard, before the input method; the on-screen
  keyboard still deletes one space (its deletes come through the input method). Backlog A18 asks Aardink for it.
* Checked in a throwaway `~/Projects/b53` (deleted after): Show Hover on a call shows `def area(…) -> int` in the editor's
  colours; from 8 spaces of indentation, one Backspace leaves 4. The engine was on Aardink, the user's choice, and stays.
* The suggestion list at its line is the same limitation as Next Edit's card and the peek (no public caret position, request
  1, A9); the draft now names all three.

## 54. Aardink: the workbench's Material You cards at their text (A19), in place of Aardink's popups (11-08; done, checked on the tablet)
User's pick: refine Aardink's hover ("Material You is the style guideline; I like what sora's tooltips do") and A19. 377 app
unit tests pass.
* Aardink's hover card takes its colours from the editor theme (grey steps off pure black), not the app's Material You scheme,
  and always draws a title row with a line under it, which was empty. No option changes either, so the workbench's own cards
  now go over Aardink as they go over sora, which needs to know where text is.
* `AardinkGeometry` (A19): where text is on screen, from Aardink's internals by reflection (the controller the layout's command
  handler holds: the caret rect, character bounds, the point-to-offset hit test, and the resting mouse). Version pinned and
  checked at each release review; when anything is missing it answers null, and everything falls back to batch 49-51's
  docking and Aardink's own popups (whose hover then gets the word as its title, not an empty row). Not minified, so no keep
  rules today.
* Hover: the mouse resting on a word for the hover delay shows the workbench's card (problems, then the server's Markdown with
  coloured code) above it; what Aardink's own tracking saw is taken, so it shows no card of its own. Show Hover (Ctrl+K Ctrl+I)
  and the touch menu's Info show the same card. Parameter hints are the workbench's card above the caret, and Aardink's
  signature popup gives way.
* At their line: the suggestion list under the word being typed (labels under it), Next Edit's card under the edit, the peek
  under its line, as with sora. Off screen, Next Edit still points up or down from the edge.
* Escape closes the peek, the hover card and parameter hints over Aardink (sora's view did this itself; Aardink's didn't
  pass it on).
* Checked in a throwaway `~/Projects/b54` with a virtual mouse: hover at the word (and none past a line's end), Show Hover,
  parameter hints with the active parameter in bold, the list under `pri`, Next Edit's card under its line, the peek under
  line 4 and Escape closing it.

## 55. Aardink switch, phase 6: parity on the tablet, Aardink the default, the real app measured (A5) (11-08; done but the daily use)
User's pick: A5. 381 app unit tests pass.
* **Aardink is the default engine** (`editorEngine`), sora-editor a setting away until phase 7; Settings says so. The user's
  own setting was Aardink already.
* Parity on the tablet, in a throwaway `~/Projects/b55` (deleted after, the breakpoint cleared): debugging (F9, F5, paused
  line tinted, inline values beside lines 1-4, call stack and variables, stop); linked tag editing in HTML (`div` and
  `</div>` renamed together); the 19 MiB log in the large-file view; Alt+Down and Shift+Alt+Down; Markdown preview beside
  the editor following it; Show Hover, parameter hints, suggestions, Next Edit, peek, lenses, hints, ghost text, `else:`,
  pairs, tab stops, breakpoints, conflicts and cells from batches 52-54.
* Gaps found and closed:
  * Linked tag editing wasn't wired to Aardink (sora had its own): Aardink's `linkedEditingRanges` now answers from the
    workbench's tag matcher, with `editor.linkedEditing`, for the same markup languages.
  * Backspace between a pair auto-closing inserted takes both (`editor.autoClosingDelete`), on hardware keys, as sora did.
  * A CR LF file's lines came with their `\r` from Aardink (the text itself round-trips): the surface strips it, as the
    workbench's line features expect.
  * **Line commands (move, copy, delete, insert line) replaced the whole text**: no edit event, so the language servers never
    heard of them (hints landed on the wrong lines), and undo history was wiped, with sora too. They now apply one minimal
    edit: one undo step, servers told, hints, breakpoints and decorations moving with the text. Replace All in the active
    file likewise. Reloads (file changed in the guest, Load Guest Version, a line-ending change) now tell the servers.
  * The large-file banner's page buttons were pale on its container (sora too): its content colour is now
    `onTertiaryContainer`.
* Not in the app with either engine, so not parity gaps: debug hover values (the plan listed them; the hover shows types) and
  Copilot's partial accept. Registered as G19.
* Measured, with five files and a notebook open, two terminals and the Python servers (same setup as batch 37):
  | | Aardink | sora-editor |
  |---|---|---|
  | Memory | 262-290 MB PSS, 414-442 MB RSS (Java heap 26-45, native 40, graphics 55-63, private other 16-17) | batch 37: 308-393 PSS, 420-504 RSS |
  | Key to frame, 64 keys through the test keyboard and Samsung's input method | median 30.1-30.5 ms, p95 35.3-36.9 ms | median 23.9 ms, p95 30.5 ms (same session, same way) |
  Batch 37's 18.7 / 24.3 ms were injected keys, which skip the input method's composing, so they aren't comparable. Aardink
  is about 6 ms a key slower here: for G2, which starts from these numbers. The guest stayed up throughout.
* Not checked on the tablet: the on-screen keyboard (A7), imported themes, keybindings.json chords beyond Ctrl+K V and
  Ctrl+K Ctrl+I, rename and code actions (the workbench's, unchanged), the banner's new colour.
* Seen, not investigated: a private notebook tab wasn't restored after a force
  stop; perhaps a preview tab (tapped once), which may not be restored.
* Left for the user: daily use for as long as they choose (the rest of A5), then phase 7.

## 56. Contribution guidelines (11-08; done, docs only)
User's pick: "write contribution guidelines so the overall idea stays reinforced". [CONTRIBUTING.md](../CONTRIBUTING.md) at the
root, for people and coding agents: what MaterialCode is (a native editor with a Linux machine behind it, VS Code's model,
memory first), Material You as the style guideline with the workbench's cards as the reference, the engine seam (talk to
`EditorSurface`, internals in one place with a fallback, pinned versions, edits as edits, hardware keyboards first), a
Settings switch considered per feature, licences, batches and the backlog, commit messages, and testing on the device
without disturbing the person who uses it. Linked from the handoff, which is brought up to date.

## 57. The batch before 0.1.0: sora out, offline, the guest stopping, hover cards expanded (11-08; done but A7 and one check)
User's pick (11-08): A5, A6, A7, G20, G6 and group 2 of the general backlog (G14, G17, G5 and its loose ends); then 0.1.0
([RELEASE-PLAN.md](RELEASE-PLAN.md)). 365 app unit tests pass. Left: A7 (the user's own try) and G17's check with the guest
stopped on purpose (the user's to allow). In order:

### A6: sora-editor removed (the Aardink switch's phase 7) (done; checked on the tablet)
The user started this batch, which ends A5's daily use. 362 app unit tests pass (381 before: the 19 gone tested removed code).
* **sora-editor is out of the app**: both dependencies, the engine setting (`avf.editor.engine`, now ignored if it's still in
  someone's settings), `SoraEditorSurface`, `SoraCompletion`, `NativeCodeEditor` and its view, `BracketColorizer`, the two files
  in sora's package (`FoldingLayout`, `EditorLayoutAccess`), sora's ten overlays in `EditorPane` (hints, ghost text, lenses,
  find scope, snippet stops, folds, conflicts, cells, Next Edit, hover and parameter hints placed at sora's positions), its
  scrollbar marks, its theme code (`applyEditorTheme`), its grammar registry and the N0 lab screen in `MainActivity`.
* **tm4e is the app's own `tm4e` module** (plain Java, EPL-2.0): sora 0.23.6's copy of tm4e core, 92 files taken unchanged
  from sora's tag, so colours are exactly as before. sora's `Logger` and `MatcherUtils`, which seven of them used, are
  sora's code (LGPL), so they were rewritten for the module rather than copied. The `languageconfiguration` package was left
  out (the app reads those files itself). The module's README says where it came from and what changed. Dependencies: gson,
  joni and jcodings (MIT), snakeyaml-engine (Apache-2.0).
* The controller lost the sora-only scheduling it kept for those overlays: inlay hints, code lenses and Copilot's ghost text
  by request. Aardink asks for them itself, as it has since batch 48. Ctrl+Shift+L (Select All Occurrences) now goes to
  Aardink; Ctrl+D and adding cursors above or below say they aren't available yet, as before.
* Grammar packs are read when the app starts (they were read when sora's registry was first made), so a file's colours and
  the "Colour … files?" offer don't wait for an editor.
* Removed with sora, as nothing uses them now: the app's own auto-pairing on text changes (Aardink pairs with the language's
  configuration, batch 46), the old linked-edit path (Aardink's `linkedEditingRanges` since batch 55), the fold state behind
  sora's folding layout, the line-end hint text, and the problem fade/strike-through ranges.
* The debug APK is 7 MB smaller (110.9 → 103.9 MB).
* Docs: the switch plan says done, the evaluation and spec say the LGPL question is closed, CONTRIBUTING describes the tm4e
  module.
* On the tablet: the app starts, and `example.py` opens with its colours from the new module. The guest wasn't running,
  so nothing that needs it was checked here.
* Left: the aardink-lab module still has sora for its comparison screen; it isn't in the app and goes in R10. Settings'
  "Word wrap" still says folding needs it off, which was sora's limit; to check with Aardink.

### G6: a window reopened partly off-screen goes full screen (done; checked on the tablet)
The tablet runs Samsung's desktop windowing ("Desk"), where every app is a floating window and the system reopens one at its
last bounds. The app can't move its own window, so as it opens, a window that reaches past the screen asks to be full screen
(`requestFullscreenMode`, Android 14+). It's checked once as the app opens, so a window the user drags partly off-screen later
stays where they put it. No setting: a window off the screen is never wanted.
* On the tablet: the window moved to (1400, 500)-(4360, 2176) with `am task resize`, the app's process killed in the
  background and the app opened again: it came back in its task at those bounds, logged it, and went full screen. A force stop
  doesn't reproduce it (the system opens a new task at default bounds), nor does an install; a process ended while its task
  stays (memory, or an update) does, and so may rotating, or the keyboard cover changing the screen, under a placed window.
* Found on the way: going full screen ends the desktop session when the app is its only window, so the next launches open
  full screen until it's made a floating window again (the handle at the top, then the first button). The test left the
  app floating at its old bounds, but as its own floating window rather than inside the Desk.

### G14: the offline experience, from a walkthrough with the guest away (done)
The guest wasn't running when the batch started (not stopped by me), so the walkthrough looked at the app as it was. Found and
done so far:
* **Running a cell offline lost its outputs**: `runCell` cleared them, then the kernel request failed. Offline it now says
  "Running cells needs the guest; the outputs are kept" and leaves the cell as it was (Run All and Shift+Enter go through it).
  Not tried on the tablet, to keep off the user's notebook.
* The terminal panel offered "New terminal", which can only fail offline: it now says "Terminals run in the guest".
* **The last session's tabs were lost when the app started before the guest** (the batch 55 loose end, a notebook tab not
  restored after a force stop): starting offline, tabs whose file had no copy on this device were skipped, and the next save
  of the session dropped them. They now stay in the saved session in their place (`sessionTabs`, tested) and open once the
  guest connects; one that can't open then (deleted) is let go.
* The offline Explorer listed files deleted in the guest long ago (b30, b34: the batch 52 loose end). After connecting, each
  file in the folder's offline list is checked, one request at a time, and missing ones leave the list with their copy on
  this device (kept if it holds unsaved edits). Checked on the tablet: after the guest came back, the Projects list went from
  about 40 entries to its 3 real files. Folders that are gone lose their whole offline list, copies and saved session too
  (lists for b34 and b39 were still kept).
* Done after the walkthrough: the guest was started by the app's own "Open Terminal" (it hadn't been running) and left
  running, as the tablet normally is.
* Seen and kept: the red banner while the guest is away is the app's error style, with its three ways out; Search and Source
  Control say they need the guest; the offline list is flat, by path.

### G5: Recent forgets folders that no longer exist (done)
After connecting, Recent folders of this guest are checked, and those that are gone (or aren't folders) are forgotten, as
Remove from Recent does; the launcher's shortcuts follow. On the tablet, Recent held only `/home/droid/Projects` after
connecting.

### G17: saying so when the guest goes away (built; half of it can't be done)
* An app can't count the phantom processes of the device: Android hides other apps' processes from it, and the guest can't
  see Android's. So the warning near the limit isn't possible; what's possible is explaining it when it happens.
* When a connected guest goes away and reconnecting fails, the banner says "The guest stopped at 21:05. Open Linux Terminal to
  start it again; edits are kept on this device meanwhile.", with **Why?**, which explains the causes: Linux Terminal closed
  (Back or swiping it away), Android needing memory, and the limit of 32 background processes across apps (the VM takes 6;
  MaterialCode starts none on the tablet). It mentions Developer options' "Disable child process restrictions" as the
  user's decision; the app changes nothing. No setting: it's a message.
* Not checked on the tablet: it needs the guest stopped on purpose while connected, which is for the user to allow.

### G20: the hover card's expand button (done; checked on the tablet)
A button in the hover card's corner (the editor's and a notebook cell's) shows the card whole in a **Docs** tab of the bottom
panel, where it scrolls, with its place as the title and a close button; the card closes. The tab exists only while it has
something, and isn't restored after a restart. Of the two places the user suggested (a split panel, or a tab below), the
panel tab: it doesn't change the editor's layout. No setting: the button is small and does nothing until tapped.
* On the tablet: Show Hover on `DataFrame` in `example.py`, then the button: the Docs tab opened with the whole card,
  titled "DataFrame · example.py:9", the signature on full lines rather than cut at the card's width, code coloured; Close
  took the tab away and went back to Terminal. Not tried: a notebook cell's card (same content, same button).
* Refined after the user asked whether problems should carry over (11-08): no. The Docs tab shows the documentation only;
  a place's problems stay on the card, and in the Problems panel, which keeps them current. A card with problems and no
  documentation has no expand button. Built and unit-tested; installed with the next build.

### Loose end: the unsaved dot after saving a restored deleted file (batch 39)
Looked at: saving a deleted file waits for its folders to be made before writing, so that isn't it. Not reproduced on the
tablet, in a throwaway `~/Projects/b57` (deleted after): a file opened, its whole folder removed in a terminal, then Save in
the tab's banner, once with the tab clean and once after an edit; both times the file and folders came back and the tab had
no dot. Closed as not reproducible; if it's seen again, the steps that led to it are what's needed.

### Left on the tablet
The latest build; the guest running; `example.py` and `main.ipynb` open as before; the app a floating window at its old place
(G6's test took it out of the Desk session, see above); b57 deleted; old test files of earlier batches removed from
`/data/local/tmp`. The b57 file stays in the offline list until the next connection drops it.

## 58. Release 0.1.0, part 1: the licence and the notices (R3) (11-08; done, checked on the tablet)
User's go (11-08): "We can move on to the release!" The name (R2) is still the user's to choose; it comes in with the
app id and the icon, so the work that doesn't depend on it goes first. 368 app unit tests pass.
* **Apache-2.0 for the repository**: `LICENSE` (Apache's own text) and `NOTICE` at the root; the Rust workspace's
  `license` changed from MIT. The copyright line says "Kinteshi and contributors" (the user's choice, 11-08; ownership goes to their main account).
* **Third-party notices, generated from what ships**: `scripts/third-party-notices.py` lists the release build's
  Android libraries (a new Gradle task, `:app:thirdPartyArtifacts`, walks the runtime classpath, the tm4e module's too),
  the Rust crates the daemon is built from for the tablet (`cargo metadata` for aarch64-unknown-linux-gnu), and the bundled
  VS Code grammar, themes and Seti icons, and the tm4e module: 360 components, 106 distinct texts, 290 KiB, in
  `assets/licenses/notices.json`. Each component's own licence file is used when it has one (inside the jar, or in the
  crate's source), with the NOTICE files Apache-2.0 asks to pass on; otherwise the standard text from the SPDX list
  (`scripts/licenses/`), whose copyright line then names "the authors of X" and their link, rather than a holder the
  script can't know. Of a choice (MIT OR Apache-2.0), MIT is taken. tm4e's entry says where its source is, as EPL-2.0
  asks. Nothing ships under GPL, LGPL or MPL (a unit test checks, and that the key components are listed).
* **Settings > About**: the version, the licence, and **Open-source licences**: the components by group, with a filter;
  one opens its licence text. Checked on the tablet.
* **R11's first step, the history scanned for secrets**: none found; the first two commits carry the user's personal
  email as author, for the user to decide on (details in [RELEASE-PLAN.md](RELEASE-PLAN.md), "The repository").
* **R4, release builds** (the signing key itself is left: see below):
  * The version comes from a property CI sets from the tag (`-Pavf.version=0.1.0`); other builds are `0.1.0-dev`. The
    version code follows it (0.1.0 → 100, 1.2.3 → 10203), so debug builds are 100 now too.
  * Signing reads the keystore and its passwords from the environment (`AVF_KEYSTORE`, `AVF_KEYSTORE_PASSWORD`,
    `AVF_KEY_ALIAS`, `AVF_KEY_PASSWORD`), never from the repository. Without them a release build is signed with the
    debug key, so it installs over the debug app with its data.
  * R8 shrinks the release build: **25 MB against the debug build's 104 MB**, the 8.7 MB guest daemon included. Keep
    rules (`app/proguard-rules.pro`): the app's own classes (Gson reads its saved state by field name), Aardink's (reached
    by reflection in AardinkGeometry), tm4e, joni and jcodings.
  * **Found on the tablet: the first R8 build crashed on connecting.** msgpack, the daemon protocol's encoding, chooses
    its buffer class by name; it's kept now. Then checked with the release build: connecting, the session's tabs, colours
    and semantic tokens, inlay hints, a hover card placed at its word (Aardink's reflection survives R8), and a terminal.
    The debug build is back on the tablet afterwards, for further checks.
  * **Left, the user's: the release key.** Creating it (`keytool -genkeypair -keystore release.jks -alias materialcode
    -keyalg RSA -keysize 4096 -validity 10000`) and keeping it: a password manager and a backup, as a lost key means
    users can't update; CI gets it base64-encoded in a GitHub secret. Its name can wait for R2.
* **R5, CI and releases** (GitHub Actions; written, not run: they run once pushed, the user's call):
  * `.github/workflows/ci.yml`, on pushes to `main` and pull requests: the daemon's tests; the app's unit tests (JDK 17
    and 21) and a debug build; and the third-party notices regenerated and compared with the committed file.
  * `.github/workflows/release.yml`, on a tag `v*`: checks the tag against the daemon's version and that
    `docs/releases/<version>.md` exists; builds the daemon for the tablet's guest and for Linux and WSL hosts (arm64 and
    x86_64, glibc 2.28, cargo-zigbuild 0.23.4 and Zig 0.17.0 as here); the signed APK with the arm64 daemon inside and
    the tests; checksums; and the GitHub release with the notes. It needs four secrets: the keystore (base64) and its
    passwords and alias.
  * Rehearsed here: the x86_64 daemon builds; the notices script leaves the committed file unchanged; a release build
    with `-Pavf.version=0.1.0` is version 0.1.0, code 100.
  * The first run on GitHub (after the force push) failed in both jobs, on the runner, not the code: a daemon test runs
    ripgrep, which the runner lacks (installed in the job now), and the Android setup action's default package list
    asks for `tools`, which the SDK no longer has (only `platform-tools` now). `checkout` and `setup-java` moved to v5,
    as v4 is deprecated.
  * `docs/releases/0.1.0.md`: the first release notes, a draft for people reading the release page (what it is, what
    you need, installing, what's in it, known limits). The name in it waits for R2.
* **R2, the name: QuireCode** (user, 11-08: "Quire"; plain Quire is taken nearby, see the release plan). Done in the code:
  * App id and package `io.github.kinteshi.quirecode` (the user's main account, Kinteshi, owns the repository from now);
    the app is "QuireCode" everywhere it names itself, and in what it tells servers (Copilot's editor info, the
    debugger's client name), the daemon's pairing text, the guest tools' comments, the installer, CONTRIBUTING, NOTICE,
    the release notes and workflow (`quirecode-<version>.apk`).
  * The icon is Quire's: the folded pages drawing `<` with a cursor beside them, on a pale blue; its themed layer, the
    status-bar and Quick Settings icons, the welcome page's mark and the legacy PNGs are drawn from the same paths
    (`docs/branding/quirecode-icon.svg`).
  * Kept on purpose, as renaming them would strand what's installed: the markers the guest tools recognise their files
    by ("Written by MaterialCode", "MaterialCode tcpstates wrapper"), the guest's data folder
    (`~/.local/share/materialcode`), the Windows firewall rule's id; and the internal folder and crate names
    (`apps/native-android-ide`, `crates/avf-daemon`). The commands `materialcode.resetPaneSizes` and
    `materialcode.restartLanguageServers` are now `quirecode.*`, the old ids still accepted from keybindings.json.
  * Found on the way: the controller's executor is called `io`, so names written in full from `io.github…` resolved to
    it; two imports instead.
  * The new app id makes it a separate app: installing it beside the old one needs pairing again, so it isn't on the
    tablet yet. The guest daemon's own name (`avf-native-daemon`) is a separate step: it needs the installer to move the
    running service.
* **R6, the daemon's version against the app's** (built; unit-tested, not seen on the tablet):
  * The daemon already sent its version (its Cargo version) when the app connects; the app now reads it and compares it
    with its own, as both come from the release's tag (a dev build counts as the release it leads to).
  * A daemon from an older release: a tonal banner says so, with **Update**, which opens the setup flow with the reason
    (the installer replaces the daemon and keeps the session token, so the pairing stays, and the app reconnects when the
    daemon restarts), and **Not now** for this run of the app. A newer one: the banner says to update the app.
  * Not seen on the tablet: the guest's daemon and the app are both 0.1.0, and the renamed app (a new app id) isn't
    installed yet.
* **R9, Copy Diagnostics** (built; unit-tested, not seen on the tablet):
  * **Help: Copy Diagnostics** in the command palette, and **Copy diagnostics** in Settings > About, put a plain-text
    report on the clipboard for a bug report: the app's version and build, Aardink's, Android's and its security patch,
    the device and ABI, Linux Terminal's version, the window size, free memory, the guest's state (host and port only,
    the daemon's version against the app's, when it went away), the language servers and notebook kernels running, and
    the Output panel's last 30 messages.
  * Nothing is sent: there's no telemetry. The connection token is replaced wherever it appears, and the user reads the
    report before pasting it.
  * Aardink's version now comes from one place in app/build.gradle.kts (the dependency and BuildConfig).
* **R2's last part, the guest daemon's name** (built; tested here, not yet on the tablet's guest):
  * The command is `quirecode-daemon` (`quirecode-daemon pair`, `quirecode-daemon tools install …`), run by
    `quirecode.service`, with its token, pairing code and TLS certificate in `~/.config/quirecode`. Cargo builds it under
    that name (a `[[bin]]`; the package is still `avf-daemon`), so the app's bundle, the release's files
    (`quirecode-daemon-<version>-linux-arm64`, `-x86_64`) and the WSL installer follow.
  * Moving over keeps the pairing: the installer moves `~/.config/avf-native` to `~/.config/quirecode`, stops and removes
    `avf-native.service`, the old binary and its shell-integration cache, then starts the new service (stop, wait, start,
    as before). The daemon moves the folder too when it finds only the old one (hosts updated by hand). Checked with the
    installer run against a temporary home with stubbed `systemctl` and `sudo`, twice: the token and certificate kept,
    the old files gone, the second run a plain reinstall. Two daemon tests for the folder's move.
  * The setup files go to `Download/QuireCode/` instead of `Download/avf-studio/`. The app still treats an
    `avf-native-daemon` process as its own (hidden from the terminal's process lists).
  * Not changed, as nothing a user reads shows them: the protocol's origin and client name, the `AVF_*` variables, the
    keystore aliases, the crate and folder names.
  * The old app (`com.avfstudio.nativeide`) on the tablet runs `avf-native-daemon …` for tool installs: once the guest
    is moved over, that stops working there. It's to be uninstalled anyway.
* **R10, out of the release** (the user's go-ahead, 11-09):
  * Removed: the `:aardink-lab` module (the editor trials, the last code using sora), Track A's `SPEC.md` and
    `scripts/bootstrap-avf.sh` (its guest installer), `docs/model-guide-arc-b580.md` (unrelated), and the untracked
    `android/` folder (only a `local.properties` was left in it). The specs citing SPEC.md say where it went.
  * Debug logging stays: every log tag (`AVFPERF`, `AVFNB`, `AVFLSP`…) is off unless switched on with `setprop`, so a
    release says nothing in logcat by itself.
  * Users' and developers' docs: the README (R7) is for users; CONTRIBUTING.md leads to the specs, batches and plans in
    `docs/`. HOSTING-THE-DAEMON.md is for users and linked from the README.
* **R7, first run** (checked on the tablet with the release-signed build, 11-09):
  * README.md for users: what's needed, install, setup and pairing, a computer instead, updating, the guest going
    away, reporting a problem (Copy Diagnostics), privacy, licence. HOSTING-THE-DAEMON.md offers the release's Linux
    daemon besides building it.
  * The welcome page has a **Get started** card until something is paired: what the app needs, **Set up the guest**
    (or **Developer options** when Linux Terminal isn't turned on), **Pair with a computer**, **Connect by hand**.
    **Connect** everywhere (the top bar, Explorer, Open Folder, the command) opens the setup instead of the URL-and-token
    dialog while nothing is paired.
  * Found in the walkthrough and fixed:
    * **The installer copied the daemon out of `/mnt/shared` with `install`**, whose copy_file_range is what made
      crosvm's virtio-fs panic and stop the VM on 10-29 (`cp` then; manual updates had switched to `cat`, the
      installer hadn't). It reads and writes the file with `cat` now. Every user's setup goes through it.
    * Pairing connected without asking for the notification permission (only the Connect dialog asked), so a new user's
      background connection had no notification: pairing asks now.
    * The welcome page didn't scroll: in a short floating window its last actions and buttons were cut off. It scrolls,
      centred when it fits, and its buttons wrap.
    * The setup dialog's "computer" paragraph named `scripts/install-native-daemon.sh`, which a user downloading the
      release doesn't have: it names the release's installer and the hosting guide.
  * The walkthrough: a clean install of the signed APK (the old debug app was gone from the tablet), the Get started
    card, Set up the guest, the installer run in Linux Terminal on the real guest (the fixed one, with the bundled
    daemon). It moved the old install over: the token from 10-27 kept in `~/.config/quirecode`, `avf-native.service`
    stopped and removed, `quirecode.service` active, the old binary gone. Then the pairing code, Pair and connect,
    and `~/Projects` opened. R6's banner stays away (both 0.1.0, as expected). R9's report checked by pasting it into
    an untitled file (not saved): versions, device, guest and daemon, recent messages, no token.
* **R8, the Material You pass:**
  * One banner (`WorkbenchBanner`, Banner.kt) for the workbench's and the editor's: the deleted-file, language-pack and
    large-file strips were flat bars whose buttons couldn't wrap; they're the workbench's rounded cards now, with icons,
    wrapping at phone width.
  * Phone width (a 380 dp window on the tablet): the terminal's toolbar row fits a tab and its six actions, the tabs
    scrolling (batch 40's loose end, closed); Files, Problems (its empty state) and the bottom bar look right. The
    panel's tab chips scroll past the edge.
* Also: the remaining "AVF Studio" in what users read (the daemon's log and errors, the guest tools' descriptions, the
  installers, HOSTING-THE-DAEMON.md) is QuireCode; the Windows script's task and firewall-rule ids stay, as its
  uninstall looks for them. A compiled Python cache (`guest/tools/__pycache__`) had been committed: removed, and ignored.
* Left for later release items: CI checking that `notices.json` is current (R5); the version shown is the build's fixed
  `0.1.0` until versions come from tags (R4); the repository link in tm4e's notice points at `main`, which this branch
  becomes (R11).

## 59. Notebook cells in Aardink, and the panel's tabs (11-09; done, checked on the tablet)
User's request (11-09): "Go for batch 59 like you suggested", with two additions. The release is on hold (R11).
* **A20:** notebook cells in Aardink, so they get the editor's features; decide how, then move them.
* **G21:** line numbers in notebook cells (`notebook.lineNumbers`, Shift+L for a cell), from Aardink's gutter.
* **G3:** the data viewer's filter with the on-screen keyboard.
* **Settings > Code intelligence** looks badly formatted (user): find why, fix it.
* **Auto-hide the panel's tabs** (user): a setting per tab hiding it while it has nothing (Ports with no forwarded
  port, Variables with no kernel running, and so on).
* Registered, not in this batch: G22, the first run, setup, connections and offline reworked (user).

Checked on the tablet in a separate **QuireCode Dev** app (`io.github.kinteshi.quirecode.dev`, debug builds; the user's
choice, 11-09), paired with the same guest and working in `~/Projects` on test notebooks of its own (`a20-test`, 150
cells in `a20-big`, a 5 000-row DataFrame in `a20-df`), removed afterwards. Debug builds are that app from now on, so
the release-signed QuireCode on the tablet is never replaced by a test build.

* **Settings > Code intelligence** (user: "badly formatted"): "Snippets in suggestions" has four long choices beside the
  text, which squeezed its title into a column of single letters. Every choice row now measures its buttons and puts
  them below the text when they'd take more than half the row (also at phone width; Auto save's four too).
* **The panel's tabs hide while empty** (user): one switch per tab in Settings > Appearance > Panel
  (`avf.panel.autoHide.terminal`, `.debug`, `.problems`, `.output`, `.ports`, `.variables`, `.interactive`). On by
  default for Ports (no port open), Variables (no kernel running) and Interactive (nothing run there); off for the
  rest. The tab being shown stays until another is chosen. Seen: Variables appears once a kernel runs, Interactive
  stays away. 2 settings tests.
* **A20, notebook cells in Aardink** (decided: moved; `avf.notebook.cellEditor`, "aardink" by default, "text" for the
  text field cells had, in Settings > Notebooks):
  * Each cell is an Aardink editor: Python's (or Markdown's) colours, bracket colours and matching, folding, several
    cursors, undo per cell kept while it scrolls away. Aardink has no height-of-its-text mode, so a cell is given its
    rows' height: measured once from Aardink (row pitch and top space, from the caret positions of a two-line cell)
    and an estimate with a spare row until then. The notebook's list scrolls; a cell's own scrolling has nowhere to go.
  * What the text field cells had, kept: Shift+Enter and the notebook's keys, Up and Down across cells in the same
    column, the kernel's completions (Ctrl+Space, Tab after a name; Up, Down, Enter, Tab, Esc in the list), Copilot's
    ghost text (through Aardink's inline completions, from the notebook's copy at the language server), the language
    server's problems as Aardink's squiggles and gutter dots, go to a problem or definition, find's current match.
    Not yet: the hover card in cells with a mouse, find's other matches drawn in cells.
  * A tap on a cell that isn't selected selects it with the cursor where it was tapped (past a line's end: the end of
    that line); a drag over it scrolls the notebook. Without this, every swipe put a cursor, and the on-screen
    keyboard, in the cell it started on.
  * Hardware Enter and the moving keys skip the input method in cells too (A11's workaround, as in files); Ctrl+Space
    is a notebook key now, before the input method (Samsung's took it). Aardink's own keyboard toolbar is hidden in
    cells (it covered a short cell; the app's key bar is there).
  * Found on the way, in the released app too: **tm4e's grammar isn't thread-safe** and one grammar is shared by every
    tokenizer of its language (the file, cells, hover code). Several cells tokenizing at once crashed the dev app
    (ConcurrentModificationException in tm4e's scope cache); the file and a hover card could in theory. Tokenizing is
    serialized per grammar now.
  * Checked: colours, exact heights, line numbers, typing and the unsaved dot, Down into a Markdown cell and back,
    Shift+Enter (ran, no newline added), a tap at a word and past a line's end, a drag scrolling over unselected cells,
    a problem drawn as you type (ty's unresolved name), Undo, the kernel's completions after `items.` chosen with
    Down and Enter. 150 cells flung to the end: memory went from 209 to 227 MB PSS (the debug build), no crash.
  * The on-screen keyboard (Samsung's): typing works, but its Enter is unreliable in Aardink, files included (A11,
    updated). And with it up and the panel open, the notebook is a sliver (G23, registered).
* **G21, line numbers in cells:** `notebook.lineNumbers` ("on"/"off", Settings > Notebooks > Line numbers in cells),
  and per cell the command **Notebook: Toggle Cell Line Numbers** (the app has no command mode for VS Code's L);
  **Notebook: Toggle Notebook Line Numbers** flips the setting. With the code editor.
* **G3, the data viewer's filter with the on-screen keyboard** (batch 39's leftover): with Android's "show the on-screen
  keyboard with a physical keyboard" on for the test (then back off), the dialog shrinks above the keyboard, its
  filter stays in view, and "row12" typed on the on-screen keys stays whole while the rows reload: 111 of 5 000.
* Debug builds are their own app (`.dev`, "QuireCode Dev"): CI's debug build and local ones no longer clash with the
  release-signed app.

## 60. The dev app told apart; hover and find in Aardink cells (11-09; done, checked on the tablet)
User's request (11-09): "differentiate the dev build from the release build with different default palette and a dev
indicator in the name and through the app", and "finish the notebook implementation with the points you deemed
missing" (batch 59's "not yet": the hover card in cells with a mouse, find's other matches drawn in cells).

* **The dev app** (`io.github.kinteshi.quirecode.dev`, debug builds; `BuildConfig.DEV_BUILD`, `DevBuild` in the app):
  * Its own palette by default: dynamic colour starts off (`avf.theme.dynamicColor` false among the dev build's default
    settings, under the user's), and the static palette is Material 3 tones from the icon's orange cursor instead of
    the release app's blue. Turning dynamic colour on in the dev app still works; the setting's summary says what off
    means there.
  * A **DEV** badge by the name in the top bar and on the welcome page; Settings > About is headed "QuireCode Dev" with
    "(dev build)" after the version; the guest connection's notification is titled "QuireCode Dev". Diagnostics
    already said "debug build".
  * Its own launcher icon (`src/debug/res`): a warm background, the quire in browns and a block cursor instead of the
    bar; the themed (monochrome) icon has the block cursor too, so the two apps differ with themed icons on.
  * Seen on the tablet: the orange palette, both badges, the icon in the window's caption and the dock.
* **The hover card in Aardink cells:** a mouse resting on a name shows the language server's card (type, docs, the
  problem there), as in text field cells and files: the text field cells' pointer handling, given the character
  under the pointer from Aardink's geometry, and the card placed at the word's start from Aardink's caret position.
  Aardink's own hover tracking is taken, so it shows no problem card of its own beside ours. Checked with a test HID
  mouse: on `undefined_name` (the problem and `Unknown`), on `area` in a cell that wasn't selected
  (`def area(r) -> Unknown`), one card each time, above the word.
* **Find's matches in Aardink cells:** every match tinted, the current one stronger, as Aardink decorations (the
  file editor's colours). Checked: 4 matches of `area` across two cells, the current one moving with Enter. Found on
  the way: Aardink draws a selection in a cell without focus, so find's previous match stayed selected in the cell it
  left, and a bracket pair stayed boxed at a caret that isn't shown. A cell that stops being selected drops its
  selection now, and only the selected cell matches brackets.
* The release notes' known limit about cells (no line numbers, not all of the editor's features) is gone: cells are
  Aardink editors with line numbers on request (batch 59), the hover card and find (this batch).

## 61. Connections reworked (G22), the panel makes room for the keyboard (G23), the Aardink requests drafted (11-09; done, checked on the tablet)
User's request (11-09): "Go for batch 61" (G22, G23, and the Aardink requests drafted on the side), and "you can leave
the dev app installed alongside the release one".

* **G22, the first run, connections and offline** (user: "the red banner is strikingly alarming, but the app should be
  usable"; "use the connection chip to show all status and clicking it opens a dialog to choose connections, create new
  ones and further troubleshoot"):
  * One status for the chip, the banner and the dialog (`Connections.kt`: `ConnectionState`, `connectionSummary`, 3
    tests): not set up, not connected, connecting, connected, the guest stopped at a time, can't reach it, Linux
    Terminal's forwarding stuck, pairing refused, another failure. Each says what happened and that the app still works
    (files from this device's copies, saves waiting), in the same words everywhere.
  * **The chip** shows it in a few words: the connection's name, Connecting… (with a spinner), Offline, Pair again, Set
    up. Calm colours: the primary container to start, the secondary container while away; never the error colour.
  * **The banner** (was red, five buttons): a surface-coloured note, "Can't reach the Linux guest. You're working
    offline meanwhile; QuireCode reconnects by itself.", with the one step that most likely helps (Open Linux
    Terminal, App info, Pair again, or Retry for a computer), Details and Hide (until the state changes). Setting
    `avf.connection.banner` (Settings > Guest: Banner while away), on by default.
  * **The Connections dialog** (the chip, Details, Settings > Guest > Connections, the welcome page): the status and its
    next steps; the saved connections (tablet or computer icon, which is current or connected; a tap switches, a menu
    edits, pairs again or deletes); **Add a connection**: this tablet's Linux guest, a computer on the network, by hand;
    **Troubleshoot** (open by itself while away): Linux Terminal turned on, whether anything answers on the daemon's
    port (a socket check), pairing refused, with App info, why the guest stops, and Copy diagnostics.
  * A refused token no longer opens the setup dialog unasked: the chip and banner say "Pair again". Pairing the
    tablet's guest always pairs the tablet's guest (it used the current connection's URL, a computer's if that was
    current) and updates its saved connection. The setup dialog is the tablet's only; pairing a computer and "by hand"
    are dialogs of their own (the old Connect dialog's form is the editor, with "blank keeps the saved token").
  * Switching connections on purpose isn't "the guest stopped" (it was, at first). Deleting the current connection
    drops its problems and picks the next saved one.
  * Explorer's empty state says the connection's title ("Not set up yet", "Can't reach the Linux guest").
  * Checked on the dev app, from a fresh install: Set up on the chip and the first-run dialog (only the three ways to
    add), pairing the tablet's guest from it, connected ("Linux guest"), a by-hand connection to a closed port
    (Offline, the calm banner, Troubleshoot finding nothing on 127.0.0.1:19871), the same with a wrong token (Pair
    again everywhere, no dialog by itself), deleting it and switching back. Not seen: the guest really stopping
    (G17, asked first) and a computer.
* **G23, the panel makes room for the on-screen keyboard:** while a real on-screen keyboard is up (taller than 160 dp,
  so not Samsung's suggestion strip over the Book Cover) and the editor or a notebook has the focus, the panel steps
  aside, and comes back with the keyboard down. With the focus in the panel (a terminal) it stays; the panel's buttons
  (the Terminal rail item, Ctrl+`, Toggle Panel) bring it back while typing. Setting `avf.panel.hideWhileTyping`
  (Settings > Appearance > Panel: Make room while typing), on by default. Checked with Android's "on-screen keyboard
  with a physical keyboard" on for the test (then back off): terminal focused, the panel stays; a tap in the editor,
  it steps aside and the editor gets the room; the Terminal item brings it back; the keyboard down, it's back; with
  the Book Cover alone, it never moves.
* **The Aardink requests (group C) all drafted** in [AARDINK-UPSTREAM-REQUESTS.md](AARDINK-UPSTREAM-REQUESTS.md): A11
  (Samsung Keyboard: Enter, selections turned round, composing from a hardware keyboard, the on-screen Enter), A14
  (`LanguageConfiguration`'s regex on Android), A15 and A18 together ("typing as VS Code does"), with A9's problem
  reworded for what's left after 0.9. Six drafts, not filed: the user posts them.
* The dev app stays installed beside the release app (user, 11-09); stopped after the checks, its terminal closed.
* README and the hosting guide follow the chip and its dialog. 379 unit tests.

## 62. Files in and out of the app (group 9: G24–G28) (11-09; done, checked on the tablet)
User's request (11-09): "I accept your 1 batch suggestion. Go for it! You can commit and push when you're done."
Registered at the same time: G29 (fully usable offline, without a guest) and G30 (the daemon over the internet), with
suggestions, as group 10.

* **G24, Explorer's selection bar**, now below the files (it was a strip at the top with Move and Delete): "n
  selected", Share, Save to the device, Copy paths, Move to…, Delete, Clear. Selecting is as before (Ctrl+tap,
  Shift+tap, Select in a row's menu, then taps toggle).
* **G25, share files:** from a row's menu (Share…), the selection bar, an editor tab's menu and File: Share Active File.
  One file goes as itself, several as several (up to 20), anything with a folder as one zip; copied into the app's
  cache (`cache/shared`, emptied before each share, up to 512 MB) and offered through the FileProvider. An open text
  file is shared as it is in the editor, unsaved changes included; untitled files too.
* **G26, share the selection:** Share Selection in the editor's and notebook cells' context and touch menus, the
  palette's Share Selection (the editor or the selected cell), and Share output in a cell output's menu.
* **G27, save to the device:** from a row's menu, the selection bar, a tab's menu and File: Save a Copy to the Device….
  A dialog counts the files and size first, then: one file as itself (or as a zip); folders and several items as one
  zip or into a device folder picked with Android's folder picker (folders made, empty ones kept). Setting
  `avf.files.saveFoldersAs` ("zip", the default, or "folder"): which is offered first.
* **G28, import:** Explorer's header Import button (files, or a folder), a folder row's menu (Import files here…, Import
  a folder here…), and the palette. A dialog with the target folder and "Keep both" (" (2)") or "Replace" for taken
  names; folders keep their structure. The one file imported opens.
* Transfers run one at a time on their own thread, streamed in 4 MB chunks (nothing held whole in memory), with a
  progress card under the top bar (files, bytes, Cancel). The guest's files need the connection; offline it says so.
* `FileTransfers.kt` (walking, zipping, device folders, streaming in and out), `FilesUi.kt` (the dialogs, the progress
  card, the Import button). 385 unit tests (names, archive names, sizes, progress, the setting).
* **Checked on the tablet** (after the user said it was idle), in the dev app with a test folder `~/Projects/b62-test`
  (two files, a subfolder with a 3 MB file, an empty folder): the row menu's new entries; Save to the device as a zip
  (the picker suggested `b62-test.zip`; pulled and checked: every file at its size, the empty folder kept, the zip
  sound) and into a device folder (a new `b62-save` folder in Documents made in the picker, so the app was granted that
  folder only; structure, empty folder and sizes kept); two files shared from the selection bar (the share sheet said
  "2 items"); Share Selection from the editor's touch menu (the text in the share sheet); a file and a folder imported
  into the test folder (the file opened; the folder kept `deeper/b.txt`). The share sheet was closed without choosing
  anyone.
* **Fixed after the check:** the selection bar's six buttons left no room for "n selected" in Explorer's width: the
  count and Clear on one row, the five actions on a row below.
* **Second pass** (user: "have you checked everything?"), the paths the first one didn't take, with a 381 MB file and a
  notebook added to the test folder: a single file saved as itself (400 000 000 bytes; its SHA-256 matched the guest's)
  with the progress card ("0 of 1 file · 72.0 MB of 381.5 MB"); Cancel during a zip of the folder ("cancelled", no zip
  left); one file shared as itself ("1 item, hello.py") and a folder as `sub.zip`; import's Keep both (`b62-import
  (2).txt`) and Replace (the file's text replaced, no copy); Share output (the output's text); Copy paths (two paths,
  one per line, pasted to check).
* **Found and fixed in the second pass:**
  * The daemon refused any read of a file over 256 MiB ("file exceeds the 256 MiB VFS paging limit"), even in 4 MiB
    chunks, so large files couldn't be saved or shared. Each read is bounded by the chunk size, so the file-size check
    went (a test reads past 256 MiB of a sparse 300 MiB file); the guest's daemon was updated again. With an older
    daemon the app says to update it.
  * A cancelled or failed save left a partial file (or the folders made so far) on the device; an import left a partial
    file in the guest: both are removed now. A failed save was checked to leave nothing (the 256 MiB failure).
* Removed afterwards: the zip, `b62-save`, the 400 MB copy, the test folder in the guest, the staged files, the setup
  folders the dev app's pairings made, and the dev app's computer test connection. My taps opened the user's
  `main.ipynb` once (the list shifted under a tap); it was closed unchanged, no kernel started.

## 63. The daemon reachable from anywhere over Tailscale, and hardened (G30 steps 1 and 4) (11-09; done, checked on the tablet and with this machine as the computer)
User's request (11-09): "Go for suggestion 2" (G30's private network and hardening).

* **Device tokens.** Pairing now gives each device a token of its own (`devices.json` in `~/.config/quirecode`, only
  SHA-256 digests kept, 0600), named after what the app sends: "QuireCode on" and the tablet's name from Android's
  settings (else its model). The installer's shared token (`AVF_TOKEN`) still works, **from loopback only**: the
  tablet's own guest is reached through Linux Terminal's forwarding on 127.0.0.1, so the installed apps keep working
  without pairing again; from the network only paired devices connect.
* **Revoking:** `quirecode-daemon devices` lists them (id, name, paired, last seen, from where);
  `quirecode-daemon devices revoke ID` (or a unique name) unpairs one, and its open connection is closed within 15 s
  (each device's connection checks its pairing every 15 s).
* **Limits:** an address with 10 failures (wrong token, wrong code, the shared token from the network) in 10 minutes
  is refused until the oldest is 10 minutes old, with the wait in a new `RejectReason::TooManyAttempts
  { retry_after_secs }`; the app says "Too many failed attempts from this device; try again in N minutes". Loopback
  is never limited (a stale token retrying on the tablet mustn't lock it out of pairing again).
* **The connection log:** `~/.config/quirecode/connections.log` (cut back past 256 KB): connections (by device or the
  shared token), pairings, refusals and their reason, revocations, with the address and UTC time;
  `quirecode-daemon log [-n N]` shows the last lines.
* **Tailscale:** `install-native-daemon.sh --tailscale` binds to the machine's tailnet address only (`tailscale ip -4`),
  with TLS as `--remote`, retries at boot until Tailscale is up (`StartLimitIntervalSec=0`), and prints the connection
  string with that address and the MagicDNS name. The hosting guide has "Away from home: Tailscale" and "Paired devices
  and the connection log"; the README and the app's computer pairing and troubleshooting mention it. The pairing
  command's instructions now follow the connection chip (batch 61).
* The daemon serves with peer addresses (`into_make_service_with_connect_info`), read by a `PeerAddr` extractor
  that tolerates their absence.
* Tests: 134 daemon tests (devices: issue, authenticate, revoke by id or name, digests only; the loopback rule; the
  limiter; UTC times; the log's size), the pairing test now checks a device token, revoking it, and the log, and a new
  end-to-end test over this machine's own network address: a device token connects, the shared token is refused from
  the network, and ten failures bring "too many attempts". The app: 386 tests (the new reason decoded and said, the
  device name sent).
* **Checked on the tablet:** the guest's daemon updated to this build (binary only, through a `systemd-run` unit,
  stopped and started; the old one kept as `~/.local/bin/quirecode-daemon.previous`). Both apps kept their pairing (the
  shared token from loopback, logged as such). The dev app paired again from Connections (the connection's menu, Pair
  again): `quirecode-daemon devices` listed "QuireCode Dev on reference tablet" from 127.0.0.1, and the log
  had the pairing and the connection. Revoked from Linux Terminal: the app was cut off, its reconnect refused, the chip
  said Pair again (no banner: the user had turned `avf.connection.banner` off in the dev app; left as is), and
  Troubleshoot said the port answers but the pairing is refused. Paired again to restore it.
* **This machine as the computer:** the build's daemon ran here with TLS on 127.0.0.1:19871, reached from the tablet
  through `adb reverse` (WSL's NAT keeps it off the LAN without changing Windows' settings). The connection string
  typed into "A computer on your network" paired with the pinned certificate; the daemon here listed and logged the
  device; revoking it here cut the tablet off within 12 s and refused its reconnect. Tailscale itself wasn't tried
  (installing it and signing in to the user's account), nor the network-only rules on a real network (the
  end-to-end test covers them).
* **Found and fixed:** after switching between the tablet's guest and the computer, Explorer refreshed the previous
  machine's folder on the new one ("Explorer error: path is outside the configured project roots"): switching or
  pairing to another endpoint now forgets Explorer's folder, open folders and roots, and on connecting only folders the
  machine serves are kept. A `wss://` connection on localhost (a tunnel) counted as the tablet's guest: an encrypted
  connection is always a computer now (a test). Deleting the current connection clears Troubleshoot's last check.
  Checked: pairing the computer again and switching both ways, no error.
* **The installer's `--tailscale` path**, run here with stand-ins for systemctl, loginctl, sudo, uv, the tools and
  `tailscale` (an address and a MagicDNS name): the unit binds to the tailnet address with TLS and
  `StartLimitIntervalSec=0`, the service is enabled and started, lingering asked for, and the connection string printed
  with the address and the name; `--remote --address` unchanged. Without Tailscale it says to install it; with
  Tailscale down it **stopped silently** (`set -e` and `pipefail` on the failing `tailscale ip`): fixed, it now says to
  run `sudo tailscale up`.
* **Tailscale for real** (user, 11-09: made an account, chose this machine as the host, a login link, keep Tailscale
  here): Tailscale 1.104.5 from Arch's repository on this WSL machine, joined as `example-host` (100.64.0.1);
  the user put Tailscale on the tablet (100.64.0.2; a direct path over the LAN, 8 ms). The build's daemon ran here
  bound to the tailnet address only (closed on loopback and on WSL's own address). From the dev app: paired with the
  connection string carrying the tailnet address (the daemon listed and logged the device from 100.64.0.2), opened
  a file of this machine's workspace, revoked here (cut off in 5 s, the reconnect refused, "Pair again"), the shared
  token refused from the tailnet ("works only from this machine"), and after 10 failures "Too many failed attempts from
  this device; try again in 9 minutes".
* **Fixed from that run:** a computer's "needs pairing again" explained it with Linux Terminal's reset (now: revoked
  or its daemon reinstalled, and the pair command); a failure's sentence ran into "Meanwhile" without a full stop;
  Troubleshoot opened with no check (after deleting the current connection) said "Checking…" forever and now runs one
  (this last fix built and installed, not seen: the user had the tablet again).
* **Found, not fixed: with the tablet's Tailscale VPN on, Linux Terminal stopped forwarding port 19870.** The guest's
  daemon was healthy (its own `/health` answered inside the guest) and nothing reached it after the VPN came up: the
  port on the tablet accepted connections and answered nothing, and the apps showed the guest as stopped. The usual
  remedy (force stop Linux Terminal and open it again) restarts the guest and was left for the user to approve.
  Whether it holds with the VPN on, or the VPN breaks it each time, is still to see: registered as G31.
* The test daemon and its files were removed; Tailscale stays installed and enabled on this machine (the user's
  choice). The dev app's Tailscale connection was deleted.
* G30 left: steps 2 (Cloudflare Tunnel, checking a public certificate) and 3 (port forwarding), and managing devices
  from the app (list and revoke over the protocol) rather than the command line.

## 64. A device folder as the workspace, no guest needed (G29 step a) (11-09; done, checked on the tablet)
User's request (11-09): "For the next batch, I agree with your priority. Go ahead!" (G29's first step), and "Yeah go
ahead" to restarting Linux Terminal for G31.

* **Open device folder…** (the welcome page, the top bar's menu, the palette's File: Open Device Folder…): a folder
  picked with Android's folder picker (Documents, a USB drive, a synced folder) becomes the workspace, with its access
  kept across restarts. Its files have paths of their own (`tree:/<encoded tree URI>/src/main.py`, `DeviceTreeFs.kt`)
  and the app's file calls go through `RoutingVfs`, which sends a device folder's to the device and the rest to the
  guest; the document repository, Explorer, Quick Open, transfers and file actions use it unchanged.
* What works there **without the guest**: Explorer (tree, expand, refresh), opening, editing and saving (written
  through the folder's provider; a file another app changed meanwhile gets the conflict view, worded for the device),
  Quick Open, Find in files (done by the app: literal or regex, case, whole word, include and exclude globs, text files
  up to 2 MB, the same results panel), new file and folder, rename, move, delete (always confirmed, "can't be undone":
  no trash), share, save to the device, import, and the session (tabs, the active one, open folders) restored at
  launch, with the folder itself if it was the last. Names read as the folder's ("b64-folder/src/main.py") in the
  title, breadcrumbs, Explorer, dialogs and statuses, never the tree URI.
* What stays the guest's: terminals (open in the guest's home), language servers, Copilot and the chat agents (not
  sent device files), Git, debugging, running. With the guest connected the device folder stays the workspace.
* Recent lists device folders (a phone icon, "on this device"), with or without the guest. One that was deleted or
  moved says so and leaves Recent, and its access grant is released.
* **Found and fixed on the tablet:**
  * Starting with no connection to make crashed the app at launch (a session restore ran before part of the controller
    existed); startup now runs once the controller is built. In the released app too, whenever the last connection was
    gone and Offline mode was on.
  * A saved tab kept its unsaved dot when nothing else redrew it (for a guest file the Git refresh after saving did);
    each tab now reads the document revision itself. Also in the released app, unseen there.
  * Opening a search result built a `file://` URI from the path, which crashed for a device folder; results go by path.
  * At launch the guest's connection could replace a device folder that was still opening with the guest's last
    folder; a folder opening counts as open.
  * After deleting the last-used connection the app selected none at launch and didn't reconnect; it falls back to the
    first saved one.
  * Making a folder that exists (New file `docs/new.txt` makes `docs` first) failed as "name taken"; it's fine now,
    as the guest's.
* 390 app unit tests (paths, globs, the search matcher, the router's rules). Tested in the dev app with a test folder in
  Documents (granted to that folder only), deleted afterwards; the dev app is back on the guest's Projects.
* **G31 (Linux Terminal and the tablet's Tailscale VPN):** with the user's OK, Linux Terminal was force-stopped and
  opened with the VPN still on: the daemon answered in 20 s and kept answering (8 of 8 probes over a minute; the gaps
  seen first were the probe's own `nc` closing early). So one restart with the VPN on was enough; whether turning the
  VPN on again breaks it each time is still to see.
* Left for G29: (b) "keep available offline" for a guest folder, (c) notebooks without a kernel and what else needs no
  guest; a device folder's files in language servers would need a server on the device.

## 65. Paired devices managed from the app (G30) (11-09; done, checked on the tablet over Tailscale)
User's request (11-09): "Go for 1" (the paired devices in the app).

* **Protocol:** `SystemMessage::ListDevices { request_id }` and `RevokeDevice { request_id, id }`, both answered with
  `Devices { request_id, devices: [PairedDevice { id, name, paired_at, last_seen, last_address }], this_device,
  recent, error }`: the paired devices (never their tokens), which one the asking connection is, the connection log's
  last 30 lines, and why a revoke failed. Daemons with a devices file advertise the Welcome feature `devices`; the app
  shows nothing to older ones. Any authenticated connection may list and revoke (a paired device, or the shared token
  from the machine itself); a revoke from the app is logged "from the app by device <id>".
* **The Connections dialog,** while connected to such a daemon: "Devices paired with <name>", each with its name, a
  "This device" badge on the one in use, when and from where it last connected, when it was paired and its id, and
  Revoke, asked first (in the title with its id when two have the same name; for this device: "it's disconnected
  within 15 seconds and has to pair again"). Below, "Recent connections": the log, newest first. No settings toggle: it
  shows only what the daemon has and only in this dialog.
* Checked on the tablet with this machine's daemon over Tailscale (the guest's daemon wasn't updated: that would have
  ended the apps' terminals and kernels): hidden for the guest's older daemon; after pairing, the dev app listed with
  "This device" and its tailnet address; paired again, both listed, the old one revoked from the app (gone from the
  daemon's list, logged "from the app by device dbb204"); then this device revoked: cut off in 8 s, its reconnect
  refused, "Pair again". The test connection was deleted afterwards and the dev app is back on the Linux guest.
* Fixed from that: the status bar said "The guest no longer accepts…" for a computer (now its name).
* Tests: the protocol round trip, a daemon test (list with this device marked, revoke another, a revoke of an unknown
  id answered with its error, the log line), the app decoding the reply. 136 daemon tests, 391 app tests.
* Noticed, registered: pairing again with the same computer leaves the earlier pairing listed (the app could revoke it
  itself after pairing, knowing its old device id); the tablet's own guest daemon needs updating (the app's Update, or
  the installer) before its devices show here.

## 66. A guest folder kept available offline (G29 step b) (11-09; done, checked on the tablet)
User's request (11-09): "Please, resume the ongoing work of G29. You have access to everything you need."

* **"Keep available offline" on guest folders (G29 step b):**
  * **Explorer & palette:** Explorer's folder context menu gains *Keep available offline* / *Stop keeping offline* (with an
    `OfflinePin` icon); kept folders show the pin icon in the Explorer tree. The palette gains *Files: Keep Workspace Available
    Offline* and *Files: Stop Keeping Workspace Offline*.
  * **Offline index & persistence:** `OfflineIndex` stores a JSON tree description per folder under `files/offline-folders/`
    (SHA-256 hash filename), recording entry paths, sizes, modification times, sync timestamps, skipped paths, and total bytes.
  * **Sync engine:** `WorkbenchController.syncOfflineFolder` walks the folder via guest VFS, enforces safety bounds (max 2 MB per
    file, max 5,000 files, max 256 MB in all), stores clean text copies in `EncryptedDocumentCache` via `DocumentRepository.storeCopy`
    (skips binary files with NUL in first 8 KB; never overwrites dirty local edits), and prunes deleted files via `forgetCleanCopy`.
    On reconnect, `updateOfflineFolders` automatically refreshes each kept folder once pending dirty saves are reconciled.
  * **Seamless offline browsing:** `RoutingVfs` routes `listDir` and `stat` calls to `OfflineIndex` while `servesOffline` is true
    (guest is disconnected and path is inside or leading down to a kept folder). Explorer tree displays the synced folder structure
    instead of the empty or offline-fallback list.
  * **File operations offline:** opening a cached file (`openPath`) loads the clean copy from cache without failing; saves queue
    optimistically (`SaveResult.QueuedOffline`) and mark documents dirty; Quick Open (`refreshQuickOpenIndex`) walks the kept tree
    offline; and Find in Files (`searchOfflineCopies`) streams regex/case/word search results over cached text without a guest.
  * **Settings:** Files & Explorer displays a *Kept offline* section listing each kept folder, file count, size, skipped count,
    and formatted sync time. Tapping updates the folder immediately if connected.
  * **Stop keeping offline:** removes the saved tree index and evicts clean cached file copies from device storage (open tabs and
    dirty edits are preserved).
* **Checked on the tablet (SM-X930):**
  * Dev app connected to `Linux guest`: kept `/home/droid/Projects` offline (3 files, 1.0 MB synced).
  * Checked Settings > Files & Explorer: displayed `Projects` with 3 files kept, 1.0 MB, and the sync timestamp.
  * Switched connection to an unreachable offline profile: verified Explorer tree remained visible and pinned, `example.py`
    opened cleanly from local cache with syntax highlighting and breadcrumbs, Quick Open listed the workspace files, and Find in
    Files for "DataFrame" streamed 22 matches across 3 files offline.
  * Switched connection back to `Linux guest`, deleted test profile, tested *Stop keeping offline* (verified `offline-folders/` was
    cleared), closed open editor tab, and returned to clean state.
* **Also checked before the commit, with this machine as the computer over Tailscale** (added in batch 69; this run and
  its fixes were left out of the entry above):
  * Kept a 3-file test folder; with the daemon stopped, the folder opened, a file was edited and saved (queued), Quick Open
    and Find in files worked from the copies, and *Stop keeping offline* worked while offline.
  * The queued save reached the computer when the app reconnected by itself, and the next sync picked up a file changed
    on the computer.
  * **Found and fixed on the way:**
    * A binary file failed the whole sync; it's skipped now (`BinaryFileException` → not kept).
    * The folders leading down to a kept folder weren't listed offline; `OfflineIndex.listDir` lists them now.
    * The first failed attempt after launch scheduled no reconnect, so a computer that came back wasn't noticed;
      reconnects are always scheduled now.
    * The "Linux Terminal stopped forwarding" diagnosis showed for a computer; it's only for the tablet's guest now.
    * Settings' kept count was unclear; it now says how many files were kept and how many skipped.
* **Tests:** 394 app unit tests passing (added `storeCopyKeepsCleanTextFilesAndSkipsBinary` in `DocumentRepositoryTest`),
  143 daemon/protocol cargo tests passing.
* **Left for G29:** (c) notebooks without a kernel, and offline previews (Markdown, SVG, images).

## 67. Offline and device-only features made whole (G29 step c) (11-09; done, checked on the tablet)
User's request (11-09): "Start G29c. Then commit and push"

* **What needs no guest, made whole (G29 step c):**
  * **Markdown & notebook Markdown previews (`MarkdownPreview.kt`, `MarkdownCells.kt`, `WorkbenchController.kt`):**
    * Added `markdownBaseUrl` and `markdownUrlPath` so relative links and images in Markdown previews and notebook Markdown cells resolve cleanly across guest paths (including spaces), device folders (`tree:/<encoded>`), and device files (`device:/...`) without double-decoding SAF percent-encodings (`%3A`, `%2F`).
    * Updated `openMarkdownLink` and `readPreviewImage` to work when disconnected (from kept folders or cached file copies) and inside `tree:/` device folders instead of rejecting links or images when `roots` is empty.
  * **Images & hex view offline (`DocumentRepository.kt`, `WorkbenchController.kt`):**
    * Added `BINARY_CACHE_ENCODING` (`"BASE64"`), `storeBytesCopy`, and `copyBytes` in `DocumentRepository`. Image files (`.png`, `.jpg`, `.jpeg`, `.gif`, `.webp`, `.bmp`, `.ico`) are now cached during *Keep available offline* (`storeCopy`) and when opened in the image viewer (`readImageBytes`), without polluting offline text search (`copyText` returns `null` for binary snapshots).
    * `DocumentRepository.readBytes` prefers dirty local drafts (so unsaved edits to SVGs, `.vscode/settings.json`, or `.code-snippets` take effect immediately) and falls back to `copyBytes` when disconnected.
    * Small binary files (`<= 2 MB`) opened in the hex view while connected are cached and reopen in the hex view offline (`openHex` serves `copyBytes` when `!files.isConnected(path)`).
  * **Snippets & workspace settings (`WorkbenchController.kt`):**
    * `loadWorkspaceSettings` now reads through `repository.readBytes` instead of `vfs.read`, working across `tree:/` device folders and kept offline folders.
    * `openOfflineWorkspace` and offline saves (`SaveResult.QueuedOffline`) reload `.vscode/*.code-snippets` and `.vscode/launch.json`, falling back to cached copies in `offlineFiles()` when the folder itself isn't kept.
    * `Snippets: Insert Snippet` (`showInsertSnippet` and `insertSnippet`) now works inside notebook Code (`.py`) and Markdown (`.md`) cells (both Aardink and text-field cell editors).
  * **Notebooks without a kernel (`WorkbenchController.kt`):**
    * Guarded `syncCellMirror`, `startNotebookLanguageServer`, `onCellInput`, `cellInlineCompletions`, `requestCellSuggestion`, `diagnosticUri`, `documentPathFor`, and `beginCopilotSignIn` with `onDevice` / `guestWorkspace` so device notebooks never send `tree:/` or `device:/` paths to guest LSP or Copilot servers.
    * `chooseKernel` and `runCell` when offline or on a device notebook keep the notebook's saved outputs and state (`Not started`) and report calmly in the status bar (`"Running cells needs the guest; the outputs are kept"` / `"Kernels run in the guest; a notebook on this device keeps its saved outputs"`).
    * `interruptKernel` and `restartKernel` when no kernel is running report `"No kernel is running"` instead of setting `"Restart failed"` and clearing cell execution counts.
  * **Session & offline file isolation (`WorkbenchController.kt`):**
    * Scoped `persistSession` and `offlineFiles(workspace)` with `isPathWithinRoot(it, workspace)` so tabs from another workspace (such as a `tree:/` device folder) never bleed into a guest folder's offline file list.
* **Checked on the tablet (SM-X930):**
  * Opened `main.ipynb` (with saved DataFrame and Plotly outputs and `[2]`, `[3]`, `[4]` execution counts), verified `Restart kernel` with no kernel running kept `Not started` and all execution counts while reporting `"No kernel is running"`.
  * Switched to an offline connection profile: verified Explorer's offline list showed only `Projects` files (`main.ipynb`), tapping the kernel chip and `Run cell` preserved all saved outputs and reported `"Running cells needs the guest; the outputs are kept"`, then deleted the test profile and reconnected cleanly to `Linux guest`.
* **Tests:** 396 app unit tests and 143 daemon/protocol cargo tests passing.

## 68. Group 10 completed: Troubleshoot port-vs-daemon check & Tailscale VPN guidance (G31), auto-revoking earlier pairings on re-pair, Cloudflare Tunnel (`--tunnel`) and router port forwarding (G30) (11-09; done, checked on the tablet)
User's request (11-09): "Go for option A."

* **G31 — Troubleshoot tells "port open, nothing answers through it" apart from "nothing answers at port", and Tailscale VPN guidance:**
  * Added `probeDaemonPort(endpoint, fingerprint, timeoutMs)` and `ConnectionCheck.portOpen` in `Connections.kt` (called from `WorkbenchController.checkConnection()`):
    * Connects a TCP socket to `host:port` (for `wss://`, performs the TLS handshake with the pinned certificate or system Root CAs) and sends `GET /health HTTP/1.1`.
    * Distinguishes `(false, false)` (TCP port refused/unreachable), `(true, false)` (TCP port accepted the socket — such as Linux Terminal's `virtmgr` listener on `127.0.0.1:19870` when forwarding is wedged after turning on a VPN, or a tunnel whose upstream daemon is stopped — but nothing answered `/health`), and `(true, true)` (daemon answered `/health`).
  * Updated `Troubleshooting` in `ConnectionsUi.kt` and `ConnectionState.ForwardingStuck` in `Connections.kt` to report when the port is open without an answer and explain both remedies: force-stopping Linux Terminal in App info and excluding Linux Terminal (`com.android.virtualization.terminal`) in Tailscale's App Split Tunneling.
  * Updated `WorkbenchController.onConnectFailed` so `EOFException` and `"Guest handshake timed out"` on the tablet guest endpoint count as `unreachable` / `ForwardingStuck` and keep auto-reconnecting.
* **G30 remaining — Auto-replace on re-pair, Cloudflare Tunnel (`--tunnel`, public TLS), and router port forwarding:**
  * **Auto-replace earlier pairing from the same named device (`crates/avf-daemon/src/devices.rs`, `lib.rs`):** `devices::issue_replacing` removes any earlier device entries with the same non-empty normalized device name before issuing the new device ID and token, and `pair_client` logs `"paired device <id> (<name>), replacing <old_id>"` in `connections.log`.
  * **Public TLS / Cloudflare Tunnel (`crates/avf-daemon/src/tls.rs`, `lib.rs`, `PinnedTls.kt`, `ConnectionProfileStore.kt`, `ConnectionsUi.kt`):**
    * Added `quirecode-daemon pair --tunnel <hostname>` (printing `avf://<hostname>:443?fp=public&code=XXXX-XXXX`).
    * Updated `parseConnectionString` in `PinnedTls.kt` to accept `fp=public` (`fingerprint = null`, default port `443`), while still rejecting missing or malformed `fp=` values. When `fingerprint == null`, `GuestVfsClient` uses standard Android Root CA and hostname verification.
    * Added `clearFingerprint` to `ConnectionProfileStore.save` and updated `ConnectionEditorDialog` (`ConnectionsUi.kt`) so a `wss://` connection shows whether it is pinned to a certificate fingerprint (with a *Use public TLS* action to clear the pin) or verified by Android's trusted CAs.
  * **Documentation (`docs/HOSTING-THE-DAEMON.md`):** documented the Tailscale VPN + Linux Terminal port-forwarding interaction and App Split Tunneling exclusion, Cloudflare Tunnel (`--tunnel`), router port forwarding with dynamic DNS, and automatic replacement of earlier pairings when re-pairing the same device.
* **Checked on the tablet (SM-X930):**
  * Verified all three `probeDaemonPort` states live in **Connections → Troubleshoot**: port refused (`127.0.0.1:19879` closed → `"Nothing answers at 127.0.0.1:19879..."`), port open without HTTP reply (`127.0.0.1:19879` with silent TCP listener → `"Port 127.0.0.1:19879 is open, but nothing answers through it... exclude Linux Terminal in Tailscale's app split tunneling."`), and daemon answering (`127.0.0.1:19870` → `"The daemon answers at 127.0.0.1:19870"`). Removed the temporary profile and left `QuireCode Dev` connected to `Linux guest` on `/home/droid/Projects`.
* **Tests:** 398 app unit tests and 144 daemon/protocol cargo tests passing.

## 69. Fixes from reviewing batches 66–68: tunnel traffic counted as remote, re-pairing by proof of ownership, and deleting the connection in use (11-10; done, checked on the tablet with this machine as the computer)
User's request (11-10): "Go for your suggestion" (the review's fixes: Cloudflare Tunnel's loopback trust, re-pairing by
name, the untested Tailscale advice, the image and hex caching, and batch 66's test notes).

* **Connections through a tunnel or reverse proxy count as remote (`crates/avf-daemon/src/lib.rs`):**
  * **The problem:** `cloudflared` connects to the daemon from 127.0.0.1, so since batch 68's `--tunnel`, clients from the
    internet passed as the machine itself:
    * the shared install token was accepted from them;
    * failed attempts weren't limited (loopback is exempt);
    * the log showed 127.0.0.1.
  * **The fix:** `effective_peer` treats a loopback connection that carries proxy headers (`CF-Connecting-IP`, `CF-Ray`,
    `True-Client-IP`, `X-Real-IP`, `X-Forwarded-For`, `Forwarded`) as the client the proxy names. It reads the addresses
    the nearest proxy sets, and the last `X-Forwarded-For` entry rather than the client-supplied first ones. When no
    address is given, the client counts as an unknown remote one (logged as "proxied").
  * **Why headers are safe to trust here:** they only ever lower trust, so faking them gains nothing.
  * **What it doesn't cover:** raw TCP forwards (`ssh -L`, `cloudflared access tcp`) add no headers, so they still look
    local. The guide says so.
  * **Tests:** a unit test of `effective_peer`, and an end-to-end test. Through a loopback connection with
    `CF-Connecting-IP` the shared token is refused, a device token works, and the log shows the client's address.
    Without the header, the shared token still works from the machine.
* **Pairing again replaces the earlier pairing only with proof of ownership (protocol, daemon, app):**
  * **The problem:** batch 68 replaced pairings by device *name*. Names repeat ("QuireCode on Tab S11 Ultra" for two
    tablets of one model) and any client chooses its own, so pairing one device unpaired another.
  * **The protocol:** `Pair` gains an optional `previous_token`. Older apps and daemons ignore it.
  * **The daemon:** `devices::issue_replacing` removes only the device whose token digest matches that token.
  * **The app:** it sends the saved token of the connection it re-pairs: the tablet's guest, or the profile with the same
    endpoint.
  * **Tests:** a daemon test where twins, wrong tokens and the owner each pair, and protocol and app codec tests (the
    old wire bytes still decode).
* **Deleting the connection in use closes it (`WorkbenchController.deleteProfile`, `GuestVfsClient.disconnect`), found while
  checking this batch:**
  * **The problem:** it stayed connected to the deleted daemon under the next connection's name. The dialog said
    "Connected to Linux guest" while the guest was off, and showed the deleted daemon's devices and folder.
  * **The fix:** that connection now closes, Explorer forgets that machine's folders, and the next saved connection is
    tried as a switch would. With none left, the app disconnects.
* **The Tailscale split-tunnelling advice is no longer stated as a fix:**
  * Batch 68 told users to exclude Linux Terminal from Tailscale in three places: the banner, Troubleshoot and the guide.
    It was never tried; in batch 63's live test one Terminal restart was enough.
  * The app now says to force stop and reopen Linux Terminal. The guide describes what was seen, and offers the exclusion
    as an untested idea.
* **Images and the hex view don't download and store the same file again (`DocumentRepository.refreshBytesCopy` /
  `currentCopyBytes`):**
  * **Before:** batch 67 re-encrypted a copy on every image view, and the hex view read the whole file a second time just
    to keep it.
  * **Images:** a copy as of the guest's modification time is now shown without downloading.
  * **Both:** a copy is read and stored only when there's none or the file changed. Copies now record the guest's
    modification time (they had none before).
  * **Test:** `aViewedBinaryIsDownloadedAndStoredAgainOnlyWhenItChanged`.
* **Docs (`docs/HOSTING-THE-DAEMON.md`):**
  * how the daemon treats tunnel traffic, and the raw TCP caveat;
  * that Cloudflare decrypts the traffic it carries;
  * that the app can't pass Cloudflare Access yet, so an Access policy blocks it;
  * re-pairing by token;
  * the pairing code's lifetime corrected to 10 minutes in the port-forwarding section.

  Batch 66's entry gains the live Tailscale test and its fixes, which it had left out.
* **Checked on the tablet (dev app, this machine's daemon over `adb reverse`, TLS):**
  * **Re-pairing:** paired (device `1d25ee`), then paired again with a new code. The daemon listed one device (`83875b`)
    and logged "replacing its earlier pairing 1d25ee".
  * **No proof, no replacement:** after the connection was deleted, pairing once more kept the old entry, since there
    was no token to prove it. The app then listed two same-named devices, the current one marked "This device".
  * **Deleting the connection in use:** the app went offline on "Linux guest" (its VM was off), with Explorer cleared. It
    did this on two runs.
  * **The banner:** shows the softened text.
* **Not checked on the tablet:**
  * A real Cloudflare Tunnel: it means running `cloudflared`, a downloaded binary. The end-to-end test covers the
    daemon's side.
  * The image and hex copy reuse: covered by the unit test.
* **Cleanup:**
  * Test connections deleted.
  * The four leftover "ws" Recent entries from batches 63–66 are gone: the app forgot them once connected to a daemon
    whose roots covered them and they no longer existed.
  * Test daemon stopped, `adb reverse` removed, test files deleted.
  * The dev app is on "Linux guest" with only Projects in Recent.
* **Tests:** 400 app unit tests and 146 daemon/protocol tests passing. Clippy reports only the five older lints.

## 70. Connection kinds and connection-scoped Recent/workspaces (11-15; done, checked on the tablet)
User selected G33 + G34 from group 11.

* **G33 — Connection kinds and auto-connect:**
  * Classified saved endpoints as the tablet guest or a computer, and as Linux Terminal, local network, Tailscale,
    Cloudflare Tunnel, local forward, or generic WebSocket routes. The Connections dialog groups profiles by kind and
    displays route, current status, last-used time, auto-connect, and ordering.
  * Added per-profile auto-connect and persisted ordering. The “On this device” chip state distinguishes device folders
    and deliberately opened offline workspaces from a failed connection.
* **G34 — Recent and workspace state belong to their connection:**
  * Recent entries retain their connection ID; the Welcome/Open Folder UI shows each entry's origin. Switching profiles
    from Recent asks before interrupting unsaved edits or active guest work. A kept-offline copy can be opened while
    another guest is connected, after confirming the disconnect.
  * Scoped guest document copies, offline indexes, kept-offline lists, and workspace sessions by connection ID plus
    path. Legacy unscoped entries are assigned once to a stable last-used connection. Device-folder sessions remain
    device-scoped.
  * Prevented stale document and image reads from saving data into another connection's cache; saving a guest draft
    through a different connection now fails explicitly instead of risking a write to the wrong machine.
* **Found and fixed during review:** malformed dotted hostnames could be mistaken for IPv4 addresses and crash route
  classification. IPv4 parsing now rejects non-numeric octets, covered by a route test.
* **Checked on the tablet (SM-X930):**
  * Paired wireless ADB at the pairing port supplied for this run, then connected to `192.0.2.66:39495`.
  * Installed and launched the updated `QuireCode Dev` build. The guest VM was initially stopped; opened Linux Terminal
    and waited until `crosvm_debian` was running. QuireCode reconnected to its already-saved Linux guest profile; a
    separate daemon pairing was not needed.
  * Before the guest started, Welcome showed the offline Recent folder `Projects` with origin `Linux guest`.
  * In Connections while connected, the status card said “Connected to Linux guest”; the profile row showed “Linux
    Terminal · Auto-connect #1 · Connected · Last used …”.
  * No workspace file was intentionally opened, edited, run or saved; the app restored its pre-existing workspace.
* **Left:** a second computer profile was not configured, so computer grouping/order and cross-connection same-path
  isolation were verified by unit tests rather than a second live host. The ADB connection and Linux guest were left
  running for continued tablet checks; no test files or app pairings were created.
* **Tests:** 411 app unit tests and 146 daemon/protocol tests pass; debug assemble passes. Clippy passes with the same
  five pre-existing lints.

## 71. Workspace-first recoverable connections and route-aware Troubleshoot (11-17; done, checked on the tablet)
User selected Candidate 1 (`G39` + `G38`) with Option A for all three `G39` decisions (one 2 s quick retry on an active drop then recoverable offline state with explicit **Reconnect**; no prompt when reconnecting to the current workspace's own connection; prompt on same-connection folder switches when unsaved edits or guest work are active, plus **Work offline** in Connections).

* **G39 — Workspace-first startup and recoverable offline state:**
  * Added `planStartupConnection` / `StartupConnectionPlan` (`Connections.kt`, tested in `ConnectionsTest.kt`) so launch keeps the last recent workspace and its owning connection as the primary context. A device folder opens immediately on this device without auto-connecting; a guest folder restores offline right away and tries only its owning connection (never falling back to another daemon); `autoConnectFallbacks` only applies when no workspace is open.
  * Separated recoverable offline state (`Offline` chip and banner, persisted `guest-stopped-at`) from deliberate local work (`On this device`, persisted `offline-workspace-by-choice`).
  * Changed `WorkbenchController` disconnect/retry handling (`bindListeners`, `scheduleReconnect`, `onConnectFailed`, `openLinuxTerminal`, `onAppVisibilityChanged`): active drops run one 2 s retry for brief hiccups, then stop background retries and show explicit **Reconnect** in `ConnectionBanner` and `StatusCard`. Opening Linux Terminal tracks `waitingForLinuxTerminal` for bounded boot retries and a single foreground check on return.
  * Added `requestWorkOffline` / `confirmWorkOffline` (`ConfirmWorkOffline` dialog) in `StatusCard` and `requestOpenWorkspace` / `confirmWorkspaceSwitch` (`ConfirmWorkspaceSwitch` dialog) across `WorkspaceDialogs.kt` (`OpenFolderDialog`), `openRecentWorkspace`, `openRecentWorkspaceNow`, and `openDeviceFolder`.
  * Disconnection now detaches debug adapters (`endDebugSession` when active) and clears running notebook kernel/cell execution state (`kernelState = "Disconnected"`).
* **G38 — Route-aware Troubleshoot and accurate forwarding check:**
  * Added `troubleshootDiagnosis` and network/route fields on `ConnectionCheck` (`Connections.kt`, tested in `ConnectionsTest.kt`), `ACCESS_NETWORK_STATE` and `com.tailscale.ipn` visibility (`AndroidManifest.xml`), and `probeNetworkFacts` / `tailscaleAvailable` / `openTailscale` (`WorkbenchController.kt`). Troubleshoot in `ConnectionsUi.kt` diagnoses Tailscale VPN off (with **Open Tailscale**), Wi-Fi off / cellular-only, Cloudflare Tunnel edge-vs-daemon failures, and local ADB/SSH forwards.
  * Fixed `guestForwardingSuspected` in `onConnectFailed` and `checkConnection` so the "Linux Terminal stopped forwarding" state is raised only on handshake drops or when `probeDaemonPort` confirms TCP port `19870` is open without answering `/health`, not when the VM is simply stopped.
* **Found and fixed on the way:**
  * Saving a remote `ws://` address in `ConnectionEditorDialog` crashed the app when `GuestVfsClient` rejected non-loopback `ws://` URLs; added inline `connectionUrlProblem(url)` validation (tested in `ConnectionsTest.kt`, disabling **Save and connect** with `"Remote connections require wss:// (ws:// is only allowed on localhost)"`) and wrapped `vfs.connect(...)` in `WorkbenchController.connectGuest()` with `runCatching` so validation failures route through `onConnectFailed`.
  * Reconnecting via `openRecentWorkspaceNow` after opening a guest folder offline set `pendingRecentWorkspace` to the already-open path, causing `openWorkspace`'s early return to skip `onWorkspaceConnected`; `connectGuest` now falls through to `onWorkspaceConnected` when the path and connection already match.
  * When a cell execution failed because the guest disconnected, `runCell`'s completion callback overwrote `kernelState` to `"Idle"` instead of keeping `"Disconnected"`.
  * Resolved a Kotlin initialization-order error and a JVM `setGuestStoppedAt` setter clash in `WorkbenchController`.
* **Checked on the tablet:** uninstalled the previous `io.github.kinteshi.quirecode.dev` build (with maintainer approval) and installed the batch 71 debug APK on `SM-X930` (`192.0.2.66:39495`):
  * With `crosvm_debian` stopped (`Linux guest` `ws://127.0.0.1:19870/ws`), first and second connection attempts stayed on `"Can't reach the Linux guest"` with the `Offline` chip and **Open Linux Terminal** / **Reconnect** (no false `"The guest doesn't answer"` forwarding warning); Troubleshoot showed `"Linux Terminal is turned on"` and `"Nothing answers at 127.0.0.1:19870..."`.
  * In `ConnectionEditorDialog`, entering `ws://100.64.0.1:19870/ws` showed inline error `"Remote connections require wss:// (ws:// is only allowed on localhost)"` and disabled **Save and connect**.
  * Saved `wss://100.64.0.1:19870/ws` (`TS`, `Auto-connect #1`) with Tailscale VPN off on the tablet; Troubleshoot displayed `"Tailscale isn't connected on this tablet: turn on Tailscale to reach 100.64.0.1:19870."` and **Open Tailscale**.
  * Started a temporary `avf-daemon` on the host (`127.0.0.1:19875`, `AVF_TLS=1`, `adb reverse tcp:19875 tcp:19875`), paired via **A computer on your network**, opened `/tmp/b71-host/Projects/hello.py`, and ran `Files: Keep Workspace Available Offline`.
  * Tapped **Work offline** in `Connections`: chip changed to `On this device`, no error banner appeared, `hello.py` stayed open, status bar showed `"Working offline on this device"`, and `StatusCard` offered **Reconnect**. Tapping **Reconnect** reconnected directly without a confirmation prompt.
  * Stopped the temporary daemon: after one 2 s retry, background retries stopped and the app settled in `Offline` with `"127.0.0.1 stopped at 12:48. You're working offline meanwhile."` and **Reconnect**, keeping `hello.py` open in Explorer and the editor.
  * Cold-restarted `QuireCode Dev` (`am force-stop` + `am start`) while offline: `/tmp/b71-host/Projects` and `hello.py` restored immediately offline with the `Offline` chip and reconnect banner without falling back to `TS`.
  * Cleaned up the temporary daemon, test workspace, port forwards, and tablet app state afterwards (`pm clear`).
* **Tests:** 414 app unit tests (413 passed, 1 opt-in live-host test `RemoteHostIntegrationTest.pairsPinsAndConnectsToATlsHost` skipped) and 146 daemon/protocol tests pass; debug assemble and `third-party-notices.py` pass; clippy passes with the same five pre-existing lints.

## 72. Aardink 0.10.0 release review and animations backlog (11-17; done, checked on the tablet)
User's request: run an `A12` release review for the new Aardink release (`v0.10.0`), point out what can be updated to use native Aardink, and add a backlog entry for subtle, smooth animations on small UI transitions.

* **`A12` — Aardink `0.10.0` release review and pin bump:**
  * Updated `aardinkVersion` from `"0.9.0"` to `"0.10.0"` in `apps/native-android-ide/app/build.gradle.kts`, updated `DiagnosticsTest.kt`, regenerated `apps/native-android-ide/app/src/main/assets/licenses/notices.json` via `scripts/third-party-notices.py` (`com.aardarch:aardink` and `com.aardarch:aardink-android` now `0.10.0`), and updated `AARDINK-SWITCH-PLAN.md` and `AARDINK-UPSTREAM-REQUESTS.md`.
  * Built cleanly with zero source breakages (`EditorCommand.SearchWorkspace` and defaulted parameters on `EditorOptions`, `EditorTheme`, `InlayHint`, `InlineCompletion`, `CodeEditorLayout` were all additive for our call sites).
  * Added `aardinkGeometryReflectionTargetsRemainPresent` to `AardinkEditorSurfaceTest.kt` to guard `AardinkGeometry` (`A19`) reflection targets (`CodeEditorState.uiCommandHandler`, `EditorController.getView/getCoordinates/hoverAt$delegate`, `EditorView.caretRect/offsetAt`).
  * Audited `v0.10.0` upstream sources (`MIGRATION_0.10.md`, `AARDINK_ROADMAP.md`, `EditorOptions.kt`, `LanguageService.kt`, `LanguageConfiguration.kt`, `PlatformInfo.android.kt`):
    * **Newly adoptable native Aardink `0.10.0` APIs:** `CodeEditorState.refreshLanguageFeatures()` (can replace our manual language-feature revision triggers in `AardinkEditorPane.kt`), `EditorOptions` (`smoothScrolling`, `CursorBlinking.Smooth`, `indentGuides`, `bracketPairGuides`, `LineNumberStyle` `Absolute`/`Relative`/`Interval`, `CursorStyle`, `rulers`, `scrollBeyondLastLine`, `cursorSurroundingLines`, `wrappingIndent`, `wordWrapColumn`, `dragAndDrop`, plus `formatOnType`), `LanguageService.formatOnType` / `formatOnTypeCharacters`, `InlineCompletion.isSnippet` (ghost-text snippet tab stops in `copilotCompletions`), `InlayHint.tooltip` + `onOpenLink` on hover/signature popups, `EditorTheme.chromeColors` / `tokenBackgrounds` / `HighContrastDark` / `HighContrastLight`, and `CodeEditorLayout(onSearchWorkspace = ...)` for `Ctrl+Shift+F`. Also `BuiltInLanguages` added 12 languages (YAML, Properties, INI, Shell, Python, SQL, Java, Groovy, Dockerfile, Diff, SCSS, LESS) though keeping tm4e + Grammar Packs avoids regression with custom/imported TextMate themes and grammar rules (`A14`).
    * **Unchanged upstream asks (still shimmed in QuireCode):** `A9` (public offset/line bounds for reflection-free overlay cards), `A10` (gutter breakpoint icons & taps), `A11` (Samsung keyboard Enter/selection/composing), `A13` (`PlatformInfo.hasSoftKeyboard = true` on Android so `KeyboardSuggestions` stays needed with hardware keyboards), `A14` (`LanguageConfiguration`'s `Quantifier` regex `"""\{\d+(,\d*)?}"""` still lacks an escaped closing brace for Android ICU, keeping `LanguageRules`), and `A15`/`A18` (type-over auto-inserted closers & `useTabStops`).
* **Backlog — Added `G40` (Subtle, purposeful UI animations):**
  * Added `G40` (`S–M`) under **Group 7 (Window and layout)** in the General backlog for short, restrained Material 3 transitions (~120–180 ms, respecting system animator scale) on sidebar/panel/Chat toggles, banners, Explorer/Troubleshoot/Settings expand/collapse, overlay cards, status chip/tab transitions, and Aardink `0.10`'s `smoothScrolling` / `CursorBlinking.Smooth`.
* **Checked on the tablet (`SM-X930`, `192.0.2.66:39495`):**
  * Installed the updated `QuireCode Dev` (`Aardink 0.10.0`) APK over the previous build, launched it, opened **New untitled file** (`Untitled-1`), and typed `x=1`; confirmed clean rendering and input (`Ln 1, Col 4`) and verified in `adb logcat` that `AardinkGeometry` and `AardinkSyntax` logged no reflection or fallback warnings. Reset dev app data (`pm clear`) and restored `POST_NOTIFICATIONS`.
* **Tests:** 415 app unit tests (414 passed, 1 opt-in live-host test `RemoteHostIntegrationTest.pairsPinsAndConnectsToATlsHost` skipped) and 146 daemon/protocol tests pass; debug assemble, `clippy` (5 pre-existing warnings), and `third-party-notices.py` pass.

## 73. Subtle UI animations (G40) and native Aardink 0.10.0 adoption (11-17; done, checked on the tablet)
* **`G40` — Subtle, purposeful UI animations (~120–180 ms):**
  * Added `avf.workbench.animations` (`WorkbenchSettings.animations`, default `true`) and Appearance → Theme **Smooth transitions** toggle (`SettingsScreen.kt`).
  * Added shared `VerticalReveal` and `ExpandChevron` helpers in `CommonUi.kt` and wired short Material 3 transitions (snapping to `0 ms` when **Smooth transitions** is off) across `NativeWorkbench.kt` (`Crossfade` on Settings and `CompactContent`, `animateContentSize` banner stack, `AnimatedVisibility` + `Crossfade` sidebar, `VerticalReveal` bottom panel, `AnimatedVisibility` + `animateDpAsState` Chat pane, `animateColorAsState` `StatusBar` dot), `ConnectionsUi.kt` (`ConnectionChip` container/content colors and width, `VerticalReveal` + `ExpandChevron` for Troubleshooting and recent connections log), `ExplorerPane.kt` (`VerticalReveal` on `OPEN EDITORS` list and `SelectionBar`), and `EditorPane.kt` (`EditorTab` active color animation, `FindWidget` `AnimatedVisibility`).
* **Native Aardink `0.10.0` feature adoption:**
  * Settings (`WorkbenchSettings.kt`, `SettingsScreen.kt`): added **Line numbers** `ChoiceRow` (`On` / `Relative` / `Interval` / `Off`), **Cursor style** (`Line` / `Block` / `Underline`), **Cursor blinking** (`Smooth` / `Blink` / `Solid`), **Smooth scrolling**, **Scroll beyond last line**, **Indentation guides**, **Bracket pair guides**, `editor.wrappingIndent`, and **Saving -> Format on type** (`editor.formatOnType`), plus **High contrast** in **Syntax colours** (`SyntaxColors.HighContrast`).
  * Editor & notebook integration (`AardinkEditorPane.kt`, `NotebookCellAardink.kt`): wired Aardink `0.10.0` `EditorOptions`, shared `editorCursorStyle`/`editorCursorBlinking` helpers, `CodeEditorLayout(onSearchWorkspace = ...)`, `state.refreshLanguageFeatures()`, and `isSnippet = it.source.isSnippet`.
  * Themes & chrome (`SyntaxPalette.kt`, `ImportedThemes.kt`, `AardinkSyntax.kt`): added `SyntaxColors.HighContrast` mapping to `HighContrastDark`/`HighContrastLight`, loaded VS Code workbench colors via `loadSavedWorkbenchColors` (`loadSavedColorMap`), and mapped `ChromeColors` (with Material 3 fallbacks).
  * Language features (`InlayHints.kt`, `CopilotClient.kt`, `LanguageClient.kt`, `AardinkLanguageService.kt`): parsed string/`MarkupContent` tooltips in `parseInlayHints` and passed `it.tooltip` in `aardinkInlayHints`; parsed `CopilotSuggestion.isSnippet`; added LSP `onTypeFormatting` (`documentOnTypeFormattingProvider`), `formatOnTypeCharacters`/`formatOnType`, and handled `workspace/codeLens/refresh` + `workspace/semanticTokens/refresh`.
* **Checked on the tablet (`SM-X930`, `192.0.2.66:39495`):**
  * Installed the Batch 73 `QuireCode Dev` debug APK, opened `Untitled-1.py` with nested Python and verified indentation guides, bracket pair guides, and syntax highlighting; toggled **High contrast** syntax colors, **Relative** line numbers, and **Block** cursor in Settings and confirmed all three live in the editor alongside **Smooth transitions**, **Cursor blinking**, **Smooth scrolling**, **Scroll beyond last line**, and **Format on type**.
  * Toggled Search, Terminal, Chat, and Problems panes with zero logcat exceptions; cleaned up temporary screenshots and reset dev app state (`pm clear`) with `POST_NOTIFICATIONS` restored.
* **Tests:** 416 app unit tests (415 passed, 1 opt-in live-host test `RemoteHostIntegrationTest.pairsPinsAndConnectsToATlsHost` skipped — adding tests in `InlayHintsTest.kt`, `AardinkLanguageServiceTest.kt`, and `WorkbenchSettingsTest.kt`) and 146 daemon/protocol tests pass; debug assemble, `clippy` (5 pre-existing warnings), and `third-party-notices.py` pass.

## 74. Guided "Add a connection" wizard (G35) and QR/clipboard pairing (G36) (11-17; done, checked on the tablet)
User's request: proceed with candidate #1 (`G35` + `G36`).

* **`G35` — Guided "Add a connection" wizard:**
  * Added `WorkbenchDialog.ConnectionWizard` (`WorkbenchModels.kt`, `WorkbenchDialogs.kt`), pure-Kotlin guide helpers in `ConnectionGuide.kt`, and the Material 3 `ConnectionWizardDialog` in `ConnectionWizardUi.kt`, linked from **Connections → Add a connection → Guided setup** (`ConnectionsUi.kt`) and `ComputerPairingDialog`.
  * Walks the user through where code runs (`This tablet's Linux guest` vs `A computer`) and where they will connect from (`At home on the same Wi-Fi` vs `From anywhere`), recommending **Same network (`--remote`)** at home or **Tailscale (Recommended)** / **Cloudflare Tunnel (`--tunnel`, with traffic-decryption trade-off note)** / **Router port forwarding (last resort, with internet-exposure warning)** away from home.
  * Live-checks `tailscaleAvailable()` and `TRANSPORT_VPN` (`readTailscaleGuideState`, refreshed on resume), linking to Google Play (`openTailscaleInstall`) or `openTailscale` when needed, and provides **Linux** / **Windows (WSL2)** setup and re-pair commands with **Copy** and **Share to computer** (`Intent.ACTION_SEND`) actions.
* **`G36` — Terminal QR code, in-app QR scanner, and clipboard offer:**
  * Added `qrcode` (`0.14.1`, `default-features = false`) to `crates/avf-daemon/Cargo.toml` and `print_remote_pairing` / `render_qr_terminal` in `crates/avf-daemon/src/lib.rs` so `quirecode-daemon pair --remote` and `--tunnel` print a UTF-8 half-block QR code beside the `avf://` string.
  * Added CameraX (`1.5.3`) and ZXing core (`3.5.4`, Apache-2.0) to `apps/native-android-ide/app/build.gradle.kts`, optional `CAMERA` permission + `<uses-feature android:required="false">` in `AndroidManifest.xml`, and `QrScannerDialog.kt` (`decodeQrConnectionString`, supporting both light and inverted terminal QR codes and requesting `CAMERA` permission only when tapped).
  * Added `PairingInputSection` (`ConnectionWizardUi.kt`, shared with `ComputerPairingDialog` in `ConnectionsUi.kt`) to detect valid `avf://` strings on the clipboard on open/resume and offer **Pair from clipboard** / **Fill** / **Dismiss** plus **Scan QR code** and **Paste link**.
* **Checked on the tablet (`SM-X930`, `192.0.2.66:39495`):**
  * Rebuilt ARM64 `quirecode-daemon` (`cargo zigbuild`), updated notices (`notices.json`, 372 components), installed Batch 74 `QuireCode Dev`, and confirmed `CAMERA` permission was not requested or granted until tapping **Scan QR code**.
  * Opened **Connections → Guided setup**, inspected Linux and Windows (WSL2) commands, live Tailscale status (`Tailscale is installed, VPN is off` with **Open Tailscale**), and trade-off/warning notes; tapped **Scan QR code** to verify runtime `CAMERA` permission prompt and compact `AlertDialog` CameraX preview.
  * Started a temporary TLS `avf-daemon` on the host (`127.0.0.1:19875` via `adb reverse`), verified `pair --remote` printed the QR code and `avf://` string, and paired/connected live from the tablet (`Connected` on `127.0.0.1`, `/tmp/b74-host/Projects` opened in Explorer). Cleaned up daemon, forwards, temp files, and reset tablet dev state (`pm clear` + `POST_NOTIFICATIONS`).
* **Tests:** 420 app unit tests (419 passed, 1 skipped `RemoteHostIntegrationTest.pairsPinsAndConnectsToATlsHost`; added `ConnectionGuideTest.kt`) and 147 daemon/protocol tests pass; debug assemble, `cargo zigbuild`, `clippy` (5 pre-existing warnings), and `third-party-notices.py` pass.

## 75. Multi-route computer profiles and Cloudflare Access tokens (`G37` + `G32`)

Completed on 2026-11-17. Implemented multi-route computer profiles (`G37`) and Cloudflare Access service token headers (`G32`), finishing backlog group 11 (`Connections, guided`).

* **`G37` — One computer, several routes:**
  * Updated `crates/avf-daemon/src/tls.rs` (`format_host_port`, `multi_connection_string`) and `crates/avf-daemon/src/lib.rs` (`print_pairing_code`, `detect_reachable_hosts`, `is_tailscale_ipv4`) so `quirecode-daemon pair` accepts repeatable `--remote HOST[:PORT]`, combinable `--tunnel HOST[:PORT]`, and `--all [--port PORT]` to print every reachable LAN + Tailscale route as `avf://...&alt=...&tunnel=...` alongside a terminal QR code; updated `scripts/install-native-daemon.sh` to include Tailscale beside LAN `--remote` when present.
  * Extended `PinnedTls.kt` (`ConnectionRouteSpec`, `alternateRoutes`, `allRoutes()`, `&alt=` / `&tunnel=` parsing) and `ConnectionProfileStore.kt` (`RoutePreference`: `Auto`, `Wifi`, `Tailscale`, `Tunnel`, `ProfileRoute`, `extraRoutes`, `preferredRoute`, `setPreferredRoute`).
  * Added route ordering (`orderProfileRoutes`, `availableRoutePreferences`), automatic failover across saved routes during pairing (`pairWithConnectionString`) and connection (`connectGuestWithRoutes` / `onConnectFailed` in `WorkbenchController.kt`), active route label (`activeRoute`) on the top-bar `connectionSummary` chip (`Connections.kt`), **Fallback routes** and **Preferred route** filter chips in `ConnectionEditorDialog` (`ConnectionsUi.kt`), and per-profile `ChoiceRow("Preferred route (...)")` in **Settings → Guest** (`SettingsScreen.kt`).
* **`G32` — Cloudflare Access service tokens:**
  * Added encrypted AES-GCM storage for `AccessCredentials` (`CF-Access-Client-Id` and `CF-Access-Client-Secret`) in `ConnectionProfileStore.kt` and `GuestVfsClient.accessHeaders` / `extraHeaders` on HTTP pairing, WebSocket connections (`GuestVfsClient.kt`), and `probeDaemonPort` (`Connections.kt`).
  * Added optional `CF-Access-Client-Id` / `CF-Access-Client-Secret` inputs (and `Clear`) to `ConnectionEditorDialog` and expandable Access service token inputs to `PairingInputSection` / `ComputerPairingDialog` (`ConnectionWizardUi.kt`, `ConnectionsUi.kt`), plus **Second lock: Cloudflare Access service token** instructions in `docs/HOSTING-THE-DAEMON.md`.
* **Checked on the tablet (`SM-X930`, `192.0.2.66:39495`):**
  * Installed Batch 75 `QuireCode Dev`, started a temporary TLS `quirecode-daemon` on `127.0.0.1:19875` via `adb reverse`, and paired using a two-route `avf://` string (`192.0.2.1:19879` + `alt=127.0.0.1:19875`): observed automatic failover from the unreachable primary route to `127.0.0.1:19875`, `/tmp/b75-host/Projects` opening in Explorer, the top-bar chip showing `192.0.2.1 · Local`, `Connections` showing `Wi-Fi, Local · Connected (Local)`, `Edit 192.0.2.1` displaying fallback routes, preferred route chips, and Cloudflare Access fields, and **Settings → Guest** showing `Preferred route (192.0.2.1)` with zero errors in `logcat`. Cleaned up daemon, forwards, temp files, and reset tablet dev state (`pm clear` + `POST_NOTIFICATIONS`).
* **Tests:** Added/updated unit tests in `PinnedTlsTest.kt`, `ConnectionProfileStoreTest.kt`, `GuestVfsClientTest.kt`, `ConnectionsTest.kt`, and `crates/avf-daemon/src/tls.rs`; verified app unit tests, debug assemble, daemon/protocol tests, ARM64 `zigbuild`, `clippy`, and `third-party-notices.py`.

## 76. Zero-download syntax highlighting with Aardink `BuiltInLanguages` (`G41`)

Completed on 2026-11-17. Added `com.aardarch:aardink-languages:0.10.0`, prioritized Aardink's 20 built-in languages ahead of TextMate (`tm4e`) + Open VSX grammar downloads, and wired full Classic / Material You / High contrast / imported VS Code JSON theme support onto Aardink `TokenType` entries.

* **`BuiltInLanguages` priority with `tm4e` fallback:**
  * Added `implementation("com.aardarch:aardink-languages:0.10.0")` in `apps/native-android-ide/app/build.gradle.kts` and regenerated `notices.json` (374 components).
  * Updated `AardinkSyntax.kt` (`builtInRegistry` excluding `PlainText` so `.txt` remains plain, `builtInLanguageFor`, `builtInLanguageForId`, `hasBuiltInLanguage`, `builtInCovers`) so `tokenizerFor` and `codeFenceTokenizer` resolve Aardink's 20 built-in languages first (Kotlin, TypeScript/JavaScript, JSON, TOML, XML, HTML, CSS, Markdown, YAML, Properties, INI, Shell, Python, SQL, Java, Groovy, Dockerfile, Diff, SCSS, LESS) and fall back to `tm4e` / bundled Python / Open VSX grammar packs for everything else (e.g. Rust, Go, C/C++, Dart).
  * Extracted `SemanticTokenizer` and added `BuiltInSemanticTokenizer` in `TextMateTokenizer.kt` (reusing `overlayLineSemanticSpans` and caching `lastRawResult`) so LSP semantic tokens overlay built-in tokenizers while preserving cooperative scanning and `DeclarativeTokenizer`/`RegexTokenizer` `ScanCache` incremental passes. Updated `AardinkEditorSurface.kt` (`SemanticTokenizer?` and deduplicated `setDecorations`), `EditorPane.kt` (keying side-preview editors by `activeDocument.path`), `AardinkEditorPane.kt` (`tokenKindName` mapping `TokenType.Comment`/`StringLiteral` for `LanguageRules.autoClose`), and intentionally kept `AardinkLanguageService` free of `BuiltInLanguages`' `LazyConfiguredService` (`LanguageConfiguration` throws `PatternSyntaxException` on Android ICU — `A14`).
  * Updated `WorkbenchController.hasGrammar` so `languagePackOffer` and `fetchLanguagePackIfWanted` stay quiet for all 20 built-in languages; updated Settings copy (`SettingsScreen.kt`) and labelled built-in entries `"  (built in)"` in the language pack picker (`WorkbenchDialogs.kt`).
* **Custom & native theme mapping (`SyntaxPalette` + `EditorThemeParser`):**
  * Added `aardinkTokenColors()` and `aardinkTokenStyles()` in `SyntaxPalette.kt` mapping all 12 `TokenType` entries and Monaco sub-scopes (`comment.doc`, `string.escape`, `regexp`, `constant`, `constant.language`, `keyword.flow`, `number.hex`, `number.float`, `tag`, `attribute.name`, `attribute.value`).
  * Updated `SyntaxTheme` and `AardinkSyntax.resolveBuiltInTheme` / `editorTheme` to apply `EditorThemeParser.fromJson` for imported VS Code JSON themes, `SyntaxPalette` (`classic` / `materialYou`) colours/styles over `EditorTheme.fromColorScheme`, and preserve `hc.tokenFontStyles` in High contrast mode.
* **Checked on the tablet (`SM-X930`, `192.0.2.66:40433`):**
  * Installed Batch 76 `QuireCode Dev`, paired with a temporary TLS daemon, confirmed highlighting and live typing across built-in/bundled languages (`app.py`, `app.ts`, `sample.yaml`, `Main.kt`, `README.md`) with zero Open VSX banner while `main.rs` prompted the `vscode.rust` Open VSX fallback banner; switched **Syntax colours** to **Material You** and confirmed live re-colouring of `Main.kt`; verified **Settings → Languages** copy and `"  (built in)"` labels in **Get colours for a language…**, with zero errors in `logcat`, then cleaned up daemon, port forwards, temp files, and reset dev app state (`pm clear` + `POST_NOTIFICATIONS`).
* **Tests:** Added unit tests in `AardinkSyntaxTest.kt`, `SyntaxPaletteTest.kt`, and `TextMateTokenizerTest.kt`; verified app unit tests (433 total: 432 passed, 1 skipped), debug assemble, daemon/protocol tests, ARM64 `zigbuild`, `clippy` (5 pre-existing warnings), and `third-party-notices.py --check`.

## 77. Connection management polish and onboarding journey

Completed on 2026-11-17 (requested polish pass). Refined saved-connection management in `ConnectionsDialog` and `ConnectionWizardDialog`, and added an end-to-end onboarding journey for new users.

* **Connection management (`Connections.kt`, `ConnectionsUi.kt`, `ConnectionWizardUi.kt`):**
  * Added `connectionRowCopy` (`Connections.kt`): accurately displays `"Manual"` when auto-connect is disabled (instead of `"Auto-connect #$order"`), surfaces pinned route preferences (`"Prefer …"`), includes `ForwardingStuck` under `"Offline"`, and puts `"Last used …"` on its own secondary line.
  * Updated `ConnectionsDialog` & `ConnectionRow` (`ConnectionsUi.kt`): added an empty **Saved connections** explanation card when no profiles exist, highlighted **Guided setup (recommended)** at the top of **Add a connection**, added **Work offline** / **Reconnect** / **Switch to …** and disabled boundary states on **Move up** / **Move down** in the row menu, and added a confirmation dialog (**Remove `<name>`?**) before deleting a saved connection.
  * Added live `linuxTerminalAvailable()` status (refreshed on resume, with a **Developer options** button when unavailable) on step 1 of `ConnectionWizardDialog` (`ConnectionWizardUi.kt`) when **This tablet's Linux guest** is selected.
* **Onboarding journey (`OnboardingTourUi.kt`, `EditorPane.kt`, `WorkbenchController.kt`, `WorkbenchModels.kt`, `WorkbenchDialogs.kt`, `EditorCommands.kt`, `SettingsScreen.kt`):**
  * Reworked `GetStartedCard` (`EditorPane.kt`) into a three-path **Welcome to QuireCode** card (*This tablet*, *Tablet Linux guest*, *A computer*) with **Guided setup**, **Take 30s tour**, **Developer options** (when needed), and **Try sample file** (`openSamplePlayground()`, opening a highlighted `Welcome.kt` scratch buffer offline).
  * Added the 4-step `OnboardingTourDialog` (`OnboardingTourUi.kt`, `WorkbenchDialog.OnboardingTour`) with live Tablet Guest / Tailscale readiness, workbench orientation, built-in language/theme/tool overview, and one-tap launchpad actions; persisted `onboardingDone` (`ONBOARDING_DONE_KEY`), and wired **Help: Welcome & Quick Tour** (`quirecode.welcomeTour`) plus **Settings → About → Welcome & quick tour**.
* **Checked on the tablet (`SM-X930`, `192.0.2.66:40433`):**
  * Installed Batch 77 `QuireCode Dev` on a fresh cleared state (`pm clear` + `POST_NOTIFICATIONS`), verified the **Welcome to QuireCode** card, stepped through all 4 steps of `OnboardingTourDialog`, launched `Welcome.kt` via **Try a highlighted sample file**, verified **Saved connections** empty state and **Guided setup (recommended)**, verified live `Linux Terminal is ready on this tablet` in the wizard, saved a manual `Guest` profile, toggled Auto-connect off to confirm **`Manual`** + bounded menu items, opened **`Remove Guest?`** confirmation, verified **Settings → About → Welcome & quick tour**, confirmed zero crashes in `logcat`, and reset dev app state (`pm clear` + `POST_NOTIFICATIONS`).
* **Tests:** Added unit tests for `connectionRowCopy` in `ConnectionsTest.kt`; verified app unit tests (434 total: 433 passed, 1 skipped), debug assemble, notices check, and `git diff --check`.

## 78. Intentional host → folder workspace flow

Completed on 2026-11-17 (requested workspace flow pass). Unified host and folder selection so every workspace explicitly belongs to a host (`All recent`, `This device`, `Linux guest`, or a paired computer), whether online or offline.

* **Unified **Open workspace** picker (`WorkbenchModels.kt`, `WorkspaceDialogs.kt`, `WorkbenchController.kt`):**
  * Added `WorkspacePickerSource` (`RecentAll`, `ThisDevice`, `RemoteHost(profileId)`) to `WorkbenchDialog.OpenFolder`, allowing `showOpenFolder(path, source)` to work even while disconnected.
  * Added a scrollable host `FilterChip` bar (`All recent`, `This device`, saved hosts with live status, and `Connections`), inline per-folder `Open` buttons (`Icons.AutoMirrored.Outlined.OpenInNew`), **Pick folder…** inside `This device`, **Connect & browse** for offline saved hosts, and per-host recent workspace rows.
* **Host-first switching & ask-on-connect (`WorkbenchController.kt`, `ConnectionsUi.kt`):**
  * Switching connections manually (`requestConnectionSwitch` with `askFolder = true`) or pairing a new host clears stale remote workspace state (`askFolderOnConnect`) and opens the **Open workspace** picker scoped to the newly connected host once saved, whereas startup and background reconnect restore leave `askFolderOnConnect = false`.
  * Added **Browse folders…** buttons to `StatusCard` (when `Connected`) and `ConnectionRow`'s overflow menu (`openHostWorkspacePicker`), making project switching inside a host take one tap.
* **Unified entry points & deleted-host cleanup (`NativeWorkbench.kt`, `ExplorerPane.kt`, `EditorPane.kt`, `EditorCommands.kt`, `Connections.kt`):**
  * Merged `Open folder…` and `Open device folder…` into `"Open workspace…"` (`Ctrl+K Ctrl+O`) in the overflow menu, updated the top-left header pill (`"Choose workspace…"`), Explorer empty states, Welcome `"Open Workspace"` shortcut, and command label `"File: Open Workspace… (Host or Device Folder)"`.
  * Added `visibleRecentWorkspaces` (`Connections.kt`), filtering active checks by `(connectionId, path)` pair and excluding non-device recents whose host was deleted; updated `deleteProfile(id)` to remove all `recentWorkspaces` entries matching `connectionId == id`.
* **Checked on the tablet (`SM-X930`, `192.0.2.66:40433`):**
  * Ran a temporary TLS `quirecode-daemon` over `adb reverse` (`proj-a`, `proj-b`), verified offline **Open workspace** (`This device` / `All recent` / `Connections`), verified pairing opens `Open workspace` on the new host automatically, switched `proj-a` → `proj-b` via **Browse folders…** with `(127.0.0.1, proj-a)` kept in Recents, and confirmed deleting the host removes both entries from `All recent` with zero crashes in `logcat`.
* **Tests:** Added `visibleRecentWorkspacesDropsDeletedHostsAndComparesHostFolderPair` in `ConnectionsTest.kt`; verified app unit tests (435 total: 434 passed, 1 skipped), Rust tests (147 passed), clippy, debug assemble, ARM64 `zigbuild`, notices check, and `git diff --check`.

## 79. Workbench chrome & path decluttering polish

Completed on 2026-11-17 (requested UI/UX follow-up to Batch 78). Simplified the top bar, home screen, workspace dialog, Explorer header, editor breadcrumbs, and bottom-left Remote status placement.

* **Top bar & bottom-left Remote indicator (`NativeWorkbench.kt`, `ConnectionsUi.kt`):**
  * Replaced the `"QuireCode"` text header with the monochrome launcher icon (`ic_launcher_monochrome` + `DEV` badge in dev builds) beside an explicit tonal **Workspace switcher pill** (`FolderOpen` + workspace name or `"Open workspace…"` + dropdown chevron).
  * Moved `ConnectionChip` from `TopBar` to the bottom-left corner of `StatusBar`, replacing the anonymous `statusDot` circle with a compact VS Code Remote-style status badge (`height = 22.dp`, tonal container states) above Android's bottom gesture inset.
* **Home screen & `This device` picker (`EditorPane.kt`, `WorkspaceDialogs.kt`):**
  * Dropped `Open device folder…`, `Open from device…`, and duplicate `Connections` from `EmptyEditor` in favor of a single primary **Open workspace…** `Button` beside `New untitled file`; moved **Pick file…** (`pickLocalFile`) into `WorkspacePickerSource.ThisDevice` beside **Pick folder…**.
* **Clean workspace & host paths (`Connections.kt`, `WorkspaceDialogs.kt`, `ExplorerPane.kt`, `EditorPane.kt`):**
  * Hid single-root `AssistChip` noise in `WorkspacePickerSource.RemoteHost` (`controller.roots.size > 1`) and added `relativeHostDisplayPath` so the dialog path bar anchors to the configured host root instead of full filesystem paths.
  * Updated `ExplorerTree` (`atRoot`) to show the short workspace name (`controller.displayName(directory)`), and added `workspaceBreadcrumbPath` so editor breadcrumbs start at the opened workspace folder rather than host root segments.
* **Checked on the tablet (`SM-X930`, `192.0.2.66:40433`):**
  * Verified logo + tonal workspace pill + bottom-left `+ Set up` pill and simplified Welcome CTAs, verified `Pick folder…` / `Pick file…` inside `This device`, paired a temporary TLS host (`/tmp/b79-host/Projects/proj-a/src/main.rs`) and confirmed single-root chip suppression + `Projects` path bar, confirmed `proj-a` in Explorer and `proj-a > src > main.rs` breadcrumbs, and verified tapping the bottom-left `127.0.0.1` badge opens `Connections` with zero crashes.
* **Tests:** Added `relativeHostAndWorkspaceBreadcrumbPathsAnchorToRoots` in `ConnectionsTest.kt`; verified app unit tests (436 total: 435 passed, 1 skipped), Rust tests (147 passed), clippy, debug assemble, ARM64 `zigbuild`, notices check, and `git diff --check`.

## 80. Workbench UI, UX, and micro-animation polish

Completed on 2026-11-18 (requested UI/UX & animation pass). Refined Open Workspace layout stability and actions, workspace pill contrast, editor tab distinction, Explorer root headers, Welcome de-duplication, and animated transitions (`G40` patterns).

* **Open Workspace stability & clarity (`WorkspaceDialogs.kt`):**
  * Wrapped source tabs (`All recent`, `This device`, `<Host>`) in a fixed `340.dp` `AnimatedContent` crossfade (`140ms`) so dialog height never jumps when switching sources, and wrapped the inline `"New folder name"` row in `VerticalReveal`.
  * Replaced multi-line vertical recents inside a connected host tab with compact horizontal `AssistChip`s (`Recent on <host>`), changed child-row open buttons to explicit `Open` `FilledTonalButton`s, and renamed the footer confirm button to `"Open current (<folder>)"`.
* **Top Bar, Explorer, Editor Tabs & Welcome (`NativeWorkbench.kt`, `ExplorerPane.kt`, `EditorPane.kt`):**
  * Added `surfaceContainerHighest` + `outlineVariant` border styling to the TopBar workspace switcher button when a workspace is active.
  * Styled the Explorer `atRoot` workspace folder as a fixed uppercase section header (`PROJ-A`) matching `OPEN EDITORS`, keeping `..` only when zoomed into a subfolder, and added `Modifier.animateItem()` row animation.
  * Added a `2.dp` animated primary accent strip at the top of active `EditorTab`s and subtle container separation on inactive tabs.
  * Removed the duplicate `"Open Workspace"` shortcut row from `EmptyEditor` (keeping the tooltip/action on the primary `Open workspace…` button) and wrapped `GetStartedCard` in `VerticalReveal`.
* **Consistent micro-animations (`CommonUi.kt`, `FindWidget.kt`, `SidePanes.kt`, `PanelArea.kt`, `NativeWorkbench.kt`, `ConnectionWizardUi.kt`):**
  * Added `TreeChevron` (90° animated rotation, `140ms`) for Explorer tree folders, `FindWidget` Toggle Replace, and `SearchView` Toggle Replace.
  * Enabled `FindWidget` enter/exit `AnimatedVisibility` by removing its early `return`, wrapped `FindWidget` Replace, `SearchView` Replace + Include/Exclude globs, and `ConnectionWizardDialog`'s `TailscaleStatusCard` in `VerticalReveal`, and wrapped `PanelArea` (wide + compact) tab switches and `ConnectionWizardDialog` target switching in `Crossfade` / `AnimatedContent`.
* **Checked on the tablet (`SM-X930`, `192.0.2.66:40433`):**
  * Verified zero height jump across `All recent` / `This device` / `127.0.0.1` tabs in **Open workspace**, compact `proj-b` horizontal chip in `Recent on 127.0.0.1`, explicit `Open` row pills + `Open current (Projects)`, bordered `[ proj-a ]` top-bar pill, fixed uppercase `PROJ-A` header + rotating `src` chevron, `2.dp` primary tab accent across `main.rs` / `Untitled-1`, animated `SearchView` Replace & `FindWidget`, and zero crashes in `logcat`.
* **Tests:** Verified app unit tests (436 total: 435 passed, 1 skipped), Rust tests (147 passed), clippy, debug assemble, ARM64 `zigbuild`, notices check, and `git diff --check`.

## 81. Quick Open beyond 20,000 files, deep Rust crates, debugger hover values & Copilot partial word accept (G4 + G7 + G19)

Completed on 2026-11-18 (closing `G4`, `G7`, and `G19`).

* **`G4` — Quick Open beyond 20,000 files (`avf-protocol`, `avf-daemon/src/search.rs`, `GuestVfsClient.kt`, `WorkbenchController.kt`, `WorkbenchDialogs.kt`):**
  * Added `FEATURE_FIND_FILES = "find_files"` to `SystemMessage::Welcome` and added `SearchMessage::FindFilesReq` / `FilesFound`, executed by `rg --files --color=never --no-follow --threads=2` with symlink-safe canonical root validation, exclude globs (`!node_modules`, `files.exclude`, etc.), and a bounded top-K `BinaryHeap` matching the app's `fuzzyMatch` + `matchRank`.
  * Wired `GuestVfsClient.findFiles` and `WorkbenchController.searchQuickOpenFiles` (120 ms debounce when `quickOpenTruncated` is true on a connected daemon supporting `find_files`), merging/ranking remote matches with `quickOpenIndex` and updating `QuickOpenDialog`'s header hint (`"Searching all files with ripgrep…"` / `"Large workspace (first 20,000 listed); type to search all files"`).
* **`G7` — Deep Rust projects (`WorkbenchController.kt`):**
  * Refactored `trackRustCrate(path, then)` with `resolvedRustCrates` / `rustCrateCallbacks` and guarded `ensureLanguageServers(path)` with `needsRustCrateResolution(path)` so neither `openDocument` nor Compose's `onActiveDocumentChanged` starts `rust-analyzer` before `findCargoManifest` discovers deep `Cargo.toml` manifests.
  * Pre-populated `client.updateSettings(SettingsResolver.sections(serverSettings(language)))` prior to `client.start` and passed `rust-analyzer.linkedProjects` directly in `initializationOptions` alongside `workspace/didChangeConfiguration`, clearing Rust crate tracking on workspace switch/reset.
* **`G19` — Debugger hover values while paused & Copilot word-by-word partial accept (`HoverCard.kt`, `WorkbenchController.kt`, `AardinkLanguageService.kt`, `NotebookCopilot.kt`, `AardinkEditorSurface.kt`, `EditorCommands.kt`, `NotebookEditor.kt`, `NotebookCellAardink.kt`):**
  * **Debugger hover:** Added `debugHoverExpression` (member chains across `.`, `->`, `::`), `formatDebugHoverMarkdown`, and `evaluateDebugHover` (DAP `evaluate` with `context = "hover"` and `selectedFrameId`, falling back to loaded `debugVariables`), combining live debug values ahead of LSP hover in `showHoverAt` and `AardinkLanguageService.hoverDoc` (including when no language server is running).
  * **Partial accept (`Ctrl+Right`):** Added `nextInlineCompletionWord`, `editor.action.inlineSuggest.acceptNextWord` (`Ctrl+Right`), `AardinkGhostReflect` + `acceptAardinkInlineCompletionWord` (inserts one word via `state.executeEdits` and re-seeds the remaining ghost suffix via `GhostTextTracker`), `acceptCellSuggestionWord`, and non-consuming `handleKeyDown` / `onPreviewKeyEvent` handling so `Ctrl+Right` still moves the cursor by word when no ghost text is active.
* **Checked on the tablet (`SM-X930`, `192.0.2.66:40433`):**
  * Paired against a temporary TLS `quirecode-daemon` serving `big-ws` (20,003 files) and `deep-ws` (`nested/crates/core`), verified `Quick Open` searched beyond 20,000 files (`"Searching all files with ripgrep"` -> opened `z_deep/needle_b81.txt`), verified `"Inline Suggest: Accept Next Word"` (`Ctrl+Right`) in Command Palette, and verified with a temporary recording `rust-analyzer` shim that opening `nested/crates/core/src/lib.rs` passes `initializationOptions: {"linkedProjects": [.../nested/crates/core/Cargo.toml]}` on initial handshake, answers `workspace/configuration`, and displays `rust-analyzer ready` + diagnostics (`1` error badge and gutter squiggle).
* **Tests:** Added Rust `search::tests::find_files_ranks_matches_respects_excludes_and_truncates`, Android `SearchCodecTest.encodesFindFilesAndDecodesFilesFound`, `HoverCardTest` debug hover tests, `NotebookCopilotTest.nextInlineCompletionWordSplitsTokensCleanly`, and `AardinkEditorSurfaceTest.acceptsInlineGhostTextWordByWordAndReturnsFalseWhenEmpty`. Verified 441 app unit tests (440 passed, 1 opt-in live-host test skipped), 148 Rust tests, clippy, debug assemble, ARM64 `zigbuild`, notices check, and `git diff --check`.

## 82. Accessibility pass & automated on-device tests and golden screenshot comparisons (G9, G10)

Completed on 2026-11-18 (closing `G9` and `G10`).

* **`G9` — Accessibility pass (`AccessibilitySemantics.kt`, `SidePanes.kt`, `ExplorerPane.kt`, `CommonUi.kt`, `NativeWorkbench.kt`, `EditorPane.kt`, `AardinkEditorPane.kt`, `KeyBar.kt`, `NotebookEditor.kt`, `NotebookCellAardink.kt`, `NotebookOutputs.kt`):**
  * Added pure semantic description helpers (`gitStatusWord`, `explorerRowDescription`, `openEditorRowDescription`, `editorTabDescription`, `editorTabActionDescription`, `keyBarKeyDescription`, `codeEditorDescription`, `notebookCellDescription`, `cellOutputDescription`, `statusBarProblemsDescription`) in `AccessibilitySemantics.kt`.
  * Wired TalkBack `contentDescription`, `stateDescription`, `Role` (`Tab` / `Button`), `heading()`, `selected`, and accessibility click labels across `SidePanes` (`PaneRow`, ellipsized `SidebarContent` header title), `ExplorerPane` (root header heading, `OpenEditorsHeader` expand/collapse state, parent folder row, tree rows, `OpenEditorRow`, trailing close/dirty action), `CommonUi` (`PaneGutter`), `NativeWorkbench` (workspace pill, Quick Open pill, `WorkbenchRail` Git & Problems badges, `StatusBar` items/problems/guest resources), `EditorPane` (`EditorTab`, tab close/unpin button, `Breadcrumbs`, `MarkdownPreviewButtons`), `AardinkEditorPane` (`CodeEditorLayout`), `KeyBar` (`BarKeyFace` / `LatchButton` states), and `NotebookEditor` / `NotebookCellAardink` / `NotebookOutputs` (horizontally scrollable toolbar with explicit `ToolbarButton` semantics, cell headers, run/execution states, editors, collapsed output toggles, and typed cell outputs).
* **`G10` — Automated on-device tests & golden screenshot comparisons (`AccessibilityAndScreenshotTest.kt`, `goldens/workbench-goldens.json`, `scripts/on-device-tests.py`):**
  * Added `AccessibilityAndScreenshotTest.kt` with JVM tests covering semantic description builders, `GoldenVisualComparator` (16x10 cropped RGB grid drift detection and XML hierarchy unlabeled-clickable auditing), golden manifest schema validation (`shippedGoldenManifestIsWellFormed`), and opt-in `runsOnDeviceAccessibilityAndGoldenChecksWhenDeviceConfigured` gated on `AVF_DEVICE_SERIAL`.
  * Added `scripts/on-device-tests.py` to spawn an isolated TLS `quirecode-daemon` serving a deterministic fixture workspace, walk 5 workbench scenarios (`welcome_expanded`, `workspace_editor_expanded`, `command_palette_expanded`, `notebook_expanded`, and `compact_phone_layout` via freeform `am task resize`), audit interactive clickables and TalkBack labels, and record/verify cropped 16x10 RGB grids plus structural UI bounds against `apps/native-android-ide/app/src/test/resources/goldens/workbench-goldens.json` (baselined on `SM-X930`).
* **Checked on the tablet (`SM-X930`, `192.0.2.66:40433`):**
  * Built and installed the debug APK, regenerated `workbench-goldens.json` with `--update-goldens`, visually inspected the captured screenshots across expanded tablet and compact phone-width layouts, and ran the live Gradle verification test `AVF_DEVICE_SERIAL=192.0.2.66:40433 ./gradlew :app:testDebugUnitTest --tests ...AccessibilityAndScreenshotTest` (all 6 suite tests passed, 0 skipped, 0 failed).
* **Tests:** 447 app unit tests (`AccessibilityAndScreenshotTest` adds 5 always-on JVM tests + 1 opt-in device check), 148 Rust tests (`avf-daemon` + `avf-protocol`), clippy, debug assemble, ARM64 `zigbuild`, notices check (374 components), and `git diff --check`.

## 83. Binary-data, media, picker, Play & third-party ipywidgets + saved `metadata.widgets` (G8)

Completed on 2026-11-18 (closing `G8`).

* **Wire binary buffers, custom comm events & saved widget state (`guest/tools/avf-jupyter-bridge.py`, `Widgets.kt`, `KernelClient.kt`, `WorkbenchController.kt`, `NotebookOutputs.kt`):**
  * Updated `KernelClient.commMessage` and `avf-jupyter-bridge.py` (`comm_msg`) to support Base64 binary `buffers` symmetrically client ↔ kernel; updated `parseWidgetMessage` and `NotebookWidgets` to decode `buffer_paths` + Base64 `buffers`, retain `WidgetMessage.Custom` events (`comm_msg` `method="custom"`), and record a monotonic `commLog` for replay and live streaming into mounted JS widget hosts.
  * Added `loadSavedState` (`metadata.widgets["application/vnd.jupyter.widget-state+json"]` including Base64 `buffers` and `savedOnly = true` tracking) in `WorkbenchController.openNotebook`, `writeSavedState` (transitive `IPY_MODEL_*` closure) on `saveNotebook` / draft persistence, and `clearLive()` on disconnect / kernel exit so static saved widgets stay visible before a kernel starts and offline (`Saved widget state · run the cell to connect a kernel` caption in `NotebookOutputs.kt`).
  * Added client-side `LinkModel` (`jslink`) & `DirectionalLinkModel` (`jsdlink`) propagation via `NotebookWidgets.changeAndPropagate` so linked controls such as `Play` + `IntSlider` update live together.
* **New native Material You widgets & third-party widget WebView host (`NotebookWidgets.kt`, `NotebookThirdPartyWidgets.kt`):**
  * Added native Compose widgets for `PlayModel` (timer-driven playback loop with `interval`, `repeat`, `show_repeat`, Pause/Stop), `ColorPickerModel` (CSS color parser/hex formatter, concise mode, swatches & RGB dialog), `DatePickerModel` (`0`-indexed `month` `date_to_json` compatibility with Material 3 `DatePickerDialog`), `ImageModel` (PNG/JPEG/WebP/GIF, SVG via `SvgOutput`, URL image support), and `AudioModel` / `VideoModel` (HTML5 `<audio>` / `<video>` served over local HTTP `206 Partial Content` byte-range intercept via `buildByteRangeResponse`).
  * Added `ThirdPartyWidgetView` (gated under `settings.liveWidgets` + `settings.scriptOutputs`) hosting `@jupyter-widgets/html-manager@1/dist/embed-amd.js` + RequireJS for `ipycanvas`, `bqplot`, `ipyleaflet`, and other third-party libraries plus inline ES-module execution for `anywidget` (`AnyModel`), with pre-mount `custom` command replay, live state/buffer push, and bidirectional `@JavascriptInterface` `sendCommMsg` + `ResizeObserver` sizing.
* **Checked on the tablet (`SM-X930`, `192.0.2.66:40433`):**
  * Verified offline saved `metadata.widgets` rendering on a fixture notebook containing `PlayModel` linked via `LinkModel` to `IntSliderModel`, `ColorPickerModel` (`#e53935`), `DatePickerModel` (`2026-11-18`), binary `svg+xml` `ImageModel`, WAV `AudioModel`, and inline `AnyModel` (`AnyWidget inline: 42`), visually inspected the screenshot, and re-verified all 6 live `AccessibilityAndScreenshotTest` cases.
* **Tests:** Added binary/custom comm, `LinkModel`, and `metadata.widgets` round-trip tests in `WidgetsTest.kt`, plus pure unit tests (`NotebookRichWidgetsTest.kt`: CSS colors, `0`-indexed `DatePicker` serialization, media MIME/dimension/`206` byte-range slicing, third-party HTML host). Verified 453 app unit tests (451 passed, 2 opt-in skipped when env vars unset), live `AccessibilityAndScreenshotTest`, debug APK assemble, notices check, Rust tests, and `git diff --check`.

## 84. Post-flip memory & keystroke-to-frame performance pass (G1, G2)

Completed on 2026-11-18 (closing `G1` and `G2`).

* **`G2` — Keystroke-to-frame latency (`AardinkEditorPane.kt`, `AardinkEditorSurface.kt`, `EditorPane.kt`, `NativeWorkbench.kt`, `WorkbenchController.kt`, `DocumentRepository.kt`, `TextEditorHost.kt`, `PythonCells.kt`, `TextMateTokenizer.kt`, `JsonRpcConnection.kt`):**
  * Moved `codeEditorDescription(...)` inside `.semantics { ... }` in `AardinkEditorPane.kt` so cursor movement and typing no longer recompose `AardinkEditorView` / `CodeEditorLayout`.
  * Removed per-keystroke `documentRevision++` recomposition storms across `EditorArea` (`EditorPane.kt`), `StatusBar` (`NativeWorkbench.kt`), and `AardinkDecorations`: `onDocumentEdited` now only bumps `documentRevision` when `dirty` changes (`dirtyChanged`) or preview tabs unpin, schedules `editRevision` with a `180 ms` debounce for full-file decorations (`activeConflicts()`, `activePythonCells()`) and `MarkdownPreview` / `SvgPreview`, and isolates `CursorStatusItem` + `documentMetaRevision` in `StatusBar`.
  * Cached `AardinkEditorSurface.text` between edits and short-circuited `DocumentSession.updateText` / `EditorSurfaceHost` with reference equality (`===`) so full-file strings are materialized at most once per keystroke.
  * Added a zero-split fast path in `PythonCells.kt` (skipping files without cell markers in < 10 µs and scanning line indices directly), replaced `split('\n').map { removeSuffix("\r") }` with single-pass line slicing in `TextMateTokenizer.kt`, and offloaded `JsonRpcConnection.send` (`gson.toJson` + `sendRpcMessage`) onto a dedicated FIFO single-thread executor per connection.
* **`G1` — Memory footprint & caching (`AardinkSyntax.kt`, `WorkbenchController.kt`):**
  * Added equality/hashCode on `SyntaxTheme`, cached bundled APK theme/config assets (`dark_plus.json`, `light_plus.json`, `python.language-configuration.json`), cached `textMateTokenColors(registry.colorMap)`, cached `EditorTheme` instances in an LRU cache (size 6), and shared `AardinkSyntax.fenceTokenizerProvider(registry)` across tabs and notebook cells.
  * Bounded `closedDocuments` to 8 entries in `WorkbenchController.closeDocument` and cleared `conflictsCache` / `pythonCellsCache` when the last document closes.
* **Measured on the tablet (`SM-X930`, `192.0.2.66:40433`, 5 Python/Markdown files + notebook + 2 terminals, `log.tag.AVFPERF DEBUG`):**
  * **Keystroke to frame (64 injected keyevents, `big_edit.py` 1,500 lines):** improved from baseline `9.0` min / `12.7 ms` median / `19.2 ms` p95 / `32.9 ms` max down to **`6.0 ms` min / `11.4 ms` median / `13.0 ms` p95** (meeting the `<= 16 ms` budget; after the initial clean→dirty flip frame on key #1, all remaining samples stayed in `6.0–13.1 ms`).
  * **Memory (`dumpsys meminfo`, debug APK):** `225.8–236.7 MB` PSS / `360.0–370.6 MB` RSS (under `<= 250 MB` PSS budget, down from batch 55's `262–290 MB` PSS / `414–442 MB` RSS).
* **Tests:** Added `PythonCellsTest.fastPathHandlesNormalCommentsCrlfAndXmlCells`; verified full app unit suite, live `AccessibilityAndScreenshotTest` on `SM-X930`, debug APK assemble, Rust tests, clippy, ARM64 `zigbuild`, notices check (374 components), and `git diff --check`.

## 85. Antigravity CLI replaces Gemini CLI (G12), AVF `pm grant` feasibility probe (G16), and G18 dropped

Completed on 2026-11-18 (closing `G12`, completing the Size S grant-feasibility gate of `G16`, and dropping `G18` per user).

* **`G12` — Replace Gemini CLI with Antigravity CLI (`guest/tools/catalog.json`, `guest/tools/avf-node-agent.sh`, `crates/avf-daemon/src/tools.rs`, `ChatAgents.kt`, `GuestDependencies.kt`, `CopilotChatPane.kt`, `WorkbenchController.kt`, `WorkbenchModels.kt`, `EditorCommands.kt`, `WorkbenchSettings.kt`, `docs/NATIVE-ANDROID-IDE-SPEC.md`):**
  * Replaced the Node.js-backed `gemini` (`@google/gemini-cli`) catalog entry with Google's standalone native Linux binary **`antigravity` v1.5.12** (`antigravity acp --stdio`), pinned with SHA-256 checksums for both `aarch64` (`cli_linux_arm64.tar.gz`, 88 MB) and `x86_64` (`cli_linux_x64.tar.gz`, 96 MB) — eliminating the 205 MB Node.js dependency for Google's chat agent.
  * Removed `gemini` plumbing from `guest/tools/avf-node-agent.sh` (keeping `claude-code`, Node language servers, and `js-debug` intact).
  * Replaced `ChatAgentKind.Gemini` / `GuestDependency.Gemini` with `ChatAgentKind.Antigravity` (`antigravity acp --login && exit`, `quitAfterCode = false`) / `GuestDependency.Antigravity`, updated palette command to `avf.chat.selectAntigravity` (preserving `avf.chat.selectGemini` as an alias), and migrated saved `"avf.chat.agent": "gemini"` settings to `ChatAgentKind.Antigravity`.
  * Added Rust unit test `antigravity_catalog_entry_is_a_standalone_acp_download` and Android unit tests in `ChatAgentsTest`, `GuestDependenciesTest`, and `WorkbenchSettingsTest`.
* **`G16` — AVF `pm grant` & `VirtualMachineManager` runtime feasibility probe on `SM-X930` (Android 16, `BP4A.251205.006`, non-rooted):**
  * Verified on-device that `android.permission.MANAGE_VIRTUAL_MACHINE` (`signature|development|preinstalled`) and `android.permission.USE_CUSTOM_VIRTUAL_MACHINE` (`signature|development`) both grant cleanly via `adb shell pm grant io.github.kinteshi.quirecode.dev ...` (`exit=0`, `granted=true`).
  * Verified at runtime from the untrusted debug app process that `/apex/com.android.virt/javalib/framework-virtualization.jar` is on `BOOTCLASSPATH`, `getSystemService(VirtualMachineManager)` returns a live manager, `getCapabilities()` returns `3` (`CAPABILITY_PROTECTED_VM | CAPABILITY_NON_PROTECTED_VM`), `libvirtualmachine_jni.so` loads cleanly from APEX namespace `com_android_virt`, and `get("quirecode-probe")` returns `null` with zero `SecurityException`, hidden-API block, or SELinux denial.
  * Reverted the temporary debug manifest and probe hook after recording the result; `G16` now has a proven green light for future L+ implementation (not for store installs).
* **`G18` — Dropped (user, 2026-11-18):** Marked dropped in the Open backlog and removed the pending glibc-test question from `docs/NATIVE-IDE-HANDOFF.md`.

## 86. Nookra IDE rebrand (11-22; done, limited tablet check)

Request: the user selected Nookra IDE and the Collected fragments concept, then asked to "rebrand away!"

* Renamed user-facing app, setup, pairing, diagnostics and documentation references to **Nookra IDE**; debug builds use
  **Nookra IDE Dev**. Added the selected **Collected fragments** mark as editable SVG, adaptive launcher and monochrome
  icons, with a warm, dotted debug variant, and matching notification and Quick Settings icons.
  The labels are in `app/build.gradle.kts`, the welcome screen is in `EditorPane.kt`, and the pairing instruction is in
  `crates/avf-daemon/src/lib.rs`; the master icon is `docs/branding/nookra-ide-icon.svg`.
* Preserved application IDs, `quirecode-daemon`, existing configuration and export paths, release asset names, and the
  `Kinteshi/QuireCode` repository URL for compatibility at that time; batch 87 supersedes this.
* **Checks:** 455 Android unit tests (453 passed, two opt-in tests skipped); 152 Rust tests; clippy (five pre-existing
  warnings); debug and release APK assembly and ARM64 daemon `zigbuild`. Confirmed both APK labels and IDs and that their
  bundled daemon matches the rebuilt binary. Checked the icon paths against the SVG.
* **Found and fixed:** The bundled ARM64 daemon needed rebuilding after the pairing instruction changed; the rebuilt binary
  was packaged into the debug APK.
* **Tablet follow-up (11-22):** Installed the debug APK over the existing dev app without clearing data, opened it on
  `SM-X930`, and visually checked the Nookra IDE name, DEV badge and fragment mark in the offline workbench and taskbar.
  The previous workspace state remained present; no workspace files were opened. Later, with the user's permission,
  opened Linux Terminal to boot the guest on Android 17, verified the daemon's `/health` response and automatic
  reconnection, and ran `uname -r` successfully in both Linux Terminal and a temporary Nookra IDE terminal.
* **Not checked:** The release app, themed launcher icon, pairing and device golden suite were not checked on the tablet.
  Old screenshot goldens may need rebaselining. The name and logo have not received trademark clearance; existing uses
  of Nookra were found during preliminary research.

## 87. Complete Nookra IDE rebrand (11-22; done, limited tablet check)

The user requested a complete rebrand and approved changing the Android app ID and renaming the GitHub repository.
* Renamed the repository and local origin to `Kinteshi/NookraIDE`, Android packages to
  `io.github.kinteshi.nookraide` (`.dev` for debug), the daemon to `nookra-daemon` and `nookra.service`,
  its configuration to `~/.config/nookra`, and setup/export and release asset names. The new Android app is a separate
  installation: private data, connections and unsynced drafts do not transfer automatically. Keep the old app and
  preserve its work; pair the new one separately. Imported keybindings still accept legacy command IDs.
* The installer preserves a legacy configuration, pairing and certificate when migrating, stops its old service and
  refuses conflicting configurations. Standalone daemon commands fall back to old configuration folders until migration.
  Updated setup guidance to tell users to update the old daemon first; its version can match the new one.
* **Checks:** 455 Android unit tests (453 passed, two opt-in tests skipped); 156 Rust tests; clippy (four existing
  warnings); debug and release APKs, ARM64 `zigbuild`, script syntax and regenerated notices (374 components). Both APKs'
  daemon and installer hashes match the rebuilt binary and source script. Installer tests cover migration, repeat install,
  configuration conflicts and failure to stop the old service. An earlier concurrent Rust run had a clone-test failure;
  it passed on the subsequent full runs.
* **Tablet:** Installed and launched the new debug app separately on `SM-X930`. Its welcome page, name, DEV badge and
  fragment icon appeared; the old dev and release apps remained installed. The guest was still running and was not
  migrated. No pairing, old private data transfer or guest package installation was attempted.
* **Left / not checked:** Live guest migration and pairing, release app, themed icon and screenshot goldens were not
  checked. Existing exports remain in the old folder. Trademark clearance is outstanding. The sanitized repository
  history is now on the public `Kinteshi/NookraIDE`; the original archive remains private.

## 88. Publish the sanitized source and prepare v0.1.0 (11-22; done, tablet checks limited)

Request: "Can you do all of that for me? Find improvement opportunities on the way."

* **Publication:** Made the sanitized `Kinteshi/NookraIDE` public and verified that `Kinteshi/NookraIDE-private-archive`
  remains private. No release tag was created.
* **Release safeguards:** The release workflow now pins the APK's expected certificate SHA-256 and skips uploading a
  dry-run APK artifact when the repository is public. Enabled GitHub private vulnerability reporting and added
  `SECURITY.md`. Removed a private network address and notebook filenames from historical notes.
* **Checks:** The signed dry run passed on `e79df28` (run 45078830381); the certificate was `CN=Kinteshi` with the
  established SHA-256 fingerprint, and the artifact step was skipped. CI passed on that commit (run 45078824349).
  An earlier private dry run (run 45076568266) passed all four artifact checksum checks; its artifact was deleted
  before publication. The release tag remains absent.
* **Tablet:** Confirmed the old `quirecode.service` was active using a read-only terminal command. Did not run the
  installer because it can install missing guest tools and explicit permission was unavailable. Did not run
  `scripts/on-device-tests.py` because it clears dev-app data and removes ADB reverse rules. Linux Terminal and the
  guest were left running.
* **Found and fixed:** The old signer check accepted any non-debug key; it now verifies the established signing
  certificate. Public dry runs no longer publish an unreleased signed APK. Enabled private vulnerability reporting and
  added a private reporting policy.
* **Left:** Main-branch protection still needs a maintainer decision; guest migration/pairing and screenshot goldens
  need safe revalidation; name/logo trademark clearance is outstanding. The `v0.1.0` tag requires immediate
  maintainer confirmation.

## 89. Validate tablet guest migration, pairing and release goldens (11-22; done)

* **Guest migration:** ran `scripts/install-native-daemon.sh` with the rebuilt ARM64 `nookra-daemon` on `SM-X930`.
  The installer exited successfully, disabled `quirecode.service`, enabled `nookra.service`, and migrated configuration
  to `~/.config/nookra`. With the user's approval it refreshed `ty`, `ruff`, `ripgrep`, the Jupyter bridge, `debugpy`,
  TypeScript, `copilot-language-server` and `copilot`. The guest was not reset; Track A and the system code-server were
  left intact.
* **Forwarding and pairing:** the guest `/health` endpoint was healthy locally, but Android initially refused port 19870.
  Toggling the detected port off/on did not restore forwarding; after the user's approval to force-stop and reopen
  Linux Terminal, the Android-side probe returned HTTP 200 with protocol version 2. Nookra IDE Dev paired with a fresh
  one-time code, received notification permission, and opened the empty `~/Projects/b88` workspace. The user approved
  clearing Dev app data for the golden run; pairing and the test workspace were restored afterward.
* **G9/G10 device verification:** `python scripts/on-device-tests.py --verify --serial <tablet>` passed all five
  scenarios on `SM-X930`, with 0 unlabeled clickables:
  * `welcome_expanded`: mean delta `0.08`, max delta `11`
  * `workspace_editor_expanded`: mean delta `0.01`, max delta `1`
  * `command_palette_expanded`: mean delta `0.00`, max delta `1`
  * `notebook_expanded`: mean delta `0.01`, max delta `1`
  * `compact_phone_layout`: mean delta `0.04`, max delta `3`
* **Release status:** CI passed on `96c7950` (run 45084584532), the signed dry run passed on the same commit (run
  45085352367), and the tag-triggered release workflow passed (run 45086131354). The public
  [v0.1.0 release](https://github.com/Kinteshi/NookraIDE/releases/tag/v0.1.0) includes the signed APK, both Linux
  daemons, installer and checksums. The maintainer confirmed trademark clearance; `main` is protected with required
  pull requests, CI checks and conversation resolution, and force-push/deletion prevention.

## 90. Aardink 0.12.1 release review and the Git change lane (12-05; done, tablet checks pending)

* **Release review (A12):** read 0.11.0, 0.12.0 and 0.12.1 (changelogs, `MIGRATION_0.12.md`, roadmap) against the plan;
  the row is in [AARDINK-SWITCH-PLAN.md](AARDINK-SWITCH-PLAN.md#release-reviews). Pinned `0.12.1`. It moves to Compose
  1.13 and must compile against API 37.1: `compileSdk` is now `release(37) { minorApiLevel = 1 }` and CI/release install
  `platforms;android-37.1`. The app now resolves Compose UI 1.13.0 and Material 3 1.5.0. No source change was needed.
  `AardinkGeometry`'s reflection targets (A19) still exist in the AAR (`javap`).
* **Git change lane (`scm.diffDecorations`, on; Settings → Source control, "Changes in the gutter"):** Aardink's diff
  lane (a real diff since 0.12, with deleted-line marks) now shows lines added, changed or deleted against the Git
  index, as VS Code's quick diff does. The base is rebuilt without a new daemon request: `reversePatch` applies the
  file's unstaged `git diff` in reverse to the saved text. It follows every new Git status (after saves and Git
  operations) and tab switches. Untracked files, notebooks, device folders and a diff that no longer fits get no lane.
* **Checks:** `DiffModelsGitTest` adds a fixed case and 60 random edits round-tripped through real
  `git diff --no-index`; app tests 457 (0 failed, 2 opt-in skipped), `assembleDebug`.
* **Not checked (needs the tablet):** goldens after the Compose 1.13 / Material 3 1.5 move, A19 at runtime, the lane
  itself, the swipe fix (#56) and 0.11's stylus handwriting with the S Pen (A21).

## 91. Stability and performance pass (12-05; done, tablet measurement pending)

A static review of transport, controller callbacks, WebView lifetimes, caches, timers and notebook rendering. Two
concrete fixes:

* **Guest answers no longer run callers' work on the socket's reader thread.** `GuestVfsClient` completed request
  futures where OkHttp reads frames, so whatever callers chained ran there: opening a file decoded it and wrote the
  document cache to disk, and Replace All rewrote files, all while language-server, terminal and Git traffic waited.
  Answers now complete on one `nookra-vfs-answers` thread (same order as before); the reader only routes frames.
  Listeners that must see a stream's first events (PTY, RPC) are registered before their request, so the later
  completion changes nothing for them.
* **Notebook pictures decode off the main thread, once.** PNG/JPEG outputs were base64- and bitmap-decoded during
  composition, again each time a plot scrolled back into the lazy list. They now decode on `Dispatchers.Default`
  into a 16 MB LRU (small, for the memory budget) and show at once when revisited; a first decode holds the PNG's
  proportions (read from its header) so the list doesn't jump.
* **Checked and left:** every output WebView is destroyed `onRelease`; Git requests are bounded by the daemon's command
  timeout and failed on disconnect; the controller's maps are pruned or bounded; terminal find scans at most the
  10,000-line log on new output; the remote image download has connect and read timeouts. The biggest remaining
  WebView cost, one per Plotly figure, is batch 92.
* **Checks:** `GuestVfsClientTest` (answers complete off the reader thread), `RichOutputsTest` (PNG header size); app
  tests 459 (0 failed, 2 opt-in skipped), `assembleDebug`.
* **Not checked (needs the tablet):** frame times scrolling a plot-heavy notebook, and opening large files while a
  terminal streams.

## 92. Native Plotly charts (G44; 12-05; done, tablet checks pending)

Plotly figures that Nookra can draw are drawn by Compose; the rest still use plotly.js in a WebView. The output's view
menu offers both ("chart" and "chart in plotly.js"), and Settings has **Plotly renderer** (`native`, the default, or
`webview`).

* **Drawn natively:** `scatter`/`scattergl` lines, markers and fills (grouped colours), bars (grouped, stacked,
  relative, horizontal), histograms (numeric and categorical, `nbinsx`/`xbins`), box plots (plotly.js quartiles and
  whiskers, outliers), heatmaps and `imshow` (with the colour bar and reversed y), pies and donuts. Linear, log, date
  and category axes; titles, legends, `colorway`, typed `bdata` arrays (`i1`–`f8`, with shapes). Templates are read
  for colours only.
* **Left to plotly.js:** subplots and extra axes, 3D, maps, annotations and shapes, animation frames, bar text,
  error bars, violins, bubble sizes, and anything else unknown. The check is conservative: an unknown key means the
  WebView.
* **Interaction:** tap or hover for the nearest point's values; pinch or Ctrl+wheel to zoom; drag to pan once zoomed;
  double-tap or Reset to return. Tap a legend entry to hide it, long-press to isolate it; bars and boxes re-lay out
  for what's shown. Pinches over a chart no longer change the editor's font size (`OwnZoomAreas`).
* **Performance:** parsing runs on `Dispatchers.Default`; long sorted lines are decimated to min/max per pixel
  column; markers are drawn in one batch per trace; uniform heatmaps become one bitmap.
* **Review fixes:** zoom limits (a tiny span made date ticks throw), date labels out of `java.time` range, repeated pie
  labels summed, re-stacking when a trace is hidden, box widths from position gaps, plotly.js quartile
  interpolation, bubble charts sent to plotly.js, the zero floor kept for bars and fills only.
* **Checks:** `PlotlyFigureTest` (11 tests over 24 fixtures generated by plotly.py 7.2.0); app tests 470 (0 failed, 2
  opt-in skipped), `assembleDebug`.
* **Not checked (needs the tablet):** gestures inside the notebook's scrolling list, pinch over a chart versus the
  font zoom, S Pen hover, frame times with long lines, and look against plotly.js.

## 93. Recheck Aardink and native Plotly on the reference tablet (A21, A22; 12-05; partial)

Tested Nookra IDE Dev on the Galaxy Tab S11 Ultra against a throwaway workspace served by a host daemon over
`adb reverse`. Did not open the maintainer's workspace or start, update, or reset the tablet's Linux guest.

* **Compose 1.13 accessibility and goldens:** all five scenarios passed on the batch 92 build. Zero unlabeled
  clickables; the largest mean channel delta was 0.08 and the largest cell delta was 11.
* **Aardink:** a fast upward swipe in a 300-line editor fixture left the caret in place and did not raise the keyboard.
  Staging the changed visible hunk updated the change lane; Show Hover displayed an A19 card from the fixture server.
* **Chart gestures:** a two-finger pinch changed the chart's axis range without resizing the notebook editor;
  tapping Reset cleared the zoom.
* **Responsiveness:** swiped past the first two charts in a 12-chart notebook with 4,000 points in each later chart.
  A 40,000-line file opened while a terminal command was streaming from the host daemon.
* **Still open:** physical S Pen handwriting, native versus plotly.js frame times, and concurrent load in the tablet guest.

## 94. Native Markdown preview and full-screen Plotly export (G45, G46; 12-05; done)

* Markdown file previews reuse the notebook's native blocks. Parsing is debounced off the UI thread, only visible
  blocks are composed, and side-by-side mode follows editor source lines. Raw HTML, math and inline images that
  need the existing HTML rendering path retain it; the relative link and image resolution still uses the file's folder.
* A supported Plotly output can open in the same full-screen viewer as the notebook's PNG, JPEG and SVG plots.
  Share, copy and save export the current chart as PNG; existing image formats and the explicit image view keep
  their behavior. Charts needing plotly.js still use it in the notebook.
* **Tests:** `MarkdownCellsTest` checks source lines and native/HTML routing; `PlotViewerTest` checks mixed charts,
  images and unsupported figures in notebook order.
* **Tablet:** plain Markdown rendered without a WebView; a raw HTML block used the WebView. The full-screen
  chart opened Android's share sheet with a nonblank 2792 × 1508 PNG. No share target was selected.

## 95. Aardink Git diff dialog (G42; 12-05; done)

The single-file Git status dialog uses Aardink's read-only `CodeDiffEditorLayout`, side by side at wide widths and
inline in narrow windows. On a wide window, the user can switch to inline. F7 and Shift+F7 navigate changes, and
the hunk arrows work without a keyboard. The buffers show the context Git supplied, and the hunk header carries
the original source line ranges. Stage, unstage and discard still use the original Git patch and hunk index.
Multi-file, binary and unsupported patches retain the unified patch view.

* **Tests:** `GitDiffProjectionTest` covers context, hunk coordinates, line endings and unsupported patches.
* **Tablet:** F7 and Shift+F7 moved between two hunks. Stage applied just the selected hunk, verified against the
  fixture's Git index; the other hunk remained unstaged.

## 96. Visible-first semantic highlighting (G43; 12-05; done)

For language servers that advertise `textDocument/semanticTokens/range`, Nookra requests the current editor
viewport, including from range-only servers. Scroll bursts are debounced; replies for an old document, edit,
server or viewport are ignored. Servers that only implement `semanticTokens/full` keep full-file requests.
Both paths feed the same Aardink semantic overlay; syntax highlighting continues even without semantic tokens.

* **Tests:** `LanguageClientTest` checks advertised capabilities, request parameters and decoding of document-relative
  tokens returned by a range request.
* **Tablet:** a throwaway range-only server received requests for lines 0–30 initially and 77–108 after scrolling
  (zero-based), and no full-file request.

## 97. Plotly sample and renderer comparison (A22; 12-05; done, checked on the tablet)

The user asked for a tablet-ready sample and said, “Please do A22.”

* **Sample:** [samples/native-plotly-rendering.ipynb](../samples/native-plotly-rendering.ipynb) contains saved outputs
  for a 12,000-point line, 2,600-point scatter, 64-category bar chart, 44×44 heatmap and pie chart. They open without
  starting a kernel. [samples/README.md](../samples/README.md) explains how to switch renderers.
* **Tablet:** copied the notebook to `~/Projects/nookra-plotly-a22-20261205`. Nookra IDE Dev remains paired and
  connected to the guest with the notebook open; the first output was restored to native rendering. The workspace
  contains only the requested notebook. Staged scripts, the one-time pairing code, load markers and screenshots were
  removed; the saved connection was intentionally kept.
* **Renderer comparison:** reset `gfxinfo` before each run, then used the same four 600 ms vertical swipes on the
  12,000-point line, first native and then plotly.js. One `yes` CPU-load worker was verified from the guest terminal
  before and after the pair; no other worker was present. Native: 994 frames, 1 janky (0.10%), p50 10 ms, p90
  12 ms, p95 12 ms, p99 21 ms. Plotly.js: 1,088 frames, 1 janky (0.09%), p50 10 ms, p90 12 ms, p95 13 ms,
  p99 20 ms.
* **Memory and conclusion:** PSS was 290,015 KB native and 314,733 KB plotly.js (24,718 KB more for plotly.js).
  In this short paired run, frame times were effectively close and the WebView used more memory. This is one
  measurement on one device under one bounded load, not evidence of a general performance difference. The worker
  was stopped and verified absent; the first output was restored to native rendering.
* **Found and fixed:** an earlier 120-second worker was still active alongside the 240-second worker. Stopped the
  older process by its exact PID, verified one worker before and after the pair, then stopped the remaining worker.
* **Left / not done:** this does not establish performance across sessions or devices. A21's physical S Pen handwriting
  check remains open.
* **Checks:** notebook JSON parsed (6 cells, 5 saved figures); app tests 477 (475 passed, 2 skipped) and
  `assembleDebug` succeeded; daemon/protocol tests 156 passed; Clippy completed with four pre-existing warnings.
  Temporary screenshots and the UI dump were removed.

## 98. Native Plotly interaction and compatibility research (12-05; done, no app change)

The maintainer asked to research relevant Plotly features beyond `text_auto` and hover mode, and to put later work
in the backlog. Controls should not all stay visible: keep the main actions inline, with more controls available
on demand in the expanded view. This is research and scope registration, not approval to implement the candidates.

### Evidence and current gaps

Compared the official Plotly configuration, hover, text, axes, update-state and event documentation with
`PlotlyFigure.kt`, `NativePlotlyOutput.kt`, `PlotlyOutput.kt`, `PlotViewer.kt` and `PlotlyFigureTest.kt`.
Priorities below are engineering recommendations based on correctness, the maintainer's feedback and the existing
2D renderer; they are not measured feature-use frequencies.

* **Interaction (G47):** native already pinches, Ctrl-wheel zooms, pans after zooming, resets, and toggles legend entries.
  It has no rectangle zoom or interaction-mode controls. Plotly's modebar is normally hover-revealed, not permanently
  visible. Proposed inline UI: expand/actions and contextual reset only; the expanded viewer exposes an on-demand,
  keyboard-accessible toolbar with zoom in/out, pan, rectangle zoom, autoscale and reset. Do not hide it while it has
  keyboard focus or an active operation. Keep ordinary notebook dragging as scrolling until a chart mode is explicitly
  selected. Respect axis `fixedrange`, `dragmode` and static configuration when present; distinguish restoring the
  figure's initial range from autoscaling current data. Keep controls outside the exported chart layer.
* **Hover (G48):** native selects one point with a line-specific heuristic; it does not read `hovermode`, `hoverinfo`,
  `hovertemplate` or `customdata`. Plotly Express generates hover templates even for ordinary figures, so this is not
  merely an advanced feature. Implement closest/x/y/unified/off, trace inclusion rules and common generated templates
  (`x`, `y`, `z`, label/value/percent, text, `customdata[n]`, `<extra>` and numeric/date formatting).
  Use a bounded, non-executable formatter shared with labels and ticks. Unsupported template syntax must have an
  explicit fallback rather than showing different information silently. Add touch inspection and evaluate S Pen
  hover separately from the existing mouse-only hover branch. Shared-x hover must show one entry per participating
  trace, not an interpolated or decimated substitute for source values.
* **Text (G49):** `text_auto`, `hover_data`, `hover_name` and `labels` are Python authoring conveniences; implement their
  generated figure attributes rather than inventing Android parameters with those names. Nonempty `texttemplate`
  currently falls back; visible bar/scatter text and heatmap text are also rejected. Cover bar/heatmap values first,
  then scatter and pie labels: `text`, `texttemplate`, `textposition`, `textinfo`, formatting and fit behavior.
  Respect explicit placement and `uniformtext` hide/show policy, and keep contrast readable in the native theme.
  Bound layout work and do not compose a UI element for every dense point.
* **Honest support and state (G50):** the current support gate rejects selected features, not all unknown attributes.
  `config` is passed to plotly.js but not read by native. Native keeps local zoom/hidden state unconditionally while
  composed; this is not Plotly's `uirevision` reset policy, and the expanded viewer keys on the figure object.
  Classify supported semantics, deliberate native styling and unsupported behavior; surface fallback reasons and
  keep the manual plotly.js choice. Resolve relevant template defaults as well as explicit attributes.
  Preserve/reset state by output identity, trace identity and revision, including inline/expanded transitions.
  Do not blindly reject every unknown key: ordinary Plotly Express templates would otherwise eliminate native use.
* **Scientific meaning (G52):** at research time, custom tick formats/values and prefixes/suffixes were missing;
  `fixedrange` was subsequently covered by G50. Marker symbols/opacity were not modeled, and size arrays/error bars
  were rejected. Heatmap colour limits had partial support, not full shared colour-axis semantics. Prioritize units,
  explicit ticks, equal-aspect heatmaps, shared colour bounds, marker sizes/symbols/opacity and error bars over decorative
  styling. Do not let a stretched image, altered colour normalization or missing uncertainty silently change meaning.
* **Selection (G51):** box/lasso needs source trace/point identities, selected/unselected styling and clear/add/remove
  behavior. Hit testing currently returns tooltip text rather than point identifiers; histograms aggregate samples and
  pies merge labels. Selection must refer to original points (or explicitly mapped aggregates), never decimated pixels
  or filtered trace positions. Begin with scatter/markers; only offer modes supported by that trace type.
* **Events versus widgets (G55):** a native click/selection/range-change callback API is useful, but a saved MIME figure
  has no Python callback connection. Plotly `FigureWidget` uses the Jupyter widget path (currently anywidget), distinct
  from this MIME renderer. Keep local selection useful without a kernel; defer native widget comm integration and
  linked-chart Python callbacks to their own design. Do not execute embedded JavaScript in the native adapter.
* **Broader plots and a library (G53, G54):** facets/subplots, additional axes, annotations/reference lines and range
  selectors are valuable but substantially widen geometry and interaction scope. Subplots/annotations already fall
  back; ignored range controls should be covered by G50's support policy until separate scoped work is selected.
  3D, maps and arbitrary animation/shape editing are not initial native goals.
  Extract a library only after interactions, state and support reporting settle: chart model/rendering/state/event
  APIs separate from a Plotly JSON adapter and Nookra's notebooks, guest connections and export/storage actions.

### Recommended order and verification gates

1. **G50 + G47 (M + M):** truthful compatibility/state handling and compact expanded-view interaction controls.
   Validate exact ranges for rectangle zoom, fixed axes, initial reset versus autoscale, notebook scroll arbitration,
   keyboard/touch operation, toolbar visibility and PNG export without controls.
2. **G48 + G49 (L + L):** shared formatting plus hover and labels. Compare fixtures generated by Plotly Express
   and graph objects, covering hidden traces, nulls, custom data, dates, percentages and unsupported expressions.
3. **G52 then G51 (L each):** scientific fidelity and local selection. G52 is done in batch 102; verify equal-aspect
   geometry, displayed units and colour bounds. G51 is done in batch 103; selection uses original point indices after
   hiding/reordering and never refers to decimated line pixels.
4. **G53/G55/G54:** select specific broader plots or widget needs before building them; library feasibility follows
   the stable interaction/event API, rather than forcing extraction now.

The existing 12,000-point saved notebook is a useful regression workload, not a complete compatibility suite.
Reuse the existing tablet budgets (250 MB PSS and 16 ms p95 key-to-frame) for their defined workloads; separately
record chart-specific frame/interaction latency and memory under identical conditions. Batch 97's plot-heavy debug
PSS (290,015 KB native) does not demonstrate that the general memory budget is met. Establish chart acceptance
thresholds explicitly before implementation rather than reusing a key-to-frame metric as a chart benchmark.

### Sources (read 12-05)

* [Configuration and modebar](https://plotly.com/python/configuration-options/): reveal behavior, static charts, zoom
  configuration and export controls.
* [Hover text and formatting](https://plotly.com/python/hover-text-and-formatting/): shared/unified hover, Express
  generated templates, custom data and formatting.
* [Text and annotations](https://plotly.com/python/text-and-annotations/) and
  [heatmap labels/aspect](https://plotly.com/python/heatmaps/): trace text versus annotations, `uniformtext` and `text_auto`.
* [Axes](https://plotly.com/python/axes/), [axis reference](https://plotly.com/python/reference/layout/xaxis/) and
  [layout reference](https://plotly.com/python/reference/layout/):
  axis semantics, click/selection modes and revision controls.
* [Interaction persistence](https://plotly.com/javascript/uirevision/) and
  [event payloads](https://plotly.com/javascript/plotlyjs-events/): reset semantics, source point indices and aggregate bins.
* [FigureWidget](https://plotly.com/python/figurewidget/): the widget path is distinct from static MIME figures.

**Found on review:** compatibility claims must separate implemented rendering from ignored interaction settings.
Official live docs can describe features newer than the fallback's pinned plotly.js 4.1.1; validate the intended
version when generating fixtures, and do not promise complete current-Plotly parity.
**Checks:** second-pass source/document review and `git diff --check`. No app code changed, no packages installed,
and no tablet interaction in this research batch. Rechecked the required app tests/debug assemble (up-to-date;
existing report: 477 tests, 475 passed, 2 skipped), 156 Rust tests and Clippy (four existing warnings). Latest successful
listed CI is on `958917b`; later local batches have no matching CI run. G47-G55 are registered, not implemented.

## 99. Native Plotly compatibility and compact interactions (12-06; done locally)

Implemented G50 with G47. The renderer now reports a concise reason beside the plotly.js fallback when the native
capability gate rejects a figure or the native parser cannot read it. The manual plotly.js view remains available;
unsupported drag modes, linked/fixed-aspect axes, axis range widgets, multiple axes, and axis/legend-specific revisions
do not silently appear native. Figures using `scaleanchor` (including the saved heatmap fixture) now deliberately use
plotly.js until equal-aspect geometry was implemented in G52 (batch 102); unsupported linked axes still use plotly.js.

Native charts now honor `staticPlot`, `scrollZoom`, supported `dragmode` values, axis `fixedrange`, and top-level
`uirevision`. A bounded per-notebook state cache keys state by cell/output; inline and expanded charts share zoom,
legend visibility, and interaction mode. A changed or missing `uirevision` resets zoom/legend state; a stable revision
preserves ranges and remaps hidden traces by `uid` (with a conservative fallback identity).

The expanded viewer has an on-demand menu for zoom in/out, pan, rectangle zoom, autoscale and reset. The active pan or
box-zoom mode remains labeled. Inline chart dragging continues to scroll the notebook until an expanded interaction is
selected; pinch, tap inspection and contextual reset remain. Fixed axes do not change during zoom/pan, autoscale ignores
explicit axis ranges, and the menu stays in the viewer header outside the captured PNG chart layer. Static plots and
pie charts do not expose inapplicable interaction controls.

**Tests:** 15 `PlotlyFigureTest` cases cover support reasons, configuration, state revision/trace identity, fixed axes
and autoscale; `NotebookViewTest` verifies the WebView-only fallback and explanation. The full app suite passed
482 tests (480 passed, 2 opt-in tests skipped), and `assembleDebug` succeeded. Daemon/protocol tests: 156 passed.
Clippy completed with four pre-existing warnings (`tmpdir.rs` iterator use and `lib.rs` casts).
`git diff --check` passed. No tablet UI check or guest/app installation was done. The latest listed CI success remains
on `958917b`; these local changes have no matching CI run.

## 100. Native Plotly hover modes and templates (G48; 12-06; done locally)

Native hit testing now honors closest, x, y, x-unified, y-unified and off hover modes. Shared modes select the
nearest original point per trace along the requested axis; they do not interpolate or use the renderer's decimated
line geometry. Hover-info is checked against each trace type. Supported templates substitute x/y/z, name, text,
pie label/value/percent and customdata, including `<extra>`, bounded numeric formats and common UTC date directives.
Pie hover arrays/customdata follow the native renderer's existing duplicate-label aggregation. Taps and the existing
mouse/stylus hover path use the same formatter.

Figures whose hover modes, fields, data mapping or template syntax cannot be drawn faithfully keep the plotly.js
fallback, including a concise reason. Per-sample templates for aggregated histograms/boxes, custom box hover text and
unsupported format syntax deliberately fall back rather than silently showing approximate details.

**Found on second pass:** generic field validation alone could accept a field absent on a particular trace, hide its
tooltip, or format a category index as a number. The capability gate now validates fields/data by trace type, handles
missing customdata as blank, retains source-row hover data when pie labels are summed, and uses the category label.
**Tests:** 19 `PlotlyFigureTest` cases cover all hover modes, template/customdata parsing, fallback reasons, numeric
and date formatting, and pie-row aggregation. The full app suite passed 486 tests (484 passed, 2 skipped),
`assembleDebug` succeeded, and `git diff --check` passed. No tablet UI check or guest/app installation was done; the
latest listed CI run is on an earlier commit and there is no matching run for these local changes.

## 101. Native Plotly labels and text (G49; 12-06; done locally)

Native bars and heatmaps now draw `text`, `texttemplate` and generated Plotly Express `text_auto` output. Scatter
labels render when `mode` includes `text`; pie labels support `textinfo`, templates and inside/outside/auto placement.
Templates reuse G48's bounded, non-executable formatter for numeric/date data, names, text and custom data.
`uniformtext` hide/show and minimum size, scalar text-font color/size, mark-aware contrast and fit decisions are
handled in the native canvas renderer. Labels are drawn directly on Canvas, not composed as per-point UI; render work
is bounded to 600 bars, 1,200 sampled heatmap cells, and 400 scatter or pie labels.

Unsupported template fields/syntax, per-point placement, unsupported text-font styling and invalid uniform-text
policies retain the plotly.js fallback with a reason. Dense labels that cannot fit are hidden under the hide policy;
auto placement moves labels outside marks when possible. Pie label arrays retain the first source row when Plotly
aggregates duplicate labels, matching the existing hover mapping.

**Found on second pass:** the prior native-support test deliberately treated the existing `bar_text` Plotly Express
fixture as unsupported. It now verifies the generated `%{y}` template is accepted, alongside scatter, heatmap and pie
label parsing and explicit fallback cases. **Tests:** 488 app tests (486 passed, 2 skipped), `assembleDebug`, 156
daemon/protocol tests, Clippy and `git diff --check` passed. Clippy reports four pre-existing warnings in
`tmpdir.rs` and `lib.rs`. No tablet UI check or guest/app installation was done; the latest listed CI run is on an
earlier commit and there is no matching run for these local changes.

## 102. Native Plotly scientific fidelity (G52; 12-06; done locally)

Native axes now render explicit `tickvals`/`ticktext`, supported numeric and UTC date `tickformat` directives, and
tick prefixes/suffixes. Invalid values, unsupported intervals (`tick0`/`dtick`), category mismatches and unsupported
formats keep the plotly.js fallback. G50's `fixedrange` behavior remains unchanged.

The renderer preserves equal data-unit aspect for linear axes when Plotly uses `scaleanchor` with ratio 1 and
`constrain:"domain"` over the full axis domains. Heatmap colour bounds now honor shared color axes across heatmaps and
numeric scatter colors, including automatic combined data bounds, explicit `cauto:false` bounds, named reversed scales,
and showscale visibility. Unsupported color midpoints, custom color-bar styling, conflicting local/shared bounds and
non-unit or non-linear aspect constraints fall back with a reason.

Scatter markers draw per-point diameter/area sizes (`sizeref`/`sizemin`), a supported subset of symbols, and per-point
opacity. The renderer draws symmetric or asymmetric data-unit x/y error bars on scatter traces, including log-axis
endpoints, and hover templates can report source marker sizes. Other trace types or unsupported error-bar, marker,
tick or color-axis semantics retain the WebView renderer rather than silently dropping meaning.

**Found on second pass:** the heatmap fixture's equal-aspect request was previously the exact fallback case; it now
uses the measured plot rectangle instead of stretching cells. Shared automatic colour ranges include every trace
referencing that color axis. A category tick value that did not match a category is explicitly rejected rather than
being parsed into a missing tick.
**Tests:** 492 app tests (490 passed, 2 skipped), `assembleDebug`, 156 daemon/protocol tests, Clippy and
`git diff --check` passed. Clippy reports four pre-existing warnings in `tmpdir.rs` and `lib.rs`. Focused
`PlotlyFigureTest` cases cover tick labels/formatting and invalid inputs, equal-aspect sizing,
fixed and automatic shared colour bounds (including scatter/heatmap sharing), per-point marker properties, error bars,
and fallbacks. No tablet UI check or guest/app installation was done; current local changes have no matching CI run.

## 103. Native Plotly point selection (G51; 12-06; done locally)

The expanded native plot viewer offers click, box and lasso selection only when the figure has selectable scatter
markers. Click selects one point; clicking a selected point toggles it off, and clicking empty plot space clears the
selection. Box and lasso replace the selection by default; Shift adds points and Ctrl toggles/removes them. Selected
markers are outlined and unselected markers are dimmed. A clear-selection action is available in the chart controls.
Lasso tracking samples the path and caps it at 512 vertices so pointer movement cannot grow unbounded gesture state.

Selection identities pair the G50 trace identity with the original source point index, not a rendered or decimated
pixel index. Hidden traces do not contribute points while selecting, and identities survive trace reordering when the
figure preserves its trace identity and `uirevision`; missing or changed `uirevision` clears the selection with the
other local chart state. Histograms, pies and other aggregate/non-scatter traces are not selectable. No kernel event
callback is provided; that remains G55.

**Found on second pass:** the parser omits `visible:false` traces, so selected marker traces also retain their raw
source trace index for identity mapping. A trace reorder test verifies that selection follows its `uid` rather than
the current render-list position. Box and lasso tests cover original indices, outside points and nearest-point clicks;
state tests cover add, toggle/remove, clear, revision reset and reorder persistence. No tablet UI check or guest/app
installation was done.
**Tests:** 494 app tests (492 passed, 2 skipped), `assembleDebug`, 156 daemon/protocol tests, Clippy and
`git diff --check` passed. Clippy reports four pre-existing warnings in `tmpdir.rs` and `lib.rs`. Current local
changes have no matching CI run.

## 104. Native Plotly shapes and annotations (G53, part 1; 12-08; done locally)

G53 is now delivered in parts (104 shapes/annotations, 105 multiple axes, 106 subplots/facets, 107 range controls),
each keeping the plotly.js fallback for whatever it does not yet draw. This part draws `layout.shapes` of type
`line`, `rect` and `circle` and `layout.annotations` natively on cartesian charts, and paper-referenced shapes and
annotations on pies (such as the text in a donut's hole). That covers what plotly.py's `add_hline`, `add_vline`,
`add_hrect`, `add_vrect`, `add_shape` and `add_annotation` write, including their `annotation_text` labels.

Coordinates follow plotly.js: data references (`x`, `y`, the default) use the axis's dates or categories, `x domain`/
`y domain` refer to the plot rectangle and `paper` to the plotting area. Shapes have line colour/width/dash, fill,
opacity and above/below layers; data shapes are clipped to the plot. Annotations have pixel or data arrow tails,
arrowheads, anchors including Plotly's `auto` rules, shifts, alignment, font size/colour, background, border and
opacity; an annotation whose data position leaves the view is hidden, as plotly.js hides it. Data-referenced shapes and
annotation positions stretch autorange. Path shapes, shape labels, pixel-sized shapes, rotated or click-to-show
annotations, references to axes the chart does not draw, log-axis references and unknown properties keep plotly.js
with a precise reason.

**Found on second pass:** plotly.js defaults an omitted `xref`/`yref` to the first data axis (paper only without
cartesian axes), not to the paper; the parser follows that. A path shape reported an unknown property rather than its
unsupported type; type is now checked first.
**Tests:** 496 app tests (494 passed, 2 skipped), `assembleDebug` and `git diff --check` passed; no daemon code changed. Focused `PlotlyFigureTest` cases cover plotly.py reference-line,
region and annotation output, dates and categories, autorange, donut paper annotations, anchor and arrow placement,
and fallback reasons. No tablet UI check was done; current local changes have no matching CI run.

## 105. Native Plotly secondary and free axes (G53, part 2; 12-08; done locally)

The native chart now draws extra axes that overlay the main plot: what plotly.py's
`make_subplots(specs=[[{"secondary_y": True}]])` writes (`yaxis2` overlaying `y` on the right) and plotly.js's
multiple-axes layout (several y axes, some `anchor: "free"` at a paper `position` beside a narrowed x `domain`).
Overlaid x axes on top work the same way. Axes honour `domain`, `side`, `anchor`, `position` and `showgrid` (overlaying
axes draw no grid unless asked, so the main grid stays readable); margins grow only as far as labels outside the
paper need, so the space `make_subplots` leaves for the right axis is not doubled.

Underneath, the model is now per axis: each trace keeps its `xaxis`/`yaxis`, types, categories and autorange are found
per axis from its own traces, and the zoom state is a map of ranges (the old x/y view still reads the same). Bars and
boxes are grouped within one pair of axes, as plotly.js groups them, and `tonexty` fills to the previous trace on the
same axes. Zoom, pan and box zoom move every axis of the panels under the pointer, keeping fixed-range axes; hover and
point selection use each trace's own axes; shapes and annotations may refer to any drawn axis. This prepares the
subplot work of part 3.

Separate subplot panels (non-overlaying extra axes), axes overlaying an overlaying axis, auto-shifted axes, axes
traces refer to but the layout does not define, `xaxis1`-style keys and fixed aspect on extra axes keep plotly.js with
a precise reason.

**Found on second pass:** heatmaps sharing a colour axis shared one cached bitmap, so a second heatmap could be drawn
with the first one's cells; the cache is now per trace. Review found that gestures starting over tick labels no
longer moved the chart and that a pinch panned from its first finger; off-plot gestures now move the main panel
again (box zoom still needs the plot), and pinches pan from the centroid.
**Tests:** 499 app tests (497 passed, 2 skipped), `assembleDebug` and `git diff --check` passed; no daemon code
changed. Focused `PlotlyFigureTest` cases cover plotly.py's secondary-y and plotly.js's
multiple-axes output (axes, sides, free positions, domains, per-axis autorange, zoom with a fixed axis), per-pair bar
grouping and fallback reasons. No tablet UI check was done; current local changes have no matching CI run.

## 106. Native Plotly subplots and facets (G53, part 3; 12-08; done locally)

The native chart now draws several panels in one figure: what plotly.py's `make_subplots` writes (each panel its own
x/y pair with domains, `shared_xaxes`/`shared_yaxes` and `subplot_titles`) and plotly express's `facet_col`,
`facet_row` and `facet_col_wrap` output. Each panel has its own grid, ticks, titles and clipping, on the axis lines
its anchors give.

Axes with `matches` act as one: they share a type, categories (in the first-listed order across all of them) and an
autorange over all their data, and zoom, pan and box zoom in any panel move every matched axis, as facets do in
plotly.js. Unmatched panels keep their own ranges. `showticklabels: false` hides an axis's labels and the space they
would take, so inner facet axes don't push the panels apart. Annotations may be turned by right angles, which draws
px's row labels beside the right-hand column; like plotly.js, the turned box is what is anchored. Paper annotations
outside the plot, such as facet and subplot titles, now get room in the margins (at most a quarter of the chart each).
A legend entry shows and hides its whole `legendgroup`, so one colour switches in every facet; long-press "show only"
keeps the group. The colour bar spans all panels.

`layout.grid`, matches between different letters or onto overlaying axes, loops of matches, matched axes of different
types and other text angles keep plotly.js with a precise reason.

**Found on second pass:** an empty `matches`, `overlaying` or `anchor` string would have thrown in the support
check (the latter two since 105) and crashed building the outputs; they now fall back with a reason.
**Tests:** 501 app tests (499 passed, 2 skipped), `assembleDebug` and `git diff --check` passed; no daemon code
changed. Focused `PlotlyFigureTest` cases cover px facet output (matched groups, shared autorange, hidden inner tick
labels, turned row labels, legend groups), matched category axes and fallback reasons; `subplots.json` moved to the
supported list. A temporary check also drew plotly.py's `facet_col_wrap`, shared-axis `make_subplots` with titles,
and histogram, box and date facets natively. No tablet UI check was done; current local changes have no matching CI
run.

## 107. Native Plotly range slider and selector (G53, part 4; 12-08; done locally)

The native chart now draws `xaxis.rangeslider` and `xaxis.rangeselector`, as plotly.py's
`update_xaxes(rangeslider_visible=True, rangeselector=...)` writes them, completing G53. The slider sits under the
x tick labels (the x title moves below it), `thickness` of the plot high. It shows every trace over the data range
and the axis range (or its own `range`, widened the same way), with the y axes at the plot's range (`rangemode`
"match"), and shades what is outside the view. A horizontal drag moves the window, an edge handle resizes it, a
drag outside draws a new window, and a tap centres it there; matched x axes follow. A vertical drag on the slider is
left to the notebook so it still scrolls. As in plotly.js, y axes on a slider's x axis don't zoom unless the figure
sets `fixedrange: false`.

Selector buttons (`step` month/year/day/hour/minute/second/all, `stepmode` backward/todate, `count`, `label` or
plotly's default label such as "1m") take a row above the chart rather than floating over the plot, and the button
matching the view is highlighted. Steps count back from the end of the view in UTC as plotly.js does; "todate" starts
at the next whole step (one year to date starts on 1 January), and "all" autoranges.

A slider on another x axis or beside one, with the x axis on top, with y `rangemode` other than "match", or with
other properties such as fonts, and a selector on a non-date or secondary axis, keep plotly.js with a reason.

**Found on second pass:** a thick slider made the three-pass margin fit oscillate, so `thickness: 1` could leave a
blank chart; the slider height is now solved from the plot height without it. An explicit slider `range` wasn't
widened to the axis range and view as in plotly.js, so the first drag snapped the window (the widening now only
grows, as plotly.js keeps it, so the slider can't rescale under a drag after a zoom-out); and month or year steps
clamped to the end of a shorter month (31 May less a month gave 30 April) where JavaScript dates roll over (1 May).
**Tests:** 505 app tests (503 passed, 2 skipped), `assembleDebug` and `git diff --check` passed; no daemon code
changed. Focused `PlotlyFigureTest` cases cover a px range slider/selector fixture (`range_slider.json`), default
labels, fixed y axes, step and to-date maths including roll-over, slider range widening, window dragging limits and
fallback reasons. No tablet UI check was done; current local changes have no matching CI run.

## Backlog
### Open backlog (11-08)
The current lists of what's open, in two: the general backlog, and the Aardink switch's until it's complete. The older
lists below keep the history and details. "#" is the number used when showing the user these tables (G for general,
A for Aardink). "Item" is the number in the lists below, where one exists.

#### General backlog

Grouped (11-08) so that what's cheaper done together is done together; the numbers stay as they were.

| Group | # | Item | Size | Description |
|---|---|------|------|-------------|
| **1. Performance, after the flip** | G1 | 52 | Done in 84 | Memory against 250 MB budget: `225.8–236.7 MB` PSS / `360.0–370.6 MB` RSS (debug build; batch 55 was 262–290 PSS / 414–442 RSS); cached APK syntax assets/`EditorTheme`/`textMateTokenColors`/fences, bounded `closedDocuments` (8), cleared caches on empty workbench |
| | G2 | 53 | Done in 84 | Key to frame against 16 ms p95 budget: **`11.4 ms` median / `13.0 ms` p95** injected (down from `12.7 / 19.2 ms`); moved `codeEditorDescription` into `.semantics`, dropped per-keystroke `documentRevision` recomposition in `EditorArea`/`StatusBar`/`AardinkDecorations`, fast-pathed `pythonCells` & `splitLines`, cached single-copy `state.text`, and offloaded `JsonRpcConnection.send` |
| **2. Guest away** | G17 | 69 | S, the user's | Check the "guest stopped" banner with the guest stopped on purpose while connected; the rest was done in batch 57 (G14 and G5 too) |
| **3. Backends, and running without Terminal** | G13 | 65 | S–M to explore, L+ to adopt | Other backends: proot, Termux and others. Preliminary research recommends an opt-in Termux + PRoot proof of concept; adoption remains undecided |
| | G16 | 68 | Grant proven in 85; L+ to build | Bundle the image and use AVF without Terminal (not for store installs). Batch 85 verified on `SM-X930` (Android 16): `adb shell pm grant` grants both `MANAGE_VIRTUAL_MACHINE` and `USE_CUSTOM_VIRTUAL_MACHINE` (`exit=0`), `VirtualMachineManager` is on `BOOTCLASSPATH`, `getCapabilities() == 3` (protected + non-protected VMs), and `get()` succeeds from `untrusted_app` with no SELinux/hidden-API block |
| | G18 | 70 | Dropped (user, 11-18) | Mode without Terminal: local backend, ML on another machine, glibc test |
| **4. Tests and accessibility** | G9 | 22 | Done in 82 | Accessibility pass: TalkBack labels, `contentDescription`, `stateDescription`, `Role`, `heading()`, and click actions across Explorer, editor, tabs, breadcrumbs, `KeyBar`, notebooks/outputs, top bar, and status bar |
| | G10 | 23 | Done in 82 | Automated on-device tests (`scripts/on-device-tests.py`) and 16x10 golden screenshot & structural bounds comparisons (`workbench-goldens.json`, `AccessibilityAndScreenshotTest.kt`) |
| **5. Notebook outputs** | G8 | 56 | Done in 83 | Binary buffers (`buffer_paths`/`buffers`), custom comms, native `Play`/`ColorPicker`/`DatePicker`/`Image`/`Audio`/`Video` + `LinkModel`, `@jupyter-widgets/html-manager` + `anywidget` WebView host, and saved `metadata.widgets` rendering/persistence (`G3` done in 59) |
| **6. Large workspaces** | G4 | 61 | Done in 81 | Files beyond Quick Open's 20,000: daemon `find_files` (`rg --files`) wired into Quick Open when local walk truncates |
| | G7 | 55 | Done in 81 | Deep Rust projects: `findCargoManifest` resolves before `rust-analyzer` start and populates `initializationOptions.linkedProjects` |
| **7. Window and layout** | G40 | – | Done in 73 | **Subtle, purposeful animations on small UI transitions** (user, 11-17). Done in batch 73: `avf.workbench.animations` (**Smooth transitions**), shared `VerticalReveal` / `ExpandChevron`, restrained transitions across `NativeWorkbench`, `ConnectionsUi`, `ExplorerPane`, and `EditorPane`, plus Aardink `smoothScrolling` / `CursorBlinking.Smooth`. Done earlier in group 7: G23 in batch 61, G6 (57), terminal toolbar at phone width (58) |
| **On its own** | G12 | 64 | Done in 85 | Replaced Gemini CLI (`@google/gemini-cli` on Node.js) with Google Antigravity CLI v1.5.12 standalone binary (`antigravity acp --stdio`), pinned SHA-256 for `aarch64`/`x86_64`, `antigravity acp --login && exit`, legacy `"gemini"` setting migration |
| | G19 | – | Done in 81 | Debugger hover values while paused (`evaluate(context="hover")`) + Copilot partial accept word-by-word (`Ctrl+Right`) |
| | G11 | – | ? | Copilot exits after a daemon restart (watching) |
| **12. From the Aardink 0.12 review** (12-05) | G42 | Done in 95 | M | The Git diff dialog uses Aardink, with responsive layout, F7 navigation and original Git hunk actions |
| | G43 | Done in 96 | M | Visible-first semantic colours using LSP `semanticTokens/range`, with a full-file path for full-only servers |
| **13. Fewer WebViews** (user, 12-05) | G44 | done (92) | L | Plotly figures drawn natively; plotly.js stays for what isn't drawn natively. Tablet check completed in batch 97 (A22) |
| | G46 | Done in 94 | S–M | Native Plotly charts open full screen in the plot viewer and export as PNG |
| | G45 | Done in 94 | S–M | Plain Markdown file preview uses the cells' native renderer; HTML fallback remains |
| **14. Native Plotly follow-ups** (research, 98) | G50 | Done in 99 | M | Honest capability/fallback reporting, supported interaction config, identity/revision-based state across updates and expanded view; template defaults remain scoped for later fidelity work |
| | G47 | Done in 99 | M | On-demand expanded toolbar for zoom/pan/rectangle zoom, autoscale and reset; fixed axes, scroll arbitration, keyboard-accessible controls excluded from PNG export |
| | G48 | Done in 100 | L | Closest/x/y/unified/off hover; trace-specific hover-info and supported Express templates/customdata with bounded numeric/date formatting; unsupported semantics retain plotly.js |
| | G49 | Done in 101 | L | Native bar/heatmap/scatter/pie labels, generated `text_auto` attributes, text templates and info, placement, contrast, fit policy; reuses G48's formatter |
| | G52 | Done in 102 | L | Native explicit ticks/formatting/units, linear equal-aspect axes, shared heatmap/scatter colour bounds, scatter marker size/symbol/opacity and data-unit error bars; unsupported combinations retain plotly.js |
| | G51 | Done in 103 | L | Expanded native scatter click/box/lasso selection, original trace/point IDs, selected styling, Shift add/Ctrl toggle and clear; no kernel callback |
| | G53 | Done locally (104–107) | L+ | In parts: shapes/annotations (104), overlaying and free axes (105), subplots/facets (106), range slider/selector (107); needs a tablet UI check; unsupported variants keep the WebView with a reason |
| | G55 | – | L+ | Later: native FigureWidget comm/events and Python linked-chart callbacks; depends on G51 event identities, separate from saved MIME figures |
| | G54 | – | M to assess; L to extract | Later: standalone Compose chart library with separate Plotly adapter; after G47-G52 state/interaction/event contracts stabilize |
| | G41 | Done in 76 | S | **Zero-download syntax highlighting via `com.aardarch:aardink-languages:0.10.0`** (user, 11-17). Done in batch 76 (with stability pass): wired `BuiltInLanguages` (20 languages, `PlainText` excluded) ahead of `tm4e` + Open VSX Grammar Packs (with `languagePackOffer` quiet for built-in files and `(built in)` noted in the pack picker), added `BuiltInSemanticTokenizer` (`lastRawResult` `ScanCache` preservation) while keeping `LanguageConfiguration` (`A14`) disabled, keyed Markdown side-preview editors by path, and mapped `SyntaxPalette` (`classic` / `materialYou`), `HighContrast` font styles, and `EditorThemeParser.fromJson` (imported JSON themes) onto Aardink `TokenType` entries |
| **8. First run and connections** | – | – | – | Done in batch 61 (G22): the status in the chip, a calm banner, the Connections dialog. The request was: Rework the first run, setup, connection management and the offline experience (user, 11-09). The red banner when the guest is away is alarming while the app is still usable offline: say it calmly. The connection chip shows the whole status; a tap opens one dialog to choose a connection, create new ones (tablet guest, computer), and troubleshoot (port forwarding, guest stopped, pairing again). Builds on R7's Get started card and Connect-leads-to-setup |
| **9. Files in and out of the app** (user, 11-09) | G24 | – | Done in 62 | **Explorer's selection, with an action bar below.** The multi-selection exists (Ctrl+tap, Shift+tap, Select in a row's menu) but only drag and drop uses it: while something is selected, a bar under Explorer with what applies to all of it (share, download, copy path, move, delete, clear the selection), and an easy way in by touch (long press). The other items' actions go there |
| | G25 | – | Done in 62 | **Share files out of the app**: a file, or the selection, through Android's share sheet (from Explorer's row menu and the selection bar, and an editor tab's menu). The guest's files are read into a cache and offered through a FileProvider; folders zipped (G27's option). Today only a plot can be shared |
| | G26 | – | Done in 62 | **Share the editor's selection**: the selected text (in a file, a cell, an output) through the share sheet, from the editor's context and touch menus and the command palette |
| | G27 | – | Done in 62 | **Download to the device's storage**: files or folders from Explorer to a place the user picks (Android's file picker), kept there; the option to zip them into one archive (a setting for the default). Progress and the size before starting, as large folders come from the guest over the connection |
| | G28 | – | Done in 62 | **Import into Explorer**: files or a whole folder from the device (Android's file picker) into the folder chosen in Explorer, with replace or keep both on name clashes. Builds on receiving shared files (the share sheet into the workspace) and Open from device |
| **10. Beyond the tablet's guest** (user, 11-09) | G29 | – | Done: (a) 64, (b) 66, (c) 67 | **Fully usable offline, without a guest** (user: "where possible"). Done: (a) **a device folder as the workspace** (Android's folder picker: Documents, a synced folder), with Explorer, tabs, editing, Quick Open, find and replace in files done in the app and saves straight to the device (batch 64); (b) **"Keep available offline"** for a guest folder: all of it copied to the device and synced back with conflict checks, beyond today's copies of opened files (batch 66); (c) what already needs no guest, made whole: colours, snippets, previews (Markdown, SVG, images, hex), notebooks edited with their saved outputs and no kernel (batch 67). What can't be without some machine: language servers, debuggers, kernels, terminals, Copilot and the agents (they run in the guest). Later, research: a Python kernel in the browser engine (Pyodide in a WebView) for notebooks (L+). Overlaps G18 |
| | G30 | – | Done: (1, 4) 63, devices 65, (2, 3, re-pair) 68, fixes 69 | **The daemon reachable over the internet.** Done: Tailscale (`--tailscale`), device tokens, revoking, attempt limits, and the connection log (batch 63); paired devices listed and revoked from the app (batch 65); Cloudflare Tunnel with public TLS (`quirecode-daemon pair --tunnel`, `fp=public`), router port forwarding guide, and replacing a device's earlier pairing when it pairs again (batch 68; by its old token since batch 69, not by name) |
| | G31 | – | Done in batch 68 | **Linux Terminal stopped forwarding the guest's port when the tablet's Tailscale VPN came on** (batch 63's live test): Troubleshoot now probes `GET /health` over the open socket (`probeDaemonPort`) to tell `"Port 127.0.0.1:19870 is open, but nothing answers through it"` apart from a refused port, and both the app and `docs/HOSTING-THE-DAEMON.md` explain force-stopping Linux Terminal and excluding it in Tailscale's App Split Tunneling |
| **11. Connections, guided** (user, 11-10) | G33 | Done in 70 | M | **Every connection's kind, clearly.** Three places to work: this tablet's guest, a computer (on the same network, over Tailscale, through a tunnel), and this device alone (device folders and kept-offline folders, no connection at all). The Connections dialog groups them by kind. Each row shows its route (Wi-Fi, Tailscale, tunnel, adb or SSH), its state and when it was last used. Working on this device by choice is a state of its own (the chip says "On this device"), not an error. Each connection gets its own auto-connect, and the order to try them in (the guest first, then a computer). Settings: that order, and auto-connect per connection |
| | G34 | Done in 70 | M | **Recent folders remember their connection.** Each entry keeps the connection it was opened through and its kind. Welcome and Open Folder show it ("Projects · Linux guest", "api · work-pc over Tailscale", "Notes · this device"). Opening an entry from another connection switches to it, asking first when something is unsaved or running. A deleted connection's entries go. Kept-offline entries still open without one. Per-folder state is keyed by connection and path: the tabs of the last session, the kept-offline list and the copies. Today two machines that both have `/home/droid/Projects` share them. Older entries are mapped to the connection they were last seen on. Overlaps G33 (one model) |
| | G35 | Done in 74 | M–L | **A guided "Add a connection": the best setup for what the user wants.** Done in batch 74 (`ConnectionWizardDialog` / `ConnectionGuide.kt`): asks where code runs and where it is used from, ranks guest / LAN / Tailscale (with live installed + VPN check and Play Store/app links) / Cloudflare Tunnel (with decryption trade-off note) / router port forwarding (last resort warning), shows Linux and Windows (WSL2) commands with copy/share, and pairs via clipboard or QR |
| | G36 | Done in 74 | S–M | **No typing the connection string.** Done in batch 74: `quirecode-daemon pair --remote` and `--tunnel` print a terminal QR code (`qrcode`), `QrScannerDialog` scans normal or inverted QR codes with CameraX + ZXing (`CAMERA` requested only when tapped), and `PairingInputSection` detects valid `avf://` strings on the clipboard |
| | G37 | Done in 75 | M | **One computer, several routes.** Done in batch 75: daemon `pair` supports repeatable `--remote`, `--tunnel`, and `--all` (LAN IP + `tailscale ip -4`) producing `avf://...&alt=...&tunnel=...`; profiles store fallback routes and `preferredRoute` (`Auto` / `Wi-Fi` / `Tailscale` / `Tunnel`) with automatic pairing/connect failover, active route in the top-bar chip, Fallback routes & Preferred route in `ConnectionEditorDialog`, and per-profile `Preferred route` in Settings → Guest |
| | G38 | Done in 71 | S | **Checks that know the route**: Troubleshoot says what's wrong for the route in use. A Tailscale address while the tablet's VPN is off: "Turn on Tailscale". A home network address on mobile data: "You're away from home: use Tailscale" (G37). A tunnel: check `cloudflared` on the computer. The guest's "stopped forwarding" banner only shows when the port is open but nothing answers (`probeDaemonPort`), not when nothing listens at all (it showed with the VM off in batch 69) |
| | G39 | Done in 71 | M–L | **Workspace-first, recoverable connection behavior** (user, 11-15). Keep the last folder and the connection that owns it as the app's primary context. If the user is working offline, discovering another daemon must not silently connect to it or replace that context; determine whether auto-connect should follow the last folder/connection. Treat a lost connection as a recoverable workspace state: offer an explicit reconnect (including after closing and reopening), keep the current folder and activity context where possible, and ask before reconnecting, switching workspaces/connections, or closing in a way that would discard or interrupt that context. Design the lost-connection and app-restart flow together; don't assume an interruption can preserve live processes |
| | G32 | Done in 75 | S–M | **Cloudflare Access in a connection.** Done in batch 75 (from batch 69's review): profiles store encrypted `AccessCredentials` (`CF-Access-Client-Id` / `CF-Access-Client-Secret`), sent on pairing, WebSocket connections, and `probeDaemonPort`; editable in `ConnectionEditorDialog` and `PairingInputSection` / `ComputerPairingDialog`, with setup steps documented in `docs/HOSTING-THE-DAEMON.md` |

Why these groups:
1. Most of the memory and the frame time is the editor's. Tuning sora's would be thrown away, so both wait for the flip (A5),
   whose measurements become their starting point.
2. One state machine: the guest stopping or being killed (phantom limit), offline copies, Recent, deleted files. One
   walkthrough on the tablet with the guest stopped finds them all.
3. One question: what the app runs on when Terminal's VM isn't there. One exploration and one write-up, then a decision.
   (G15, a VS Code port, was dropped by the user on 11-08: won't do.)
4. The accessibility pass labels the UI, and automated tests find things by those labels: doing the labels first makes the
   tests cheaper and keeps them stable.
5. Both are notebook outputs, in the same code and checked with the same notebooks.
6. Both are about big folders on the tablet (indexing, walking, memory), checked with the same large workspace.
7. Both are window size and placement, checked by resizing the same window.
8. One flow, from the first launch to a lost connection: designing the chip, its dialog, setup and offline together keeps
   one voice and one place for every connection question.
9. One way between the guest and the device in both directions: the selection bar is where the actions live, and sharing,
   downloading and importing share the file picker, the cache, zipping and progress. One pass with the same test folder
   checks them all.
10. Both are about working without the tablet's guest: with no machine at all, or with one far away. The connection
    work of group 8 (the chip, the dialog) is where both show.
11. One model of where work happens (a connection's kind, its routes, the folders opened through it) underlies the dialog,
    Recent and the setup guide. Batches 70, 71, 74, and 75 completed group 11 (`G33`–`G39` and `G32`).

#### Aardink switch backlog

Until Aardink replaces sora: the remaining phases of the [plan](AARDINK-SWITCH-PLAN.md), which has the details, and
what the switch is waiting on. Phases 0–7 are done (batches 42–57: sora was removed in 57), on Aardink 0.12.1 (bumped in 90; 0.10.0 in 72, native `0.10.0` features adopted in 73; switched on 0.9.0 in batches 45–57); A1 was phase 3, A7 concluded 11-17, and
A2, A3, A4, A8, A16, A17 and A19 were done in batches 47–54, and A5's checks in 55.

| Group | # | Item | Size | Description |
|---|---|------|------|-------------|
| **A. The flip, then sora out** | A7 | 43 | Done (user, 11-17) | Try the Aardink engine on the Book Cover itself, and the on-screen keyboard (concluded 11-17). A5 and A6 are done (batch 57) |
| **B. Popups at their line** | – | – | – | Done in batch 54 (A19): the workbench's cards at their text from Aardink's geometry; A9 would replace the reflection |
| **C. Asks to Aardink, filed together** | A9 | 71 | S to ask | Public text positions: Next Edit's card, the peek and our suggestion list at their line. Drafted |
| | A13 | 77 | S to ask | The completion list at the caret on Android with a hardware keyboard; our list stands in (batch 51). Drafted |
| | A10 | 72 | S to ask | Gutter icons and taps (real breakpoints after the bars). Drafted |
| | A11 | 73 | S to ask, drafted (61) | Samsung's keyboard: Enter, Shift+arrows, and words composed even from a hardware keyboard; our workarounds go when it's fixed. Also its on-screen Enter (batch 59): in a file it only took the word suggestion, in a cell it left the cursor before the new line |
| | A14 | 75 | S to ask, drafted (61) | `LanguageConfiguration` can't load on Android (regex); ours reads the files meanwhile |
| | A15 | 76 | S to ask, drafted with A18 (61) | Typing over auto-inserted closers; ours does it for hardware keys |
| | A18 | – | S to ask, drafted with A15 (61) | Backspace back to a tab stop in leading spaces (VS Code's `useTabStops`); ours does it for hardware keys (batch 53) |
| **E. After sora is out** | – | – | – | A20 done in batch 59: notebook cells in Aardink (`avf.notebook.cellEditor`, the text field kept as a choice); the hover card and find's matches in them in batch 60 |
| **D. Each release** | A12 | habit | S per release | Review each Aardink release against the plan and these lists, bump the pin, recheck (plan, "Release reviews"); with A19, check its reflection still works. Last: 0.12.1 in batch 90 |
| | A21 | Partial (93) | S, the tablet | Goldens, Git change lane, fast swipe (#56) and the A19 hover card passed. Remaining: physical S Pen handwriting |
| | A22 | Done in 97 | S, the tablet | Chart pinch/reset, plot-heavy scrolling and large-file responsiveness passed. A paired single-worker comparison recorded 994 native and 1,088 plotly.js frames (p95 12 vs 13 ms); PSS was 290,015 vs 314,733 KB. One short run is indicative, not a general performance claim |

Why these groups:
* A: A7 is the first day of A5's daily use, and A6 follows the period the user picks. The general backlog's group 1 starts
  from A5's measurements.
* B: done (batch 54); A9 replaces its reflection when it ships.
* C: all drafted (batch 61, six drafts: A15 and A18 are one); the user posts them. A15 and A18 could be one issue
  ("typing as VS Code does"), A9 and A13 cross-reference each other, and A11 now has the composing finding.
* D: A19 adds a check to every release review.

Watching, on Aardink's side: the hitch as a gesture starts (0.10 added JVM/Android CI perf gates, a `:sample` baseline profile, and fixed partial highlighting re-scanning the whole document for line starts; needs tablet gesture recheck), saved view state (1.0),
and Samsung's keyboard composing words even from a hardware keyboard (batch 52).

Loose ends: placed in the groups above (11-08).

#### Release backlog (first release)

**Status (11-22):** The sanitized repository is public and the original archive remains private. `v0.1.0` is tagged and
the public release is available; CI, the signed dry run and the tag-triggered release workflow passed. Batch 89 verified
guest migration/pairing and screenshot goldens. Trademark clearance was confirmed by the maintainer, and `main` is
protected. The remaining general/Aardink backlog, including G17, is separate from the published release.

Decisions and options are in [RELEASE-PLAN.md](RELEASE-PLAN.md). The user-selected 0.1.0 scope shipped on 11-22.
R2–R13's release gates are complete; the remaining general and Aardink backlog stays in the lists above for future
work. The original request, registered 11-08, was: "let us think about releasing… items in the backlog I don't want
to sweep under the rug… we have to polish the app for an initial release cycle".

| Group | # | Size | Description |
|---|---|---|---|
| **1. Decide** | R1 | Decided 11-08; its batch done (57) | 0.1.0 follows batch 57: A5, A6, A7, G20, G6 and the whole of group 2 (G14, G17, G5 and its loose ends) |
| | R2 | Done (58); rebranded in 86–87; clearance confirmed 11-22 | **Nookra IDE**, app id `io.github.kinteshi.nookraide`, Collected fragments icon; daemon `nookra-daemon` (`nookra.service`, `~/.config/nookra`); repository `Kinteshi/NookraIDE`. |
| | R3 | Done (58) | Licence **Apache-2.0**: LICENSE and NOTICE, Cargo changed, notices generated from what ships and shown in Settings > About |
| **2. Build and ship** | R4 | Done (58) | Release builds: version from the tag, signing from the environment, R8 (25 MB); the user's release key, checked by CI's dry run |
| | R5 | Done (58) | CI and releases (GitHub Actions): tests, notices check, daemon for the guest and hosts, signed APK, checksums, release from a tag; notes in docs/releases/ |
| | R6 | Done (58) | The app compares the guest daemon's version with its own and offers to update it, keeping the pairing |
| **3. Polish** | R7 | Done (58) | First run and setup: what's needed (Android version, Linux Terminal, AVF), Set up guest, pairing, offline; a README for users, apart from the specs |
| | R8 | Done (58) | Material You pass: cards, dialogs and banners consistent (as the large-file banner wasn't), empty states, phone width (the terminal toolbar loose end) |
| | R9 | Done (58), checked on the tablet | Diagnostics for bug reports: a Copy Diagnostics command (versions, device, guest state, recent errors); no telemetry |
| | R10 | Done (58) | Out of the release: the aardink-lab module, debug probes, Track A's leftovers (SPEC.md, the untracked `android/`), developer docs kept apart from users' |
| **4. The repository** | R11 | Done (58); protection and release completed 11-22 | This branch became the definitive `main`; the other branches and trials (old `main`, the four `agents/*` on GitHub) were scrapped after a check of the history for secrets; `main` is protected and `v0.1.0` was released |
| **2. Build and ship** | R12 | Done (88) | Pin the expected release certificate SHA-256; do not upload signed pre-release artifacts from a public dry run |
| **4. The repository** | R13 | Done 11-22 | `main` requires pull requests, strict CI checks and resolved conversations; admins are included, force-pushes and deletion are blocked, and approvals are optional |

Why these groups: 1 sets the scope and the name, which everything else is labelled with; 2 is one pipeline, built once; 3 is
one pass through the app as a new user meets it.

To investigate (user, 10-28):
* (Done in batch 16, with a notebook-side finding.) Plotly figures updating in place (a private notebook: `plot_handle =
  display(fig, display_id=True)`, then `plot_handle.update(fig)` per epoch). First look: the
  Jupyter bridge maps `update_display_data` to a new `display_data` output and drops
  `transient.display_id` (`guest/tools/avf-jupyter-bridge.py`, `to_nbformat_output`), so each
  update most likely appends a new output instead of replacing the one with that id: an app
  bug, not the notebook's. Check on the tablet, then keep display ids on outputs and replace by
  id (also `clear_output(wait=True)`).
* (Done in batch 21, except widgets.) Cell outputs drawn with Material You elements and interaction: native tables for DataFrames
  (sortable, scrollable, theme colours) instead of an HTML WebView, collapsible/expandable
  outputs, copy and clear actions, maybe widgets later. Decide what stays a WebView (Plotly).
* (Done in batch 19.) A tree view in Explorer (expandable folders in place, VS Code style) instead of one level at a
  time; check what exists today.
* (Done in batch 19.) Problems in the editor itself (user, 10-28): squiggly underlines in the problem's severity
  colour on the exact range, a hover/tap tooltip with the message, source and code (and its
  quick fixes), and gutter/scrollbar markers; plus "appropriate additional linting": e.g. ruff
  rule selection, ty/basedpyright strictness and TypeScript checks exposed as settings, unused
  code shown faded, deprecated code struck through (LSP diagnostic tags). First look: the editor
  shows no diagnostics today (they only reach Problems and the Outline); sora-editor 0.23.6 has
  built-in support (`DiagnosticsContainer`, `DiagnosticRegion`, `DiagnosticDetail` with
  quick fixes, `setDiagnosticIndicatorStyle`, a diagnostic tooltip window), so the underline
  part is likely S-M.
* (Done in batch 18.) Outline from problems: can diagnostics feed the Outline (problems grouped per symbol, markers
  next to outline entries) or a problems-by-file tree.
* (Done in batch 22.) Open different workspaces, folders or projects: today the workspace is the daemon's root
  (`AVF_WORKSPACE_ROOTS`, ~/Projects). Needs an Open Folder flow, recent workspaces, and the
  daemon's roots/permissions model (several roots or switching the root).

* (Done in batch 21.) Sticky notebook cell headers and toolbar (user, 10-28): in a tall cell, its header (execution
  count, language) and toolbar (run, and the cell actions) stay pinned at the top of the
  notebook view while the cell scrolls, so the run button doesn't scroll away; like VS Code's
  sticky cell toolbar. First thoughts: NotebookEditor is a LazyColumn of cells, so this needs an
  overlay for the topmost partly visible cell (from `firstVisibleItemIndex` and its scroll
  offset); evaluate a setting.
* (Done in batch 21.) Notebook cell statistics (user, 10-28): each code cell shows how long its last run took and
  how it ended: done, in progress (queued or running, with a live timer) or failed; like VS
  Code's status mark and duration under the cell. First look: cells already track `running`
  and `queued` (NotebookModel) and the execute reply carries `status` ("ok"/"error"), so this
  needs a start time and duration per run, a failed state, and a small status row; maybe keep
  the timing in the cell's metadata (JupyterLab's `execution` timestamps) so it survives a
  reopen. Evaluate a setting (show run statistics). Likely S-M.
* (Done in batch 28.) Next edit suggestions (user, 10-29): Copilot proposes the next change near or away from the
  cursor, based on the edits just made, as VS Code does
  (`github.copilot.nextEditSuggestions.enabled`). The suggestion is shown as a diff in place
  (removed text struck through, new text beside it) or as a gutter arrow when it is elsewhere
  in the file. Tab jumps to it, then accepts it; Escape dismisses it. Not looked at yet: whether
  copilot-language-server offers it over LSP (open-source editor plugins use a
  `textDocument/copilotInlineEdit` request) and what the account allows. It needs a diff
  decoration in sora, and a setting (on by default when Copilot is signed in). Likely M-L.
* (Done in batch 27.) Syntax colours on demand for more languages (user, 10-31): opening a SQL file (or Rust, Go,
  TOML, …) should colour it. Today only Python's grammar ships with the app; other files are
  coloured only if a .vsix with their grammar was imported by hand (Settings → Import VS Code
  theme takes .vsix files and loads the TextMate grammars in them). First look: Open VSX
  publishes VS Code's built-in language extensions under the `vscode` namespace (e.g.
  `vscode/sql` 1.95.3, MIT grammars, ~50 KB each), and the app already installs a .vsix into
  asset-packs and registers its grammars by file extension. So: a map from file extension to
  extension id (built-ins first; an Open VSX search for the rest), an offer in the editor when a
  file has no grammar ("Colour SQL files? Downloads vscode.sql from Open VSX"), download with
  checksum, install, and re-colour open tabs. A setting to ask, always fetch, or never; an
  "Installed languages" list in Settings to remove them. Not the Microsoft Marketplace. Likely M.
* Refactor: replace sora-editor with Aardink (user, 10-28). **Decided (user, 10-28): it will be
  done, for the licence (Apache-2.0 instead of sora's LGPL-2.1).** Planning started 11-04 (user):
  [AARDINK-SWITCH-PLAN.md](AARDINK-SWITCH-PLAN.md), where Aardink is built beside sora behind a setting. Revisited
  11-04 against 0.8.0 (`docs/native-editor-evaluation.md`, "Revisit 2026-11-04").
  * Recorded, not gates (user, 11-04: "not an impediment"). Release build, one editor, 10,000 lines, 0.8.0:
    1. Memory: 430-502 vs sora's 136-152 MB before scrolling, 121-140 vs 140-142 MB after, with Aardink's own grammar. In
       batch 42 that peak turned out to be its declarative tokenizer: with our TextMate adapter 77-79 vs 107-115 MB (smaller window).
    2. Scrolling: p95 12 ms, as sora (p99 17 vs 12); 23-24 missed deadlines of ~1,600 against 1 of ~5,000, from two
       slow frames (18-50 ms) at the start of each gesture.
  * What the switch needs:
    3. (Delivered in 0.9.0, 11-08: ghost text, inlay hints, code lens, semantic tokens, Markdown hover.) Was: planned for 0.9. The app draws
       the first three as overlays on sora, but Aardink gives no pixel position for a line or caret
       (`ViewportInfo` has only scroll offsets and line numbers), so that route is closed too.
    4. Breakpoints: `DecorationStyle` has only a coloured gutter bar, and the host gets no gutter tap.
       Icons and taps aren't on its roadmap, so this needs asking upstream, a fork or a different design.
    5. Keyboards: our own pass with the Book Cover (ABNT2 dead keys), Gboard and Samsung's keyboard. Batch 43 did it
       with a virtual ABNT2 keyboard and found the Samsung issue (worked around; still in 0.9). The user's own check is left.
    6. (Done in batch 44.) TextMate: our adapter works with VS Code grammar packs and imported themes. Possible now: the
       `IncrementalTokenizer` interface and `NamedTokenType` scopes are public. It adds tm4e (EPL-2.0).
    7. (Done in batch 42.) `minSdk`: Aardink needs 26; the app is on 34.
  * No longer blockers (0.7, 0.8): change and selection events, commands and keybindings as data,
    decorations (paused line, conflict tints, symbol and find highlights), folding with the Ctrl+K chords,
    Material 3 and VS Code themes, pinch zoom, bracket pair colours, the `setText` data-loss risk (0.6.3).
  * Accepted risks: a minor may break the API until the 1.0 freeze (0.7 to 0.8 needed no lab change), one
    main author (Apache-2.0 allows a fork), no saved view state until 1.0 (scroll and folds per tab are
    ours to keep), highlighting off above 2 MiB (`plainTextFallbackChars`; the paged view stays).
  * Effort if done: still XL, about 2-3 weeks of batches, with fewer unknowns:
    * (Done in batch 20.) Route the controller's 29 direct `editorView` uses through
      `EditorSurface`. An Aardink switch now replaces `SoraEditorSurface` and the editor pane.
    * A Compose editor pane in place of `NativeCodeEditor` and sora's view: keys, IME, the app's window-level
      key routing (L; M-L now that its commands and bindings are data).
    * The TextMate tokenizer adapter on tm4e (L).
    * Completion onto `LanguageService` in place of `SoraCompletion.kt` (M). Added since 10-28.
    * Themes mapped to `EditorTheme` (S-M; was M).
    * Semantic colours through the adapter or 0.9's layer; built-in bracket colours replace
      `BracketColorizer.kt` (M; was M-L).
    * Problems onto its diagnostics; folding onto `FoldingProvider`, dropping our two Java files in sora's
      package (S-M).
    * Overlays drawn over the code since 10-28: inlay hints, code lenses, ghost text, notebook-style `# %%`
      cells, fold arrows, conflict actions (M, needs 0.9 or positions).
    * Breakpoints (blocked, see 4). The large-file view (S), and tests and tablet checks (M).
  * Gains: Apache-2.0 (settles the open LGPL question), Compose-native, and built-in
    find/replace, minimap, sticky scroll, multi-cursor, snippets, overview ruler and breadcrumbs. Notebook
    cells could share the same editor.

Candidates from the spec review (10-29; `docs/NATIVE-ANDROID-IDE-SPEC.md` against the app).
Not picked yet. Effort: S about half a day, M about a day, L several days.
* Editor and language intelligence (spec 4.2):
  1. (Done in batch 23.) Signature help: parameter hints while typing a call (`textDocument/signatureHelp`). S-M.
  2. (Done in batch 23.) Document highlights: other uses of the symbol under the cursor. S.
  3. (Done in batch 24, at the line end.) Inlay hints: inferred types and parameter names, with a setting. M.
  4. (Done in batch 25.) Quick Open prefixes as in VS Code (`@` symbols in the file, `#` workspace symbols, `:`
     line, `>` commands). M.
  5. (Done in batch 34.) Snippets: VS Code snippet files from asset packs, and LSP snippet completions with tab
     stops. M-L.
  6. (Done in batch 23.) `files.trimTrailingWhitespace`, `files.insertFinalNewline`, `editor.formatOnPaste`. S.
  7. (Done in batch 31, with a folding layout for sora.) Code folding (LSP folding ranges or indentation). M. Checked in batch 25: sora 0.23.6
     can't hide lines, so this waits for the Aardink switch.
  8. (Done in batch 24.) Markdown preview for `.md` files (toggle or side by side). M.
  9. (Done in batch 25.) Image viewer for image files (zoom, pan; SVG too). S-M.
  10. (Done in batch 24; not checked by touch.) Pinch to zoom the editor font, persisted. S.
* Workbench:
  11. (Done in batch 27.) Replace across files in Search, with a preview and per-match accept. M.
  12. (Done in batch 27.) Explorer decorations: Git status colours and problem badges on files and folders. S-M.
  13. (Done in batch 25.) Tabs: preview tabs (a single tap opens a replaceable tab) and pinning. S-M.
  14. (Done in batch 27.) Git: a merge-conflict helper (accept current/incoming/both on conflict markers) and a
      side-by-side diff. M-L.
  15. (Done in batch 25.) Ports view: the daemon's detected listening ports, opened in the browser. M.
  16. (Done in batch 27; find lists lines, the library can't scroll to them.) Terminal: links (file:line opens in the editor, URLs in the browser) and find in
      scrollback. M.
* Notebooks (spec 5.9):
  17. (Done in batch 27.) ANSI colours in outputs (they are stripped today) and clickable traceback lines. S-M.
  18. (Done in batch 28.) More output types: `image/svg+xml`, `application/json` as a tree, `text/latex` (KaTeX). M.
  19. (Done in batch 28.) Cell reordering by drag, and undo for a deleted cell. M.
  20. (Done in batch 26.) Variable explorer (`%whos`-style, opening DataFrames in the native table). L.
  21. (Done in batch 28.) Interactive window: run `# %%` cells of a `.py` file in a kernel. L.
* Device and quality (spec 10, 11):
  22. (Done in batch 27.) Launcher shortcuts for recent folders, and "Open with" for code files from other apps. S-M.
  23. (Done in batch 28.) Touch modifier bar (Ctrl, Alt, Tab, Esc, arrows) above the soft keyboard. M.
  24. (Done in batch 37: measured; see 52, 53, 54.) Measure the spec's budgets on the tablet (cold start, RSS, keystroke latency, a
      200-cell notebook). S-M.
  25. (Done in batch 35.) Debugging extras: conditional and log breakpoints, watch expressions, `launch.json`. M.
* Left out on purpose: multi-cursor (sora is single-cursor; comes with the Aardink switch),
  split editor groups and the 3-way merge editor (L, little use on a tablet), tasks.json
  (L, the terminal covers it), MCP and other AI providers (Copilot only, by the user's choice).

Spec review (11-01, after batch 28; `docs/NATIVE-ANDROID-IDE-SPEC.md` against the code). Gaps
not listed above, found by reading the code, not by use. Effort: S about half a day, M about a
day, L several days.
* Editor:
  1. (Done in batch 29.) Completion as you type: today language-server completions come only from Ctrl+Space, in a
     palette dialog. Wanted: sora's completion window at the cursor fed by the server, with
     kinds, documentation, `additionalTextEdits` (auto-imports, not applied today), commit
     characters, `completionItem/resolve`. Setting: `editor.quickSuggestions`. M-L.
  2. (Done in batch 29; in-selection without a shaded scope.) Find widget: an inline bar instead of the Find dialog, with regex, match case, whole word,
     in selection, preserve case, previous match, match count and all matches highlighted. M.
  3. (Done in batch 32.) Go to Type Definition, Implementation and Declaration; a real Peek (today it jumps); call
     hierarchy. M.
  4. (Done in batch 30.) More edit commands: join lines, transpose, sort lines, upper/lower case, expand/shrink
     selection (LSP `selectionRange`), format selection. S-M.
  5. (Done in batch 30.) LSP extras: code lens (reference counts), linked editing (HTML tags), `$/progress` in the
     status bar (indexing). M.
  6. (Done in batch 30.) Indentation detection from the file's content (`editor.detectIndentation`). S.
  7. (Done in batch 32.) Hex view for binary files. M.
* Languages:
  8. (Done in batch 34; Taplo checked, the others not yet.) Language servers beyond Python and TypeScript/JavaScript, offered on demand like syntax
     colours: rust-analyzer is in the guest catalog but not wired in the app; Go (gopls), C/C++
     (clangd), Bash, YAML, JSON, TOML (taplo), Markdown (marksman), Dockerfile and SQL aren't in
     the catalog. A generic LSP client per language, catalog entries, an install offer. L.
  9. (Done in batch 32.) Language intelligence in notebook cells (diagnostics, hover, go to definition) through ty
     over the concatenated cells, as the Copilot mirror already does. M-L.
  10. (Done: Seti in batch 31, imported VSIX icon themes in batch 32.) File icon themes from imported VSIX packs (kept but not used today). S-M.
* Workbench:
  11. (Done in batch 30.) Undo after deleting a file (the daemon's trash can restore it; the spec asks for a 10 s
      Undo). S.
  12. (Done in batch 30.) Explorer: multi-select, drag to move, Open Editors section, `files.exclude`, compact
      folders. M.
  13. (Done in batch 34.) Source Control: stage and discard per hunk from the diff, stash, history (log) view,
      blame toggle, file timeline. M-L.
  14. (Done in batch 32; copy on select checked in batch 34.) Terminal: split, rename, profiles (zsh, tmux), shell-integration marks (jump between
      commands, exit status), copy on select. M.
* Notebooks:
  15. (Done in batch 29.) Markdown cells rendered fully: tables, links, images (attachments), code blocks and
      LaTeX math (`$…$`, KaTeX as in outputs). Today headings, bullets and inline styles only;
      commonmark is already in the app. M.
  16. (Done in batch 34.) Raw cells: the model reads them, but the cell toolbar switches only Code and Markdown. S.
  17. (Done in batch 30.) Find and replace across a notebook's cells, and a notebook outline (headings). M.
  18. (Done in batch 29.) Plot viewer: an image output full screen with pinch zoom, save and share. S-M.
  19. (Done in batch 30.) Data viewer: filter rows and page past the first rows. M.
* Debugging:
  20. (Done in batch 35: Set Value, inline values, attach to debugpy --listen, Node.js; codelldb and attaching by process id left.) Set a variable's value, inline values in the editor, attach to a process, more adapters
      (codelldb, js-debug). M-L.
* Device and quality:
  21. (Done in batch 30.) Share-sheet target (text or files into the workspace), a Quick Settings tile, haptics for
      latched modifiers and breakpoints. S-M.
  22. Accessibility pass (TalkBack labels for the editor, tree and outputs). M.
  23. Instrumented tests and golden screenshots (spec 12; the app has unit tests only). L.
  24. (Done in batch 32; the off-screen chip checked in batch 34.) Batch 28 leftovers: the next-edit card can sit under a problem tooltip; the off-screen
      chip and the Interactive window's export weren't checked on the tablet. S.
* Pointer (registered 11-01, user: "I don't know if they should be appearing, but at the moment they are not"):
  25. (Done in batch 32.) Tooltips on hover with a mouse or touchpad, as VS Code shows them. Today none show: the
      app has no TooltipBox; about 66 icon buttons have a label (contentDescription) only for
      TalkBack. Wanted: Material 3 plain tooltips on hover (and long press) for icon buttons in
      the activity bar, toolbars, the find widget, the notebook and cell toolbars, Explorer and
      the status bar, with the keybinding where one exists ("Find Next (F3)"). And the editor's
      hover: the language server's hover card (type, docs) and problems after resting the
      pointer on a symbol (`editor.hover.enabled`, `editor.hover.delay`), as Ctrl+K Ctrl+I shows
      it now. Check how the Book Cover touchpad's hover events arrive (a `hid` test mouse moved no
      pointer on 10-29). Setting for the editor hover. S-M.
* Found in batch 32 (11-02):
  26. (Done in batch 33.) Notebook language intelligence uses the workspace's interpreter (ty's environment), not the
      notebook's kernel: imports the kernel has (pandas) show as unresolved. Point ty at the
      kernel's Python for the hidden cells file, or a per-notebook environment. S-M.
  27. (Done in batch 33.) Terminals reattached after an app restart are titled "Projects" (their folder) and lose
      the profile and the exit-status mark; keep them with the daemon's session. S.
  28. (Done in batch 33.) Zsh, fish and tmux aren't in the guest; offer to install a profile's program from the
      "isn't installed" message (as other guest tools are offered). S.
  29. (Done in batch 34.) Terminal find lists the matching lines but can't scroll to them (batch 27); the scroll
      bridge from batch 32 can now take a tap on a match to its row. S.
  30. (Done in batch 34.) Find in selection (batch 29) works without the shaded area VS Code draws over the
      selection it searches. S.
* Pointer in the code editor (user, 11-02, to investigate; register only):
  31. (Done in batch 34.) The hover card "blinks and disappears" when the pointer rests on code. First look: the card
      is laid out over the whole editor (its `layout` reports the pane's size to place itself),
      so once it shows, the editor view likely gets a hover exit as if the pointer had left;
      with the card's own enter/exit tracking that closes it again. Give the card only its own
      bounds (offset placement), then recheck with a mouse and the touchpad. S.
  32. (Done in batch 34; to confirm with the user's pointer.) The pointer is the arrow over code instead of the text I-beam (VS Code shows the I-beam,
      a hand over links and the gutter's arrow). sora asks for `TYPE_TEXT` over text
      (`onResolvePointerIcon`), so Compose's host view probably decides the icon for the views
      inside it; check, and set it from the editor's region if so. Notebook cells (Compose text
      fields) and the terminal to check too. S-M.
  33. (Done in batch 34.) Double click, hold and drag (select by words) does nothing. sora's mouse handling selects
      the word on a double click and then ignores moves until release
      (`EditorTouchEventHandler.onMouseEvent`: `if (mouseDoubleClick) return true`). Extend the
      selection by whole words while dragging after a double click (and by lines after a triple
      click, as VS Code), in the editor view; check the touchpad's tap-and-drag too. S-M.
* Left from batch 34 (11-02; 34-37 done in batch 34's second round):
  34. (Done: the user confirmed both.) Confirm with the user's mouse/touchpad: the I-beam over code and the terminal, and that
      the hover card no longer blinks (only a simulated touchpad was used). S.
  35. (Done in batch 34.) Check the snippet field outlines after the redraw fix, and a language server's snippet
      completion (a call with parameter stops). S.
  36. (Done in batch 34, except Go, C/C++ and Rust with their toolchains installed.) Try the language servers not yet run on the tablet: gopls, clangd, rust-analyzer (apt,
      needs sudo), the npm ones (Bash, YAML, JSON, HTML, CSS, Dockerfile, SQL) and Marksman. S-M.
  37. (Done in batch 34.) The next-edit off-screen chip, still unchecked (from batch 28). S.
* Left from batch 34's second round (11-02):
  38. (Done: the user confirmed it.) Confirm with the user's touchpad that the hover card can be reached and scrolled (the
      hiding delay). S.
  39. (Done in batch 36.) Go, C/C++ and Rust with their toolchains: accept the offer (or install `golang-go`,
      `build-essential`, `cargo`) and check gopls, clangd and rust-analyzer on a module, a file
      with `#include <stdio.h>` and a cargo project. S.
  40. (Done in batch 36.) Snippets wait for the language server's answer: while a fresh server is still indexing
      (ty with a large environment takes seconds), typing a prefix shows nothing. VS Code shows
      snippets at once and merges the server's items when they come. S-M.
  41. (Done in batch 35.) Restored tabs come back in the order their files finished loading, with the active one
      last; keep the saved order. S.
  42. (Done in batch 35.) sqlint (inside sql-language-server) reports its style rules ("A linebreak is required
      after SELECT") as errors; consider a default `.sqlintrc` or lowering them to warnings. S.
* Left from batch 35 (11-02):
  43. (Done in batch 36.) Remove a guest tool: the daemon has no uninstall, so deleting a tool's files leaves its
      registry entry (the app then sees it installed but failing). `avf-native-daemon tools
      remove <name>` and a Remove button in Settings → Guest tools. S-M.
  44. (Done in batch 36.) C, C++ and Rust debugging with codelldb (needs the toolchains of backlog 39 to try). M.
  45. (Done in batch 36.) Breakpoints stay on their line numbers when lines are added or removed above them; VS Code
      moves them with the text. S-M.
  46. (Done in batch 36.) The Debug console can join a logpoint's line with a half-printed stdout line (seen once:
      "n is 7" followed by " 4 total = 104"); keep output categories apart. S.
  47. (Done in batch 36.) Not tried on the tablet: hit counts, Debug: Add to Watch, editing an existing breakpoint
      and Remove, the inline values setting, the single "Debug session ended". S.
* To investigate (user, 11-03):
  48. (Done in batch 36.) Graphics left behind when every editor tab is closed: the welcome page shows the last
      file's editor overlays at their old places: code lenses ("2 references", "1 reference"),
      two fold chevrons at the left edge, and inlay hints ("data: list[int]", "total: int",
      "values=data", "factor=3", "factor=10") over the welcome title and shortcut list. The
      overlays in EditorPane (CodeLens, fold arrows, InlayHintsOverlay) probably keep their last
      state when no editor is shown; clear them (or skip drawing) when there's no active
      document. S.
* Left from batch 36 (11-03):
  49. (Done in batch 37; not checked on the tablet.) rust-analyzer finds a Cargo.toml only in the workspace root or one folder down; a deeper
      crate gets "Failed to discover workspace" (VS Code too). Pass `linkedProjects` with the
      active file's crate when the user hasn't set it. S-M.
  50. (Done in batch 37.) The suggest popup stays open with the previous list (False, None…) after the typed word is
      deleted with Backspace; VS Code closes it. S.
  51. (Done in batch 37.) Restart commands for the language servers (Python: Restart Language Server, rust-analyzer:
      Restart Server, Go: Restart Language Server…); today only an app restart does it. S.
* Left from batch 37 (11-03):
  52. Memory: 420–504 MB RSS with five files, two terminals and the servers (budget 250 MB; the
      single-editor prototype was already 257 MB). Find what holds it (Java heap 66–123 MB,
      native 57–88 MB, "private other" 87–90 MB: WebViews?). M-L.
  53. Keystroke to frame: median 18.7 ms, p95 24.3 ms (budget 16 ms p95, i.e. one frame at
      120 Hz). Profile a key press (sora's layout, the overlays, LSP didChange on the main
      thread?). M.
  54. (Done in batch 39.) Quick Open's index walk of a 100 000-file workspace slows other guest reads (a 484 KB
      notebook: 0.4 s at startup, 2.7 s from Quick Open; a 50 MB log's first page 3.6 s once),
      and keys typed while "Indexing workspace…" are lost. Give file reads priority or stream the
      index. S-M.
  55. Check 49 on the tablet (needs rust-analyzer and cargo, about 1 GB, installed again). S.
  56. ipywidgets not drawn yet: binary-data widgets (ipycanvas, bqplot), media (Image, Video,
      Audio), pickers (ColorPicker, DatePicker), Play, and third-party widget libraries; saved
      `metadata.widgets` drawn before the kernel runs. M-L.
  57. (Done in batch 39, except the on-screen keyboard.) Check on a slow reply that the chat holds its position when scrolled up (batch 38: Copilot's
      replies arrived in bulk), and that a filter typed in the data viewer keeps the keyboard's
      input. S.
  58. (Done in batch 39.) A wide table's index column that stays while the columns scroll (notebook and data viewer). S-M.
  59. (Done in batch 39.) A tab restored for a file that no longer exists (launch.json and cells.py on the tablet) shows
      its saved copy with no sign the file is gone; VS Code marks it deleted. S.
  60. (Done in batch 39.) Check whether batch 38's fixed Quick Open window also stops the keys lost while indexing (54). S.
  61. Find files beyond Quick Open's 20 000 in very large folders (ask the guest: `rg --files`). S-M.
  62. Open Folder's Recent keeps folders that no longer exist (b34, django_example on the tablet);
      drop them, as the environment pickers do. S.
  63. The app can reopen as a floating window partly off-screen after an install or restart. S-M. From batch 42's lab: after an
      uninstall a window opens floating; `<layout>` in the manifest and `am start --windowingMode 1` don't change it.
  64. Replace Gemini CLI with Antigravity CLI as the Chat view's Google agent (user, 11-04). First check
      that it has a Linux arm64 build, how it signs in, and whether it speaks ACP. Touches the tool
      pack (`guest/tools/catalog.json`, `avf-node-agent.sh`), `ChatAgents.kt`, `GuestDependencies.kt`,
      the sign-in flow, the commands and the spec's agent list. S-M if it speaks ACP; L if not.
  65. Explore other backends besides the AVF guest: proot, Termux and others (user, 11-04). Compare
      memory, file and process speed, stability under memory pressure (the guest's main problem),
      background survival on Android, and what the daemon and tools need (they are glibc arm64
      builds today). Exploring S-M; adopting one L or more. proot and Termux themselves not tried yet.
      VSCodroid 1.6.0 (Play) is a working no-VM example, run and probed on the tablet 11-04 (Termux-style
      `usr` tree, executables packed as `lib*.so`, no VM permission, Android-ABI Python 3.14):
      * Works: a real ipykernel 7.4 (ready in 6.4 s, 69 MB, ran numpy), numpy 2.5 with OpenBLAS (1500x1500
        matmul 0.14 s), pandas 3 (groupby of 1M rows 0.07 s), plotly, git, bash, tmux, make, ripgrep, npm.
        Files are direct: 300 MB written in 0.19 s, 3 000 files created in 0.13 s, listed in 14 ms.
      * No Android wheel: scipy, scikit-learn, matplotlib, pillow, pyarrow, torch, tensorflow, catboost,
        lightgbm, xgboost, onnxruntime, opencv, statsmodels, numba, lxml, cryptography, orjson, ruff.
        So the user's notebooks (torch, scikit-learn, catboost) can't run this way. Its optional C/C++
        pack wasn't tried. Without it, pip builds only pure-Python fallbacks (markupsafe, tornado).
      * Missing: apt, sudo, proot, compilers, curl. A plain Linux binary is refused (rg: "unexpected
        e_type: 2"); an Android binary copied to the home folder runs through `linker64` and
        `libtermux-exec.so`, so code in writable storage can be mapped executable. VSCodroid's own
        notes say shared storage (FUSE) has no symlinks, which breaks npm there; not checked.
      * Memory: about 1.2 GB with one README open (app 409 MB, renderer 409 MB, Node about 400 MB, by
        dumpsys's per-process totals), against the 400-700 MB it advertises. Service survives Home (see 69).
      * Open: glibc in the sandbox, which would make normal manylinux ML wheels possible (see 70).
        Not checked: screen off, long background runs.
  66. Improve and refine the offline experience (user, 11-04). Batch 24 built the base
      (`avf.offline.openLastFolder`: cached files, queued saves, Explorer of known files). Start by
      walking through it on the tablet to list the rough edges, then choose. M, to be sized after the walk.
  67. Could VS Code be ported to serve the app, or a new native app and Rust backend be made from a VS Code
      port? (User, 11-04; a question to answer first.) Weigh it against what is known: Track A (code-server)
      was unreliable under memory pressure, the spec rejected Monaco in a WebView for that reason,
      and VS Code's workbench is TypeScript on the DOM. Find what could really carry over (extension host,
      extensions, grammars) and its measured memory. Answering S-M; doing it XL. VSCodroid (see 65) is the
      first form on Android: VS Code's server on Node, its web client in a WebView. It says 400-700 MB
      typical; measured about 1.2 GB idle with one file open, so a port doesn't answer the memory problem.
  68. Explore bundling the terminal image with the app, using AVF without depending on the Linux Terminal
      app: is it possible? (User, 11-04.) Today's cost of that dependency: the app's foreground service can't
      keep Terminal's VM alive, and Back in Terminal stops it. Checked 11-04: not for a store install.
      On the tablet (Android 16), `MANAGE_VIRTUAL_MACHINE` is signature|development|preinstalled and
      `USE_CUSTOM_VIRTUAL_MACHINE` is signature|development; the VM API is a system API. AOSP's README allows
      `adb shell pm grant` for development, so it may work on this tablet only; not tried. It would not
      fix the guest's trouble under memory pressure. Trying the grant S; doing it L or more.
  69. The guest can be killed by Android's phantom process limit (found 11-04). `max_phantom_processes` is 32 for
      the whole device, and a running VM takes 6 (`virtmgr`, 4 `crosvm`, `crosvm_debian`). Over the limit,
      a change of foreground app trims processes of any app: with 40 test `sleep`s in VSCodroid, pressing Home
      killed all of VSCodroid's processes (its Node server came back; terminals and work were lost), another
      app's `logcat` and Terminal's `virtmgr` within 4 s. Under the limit, all stayed up for at least 3 min
      after Home. So many processes in any app (DataLoader workers, npm) may stop the guest. Unproven whether
      this has already happened: the VM was found off at 16:15, before the test, with a stale `virtmgr`, cause not
      logged (no `crosvm` kill in the events log since 14:39). Work: warn near the limit and say so when
      the guest goes away; explain Developer options' child process setting (not changed; check Samsung's menu).
      No Settings toggle: a warning only. S-M. Don't repeat this test with the VM up.
  70. A mode for when Terminal/AVF isn't available (user, 11-04; from 15, 65, 68). Sketch, by layers:
      (a) Offline editor: exists (batch 24, item 66). (b) Local backend: the daemon built for
      aarch64-linux-android, packed as `lib*.so` with Python, git and ripgrep, same protocol so the UI stays;
      gives editor, terminal, Git and light notebooks (numpy, pandas, plotly), and it must stay well under 32
      processes. M-L. (c) ML: a daemon on another Linux machine, through the existing connection profiles; the
      one route for torch available now, not tried. (d) Unproven: glibc in the sandbox. Tried in VSCodroid: Android's
      `linker64` refuses Debian's loader for lacking PT_PHDR; with that added it segfaults on RELRO, because both
      linkers relocate it. The next attempt was blocked by Claude Code's permissions, not by Android.
      An app of our own wouldn't need this: a loader packed as `lib*.so` can be executed directly. Prove it with one
      manylinux wheel before planning on it. Settings: a backend picker (AVF guest, local, remote). L overall.
  71. Ask Aardink for public text positions: a pixel rect for an offset or line, updated on scroll and layout
      (user, 11-04: yes, draft first). Ten of the app's overlays needed them; since 0.9 only two do (Next Edit's card, the
      definition peek), the rest having built-in answers. Still not on its roadmap. S to
      ask; the answer decides phase 5 of the [switch plan](AARDINK-SWITCH-PLAN.md). Drafted in
      [AARDINK-UPSTREAM-REQUESTS.md](AARDINK-UPSTREAM-REQUESTS.md); not filed: the user will come back to it (11-05).
  72. Ask Aardink for a gutter icon in a decoration and a host callback for gutter taps (user, 11-04: yes, draft
      first). Breakpoints need them; the roadmap's glyph was built as a bar. S to ask. Drafted in the same file; not filed: the user will come back to it (11-05).
  73. Tell Aardink: with Samsung's keyboard, a hardware Enter leaves the cursor before the line break, and a keyboard
      selection is turned round by the input method's `setSelection` (11-08, batch 43; worked around in the app). Its
      `setSelection` could ignore a range equal to the current one. S to ask; not drafted yet. The user will come back to it.
      Still there in 0.9.0 (lab, 11-08).
  74. (Withdrawn 11-08, batch 46: a misdiagnosis. Settings live on the device; the engine changes were the user's.)
  75. Tell Aardink: `LanguageConfiguration` can't load on Android, a regex Android's engine refuses in a class initializer
      (`\{\d+(,\d*)?}`, the `}` unescaped). Ours reads the files meanwhile. S to ask; not drafted.
  76. Ask Aardink for typing over closers it auto-inserted (VS Code's `autoClosingOvertype`). Ours does it for hardware keys. S to ask.
  77. Ask Aardink for the completion list at the caret on Android with a hardware keyboard (`PlatformInfo.hasSoftKeyboard` is
      fixed at true there), with its keys. Until then suggestions can't be chosen from the keyboard: this blocks the default
      flip. S to ask. Drafted in [AARDINK-UPSTREAM-REQUESTS.md](AARDINK-UPSTREAM-REQUESTS.md) (11-08); not filed.
  78. Meanwhile, our own suggestion list for hardware keyboards in the Aardink editor (user, 11-08: work around, and replace it
      when Aardink ships 77): the service's items, filtered and ranked as the app does for sora, Up, Down, Enter and Tab through
      the window-level key routing, shown where it needs no caret position (docked to the editor's edge) until positions exist
      (71). Remove it, and use Aardink's, as soon as a release has 77. M.
* Still left out on purpose: multi-cursor, sticky scroll, minimap (Aardink switch; folding came in batch 31);
  split editor groups and the 3-way merge editor; tasks.json; MCP, other AI providers and the
  built-in chat agent (Copilot, Claude Code and Gemini through ACP instead); foldable postures
  and S Pen hover (not on this tablet); remote kernels and localization (no need yet).

To investigate (user, 10-28, second set; planned for 10-29):
* (Done in batch 19: untitled files reach the servers.) Inline suggestions, completion and hover not working on some files; the Output shows
  "Language intelligence requires a connected Python or TypeScript language server". First look:
  `activeLspPosition` (WorkbenchController) refuses when the file's language client is not ready
  *or* the file is a `scratch:` (untitled) document, so untitled files never get a server, and
  a .py/.ts file gets the message when its server did not start. Check which case the user hit,
  whether the server started (and why not), and give untitled files a language once chosen.
  Confirmed by the user (10-28): the file was unsaved. It should not depend on saving: VS Code
  gives untitled files completion and lint (in-memory text, `untitled:` URI, or a virtual path
  under the workspace for servers that only accept `file://`).
* (Done in batch 17.) Which interpreter a .py file or the workspace uses: a status-bar chip (VS Code style) that
  shows the Python environment used for completion/lint and opens the interpreter picker; decide
  per workspace vs per file, and restart the language server on change.
* (Done in batch 16.) Guest tools / setup option: move /tmp itself onto the disk (e.g. mask `tmp.mount` or bind a
  disk directory over /tmp) so nothing stays in memory, as an explicit opt-in beside the
  daemon's automatic TMPDIR fix; needs sudo and a guest restart, so confirm and explain.
* (Done in batch 15: syntax colours from the Material You palette, Settings → Syntax colours.)

Bugs (user, 10-28): both fixed and checked in batch 15.
* (Done: Backspace after Enter now removes one indentation level, `editor.useTabStops`.)
* (Done: choosing a Ctrl+Space completion leaves the cursor after the inserted text.)

* (Done in batch 16: re-measured the app's memory, TypeScript 7 and the compact layout.)
* Copilot sometimes exits right after a daemon restart ("Guest tool exited with code unknown");
  seen once in two tries, cause unknown. Batch 19: not reproduced in five restarts; the app now
  retries three times and the daemon logs exits with stderr. Look in
  `journalctl --user -u avf-native` if it happens again.
* (Done in batch 22, except live widgets.) Notebook gap: script-based outputs (widgets, bokeh, altair) still show their text form.
* (Done in batch 37, natively instead of html-manager.) Live ipywidgets (registered 10-29): sliders, dropdowns and interact() need the kernel's comm
  messages (comm_open/comm_msg/comm_close) both ways. Work: the bridge forwards them, and one
  widget manager per notebook (@jupyter-widgets/html-manager in a WebView) is shared by its
  widget outputs. Saved widget state (`metadata.widgets`) could draw static widgets first. L.
* (Done in batch 25.) Customisable keybindings (`keybindings.json`).
* (Done in batch 17: TypeScript 7 as the default TypeScript server; compact layout reaches
  Source Control, Search, Debug, Output and extra terminals.)
* (Done in batch 18: the pickers drop environments that no longer exist.)
* Done and dropped from this list (10-28): Copilot chat sign-in and replies (batch 11),
  stopping the Copilot server while signed out (built; tablet check carried over), HTML outputs
  and kernel completions (batches 11-12).
