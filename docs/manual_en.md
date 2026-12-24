# User manual

*Deutsche Fassung: [handbuch.md](handbuch.md)*

This manual describes the web interface of the extepg server. Installation and configuration are in the
[README](../README.md), the REST interface in [rest-api_en.md](rest-api_en.md).

## Overview

The server collects EPG from several sources, merges it and passes it on to the VDRs:

1. **EPG of the VDRs:** The plugin `vdr-plugin-extepg` reports the EPG the VDR receives itself.
2. **External sources:** XMLTV files from external grabbers and the two internal grabbers.
3. **Merging:** About every ten minutes the server merges the sources per VDR channel, but only for
   channels whose EPG or mapping has changed since. Which source belongs to which
   channel is set by the [channel mapping](#channel-mapping). An XMLTV programme belongs to a VDR programme if the title
   is similar and start and end differ by at most 15 minutes, or, with a different title (e.g. the original title), if
   start and end differ by at most 3 minutes. An XMLTV programme without a counterpart whose time is more than half
   covered by VDR programmes is dropped: the broadcaster's schedule applies there. Otherwise it is cut to the gap in the
   VDR EPG (e.g. a film interrupted by a regional window); if less than 5 minutes remain, it is dropped. Season and
   episode are added from the episode lists of eplists.de when title and short text match exactly, also for programmes
   that only exist in the VDR's EPG. If the broadcaster appends its own details to the short text, it is enough that
   the short text from the episode list comes first, followed by such a detail: genre with country and year ("Der
   rote Handschuh Mystery, USA 2005 Altersfreigabe: ab 12"), an asterisk ("Opfer * Krimiserie, D 2021"), the episode
   number in parentheses ("Der Abschied (10) * Comedyserie", the number must match the episode), "...", "(WH vom …"
   or "Altersfreigabe". The short text is then replaced by the one from the episode list. If something like "- Teil 2"
   or "kehrt zurück" follows instead, it belongs to the episode title and the shorter episode list entry is not used.
   Quotation marks are ignored in the comparison: "Der Fall `Dax'" in the EPG matches "Der Fall 'Dax'" in the episode
   list, and so does "Der Fall Dax". If the broadcaster appends the episode title to the title ("Unsere Schule ist die
   Beste - Der blinde Passagier"), title and short text are split when the part before " - " is a series in the episode
   lists and the part after it one of its episodes; the broadcaster's short text is dropped then. If the whole title is
   a series in the episode lists, it stays unchanged.
4. **Search timers:** Right after that the [search timers](#search-timers) run and create timers for matching
   programmes. If neither the EPG nor a search timer or timer has changed since the last run, the run is skipped, but
   they run again after one hour at the latest.
5. **VDR:** The VDRs fetch the merged EPG and the timer changes.

Timers are synchronised with the VDRs about every 20 seconds. Changes in the web interface therefore reach the VDR
shortly, but not instantly.

## General use

The web interface is available at `http://<server>:8080/`. The menu is on the left (☰ shows and hides it), the
buttons of the current page are at the top. The server version is shown next to the title *ExtEPG*.

- **Language:** English or German. Initially the browser's language is used; it can be switched at the top right.
  The choice is stored in the browser.
- **Search fields** (with a magnifying glass) are available in all overviews. They search all columns and ignore case.
  With several words, every word must appear somewhere: `tatort ard` finds Tatort timers on ARD channels.
- **VDR selection:** In the timer and search timer overviews, the "All VDRs" selection next to the search field can
  limit the list to the entries of one VDR. It works together with the search field; the ✕ removes it again.
- **Sorting:** Clicking a column header with arrows sorts by that column.
- **Refresh:** The timer and search timer overviews update themselves when something changes, also through a VDR or a
  search timer run. Channel mapping, timer duplicates and VDRs have a *Refresh* button for this.

## TV guide

The TV guide shows the channels as rows and the programmes on a time axis. A click on a programme opens its details.
At the top of the details dialog you can schedule recordings and switch timers directly:

- **VDR:** Only VDRs whose plugin runs with timer synchronisation (`-t`) or with switch timers (`-s`) can be selected.
  The VDR selected in the guide is preselected, otherwise the first one. The buttons are only enabled if the selected
  VDR supports the respective function.
- **Create timer** opens the [timer dialog](#adding-and-editing-timers) with channel, directory (title), date and
  times of the programme. The VDR's margins are already included.
- **Create search timer** is only offered for series, i.e. programmes with a season or episode, or titles that occur
  with different short texts in the EPG. The [search timer dialog](#editing-a-search-timer) is prefilled with the title
  (exact), the programme's channel and a duplicate check on title and season/episode if known, otherwise on title and
  short text.

- **Switch** creates a [switch timer](#switch-timers) right away: the VDR asks on its OSD 60 seconds before the start
  whether to switch to the programme. For a running programme it switches right away without asking. If there already
  is one, the button reads *Delete switch*. It is disabled for programmes that have already ended.

The timer and search timer dialogs only save with *Save*; the guide then shows the new timer. Programmes with a pending
switch timer carry a blue ⇄.

## Timers

This page shows the timers of all VDRs.

### Columns

| Column | Content |
|---|---|
| Channel | Name of the channel. If no VDR has reported the channel (e.g. an outdated channel list), the channel ID is shown |
| ⚙ | State of the synchronisation with the VDR, see below |
| Days | For repeating timers the weekdays as letters (`MTWTFSS`, `-` = not set) |
| Time | Date and time from–to, in the VDR's time zone |
| Event | Title (the file name if there is no EPG), below it the short text and – for timers of a search timer – 🔍 with its name |
| Episode | Season and episode, e.g. `S02E05` |
| VDR | Name of the VDR, below it the file name of the recording |

On the right of each row: ✎ opens the timer for editing, 🗑 deletes it.

Clicking a row shows the EPG of the programme. Clicking the search timer name (🔍) opens the search timer.

### Synchronisation with the VDR

The ⚙ column and the font show whether the VDR already has the current state:

| Display | Meaning |
|---|---|
| no icon | the timer exists like this in the VDR |
| ＋ | new, will be added in the VDR |
| ± | changed, will be changed in the VDR |
| − | deleted, will be deleted in the VDR |
| normal font | timer active, synchronised |
| bold, violet | timer active, change not yet in the VDR |
| italic, red | timer inactive, synchronised |
| italic, violet | timer inactive, change not yet in the VDR |

### Duplicates

An icon ⧉ before the title marks a **duplicate**: a timer without a search timer whose programme a search timer is
already recording or has recorded elsewhere. The tooltip names the search timer, time and channel. Such timers are
usually unnecessary. With *Duplicates only* in the header the list shows only these timers.

### Programme moved

A red warning triangle before the title shows that timer and programme do not match: the programme is not completely
inside the timer, or its title is not the one the timer was created for (for timers without a search timer: it is not
in the file name). This happens when a programme is moved far: the VDR then assigns the programme covering the timer's
time to the timer, and the list shows that one. The tooltip names the reason. Such timers should be checked by hand;
with *Programme moved* in the header the list shows only these timers.

ExtEPG adjusts timers of a search timer itself, also for programmes moved far: what counts is the title of the
programme the search timer created the timer for. If the event ID now belongs to another programme, the timer is moved
to the programme with the same title whose start is closest to it (at most 12 hours away); if there is none, it stays
unchanged.

### Timers that no longer match their search timer

When a search timer is changed, the timers it has already created are kept, even if their programme no longer meets the
new criteria. *No longer matching* in the header shows only such timers: timers of a search timer whose programme is no
longer a hit of its search, or whose search timer now belongs to another VDR. Future single timers for which a programme
is found in the EPG are considered. Timers of a search timer with an invalid search expression are not checked. With the
header checkbox the timers found can be selected and then deleted together.

### Editing several timers

Timers can be selected with the boxes on the left. *delete*, *activate* and *deactivate* in the header apply to all
selected timers. *invert selection* selects the visible timers that are not selected and deselects the others. When
the filter changes, the selection is cleared, so that no hidden timers are changed as well.

*Inactive only* in the header shows only timers that are inactive in the VDR, e.g. to activate them again together.

Next to the search field and the VDR selection there is a search timer selection ("All search timers"): it shows only
the timers of one search timer, with *(without search timer)* only the timers that belong to no search timer.

### Adding and editing timers

*New timer* opens an empty dialog, ✎ the dialog for an existing timer.

| Field | Meaning |
|---|---|
| Active | Timer active or inactive in the VDR |
| Channel | Channel of the recording. Cannot be changed for existing timers |
| Title, Short text | Display only, for existing timers |
| Server | VDR that records |
| Directory | File name of the recording; `~` separates directories, e.g. `Series~Tatort` |
| Weekday | For repeating timers the weekdays. Empty = single recording |
| Date | Day of the recording, for repeating timers the first day |
| Start, End | Time in format `HH:MM`. If the end is before the start, the recording ends on the next day |
| VPS | Control the recording via VPS |
| Priority, Lifetime | Values for the VDR, 0–99 |

A single timer that is already over is not saved.

If you change the times of a timer created by a search timer, these times stay fixed. Otherwise the server moves the
times of such timers along when the programme moves in the EPG.

## Search timers

Search timers search the merged EPG and create a timer on their VDR for each matching programme. They run after every
merge, i.e. about every three minutes.

### Overview

| Column | Content |
|---|---|
| Active | Switch the search timer on or off, directly with a click |
| Timers active | Whether new timers are created as active or inactive in the VDR, switchable directly with a click. Timers already created keep their state |
| Name | Name of the search timer |
| Search criteria | Summary of all criteria set, complete in the tooltip |
| Hits | Matching programmes at the last run or save; `-1` for an invalid search expression |
| VDR | VDR on which the timers are created |

On the right: ✎ edit, ▶ [test run](#test-run), 🗑 delete. Deleting a search timer keeps the timers it has already
created.

### Editing a search timer

The general settings are at the top, below them collapsible sections for the criteria. A collapsed section shows in one
line what is set, or *– no restriction –*. Sections with settings are expanded when the dialog opens.

**General**

| Field | Meaning |
|---|---|
| Name | Unique name |
| VDR | VDR on which the timers are created. Only channels known to this VDR are searched |
| Search timer active | When switched off, the search timer creates no new timers. Timers already created are kept and still follow moved programmes |
| Timer active | Whether the created timers are active or inactive in the VDR. Not to be confused with *Search timer active* |
| VPS | Created timers use VPS |
| Only VDR EPG | Only find programmes the VDR has in its own EPG, no pure XMLTV programmes |
| Priority, Lifetime | Values for the created timers, 0–99 |

All criteria must match at the same time. An empty criterion does not restrict.

**Title, Short text, Description**

Per field a search term (*Search for…*) and an exclusion term (*But not for…*), each with a kind of search:

| Kind | Matches if the field … |
|---|---|
| Exact | equals the term |
| Contains | contains the term |
| Regexp | matches the regular expression (PostgreSQL syntax). An invalid expression is reported when saving |

*Match case* distinguishes between `Tatort` and `tatort`.

Example: title *contains* `Tatort`, short text *but not* `Wiederholung`.

**Channels, Channel groups**

*Only search these …* limits the search to the selected channels or groups, *But not these …* excludes channels or
groups.

**Categories**

| Setting | Effect |
|---|---|
| Only search these categories | The programme has at least one of the selected categories |
| + Exactly these categories only | The programme only has categories from the selection (and at least one) |
| But not these categories | The programme has none of the selected categories |
| + Exclude exactly these categories only | Only programmes whose categories are all in the selection are excluded |

**Season/Episode/Rating**

- *Season* and *Episode* take a number or a range: `3`, `1-3`, `3-` (3 and up), `-3` (up to 3). Programmes without
  this information are then not found.
- *Rating from* only finds programmes with at least this parental rating; programmes without a rating are then not
  found.
- *Only programmes without season/episode* only finds programmes that belong to no series: neither season nor episode
  is known. Season and episode are then disabled. Daily soaps with an episode number but no season are left out as well.

**Days/Time**

- *Start from/until* limits the start of the programme, *End from/until* its end, both in the VDR's time zone. If the
  start of a window is later than its end, e.g. 23:00 to 01:00, it spans midnight.
- *Days* limits to weekdays. No selection means all days.

**Duplicates**

With *Check for duplicates* the search timer creates no timer for a programme that has already been recorded or
scheduled. The checked fields (title, short text, season, episode) are compared with all entries of the
[timer duplicates](#timer-duplicates) – across all search timers. If a checked field is missing for a programme (e.g. no
short text), it only matches entries where it is missing as well. At least one of the checked fields must have a value,
otherwise there is no duplicate check.

Typical for series: *Title* and *Short text*, or *Title*, *Season* and *Episode*.

Independently of this, a search timer never creates two timers for the same programme.

**Buttons**

*Test* starts a [test run](#test-run) with the values in the dialog, without saving. *Save* stores the search timer; it
runs at the next cycle. If an input is invalid, the section concerned is expanded and the field is marked.

### What happens during a run

For every programme found, the search timer checks in turn:

1. Is the channel on its VDR? If not, the programme is skipped.
2. Has it already been recorded or scheduled according to the duplicate check? Then it is skipped.
3. Is there already a timer without a search timer for it, e.g. created manually in the VDR? Then the search timer
   adopts this timer instead of creating a second one. Its times stay unchanged.
4. Otherwise it creates a new timer. Start and end include the VDR's margins, with VPS the VPS time. The file name is
   `Title~01x05 - Short text` (customisable, see README).

Every programme created or adopted is entered in the [timer duplicates](#timer-duplicates).

If a programme later moves in the EPG, the server adjusts the timer's times, as long as they were not changed manually.

### Test run

▶ in the overview or *Test* in the dialog shows all programmes the search timer would find now, with channel, time,
title, short text, episode, rating and category. The duplicate check is not applied, and no timers are created.

- Clicking a row shows the description.
- *Create timer* opens the timer dialog with the values of this programme, e.g. to record a single episode manually.

## Channel mapping

This page sets which external EPG channels belong to which VDR channel. Without a mapping, a channel only gets the EPG
the VDR receives itself.

### Overview

Per VDR channel: number, channel group, name, channel ID, and on the right the mappings in the form
`1. Display name, source (ext ID)`. ✎ opens the dialog.

### Editing a mapping

The current mappings are at the top, below them all channels of the external sources with logo, name, source and ext ID.

- ＋ in the list adds a channel, − removes a mapping.
- The filter field above the list searches name, source and ext ID.
- The number before each mapping is the **order**. The numbers must be unique, and `1` must be used (or there is no
  mapping at all).
- Mappings marked *[currently not delivered]* belong to channels their source does not deliver at the moment.

The order works like this:

- **Source 1** provides the programme grid. Its programmes are merged with those of the VDR if time and title match.
  Short text and description then preferably come from this source; title, event ID and VPS come from the VDR.
  Programmes known only to the VDR or only to source 1 are taken over as well.
- **Further sources** (2, 3, …) only add: their matching programmes provide additional descriptions and details such as
  cast and ratings.

The change applies immediately; the channel gets the new EPG at the next merge. The mapping can be
[exported](#export) as `channelmap.conf`; for how the file and the web interface relate, see the README.

## Switch timers

For programmes you want to watch but not record. They are created in the details dialog of the [TV guide](#tv-guide)
with *Switch*. They need the plugin version 0.8 or later with option `-s`.

60 seconds before the start the VDR shows on its OSD e.g. "Tatort at 20:15 on Das Erste HD - OK to switch". *OK*
switches; without a key press it stays on its channel. During a replay only a note is shown. If the VDR is already on
the channel, it does not ask. If the programme moves in the EPG, it asks at the new time. If the switch timer is
created for a programme that is already running, the VDR switches right away without asking (during a replay only a
note is shown). If it was created before the start and the VDR is only switched on during the programme, it asks
("Tatort is running on Das Erste HD - OK to switch").

The overview shows all switch timers with their result:

| Status | Meaning |
|---|---|
| waiting | The VDR asks 60 seconds before the start |
| switched | Confirmed with *OK*, or the channel was already on |
| not switched | Not confirmed, or a recording was being played back |
| not possible | The channel is missing on the VDR, or switching failed (e.g. no free tuner) |
| missed | The programme has ended without a report from the VDR (switched off or plugin without `-s`) |

*Delete selected* removes switch timers; the server deletes them itself one week after the programme has ended.

## Timer duplicates

The list contains all programmes for which a search timer has created or adopted a timer. It is the memory of the
[duplicate check](#editing-a-search-timer): whatever is listed here is not recorded again by any search timer with a
matching duplicate check, even if the recording was deleted long ago.

Columns: VDR, channel, start, end, title, subtitle and episode (`S01E05`, `??` = unknown).

Entries are not deleted automatically. Deleting makes sense if a programme should be recorded again, e.g. because the
recording failed: select the entries, *Delete selected*. At the next run the search timer creates a timer again, if the
programme is still in the EPG.

## VDRs

All VDRs that have registered with the server at least once.

| Column | Meaning |
|---|---|
| VDR | Name of the VDR (`SVDRPHostName`) |
| Status | *online* if the VDR has reported within the last 20 minutes, otherwise *offline* |
| Last seen | last registration, in the VDR's time zone. The server updates it only every 5 minutes |
| Plugin version | version of `vdr-plugin-extepg`. *unknown (older plugin)*: the plugin does not send its version yet |
| MAC address | network interface the VDR uses to reach the server (or set with `--mac` in the plugin); basis for Wake-on-LAN. *-*: none reported yet, e.g. with older plugins |
| Wake-on-LAN | *disabled*: `wol` not enabled. *no MAC*: cannot be woken. *ready*: will be woken with the next new timer. *woken* or *failed* with time and number of new timers or *manual*: last wake attempt; on failure the tooltip shows the message, the attempt is repeated with the next timer event. Followed by *card: WOL off* or *card: no WOL* if the plugin (0.7 or later) reports Wake-on-LAN on the network card as disabled or not supported; the server still sends packets, in case WOL is only enabled on shutdown |
| Action | *Wake* sends a magic packet immediately, regardless of new timers and even if `wol` is not enabled. Only with a known MAC address. The trash can removes the VDR, see below |
| Address | host and port of the HTTP server in the plugin, used by the server to reach the VDR |
| Time zone | time zone of the VDR |
| Margin before / after | recording margins in minutes, as set in the VDR |

With `wol=enabled` in `/etc/extepg/extepg.properties` the server wakes a VDR via Wake-on-LAN as soon as a new timer
was created for it, in the web interface or by a search timer. This needs a MAC address in this list. A VDR is woken
only once per new timer, also across server restarts; if it is already running, the packet does no harm. Details in the README.

**Removing a VDR:** The trash can in the *Action* column deletes a VDR that is no longer needed, after a confirmation.
Its timers, its timer duplicate entries and its channel list are deleted on the server; nothing changes on the VDR
itself. If search timers create timers for this VDR, it cannot be removed: the confirmation then names the search
timers in which another VDR has to be chosen first. If the plugin keeps running on the VDR, it registers again within
a few minutes and sends its timers again; to remove it for good, switch off the plugin first.

## Data sources

The two internal grabbers and the import of the episode lists from eplists.de. Settings made here are stored in the
database; they take precedence over `/etc/extepg/extepg.properties` and apply immediately, without a restart.
**Reset to file** deletes the stored values of a section; the values from the file apply again. The confirmation
shows these values; if the reset disables a grabber, it is cleaned up as when disabling it. The button is only active
if something is stored for the section.

**Internal grabbers**

- **Enabled** switches the grabber on or off. Disabling it asks for confirmation, then deletes its channels and EPG and
  stops a running fetch. Channel mappings are kept. After enabling it again, the grabber fetches the data with the
  next cycle, within 10 minutes.
- **Wait time (hours)** between two fetches, 6 to 720. The server checks every 10 minutes whether a fetch is due.
- **Start now** fetches the data immediately without waiting. The grabbers run one after the other: if the other one
  is running, the status shows *waiting to start*.

**Episode lists (eplists.de)**

- **Check interval (days)**, 3 to 365: how often the server asks eplists.de for a new version. After an error it
  retries after one hour.
- **Start now** checks immediately. The archive is only downloaded if eplists.de offers a newer one, otherwise the log
  shows *No new episodes available*.
- *Last run* counts since the server start; the server checks once after every start. *Episode list date* is the date
  of the last imported archive.

The page refreshes the status every 5 seconds.

## Export

- **Export EPG** downloads the complete merged EPG as `epg.data` in VDR format.
- **Export channel mapping** downloads the current mapping as `channelmap.conf`. Stored as
  `/etc/extepg/channelmap.conf` it serves as a backup, see README.

## Diagnosis

Prepared queries for troubleshooting, e.g. when an event is not enhanced or an event shows up in the wrong place. The
queries only read, change nothing and are cancelled after 60 seconds. At most 1,000 rows are shown.

1. Choose the **Diagnosis** at the top; below it is a description of what it shows.
2. Fill in the fields the diagnosis needs (marked with *, the others are optional). As **Channel ID** pick a channel
   from the list or type an ID, e.g. `C-61441-10002-53326`. **Title** searches for part of the title, ignoring case.
3. **Run** (or Enter). *SQL query* shows the query with the values filled in.

| Diagnosis | Shows |
|---|---|
| Sources of a channel | mappings of the channel with number and time range of XMLTV events per source, plus VDR EPG and merged EPG |
| Origin of the merged EPG | rows per channel grouped by whether they come from VDR, XMLTV or an eplist and whether they were enhanced |
| Airings of a title | all airings of a title with short texts, season/episode and enhanced status |
| Check VDR to XMLTV matching | for every VDR event the nearby XMLTV events and which merge rule applies |
| XMLTV-only events in the VDR range | XMLTV events without a VDR counterpart in a period the VDR already has EPG for, with the overlapping VDR events |
| Time range of a channel | VDR EPG, XMLTV events and merged EPG of a channel in a time range |
| Eplist entries | episode list entries for a series title |
| VDRs | registered VDRs with plugin version, last contact, Wake-on-LAN and timers per status |
| Timers | timers with sync status and timer lines |
| Server status | table `status`, waiting channels, latest migrations, database |
| Tables and write load | table sizes and writes per hour |
| Custom query | any SQL, see below |

**Custom query:** Enter any SQL here, e.g. a query sent by the developer. *Run* or Ctrl+Enter executes it. The same
limits as above apply, so it cannot change data (e.g. "cannot execute DELETE in a read-only transaction"). Exactly one
statement is allowed; a trailing semicolon is fine, but nothing may follow it. Every custom query is logged with its
SQL in the server log. After running a predefined diagnosis, **Edit as custom query** copies its SQL with the values
filled in into the input field so it can be modified.

**Report for the developer:** Every run is added to the session's report with its parameters, query and result (the
last 20). **Download report** returns it as a Markdown file including server and database version; send this file to
the developer, e.g. in an issue. Long texts are cut to 300 characters there. **Clear report** starts over.
