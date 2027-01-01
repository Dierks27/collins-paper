# collins-paper

Server half of **Collins**, the video-screen system for Minecraft: a Paper
plugin that creates screens and tells every player's client what to play on
them. The matching client mod lives in the sibling repository
`collins-fabric`; you need both.

This repository is a fork of [imsawiq/collins](https://github.com/imsawiq/collins)
by Sawiq, Zorsh and EssciZ, licensed under the GPL-3.0 (see `LICENSE` and
`NOTICE`). The fork starts from upstream commit `6d77f687adedc2814265116e76235d81d58bffbf` (branch 26.1) and
targets Paper 26.3.

## Build

Requires Java 25 for the compile toolchain, which Gradle provisions through
the foojay resolver when it is missing. Gradle 8.14 itself must run on JDK
21-24: point `JAVA_HOME` at one of those (a JDK 25 `JAVA_HOME`, as the
`collins-fabric` build wants, does not work with this Gradle version).

```bash
./gradlew build
```

The plugin jar is written to `build/libs/collins-paper-<version>-mc26.3.jar`.
GitHub Actions builds every push. A push to `main` that carries a new
`version` (in `build.gradle`) publishes the jar as Release
`v<version>-mc26.3`; pushing a `v*` tag does the same.

## Install

Drop the jar into the server's `plugins/` folder and restart. On first start
the plugin downloads `yt-dlp` and `ffprobe` into `plugins/collins-paper/tools/`
(see `config.yml`, section `ffprobe`).

## Permissions and whose screen it is

A screen belongs to the player who made it.

| Permission | Default | Lets you |
| --- | --- | --- |
| `collins.use` | everyone | make screens, and control, change and remove **your own** |
| `collins.admin` | ops | do that to **anyone's** screen, change the server-wide volume and hear radius, and reassign owners |
| `collins.url.any` | ops | put any address on a screen, not only YouTube and Twitch |
| `collins.remote.craft` | everyone | craft the TV Remote |

For an admin group that is not op, e.g. LuckPerms:
`lp group admin permission set collins.admin true` and
`lp group admin permission set collins.url.any true`.

- **Screens made before 1.8.0 have no owner** and can only be changed by
  admins. Hand one to a player with `/collins owner <screen> <player>` (the
  player has to be online); `/collins owner <screen> none` clears it, and
  `/collins owner <screen>` shows it.
- **Limit**: a player may own `screens.maxPerPlayer` screens (3 as shipped,
  0 = no limit). Admins have no limit.
- **Protected land**: with Towny or WorldGuard installed, a player cannot put
  a screen where they could not build (`screens.respectProtection`). Admins
  are not checked. With neither plugin installed nothing is checked.
- A name that is taken cannot be reused by someone who may not manage that
  screen.

## Commands (permission `collins.use`, player only)

- `/collins pos1`, `/collins pos2` - mark the two corners of a flat rectangle (looking at the blocks).
- `/collins create <name>` - create the screen from the selection.
- `/collins seturl <screen> <url>` - set a YouTube / Twitch / direct video URL.
- `/collins play|pause|resume|stop <screen>`.
- `/collins loop <screen> on|off` - replay when the video ends (default off). With a playlist on the screen, the whole playlist starts over instead.
- `/collins quality <screen> [auto|360|480|720|1080|1440|2160]`.
- `/collins seek <screen> <seconds>`, `/collins back <screen> <seconds>`.
- `/collins speaker <screen> <player|everybody>` - whose computer plays the sound (see "Who hears a screen").
- `/collins private <screen> on|off` - tell nobody outside the room of this screen.
- `/collins front <screen>` - the room on your side of the screen is the one that hears it.
- `/collins volume set <0..2>|reset`, `/collins radius set <1..512>|reset` (admins; both are server-wide and kept over a restart).
- `/collins playlist <screen> add <url>|remove <index>|play [index]|next|prev|list|clear|loop on|off|enable|disable`.
- `/collins list`, `/collins remove <screen>`.
- `/collins name <screen> <name...>` - name the video on the screen; `reset` goes back to the video's own title.
- `/collins playlist <screen> name <index> <name...>` - name a playlist video; `reset` as above.
- `/collins owner <screen> [player|none]` - show the owner; admins can change it.
- `/collins panel refresh [screen]` - admins: re-read `screens.panel` from `config.yml` and rebuild the panels of one screen or all (see below).
- `/collins remote [player]` - hand out a TV Remote (see below).

## Who hears a screen

Needs nothing new on the client: the mod 1.6.0 is enough.

- **The room, and nobody else.** A screen is heard by everybody in the closed
  room it stands in. The plugin finds the room by itself, from the air in
  front of the screen outward. Doors, gates, trapdoors, windows and fences
  count as walls, **also when they stand open**; a gap in the wall does not,
  so an archway makes two rooms one. It looks again every half minute and soon
  after a block changed.
- **No closed room** (a screen outdoors, a gap in the wall, a hall of more than
  `sound.maxRoomBlocks` blocks of air): it is heard on that side of the screen,
  `sound.radius` blocks far, 24 as shipped. Before 1.11.0 every screen was heard
  100 blocks far, through walls.
- **Outside the room** but within `sound.pictureRadius` (48 blocks) players see
  the picture without sound; once they have it, they keep it until 16 blocks
  farther away. Beyond that, and in other worlds, they are not told of the
  screen.
- **Stepping out** keeps the sound for `sound.graceSeconds` (4), and in the
  doorway everything stays as it was. Coming back does not start the video
  over. Teleporting away ends it at once.
- The screen's menu and the list say what was found: "Heard only in its room
  (1240 blocks)" or "No closed room: heard 24 blocks far".
- **The front.** In a wall between two rooms the video shows on both sides; the
  room in front is the one that hears it. The front is the side you stood on
  when you made the screen. An older screen is heard on both sides until
  somebody opens its menu or starts a video while in its closed room (or near
  it, where neither side has one). On the other side, or as long as the front
  is not known, the screen's menu shows a compass: click it, and the screen is
  heard where you stand. `/collins front <screen>` does the same.
- **After a restart** a video that was on starts from the beginning, at the same
  time for everybody.

**One speaker.** When two people watch at two computers in one real room, both
computers play the sound and it echoes. In the TV Remote's screen menu the
bottom row shows a jukebox (everybody hears it) and the heads of the players
in the room: click a head, and only that player's computer plays the sound
while the others see the picture. It changes at once, the video runs on, and
the choice is kept. When that player leaves the room or the server, everybody in
the room hears the screen until they are back: better than silence nobody can
explain. Only players with the client mod are offered.

**Private screens.** Stand in the room and click the glass in the screen's menu
(or `/collins private <screen> on`). From then on nobody outside that room is
told of the screen, not even its owner or an admin: no picture, no sound, no
name, nothing in `/collins list`, the remote's list or the tab key, and no
panel on the back of its wall.

- It needs a closed room; without one it is refused.
- The room as it was when you made the screen private is the one that counts,
  also after a restart: it is kept in `screens.yml`. A hole somebody makes in
  the wall later lets nobody in on it, neither the room next door nor the open
  air. Furniture may come and go.
- After enlarging the room, turn private off and on again.
- Should that entry in `screens.yml` be lost, nobody is shown the screen until
  its owner points the remote at it, standing in the room.
- Whoever may manage it can still use the commands by typing its name, e.g.
  `/collins private <screen> off` from anywhere.
- A new screen is not private until you make it so; do that before you put a
  video on it.
- An older plugin version knows nothing of private screens: after going back to
  1.10.0 they show and sound as all others do, and the choices of this chapter
  are dropped from `screens.yml`.

Settings are in `sound` in `config.yml` (added to an existing file on the first
start). The server-wide volume and hear radius somebody sets are kept in
`screens.yml`; `reset` goes back to 1.0 and to `sound.radius`.

## Video names

Videos show by name instead of by link: in the TV Remote's screen list, the
screen menu and the playlist, and in chat (`/collins list`, the playlist
commands).

- **Automatic**: the video's own title, from the site (YouTube, Twitch,
  RuTube, VK, ...). It comes from the same `yt-dlp` check the server already
  runs to measure a video's length, so it costs nothing extra. It appears a
  few seconds after a link is set or added. Videos saved before 1.10.0 are
  looked up one at a time at startup.
