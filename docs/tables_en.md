# Database tables

*Deutsche Fassung: [tabellen.md](tabellen.md)*

This overview describes all tables of the database. They are defined in the Flyway migrations under `src/main/resources/db/migration`:

- `V1__create_table.sql`: base tables and composite types
- `V2__searchtimer_tables.sql`: search timers
- `V5__helper_functions.sql`: helper tables for overlaps and gaps
- `V7__recordings.sql`: recordings

The tables are in the schema set by `DB_SCHEMA` and have no prefix. Times of type `bigint` (`start_time`, `stop_time`, `last_seen` etc.) are Unix timestamps in seconds.

The ER diagram with all columns and foreign keys is in [database-er-diagram_en.md](database-er-diagram_en.md), as an image in [database-er-diagram_en.svg](database-er-diagram_en.svg).

## Overview

| Table | Content | Written by |
|---|---|---|
| `xmltv_channel` | Channels from XMLTV sources | `insert_xml` |
| `xmltv_epg` | Programmes from XMLTV sources | `insert_xml` |
| `xmltv_epg_errors` | Faulty XMLTV entries | currently unused |
| `vdr_epg` | EPG received by the VDRs themselves | REST `insertvdrepg`, `dropoutdated` |
| `vdr_channels` | Channel list per VDR | REST `insertvdrchannel`, read by `getchannelsconf` |
| `channel_mapping` | Mapping of external channels to VDR channels | channel mapping, REST `insertvdrchannel` |
| `eplists` | Episode lists | job `Episodes` |
| `eplist_files` | Last imported state per series file | job `Episodes` |
| `epg_merge` | Merged EPG from VDR and XMLTV | job `merge` |
| `epg_merge_overlaps` | Overlapping programmes | `epg_merge_find_overlap()` |
| `epg_merge_gaps` | Gaps between programmes | `epg_merge_find_gaps()` |
| `categories` | Known EPG categories | during merging |
| `vdrs` | Registered VDRs | REST `hello`, `updatemargins` |
| `timers` | Timers of all VDRs | REST `timerupdate`, GUI, search timers |
| `timer_duplicate_done` | Programmes for which a search timer has already created a timer | search timers, GUI, REST `deletetimerduplicates` |
| `searchtimer` | Search timers | GUI, REST `updatesearchtimer` |
| `status` | Key-value store for application state | various jobs |
| `debug_grabber_xml` | Last input of the internal grabbers, for debugging | `insert_epg_internalgrabber1/2` |
| `recordings` | Recordings from `recording.dir` | Job `Recordings` |

## EPG sources

### xmltv_channel

Channels from XMLTV sources, one row per channel and source. Unique on `(ext_id, source)`.

| Column | Meaning |
|---|---|
| `id` | Primary key |
| `ext_id` | Channel ID within the source, e.g. `DasErste.de` |
| `source` | Name of the source, as in `insertxmltvepg?src=` |
| `display_name`, `icon`, `url` | Data from the XMLTV file |
| `grabber` | Kind of grabber: `external` (default), `internal1`, `internal2` or `unknown` |
| `configured` | Programmes are only taken over for channels with `true` |
| `status` | State after the last import: `0` = no longer in the file, `1` = new, `2` = updated |

### xmltv_epg

Programmes from XMLTV sources. Unique on `(xmltv_channel_id, start_time)`.

The IDs start at `0x10000`. They are therefore always higher than the 16-bit event IDs of the DVB EPG, and the plugin can tell from the ID whether an event comes from XMLTV.

| Column | Meaning |
|---|---|
| `id` | Primary key, also the XMLTV event ID |
| `xmltv_channel_id` | Channel, foreign key to `xmltv_channel` |
| `channel_id` | Array of the VDR channel IDs the programme is mapped to via `channel_mapping` |
| `start_time`, `stop_time`, `duration` | Time span, duration in seconds |
| `title`, `title_episode`, `short_text`, `description` | Texts |
| `director` … `guest`, `actor` | Credits. `actor` has the type `actor_type[]` with name, role, image and URLs |
| `category`, `keyword` | Categories and keywords |
| `language`, `orig_language`, `country`, `created_at` | Further XMLTV data |
| `video`, `audio` | Features as types `video_type` (HD, 16:9, subtitles, repeat, live …) and `audio_type` (stereo, Dolby …) |
| `episode_num` | Episode number in the source's format |
| `rating`, `star_rating`, `review` | Age ratings, star ratings and reviews as type arrays |
| `icon`, `url`, `image` | Images and links |
| `status` | State after the last import, `0` = no longer in the file |

### xmltv_epg_errors

