# SCRTVWR

Made this Media Viewer Application to brush up my Kotlin skills.
Nothing out of the ordinary here.

## Serving media from a PC

From the repository folder, run:

```powershell
python tools/media_http_server.py 8000 --bind 0.0.0.0 --directory "D:\Media"
```

Replace `D:\Media` with the folder you want to browse. Stop any other server using port 8000
first. Add `http://<PC-LAN-IP>:8000/` as an HTTP server in SCRTVWR.

To require a password, pass it with `--password`. Browsers then ask for a username and
password; enter the same ones in SCRTVWR when adding the server, or tap the key on its card
later. Any username works unless you also pass `--user`.

```powershell
python tools/media_http_server.py 8000 --bind 0.0.0.0 --directory "D:\Media" --password "your-password"
```

Other users of the PC can see command lines, and PowerShell keeps them in its history. To keep
the password out of both, put it on the first line of a file and pass `--password-file` instead,
or set `MEDIA_HTTP_PASSWORD`.

```powershell
python tools/media_http_server.py 8000 --bind 0.0.0.0 --directory "D:\Media" --password-file "$HOME\media-password.txt"
```

This is HTTP Basic auth over plain HTTP, so the password is not encrypted on the network. It
keeps out casual visitors on a trusted home network, not someone watching its traffic.

This server uses Python's standard library and supports byte ranges (`206 Partial Content`),
so the video player can seek without downloading everything before the requested position.
Expected connection resets when the player seeks or stops do not print a traceback.
The ordinary `python -m http.server` still works for browsing, but lacks byte-range support.

Remote videos have no app file-size limit. They stream directly with a 32 MiB memory buffer
target and no video file or persistent video cache on the phone. Consumed playback data is
discarded; finishing, stopping, or closing the player releases its buffers. A slow read may wait up to
60 seconds before failing; total playback duration is unrestricted.

Remote images and archives also have no download-size cap, subject to available disk space.
Images download to a temporary file, decode at the requested resolution, and delete the
original temporary file after decoding, failure, or cancellation. Small decoded thumbnails
may remain cached. Archives need a complete local copy for ZIP/RAR random access and use a
1 GiB default cache budget; the archive being opened is retained even if it exceeds that budget.
The existing 128 MiB limit on each decompressed archive image remains in place.

## Downloading from HTTP servers

In **Others**, enable **Show file actions**. On an HTTP file or folder, choose
**Download / copy**, then **Choose folder** to select internal storage, an SD card, or USB
storage through Android's folder picker. Long-press to select multiple entries and use the
download button. Alternatively, copy the entries, open a local directory from **Storage**,
and tap **Paste here**; this also supports writable storage roots that Android's picker
does not offer. Android storage permissions and protected-directory restrictions still apply.

Folder downloads preserve subfolders, hidden files, and empty directories. Existing files
are skipped by name, regardless of size or contents; matching folders are reused and their
contents are copied recursively. A file blocking a folder name reports an error. Transfers run
sequentially in a foreground service and continue after leaving the browser. Tap the notification or open
**Others → Downloads** for file counts, transferred bytes, average speed, current-file
progress, source, destination, saved name, timestamps, cancellation, and retry.

Each new HTTP Download / copy task also records **Speed diagnostics** under **Details**.
These show overall speed, speed excluding the initial scan, completed files per second,
average completed-file size and time, and cumulative times for folder scanning, waiting for
HTTP responses, reading the network, writing storage, setting up destinations, opening/closing
streams, and finalizing files. This helps distinguish many-small-file overhead from slow
network reads or destination writes. Measurements use a monotonic clock and exclude queue wait.
Scanning includes folder listing and folder setup, so those timings overlap rather than add up.

Tap **Export diagnostics JSON** on a task to save a snapshot through Android's document picker.
The versioned JSON includes task status, discovered/copied/skipped file counts, byte counts,
timings in milliseconds, rates, and completed-file size groups (up to 64 KiB, up to 1 MiB,
up to 16 MiB, and larger). File averages and groups include setup, HTTP, IO, and finalization
for successfully saved files; skipped and partial files are excluded. Bytes written and
overall rates include partial-file writes, even if the partial file is later removed.
Transfer settings include the copy buffer, request timeouts, sequential concurrency, and
whether the destination uses a document provider or filesystem access.
The export contains source URLs, destination paths, file names, and errors for troubleshooting.
Diagnostics remain with the latest 100 finished tasks, including failures and cancellations.
Older history has no retroactive measurements. An interrupted task retains its last saved
snapshot; time while the app was stopped is not counted. Aggregates have fixed size and no
per-file log grows with the transfer.

