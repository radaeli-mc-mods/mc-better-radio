# Changelog

## [0.3.1] - 2026-12-07

### Fixed

- Fixed music glitching when opening and closing GUIs while the player is paused.

### Changed

- Bumped minimum version of R-UI Lib to 0.12.0, fixing tooltip issues.

## [0.3.0] - 2026-11-27

### Added

- Added confirmations when saving, queueing and removing tracks.

### Changed

- Redesigned the player with the Workshop theme, persistent playback controls and five side tabs.
- Moved the searchable music library into its own player tab.
- Updated track details with separate titles and artist or category labels, plus native disc thumbnails.
- Requires R-UI Lib 0.11.0 or newer.

### Fixed

- Fixed keyboard focus after actions that remove or replace a track row.
- Prevented playback shortcuts from interrupting text entry in the library search.

## [0.2.0] - 2026-10-14

### Added

- The full Better Radio player and settings are now available on Forge 1.20.1.

### Fixed

- Paused music stays paused after closing the player and resumes only after a direct play action.

## [0.1.1] - 2026-10-14

### Fixed

- Paused music stays paused instead of being replaced by another track, including after reloading the world or game.

## [0.1.0] - 2026-10-09

### Added

- A personal music player on NeoForge 1.21.1 with playback controls, a queue, listening history, playlists, and shuffle.
- Track names, playback progress, and clear states for paused music, startup, and intervals between songs.
- A searchable music library with background tracks and discs, including music from compatible mods. Save favorites directly from your history.
- Free flow with adjustable biome preference and separate interval settings for Free flow and Playlist, including Non-stop.
- Saved playlists and preferences across sessions, plus a choice of startup mode.
