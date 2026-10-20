# ERForge

[Japanese](README.ja.md)

This tool helps maintain database ER diagrams and table catalogs in a Git-friendly format.

See: https://github.com/artistrytech/er-forge

## Distribution Types

Each release has two ZIPs. They differ only in whether the two main files (`erd-server.jar` and `index.html`) are included.
Usage after extraction and the Git management policy are the same.

| ZIP | Contents | Suitable when |
|---|---|---|
| `ERForge-<version>.zip` | Bundled. Includes the two main files (about 16 MB). | You want to use it right after extraction, or GitHub is not reachable. |
| `ERForge-<version>-lite.zip` | Lite. Does not include the two main files (tens of KB). | GitHub is reachable. The first run of `setup` (or `erd.bat` / `erd.sh`) downloads them automatically. |

## Included Files

| File | Description |
|---|---|
| `erd-server.jar` | Server mode application. Requires Java 17 or later. **Bundled ZIP only**; `setup` downloads it for the lite ZIP. |
| `index.html` | Viewer. A single HTML file that can be opened directly in a browser. **Bundled ZIP only**; `setup` downloads it for the lite ZIP. |
| `erd.version` | The tool version used in this directory and the SHA-256 of `erd-server.jar` and `index.html`. **Commit this file instead of the two files themselves.** |
| `setup.bat` / `setup.sh` | Download `erd-server.jar` and `index.html` of the version in `erd.version` from GitHub Releases. Java is not required. |
| `erd.bat` / `erd.sh` | Startup scripts. Run without arguments to start the server, or with `export` to create a viewer ZIP. They run `setup` automatically before starting. |
| `drivers/` | Location for JDBC drivers. Empty by default and **shared by all workspaces**. Drivers for major databases can be downloaded from the reverse engineering screen. You can also place JAR files manually. See `drivers/README.txt`. |
| `THIRD-PARTY-NOTICES.txt` | Copyright and license notices for bundled open source software. |
| `.gitignore` / `.gitattributes` | Git settings for this directory. Commit them as is after extracting the ZIP. |

## Setup

1. Extract the contents of this ZIP into any directory inside your project repository.
2. Commit the extracted directory as is. `erd-server.jar` and `index.html` are excluded by the bundled `.gitignore`, so `git add` skips them.

   ```
   git add erd
   git commit -m "Add ER diagram management tool"
   ```

**The directory name is up to you**. This document uses `erd/` as an example. The server treats the directory it is placed in as the project root, and the bundled `.gitignore` / `.gitattributes` work relative to that directory, so the name and nesting depth do not matter.

You do not need to add anything to your project's own `.gitignore`. The bundled `.gitignore` already covers everything that should be excluded, and all files created by the tool, including personal data, stay inside this directory.

## Git Management Policy

**As a rule, everything in the extracted directory should be tracked by Git**, including the startup scripts and `erd.version`.
The exceptions are `erd-server.jar` and `index.html`: they would add tens of megabytes to the history with every upgrade, so they are not committed.
`erd.version` pins the version, and `setup` downloads the files to each member's machine.
Downloads are checked against the SHA-256 in `erd.version`, so every member uses exactly the same binaries.

| Target | Track in Git | Notes |
|---|---|---|
| `erd.version`, `erd.sh`, `erd.bat`, `setup.sh`, `setup.bat` | Yes | Version pin, startup and download scripts. |
| `erd-server.jar`, `index.html` | No | Downloaded from GitHub Releases by `setup`. |
| `workspaces.js`, `config.js`, `workspace-*/data/**` | Yes | Review targets. |
| `drivers/README.txt` | Yes | Explains how to place drivers. |
| `.local/` | No | Personal data, including database connection information (passwords only when explicitly saved), backups taken before reverse engineering is applied and before AI writes, the AI integration (MCP) settings and token, and personal settings. |
| `drivers/*.jar` | No | Downloaded by each user for licensing reasons. |

### Upgrading

Extract the new ZIP (either bundled or lite) over the same location and commit the diff.
**Do not delete the directory and extract it again.** That would also delete schema data and personal data.
The diff is mainly `erd.version`. After `git pull`, other members get the new version automatically when they start `erd.bat` / `erd.sh`
(readers who only browse get it when they run `setup`).

### Without Network Access

`setup` downloads from the `url` in `erd.version` (GitHub Releases). If that is not reachable, for example behind a proxy,
put `erd-server.jar` and `index.html` from the **bundled ZIP** of the same version into this directory.
When the SHA-256 matches, `setup` does nothing.
If you host the two files on an internal server, you can also change `url` to point there.

If nobody on the team can download, you can also delete the `/erd-server.jar` and `/index.html` lines from the bundled `.gitignore`
and commit the two files. The history then grows with every upgrade, and extracting a new ZIP restores `.gitignore`, so delete the lines again each time.

### Migrating From Earlier Versions (Which Tracked the Binaries)

If `erd-server.jar` and `index.html` are already committed, remove them from Git after extracting the new ZIP.
The files stay on disk.

```
git rm --cached erd/erd-server.jar erd/index.html
git add erd
git commit -m "Stop tracking ERForge binaries"
```

Later upgrades no longer grow the history. Files in past commits remain as they are.

## Usage

### For Editors: Server Mode

Requires Java 17 or later.

Run `erd.bat` on Windows or `./erd.sh` on macOS / Linux. The server starts at
`http://127.0.0.1:5321/`, and the browser opens automatically.

