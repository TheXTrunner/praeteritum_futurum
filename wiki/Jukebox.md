# Jukebox Module

![jukebox-playing.png](images/jukebox-playing.png)

The Jukebox Module plays music discs stored in inventories connected through an adjacent I/O Module. Choose a fixed playlist order or shuffle the discs automatically. Craft it with one Jukebox and four Refined Scrap.

## Set Up the Jukebox

1. Install the Jukebox Module in a Machine Framework.
2. Install an I/O Module in a neighboring grid slot. Click the direction button beside it to connect the Jukebox in Queue mode. Shift-click an unconfigured direction to connect it in Shuffle mode.
3. Set the I/O Module's world-facing sides to `OPEN` where they point toward inventories containing music discs. The Jukebox reads discs from these open faces.
4. Put music discs in the connected inventories. You can also place a disc directly in the Jukebox's center slot.

![jukebox.png](images/jukebox.png)

Click the active direction button to cycle between Queue, Shuffle, and Disabled. Shift-click to cycle backward. Disabled disconnects the I/O Module and stops automatic loading; a disc placed in the Jukebox slot can still play.

## Choose a Playlist Mode

- **Queue** plays discs in order and loops back to the start. It scans open faces in this order: Up, Front, Back, Left, Right, then Down; Left and Right are relative to the machine's front. Within each connected inventory, it checks slots from first to last.
- **Shuffle** plays playlist positions in a random order. It tries each position before reshuffling, so a disc in the playlist is not repeated until the other positions have had a turn.

Only music discs are accepted in the Jukebox slot. Empty slots and slots without a recognized music disc are skipped.

## Disc Returns

When a song ends, the Jukebox returns the disc to the inventory slot it came from. If that slot has changed or cannot accept the disc, the module keeps it in its own slot and waits until it can return it to an available slot in a connected inventory. Autoplay pauses while a disc is waiting to be returned, so leave room in the connected inventories.

## Redstone Control

The Jukebox supports `IGNORE`, `HIGH`, `LOW`, and `PULSE` control. Redstone controls whether it loads and starts more discs; it does not interrupt a song that is already playing. In `PULSE` mode, each rising edge allows one disc to start, and more discs wait for more pulses. See [[Redstone]] for the shared signal rules and source badges.

A boundary Observer detects playback starting and stopping. It does not pulse for the per-tick playback countdown or when one disc transitions directly into another without playback stopping.

For other modules and their connection modes, see [[Modules]].