Intended for faulty XMLTV entries. `xmltv_epg_entry` holds the entry as JSON, `time` the time of the error. Writing to it in `insert_xml` is currently commented out, so the table stays empty.

### vdr_epg

EPG events the VDRs receive themselves and report with `insertvdrepg`. There is no primary key. Unique on `(channel_id, event_id, start_time, table_id)`.

| Column | Meaning |
|---|---|
| `channel_id` | VDR channel ID |
| `event_id` | DVB event ID |
| `start_time`, `stop_time`, `duration` | Time span |
| `table_id`, `version` | Origin in the DVB EIT. `dropoutdated` uses them to delete outdated events |
| `title`, `title_episode`, `short_text`, `description` | Texts. A part in parentheses at the end of the title is stored in `title_episode` |
| `parental_rating`, `vps`, `aux` | Age rating, VPS time, auxiliary data |
| `status` | `1` after writing |

### vdr_channels

Channel list per VDR, as reported with `insertvdrchannel`. Unique on `(vdr, channel_id)`. Channels a VDR no longer reports are deleted.

| Column | Meaning |
|---|---|
| `vdr` | Name of the VDR (`vdrs.name`, not a foreign key) |
| `channel_id`, `channel_number`, `channel_name`, `channel_group` | Channel data from the VDR |
| `lcn` | Logical Channel Number |
| `raw` | Channel line as in `channels.conf` |
| `status` | `1` = new, `2` = updated |

### channel_mapping

Maps channels of external sources to a VDR channel. The configuration format is the same as in `vdr-epg-daemon`, see `configuration/channelmap.conf`. Unique on `(ext_id, channel_id, source, merge)`.

| Column | Meaning |
|---|---|
| `ext_id` | Channel ID in the source. `0` for the VDR channel itself |
| `channel_id` | VDR channel ID |
| `source` | Source, e.g. `vdr`, `xmltv` or `web.magentatv.de` |
| `merge` | Order of the sources when merging, `1` = first source. `0` for the VDR channel |
| `channel_number`, `channel_group`, `channel_name`, `format` | Channel data |
| `last_merge` | Time of the last merge |
| `status` | State after the last read of `channelmap.conf`: `0` = dropped, `1` = new, `2` = existing. `3` = changed in the GUI (`update_channel_mapping`) |

### eplists

Episode lists used to determine season and episode of a programme. Unique on `(title, short_text, season, episode)`.

| Column | Meaning |
|---|---|
| `id` | Primary key, referenced by `epg_merge.eplist_id` (set to NULL on delete) |
| `title`, `short_text` | Series title and episode title |
| `season`, `episode`, `nummer` | Season, episode within the season, running number |
| `ermittler`, `ort`, `sender` | Additional data (investigator, location, broadcaster), e.g. for crime series |
| `thetvdbseason`, `thetvdbnumber` | Season and episode at TheTVDB |

### eplist_files

Last imported state per series file from eplists.de. The `Episodes` job skips files whose content has not changed since the last successful import. Unique on `serie`.

| Column | Meaning |
|---|---|
| `serie` | Name of the series file without `.episodes`, equals `eplists.title` |
| `hash` | SHA-256 of the file content at the last successful import |

## Merged EPG

### epg_merge

Result of merging VDR and XMLTV EPG. The VDRs get their EPG from this table (`collectedepg`, `getepgcache`). Unique on `(channel_id, start_time)`.

| Column | Meaning |
|---|---|
| `channel_id`, `channel_group` | VDR channel and channel group |
| `start_time`, `stop_time` | Time span |
| `vdr_event_id` | Event ID from `vdr_epg`, if any |
| `xmltv_event_id` | ID from `xmltv_epg`, if any |
| `other_xmltv_event_id` | Further matching XMLTV events from other sources |
| `title`, `short_text`, `description`, `aux` | Texts from VDR, XMLTV or generated |
| `season`, `episode`, `eplist_id` | Season and episode, optionally with a reference to `eplists` |
| `parental_rating`, `category` | Age rating and categories |
| `status` | Processing state during merging |
| `difference` | Intended for the deviation between the sources, currently never set |
| `enhanced` | `enhance_description` has already extended the description (prevents appending twice) |

There are deliberately no foreign keys to `vdr_epg` and `xmltv_epg`, because an entry can exist without a VDR event.

### epg_merge_overlaps

Helper table, filled by `epg_merge_find_overlap()`. Lists programmes that overlap with the previous programme on the same channel. Holds the data of both programmes, the overlap in seconds (`overlap_seconds`) and the times also as `timestamp`.

### epg_merge_gaps

Helper table, filled by `epg_merge_find_gaps()`. Lists gaps between consecutive programmes of a channel, with the programme before and after, and start, end and duration of the gap (`gap_duration_seconds`).