The latest 100 finished transfers remain in history across app restarts. Cancelling removes
the current partial file when the storage provider permits, while completed files and created
folders remain. A process kill can leave a hidden `.part` file. Retry reuses the same folder
tree, skips existing files, and downloads missing files from the beginning.
[Android background transfer timeouts](https://developer.android.com/develop/background-work/services/fgs/timeout) stop the
service and mark remaining work interrupted. These downloads are saved files, independent
of the media cache; clearing the cache or download history does not delete them.

## Search and viewer actions

Tap Search in the directory browser to search file and folder names, including subfolders by
default. Turn off **Include subfolders** to search just the open folder. Combine the existing
media-type chips with **Size and date filters** to filter by minimum/maximum file size in MiB
and modification date. Size and date filters also work with an empty search query. Searches
stay inside the open folder, skip hidden folders unless enabled, and do not expand archives.
HTTP searches visit the server's folder listings and request metadata only for matching files
when a filter or sort needs it. Files without the required metadata are excluded.

Both viewers have an **Open with** toolbar button as well as their existing menu/tray option.
It offers installed apps for a local file or remote URL. Individual images inside an archive
do not have a standalone file to hand to another app. Password-protected URLs may require the
other app to sign in separately.

## Purge Mode

In the directory browser, enable **Purge Mode** while browsing internal shared storage to
see each folder's total file size, including hidden files and nested folders. Every completed
subfolder total is saved, including folders found during recursive searches, so navigating,
sorting, returning to the app, and ordinary refreshes reuse the saved values. Sizes persist
across app restarts. Newly encountered folders without a saved total are calculated once.
Use **Largest first** or **Smallest first** to sort by those totals.
List, grid, and timeline views show the totals. The mode is unavailable on SD cards, USB
storage, and HTTP servers.

The scan skips the internal storage `Android` tree and symbolic links. Unreadable folders
show **Size unavailable**; incomplete totals show **≥** and **incomplete**. These are file
byte totals, not allocated disk space or app-private system storage usage. Tap the **reload
icon inside the Purge Mode button** to recalculate the current folder and all its subfolders,
including hidden folders. Previous values stay visible until their replacements finish.
Saved totals otherwise stay unchanged, even after file operations; reload an ancestor to
update its total after recalculating a child. Existing file actions and delete confirmations
continue to apply; enable file actions in Settings to delete folders.

## Cache controls

Under Settings, **Media cache** shows thumbnails, viewer copies, archives, temporary downloads,
and available device storage. Usage updates while Settings is visible. The three completed-file
cache limits are adjustable and saved; defaults are 64 MiB, 512 MiB, and 1024 MiB respectively.
Older copies are evicted when limits are reduced. The most recent viewer copy or archive is
retained even when it exceeds its budget, and active downloads may temporarily use more space.

**Clear cache** removes cached previews, viewer copies, and completed remote archives after
active readers and downloads finish. Original media, bookmarks, history, and server settings
are preserved. Screens that remain active can create new cached files afterward.

## Verification

For HTTP downloads, verify a single file, a folder with nested/hidden/empty subfolders, and
multiple selected entries. Try the folder picker and browser copy/paste on internal storage
and a removable volume. Repeat a download into the same directory and confirm existing files
are unchanged, matching folders are reused, and the tracker counts skipped files without
transferring them again. Cancel a large file, disconnect the server, fill the destination, and revoke
the folder grant; check the tracker reports cancellation or failure and retry skips completed
files while filling missing contents in existing folders. Leave the app during a transfer,
open the tracker through its notification, and restart the app after a completed transfer
to check history. The unit coverage for HTTP output
streams and scan cancellation is in `HttpDirectoryDownloadTest`. Device tests for matching
destination names and recursive folder reuse are in `DownloadDestinationTest`.

For diagnostics, compare a single large file with a folder of many small files. Open each
task's Details and export JSON while active and after completion. Check copied/skipped/total
counts, size-group counts and byte totals, and that scan time is excluded from transfer rates.
Repeat into the same destination to check all-skipped transfers have no completed-file averages.
Also export cancelled, failed, empty-folder, zero-byte-file, and restored-history tasks;
undefined rates should be JSON null, and final timings should stop increasing. Cancelling the
export picker should leave the transfer running. Try a failed export destination and confirm
the error is reported. Reopen Downloads after restarting the app to check saved diagnostics.
`TransferDiagnosticsTest` covers rates, completed-file averages, size-group boundaries, and
stopped timing phases. `TransferDiagnosticsJsonTest` covers JSON round trips and export fields
on a device or emulator.

From the repository folder, run these when you want to verify changes:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
python -m unittest discover -s tools/tests
```

On a device, open an image over 64 MiB, an archive over 512 MiB, and a multi-gigabyte video.
Seek near the end of the video, then switch videos, finish playback, and leave the viewer.
Replay a finished video and verify repeat-one/repeat-all still work. Check that video
playback creates no downloaded video files. Cancel an archive or image
download and check that its partial file is removed. The server should log `206` for video
range requests; unsupported codecs or damaged files can still fail independently of size.