On first launch, the workspace creation screen is shown. You are expected to create one workspace per database.
Enter an ID (letters, numbers, hyphens, and underscores; defaults to `default` if omitted) and a display name, and
`workspace-<ID>/` will be created. When working with multiple databases, you can add or switch workspaces from the dropdown next to the application title.

The bootstrap screen is shown next. If you choose "Import sample data", a ready-made sample of about 30 tables is written to
`workspace-<ID>/data/`, so you can try the features without a database.

After editing, commit and push `workspaces.js` and `workspace-*/data/**`.
If you changed driver settings, commit `config.js` as well.

### For Readers: Static Mode

Java is not required.

1. Run `git pull`.
2. Run `setup.bat` on Windows (double-clicking also works) or `./setup.sh` on macOS / Linux to download `index.html`.
   This is needed **only the first time and after the tool version changes**. It does nothing when already up to date, so running it when in doubt is fine.
3. Open `index.html` in a browser.

You can browse ER diagrams, search, and use the table catalog right away.

### Sharing With People Who Do Not Use Git

You can create a ZIP that contains only what is needed for viewing.
Recipients only need to extract it and open `index.html` in a browser. Git and Java are not required.

```
ERForge-viewer-20260806-2312.zip
|-- index.html
|-- workspaces.js
|-- workspace-<ID>/data/**      selected workspaces
`-- THIRD-PARTY-NOTICES.txt
```

**Connection information (`.local/`), JDBC drivers, and `erd-server.jar` are not included.**
This prevents database credentials from being mixed in when sharing outside the company, but note that
**all schema content for the selected workspaces is included**.

#### From the Screen

In server mode, choose **Tools (wrench) -> Export viewer ZIP** from the header.
You can specify the file name and included workspaces, and the file is saved as a browser download.
The screen also shows the command that produces the same output, so you can copy it if you later want to switch to scheduled runs.

#### From the Command Line

This can be used without starting the server.

```
erd.bat export      (Windows)
./erd.sh export     (macOS / Linux)
```

The ZIP is created in this directory. Both options can be omitted.

| Option | Default | Example |
|---|---|---|
| `--prefix=<name>` | `ERForge-viewer` | `erd.bat export --prefix="Sales ERD"` |
| `--workspaces=<a,b>` | All workspaces | `erd.bat export --workspaces=sales,billing` |

The file name becomes `<name>-<timestamp>.zip`. The name may contain Japanese characters and spaces.
Characters that are invalid in file names, such as `\ / : * ? " < > |`, cannot be used.

### Reading and Writing with AI Agents (MCP, Server Mode)

AI agents such as Claude Code can connect to ERForge over [MCP](https://modelcontextprotocol.io/).
Because the agent connects directly to this server, it works only **while the server is running**.

#### Enabling it

1. Open **Settings (gear) → [AI integration (MCP)]** in the header
2. Turn on **[Enable MCP]** and press **[Issue]** to create a token
3. Pick the tab for your AI client (Claude Code / Codex / Cursor / GitHub Copilot), press **[Copy]**,
   and paste the configuration into that client's configuration file (the file to paste into is shown on screen)
4. Reconnect from the AI client (in Claude Code, `/mcp` then reconnect)

**The token is shown only right after it is issued.** Once you close the dialog, only its last few characters remain visible.
If you lose it, press **[Reissue]** (the old token stops working immediately).

**Last access** on the same screen tells you whether the client is actually connected. If nothing shows up, check that
the server is running, that you reconnected from the client, and that the port has not changed
(the port can change between restarts; paste the configuration again if it did).

> **The configuration you pasted contains the token.** Do not commit files such as `.mcp.json` to your repository.
> ERForge's own copy of the token lives in `.local/`, which is excluded from Git.

#### What the agent can do

| | Contents |
|---|---|
| **Read** (always) | Table list, definitions, relationships, the column dictionary, and diagram pages. Useful as context for code generation and SQL. |
| **Write** (only when **[Allow writing]** is on) | Logical names, notes, tags, colors, logical constraints (relationships and uniqueness that do not exist in the database), creating pages and placing tables, the column dictionary, and the ignore list. |
| **Cannot write** | Columns, types, primary keys, foreign keys, and indexes. These are physical attributes imported from the database; anything the agent wrote would be overwritten by the next import, so they stay read-only even when writing is allowed. |

For diagram layout, **the agent decides which tables go on the same page and the server computes the coordinates**.
You can ask for things like "read the source code, split the ER diagram into pages by business domain, and register
relationships that exist in code but have no foreign key in the database as logical foreign keys".

**Commit before allowing writes.** Every change the agent makes lands in the text files under
`workspace-*/data/**`, so you can review it with `git diff` and revert what you do not like.
As an extra safety net, a backup is taken into `.local/` before the agent writes (the last three are kept).

### Exporting Schema Information

Available in both modes.

Use **Tools (wrench) -> Export schema information as JSON** in the header to save all table definitions,
metadata (logical names, tags, colors, notes, and logical constraints), and relations into a single JSON file
named `schema-<workspace-id>.json`.

Page information and ER diagram placement are not included.
Column dictionary logical names and tags are exported into each table's `meta.columns`, so tools that consume the file do not need to resolve
"individual table -> dictionary" values. Dictionary colors are display attributes and are not exported.
The output is minified JSON, intended to be passed to other tools.