- **By hand**: `/collins name <screen> <name...>`, `/collins playlist <screen>
  name <index> <name...>`, or the remote ("Name this video" in the screen
  menu; right-click a video in the playlist). A name wins over the title;
  `reset` goes back to the title. Naming needs the same rights as changing
  the screen.
- A name belongs to one screen: naming a video on your screen never changes
  what it is called on someone else's. A site's title is shared by every
  screen with that link.
- Direct video files (`.mp4` and the like) have no title; they show their file
  name until someone names them.
- Names and titles are cut to 64 characters, and colour codes in them are
  ignored. They are kept in `plugins/collins-paper/titles.yml`.

## Screen panel

Every screen shows as a switched-off TV: a thin panel (black concrete as
shipped) lies over both faces of the screen's blocks. It is an ordinary
display entity, so **everyone sees it, including players without the client
mod**. With the mod, the video is drawn on top of it.

- The client mod draws the video 0.01 blocks out from the screen's blocks,
  on the side the viewer is on, so there is a panel on both faces and it sits
  closer than that: keep `offset + depth` below 0.01, or the panel covers the
  video (the console warns).
- `screens.panel` in `config.yml`: `enabled`, `block` (`BLACK_CONCRETE`,
  `WHITE_CONCRETE`, `WHITE_CARPET`, ...; a carpet is drawn as its wool, which
  has the same texture), `depth`, `offset`, `brightness` (-1 = the light of the
  world, 0..15 = always that bright). After a change, `/collins panel refresh`
  applies it without a restart.
