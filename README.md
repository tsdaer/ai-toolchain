# AI Toolchain

[![Version](https://img.shields.io/jetbrains/plugin/v/MARKETPLACE_ID.svg)](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/MARKETPLACE_ID.svg)](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID)

<!-- Plugin description -->
**AI Toolchain** supercharges your JetBrains IDE with a fully integrated AI chat workspace.  
Manage multiple chat sessions, define reusable HTTP request templates, and get beautifully rendered responses – all without leaving the editor.

- **Multi‑session chat** – switch between conversations, rename them, and pick up where you left off.
- **Custom templates** – create, edit, and organise HTTP request templates with placeholder substitution.
- **Rich Markdown display** – headings, code blocks with syntax highlighting, tables, blockquotes, and LaTeX formulas are rendered natively.
- **Admonitions (callouts)** – Note, Tip, Important, Warning, and Caution blocks with coloured borders and icons.
- **Reasoning & avatars** – view collapsible reasoning panels and configurable user/AI avatars.
- **Message editing** – double‑click any AI message to edit it, then update the persistent history.
- **Persistent storage** – all sessions and messages are stored in a local SQLite database, loaded on demand with infinite scroll.
- **Deep IDE integration** – `psi_element://` links navigate to source code, ToolWindow panels stay in sync with your project, and the UI follows your theme.
<!-- Plugin description end -->

## Features

### Smart Chat Interface
- **Tool Window integration** – open `AI Toolchain` or `AI Chat` from the side bar or via actions.
- **Multi‑line input** – use `Shift+Enter` for new lines, `Enter` to send.
- **Unread message indicators** – see which conversations have new replies at a glance.

### Markdown & Math Rendering
- Full CommonMark support: paragraphs, headings, code blocks (with language detection and IntelliJ native highlighting), lists, blockquotes, thematic breaks.
- **LaTeX** – inline `$...$` and block `$$...$$` formulas are rendered as scalable icons using *JLaTeXMath*.
- **Tables** – aligned grid rendered with native `JTextPane` components, header row highlighted.
- **Images** – asynchronous loading, high‑quality scaling, and a configurable maximum width.

### Templates & Settings
- **Template editor dialog** – configure HTTP endpoints, headers, body, and system prompts.
- **Message list editor** – customise system messages and define prompt sequences.
- **Placeholder substitution** – inject dynamic values before API calls.
- **Prompt file watcher** – automatically reloads instructions when `prompt.md` changes.

### Persistent History
- Fully replaced XML‑based storage with **SQLite** (`chat_session` and `chat_message` tables).
- **Pagination & infinite scroll** – older messages load as you scroll up.
- **Graceful shutdown** – database connection is closed safely via `AppLifecycleListener`.

### Developer‑friendly Extras
- `psi_element://` link navigation jumps to classes, methods, or files inside the IDE.
- Theme‑aware colour system – text, code backgrounds, and borders adapt to light/dark/other L&Fs.
- Markdown demo action (`Show Markdown Demo`) lets you preview any Markdown content right inside the IDE.

## Installation

- **From the Marketplace**  
  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>Marketplace</kbd> > search for **AI Toolchain** > <kbd>Install</kbd>

- **From JetBrains Marketplace website**  
  Open [https://plugins.jetbrains.com/plugin/MARKETPLACE_ID](https://plugins.jetbrains.com/plugin/MARKETPLACE_ID) and click <kbd>Install to …</kbd>.

- **Manual installation**  
  Download the [latest release](https://github.com/tsdaer/ai-toolchain/releases/latest) and use  
  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>⚙️</kbd> > <kbd>Install plugin from disk…</kbd>

## Usage

1. Open the **AI Toolchain** tool window (usually docked on the right).
2. Create a new session with the `+` button, or rename an existing one by double‑clicking its name.
3. Configure your request templates via the template editor – set API endpoint, headers, system prompts, and optional avatars.
4. Send a message – the response will be rendered with Markdown, code highlighting, and collapsible reasoning blocks.
5. Edit any message by double‑clicking the bubble. Press <kbd>Enter</kbd> to save or <kbd>Escape</kbd> to cancel.

## Building from Source

```bash
git clone https://github.com/tsdaer/ai-toolchain.git
cd ai-toolchain
./gradlew buildPlugin
```

The plugin distribution zip will be in build/distributions/.

## Acknowledgements

This plugin began as a fork of the IntelliJ Platform Plugin Template.
Markdown processing: commonmark-java · LaTeX rendering: JLaTeXMath · Database: SQLite JDBC.