### categories

All known EPG categories (`category`, unique). Extended during merging and used for selection in the search timer filters.

## VDRs and timers

### vdrs

Registered VDRs. Unique on `name`.

| Column | Meaning |
|---|---|
| `id` | Primary key, referenced by `timers.vdr_id` and others |
| `name` | Name of the VDR (`SVDRPHostName`) |
| `host`, `port` | Address of the plugin's HTTP server |
| `tz` | Time zone of the VDR |
| `last_seen` | Last `hello` call |
| `margin_start`, `margin_stop` | Recording margins from `updatemargins` |

### timers

Timers of all VDRs. Unique on `(vdr_id, channel_id, day, start, stop, weekdays)`, with `NULLS NOT DISTINCT`: rows with `NULL` in one of these columns are also treated as equal.

| Column | Meaning |
|---|---|
| `id` | Primary key, passed to the VDR as `f3` during timer synchronisation |
| `vdr_id` | VDR, foreign key to `vdrs` |
| `timer_id` | ID of the timer in the VDR |
| `searchtimer_id` | Search timer that created or adopted the timer. An existing single timer without a search timer is adopted when a search timer finds the same programme (same event ID, similar start time); `times_fixed` is set in that case |
| `flags`, `channel_id`, `day`, `first_day`, `weekdays`, `start`, `stop`, `priority`, `lifetime`, `filename`, `pattern`, `aux` | Timer fields as in VDR's `timers.conf`. `start` and `stop` in `HHMM` format in the VDR's time zone. `day` is the start of the recording day (00:00 in the VDR's local time). For repeating timers (`weekdays > 0`) `day` is always `0`, because the VDR resets the value itself. The first day is then stored in `first_day` |
| `event_id` | Related event |
| `start_time`, `stop_time` | Time span as timestamps, truncated to minutes |
| `raw_data` | Timer line as reported by the VDR |
| `status` | Synchronisation state: `V` = as in the VDR, `A` = add, `U` = change, `D` = delete, `X` = only internally during `timerupdate`. Details in [rest-api_en.md](rest-api_en.md#timers) |
| `version` | Change counter. A trigger increments it when timer fields or the status change |
| `times_fixed` | Times were changed in the GUI or on the VDR. Otherwise `adjust_searchtimer_timers` moves the times of search timer timers along with shifted events |
| `sent_at`, `sent_version`, `sent_data` | Time, version and content of the last hand-over to the VDR (`gettimerupdates`). If the timer was changed afterwards (`version <> sent_version`), `marktimerupdate` does not set it to `V`: it stays `U`, and `sent_data` becomes the new `raw_data`. Otherwise it becomes `V`, and `raw_data` is set to `sent_data` as well. An `A` timer that was already handed over (`sent_at` set) is not removed directly when it is deleted or moved to another VDR; it is set to `D` instead |

### timer_duplicate_done

Programmes for which a search timer has already created or adopted a timer. The search timers use it to detect duplicates by title, short text, season and episode. Also read and deleted through the REST endpoints `gettimerduplicates` and `deletetimerduplicates`.

| Column | Meaning |
|---|---|
| `vdr_id`, `searchtimer_id` | VDR and search timer |
| `channel_id`, `vdr_event_id`, `xmltv_event_id` | Programme |
| `start_time`, `stop_time`, `title`, `short_text`, `season`, `episode` | Programme data |
| `done` | Marks the entry as done (the recording has run, the VDR no longer reports the timer). It is set in `update_timer`; currently only shown in the GUI |

Entries are not deleted automatically. They can be removed manually in the GUI.

### searchtimer

Search timers that create timers automatically. Unique on `name`. Also read and written through the REST endpoints `getsearchtimers` and `updatesearchtimer`.

| Columns | Meaning |
|---|---|
| `channel_id`, `channel_exclude`, `channel_group`, `channel_group_exclude` | Channel filters as JSON |
| `title*`, `shorttext*`, `description*` | Search term and exclusion term per field. `*_type` sets the kind of search: `1` = exact, `2` = contains, `3` = regular expression, `*_case` the case sensitivity |
| `search_season`, `search_episode` | Filter on season and episode |
| `search_days` | Weekdays as a JSON array of abbreviations (`mon` … `sun`) |
| `search_time_from_from` … `search_time_to_to` | Time windows for start and end |
| `search_category`, `search_category_exclude` and the `*_all` fields | Category filters, `*_all` = all categories must match |
| `check_dups_title`, `check_dups_short_text`, `check_dups_season`, `check_dups_episode` | Which fields are compared in the duplicate check |
| `enabled` | Search timer switched on (default `true`). When switched off it creates and adopts no new timers; timers it already created are kept and still follow shifted programmes |
| `active` | Sets the "active" flag of the created VDR timers. Whether the search timer runs is controlled by `enabled` |
| `vps`, `only_vdr` | Use VPS, search VDR EPG only |
| `fsk` | Filter on the parental rating: only programmes with `parental_rating >= fsk` |
| `no_series` | Only programmes without season and episode (`season IS NULL AND episode IS NULL`), i.e. no series episodes |
| `priority`, `lifetime`, `filename` | Values for the created timers |
| `vdr_id` | VDR on which the timers are created |
| `compiled` | Search pattern generated from the criteria. A trigger regenerates it on every `INSERT` and `UPDATE` |
| `hits` | Number of matches at the last run or save, `-1` for an invalid expression |

## Other

### status

Key-value store for application state. Unique on `key`. Keys in use:

| Key | Meaning |
|---|---|
| `version` | Schema version, `1` on a fresh install |
| `last_channel_mapping` | State of the last channel mapping read |
| `last_eplist` | `Last-Modified` of the last fully imported archive from eplists.de, in milliseconds |
| other keys | Set with `update_lastgrab(name, ti)`, e.g. the last run of a grabber |

### debug_grabber_xml

Last input of the internal grabbers, for debugging, one row per grabber. Each run replaces the previous one.

| Column | Meaning |
|---|---|
| `grabber` | `internal1` (web.magentatv.de) or `internal2` (sample1) |
| `value` | Last processed input as JSON text |

### recordings

Recordings in the directory `recording.dir` (see README), one row per `.rec` directory. The table mirrors the directory: the job `Recordings` reads it after the start and then every `recording.waittime` minutes and calls `update_recordings(json)`. New recordings are inserted, existing ones updated (the `id` stays), vanished ones deleted. If the directory cannot be reached, the table stays unchanged. Deleted recordings (`*.del`) are skipped. The GUI reads it with `get_recordings()`. `get_recordings_name_mismatch()` (`V8__recordings_name_mismatch.sql`) returns the recordings whose title and short text appear in `eplists`, but whose name does not follow the scheme of `create_searchtimer_filename`, each with the expected name.

| Column | Meaning |
|---|---|
| `path` | Path of the `.rec` directory relative to `recording.dir`, unique |
| `name`, `folder`, `title` | Name as in VDR (folders separated by `~`), folder and last part of the name. Encoded characters in the directory name (`_`, `#XX`) are decoded |
| `edited` | Cut recording (name starts with `%`) |
| `pes` | Old format (VDR before 1.7, `*.vdr` files) |
| `start_time` | Start from the directory name, local time of the VDR (`timestamp` without time zone) |
| `channel_number`, `resume_id` | From the directory name (new format only) |
| `priority`, `lifetime` | From the info file, in the old format from the directory name |
| `has_info` | An info file was present |
| `channel_id`, `channel_name` | info `C` |
| `event_id`, `event_start`, `event_duration`, `table_id`, `version` | info `E`. `event_start` as Unix timestamp, `event_duration` in seconds |
| `info_title`, `short_text`, `description` | info `T`, `S`, `D` (`\|` as line break) |
| `genres`, `parental_rating` | info `G` (DVB genre bytes) and `R` |
| `components` | info `X` as JSON array with `stream`, `type`, `language`, `description` |
| `vps` | info `V`, Unix timestamp |
| `fps`, `frame_parameters` | info `F`: frame rate and further values (VDR 2.7: width, height, scan type, aspect ratio) |
| `errors` | info `O`: errors during the recording |
| `aux` | info `@`: additional data of plugins, e.g. epgsearch |
| `info_unknown` | All other info lines as JSON, by key letter |
| `video_files`, `video_size` | Number and size in bytes of the video files |
| `frames`, `length` | Frames from `index`, length in seconds (frames / frame rate) |
| `resume_frame` | Resume position from `resume` |
| `marks` | Cutting marks as JSON array with `position`, `offset` (seconds), `comment` |
| `recording` | Recording is running (file `.timer` present) |
| `other_files` | All other files with their size as JSON |
| `first_seen`, `last_seen` | First and last scan |

## Composite types

`V1__create_table.sql` creates these types for `xmltv_epg`: `image_type`, `url_type`, `actor_type`, `video_type`, `audio_type`, `rating_type` and `review_type`.

## Read access

The role `read_only` may use the schema and can only read `epg_merge`, `xmltv_epg` and `vdr_epg`. The search timers run their dynamically generated search query with this role (`guard_dynamic_select_epg_merge`), so the application's database user must be a member of `read_only` (`GRANT read_only TO extepg`).