- Panels are never saved with the world. They are spawned when a screen is
  created and when its chunk loads, and removed with the screen, so there is
  always exactly one per face. Screens made before 1.9.0 get theirs on the
  first start.
- A panel has no hitbox: it does not stop you hitting or placing blocks, and
  the TV Remote still finds the screen behind it.

## Which sites can be played

Every nearby player's game downloads the video itself, straight from the
address on the screen. So regular players can only use **YouTube and Twitch**
links; anything else is refused with "Only YouTube and Twitch links can be
played here." and nothing changes. This applies to `/collins seturl`,
`/collins playlist ... add` and the TV Remote alike.

- **Admins**: the permission `collins.url.any` (ops by default) lets its
  holder use any public http(s) address. For a non-op admin group, e.g.
  LuckPerms: `lp group admin permission set collins.url.any true`.
- An address an admin has put on a screen is approved: regular players can
  then play, pause and resume it (and reuse that exact address), but cannot
  set a different one.
- `security.allowedHosts` in `config.yml` is the list (YouTube and Twitch as
  shipped). A listed host covers its subdomains and nothing else:
  `youtube.com.evil.example` and `evil.example/?youtube.com` do not match.
- `security.restrictHosts: false` turns the limit off (any public address for
  everyone, as before 1.7.0). Both keys are added to an existing `config.yml`
  on first start.
- Addresses saved before 1.7.0 that are not on the list stop playing at
  startup (the console names each screen) until someone with
  `collins.url.any` sets or starts them again. They are never sent to
  players' games in the meantime.
- The check is on the address as typed. Where a listed site itself redirects
  is trusted.

## TV Remote

`/collins remote` gives you a TV Remote (`/collins remote <player>` gives one
to someone else), so nobody has to type the commands above. It can also be
crafted by anyone with the permission `collins.remote.craft`, who also get
the recipe in their recipe book on joining. Every player has that permission
by default; take it away with a permissions plugin, e.g. LuckPerms:
`lp group default permission set collins.remote.craft false`. To drop the
recipe altogether, set `remote.craftable: false` in `config.yml`.

```
  .  G  .      G = glass pane
  I  R  I      R = redstone dust
  .  I  .      I = iron ingot
```

Using it needs `collins.use`, like the commands. Everything it does goes through the same
code as the commands, and it needs nothing on the client beyond the mod.

- **Right-click while looking at a screen** (up to 200 blocks away): that
  screen's menu. Play / Pause / Resume / Stop, back and forward 30 seconds,
  loop, YouTube quality, Set URL, the playlist, who hears it, private, and
  Remove screen (click twice).
- **Right-click anywhere else**: the list of your screens (admins: all
  screens), with a New screen button and, for admins, the server-wide global
  volume and hear radius.
- **Set URL** and the playlist's **Add a video** close the menu and take your
  next chat message as the URL. The message is not shown to anyone. Type
  `cancel` to back out; it also gives up after 60 seconds. Set URL starts
  playing straight away.
- **New screen**: left-click one corner block with the remote, right-click the
  opposite corner, then type the screen's name in chat. Sneak-click cancels.
- **Playlist**: click a video to play it, shift-click to remove it. The shears
  button switches to "remove mode", where a plain click removes, for clients
  that cannot shift-click.

While you hold the remote it does nothing else: it does not break, place,
hit or open anything. The item is `BLAZE_ROD` by default (`remote.material` in
`config.yml`); only a hidden tag makes it a remote, so renaming it is harmless.

**Look**: `remote.item_model` (default `collins:tv_remote`) gives the remote
its 3D model from the server resource pack. The model is not inside the
plugin: it is the CraftBridge pack source
`plugins/CraftBridge/pack/sources/collins.zip`, so it can be changed in
Blockbench without a plugin release. Blank = the plain item. Remotes made
earlier pick up the model when their holder joins or uses them (only the
model and the glint change). `remote.glint` (default `false`) turns the enchantment shimmer
on or off; existing remotes follow the setting the same way as the model.

## Differences from upstream

- Regular players can only play YouTube and Twitch (`security.allowedHosts`,
  permission `collins.url.any` for everything else).
- The TV Remote item and its menus (`/collins remote`), with a custom model.
- Videos show by name: the site's title, or a name a player gives them.
- A screen is heard in its room and nowhere else, one player's computer can be
  the speaker, and a screen can be private.
- A visible panel over every screen, for players with and without the mod.
- Ported to Paper 26.3 (paper-api 26.3.build.230-stable, Java 25).
- The Modrinth update checker is off by default (`updates.check_modrinth` in
  `config.yml`); this fork is private and never published there.
- Screens have owners: `collins.use` (everyone) for your own, `collins.admin`
  (ops) for everyone's; a per-player limit; Towny/WorldGuard protection.
- Screen loop and playlists share one switch: `/collins loop <screen> on` makes a
  single video replay and a playlist start over from its first entry.
