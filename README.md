# FallingSky

A client-side Fabric mod for **Hypixel SkyBlock** (Minecraft 26.2).

All commands start with **`/sk`**. Type `/sk ` and press Tab to see them.

## Features

- [Mob glow](#mob-glow): outlines the mobs you hunt, and the souls they drop.
- [Chat alerts](#chat-alerts): big on-screen text and a sound when a chat message matches.
- [Collection tracker](#collection-tracker): what goes into your sacks and inventory, how much you get per hour, and what it is worth.

---

## Mob glow

Makes mobs whose name matches a pattern glow through walls, so they're easy to find (default: `Crypt Ghoul`).
Only mobs you have line of sight to are outlined.

**Soul highlighting:** when a glowing mob dies and drops a soul (an armor stand wearing a player head),
the soul glows too. Hypixel doesn't say which mob a soul came from, so the mod matches them up by where
the mob died and where the soul appeared shortly after.

| Command | What it does |
|---|---|
| `/sk glow` | Turn glow on / off |
| `/sk glow true` / `false` | Turn glow on / off |
| `/sk glowC <color>` | Outline color: `green`, `yellow`, `red`, `aqua` |
| `/sk glowE <regex>` | Which mobs glow, as a regex on the mob name (ignores case), e.g. `Crypt Ghoul\|Zombie` |

**Keybind:** `G` turns glow on / off (change it under Options → Controls).

---

## Chat alerts

Watches chat for a text. When it shows up, a big text appears on screen and a sound plays.

Use either one **temp text** (quick, not saved) or a saved **list** of texts. Each text in a list can show
its own screen text.

| Command | What it does |
|---|---|
| `/sk text <text>` | Set the temp text to look for |
| `/sk textstop` (or `/sk text`) | Turn alerts off: clears the temp text and the active list |
| `/sk textut <text>` | Default screen text. `&` color codes work, e.g. `&cBoss spawned!` |
| `/sk textmenu` | Open the settings screen |
| `/sk textpos` | Move and resize the screen text (drag to move, scroll to resize) |

**Lists**

| Command | What it does |
|---|---|
| `/sk textlist create <list>` | Make a new list |
| `/sk textlist delete <list>` | Delete a list |
| `/sk textlist add <list> <text>` | Add a text (shows the `/sk textut` text) |
| `/sk textlist add <list> <text> \| <screen text>` | Add a text with its own screen text |
| `/sk textlist remove <list> <text>` | Remove a text |
| `/sk textlist use <list>` | Make a list the active one |
| `/sk textlist off` | Turn off the active list |
| `/sk textlist show [list]` | Show all lists, or the texts in one list |

**Sound** (anvil place by default)

| Command | What it does |
|---|---|
| `/sk textsound` | Show the current sound |
| `/sk textsound <sound>` | Use any Minecraft sound, e.g. `block.note_block.pling` (Tab suggests them) |
| `/sk textsound default` | Back to the anvil sound |
| `/sk textsound off` | No sound |
| `/sk textsound test` | Play it |

**Settings screen (`/sk textmenu`):** sound volume, test sound, choose / create / delete lists, set the
active list, add and remove texts, and move the screen text.

The sound plays on the **Master** volume channel, so it is only as loud as your Master volume allows.

---

## Collection tracker

Hypixel sends a `[Sacks] +45 items. (Last 30s.)` message when items go into your sacks; hovering it lists
the items. The tracker reads that list (the same way SkyHanni does) and shows on screen what you got and
how many per hour.

- **Per hour** is items ÷ time spent collecting. Time only counts while items are coming in: after 30
  seconds without items the timer pauses, and that gap isn't counted.
- The data is saved, so the average gets more accurate the longer you play.
- **Coins:** an estimate of what the items are worth, and coins per hour. Switch between **bazaar
  insta-sell**, **bazaar sell offer** and **NPC price** with the **Price** button or `/sk collection price`.
  Prices come from Hypixel's public API; items not on the bazaar use their NPC price.
- **Groups:** pick the items you care about (e.g. a "fig" group with Fig Log and Mangrove Log). Each group
  has its own counts and time, and only changes when one of its items comes in. Each item's per-hour only
  counts the time that item itself was coming in.
- **Areas:** tie a group to an area (`⏣ Village` in the sidebar) or a whole island (`Area: Hub` in the tab
  list). The HUD switches to that group when you go there.
- **Inventory items** (on by default): items that come into your inventory are counted too, not only
  sack items. Items you drop and pick up again, items taken out of your sacks, and anything that moves
  while a menu (chest, bazaar, inventory) is open are not counted.
- **Shards** (on by default): attribute shards you get from hunting, fishing, charming, loot share,
  floor drops and bosses are read from chat and counted as e.g. "Lapis Zombie Shard", with bazaar
  prices. Fusing isn't counted.
- **Hide** items you don't want on the HUD.

| Command | What it does |
|---|---|
| `/sk collection` | Open the collection tracker screen |
| `/sk collection hud` | Show / hide the HUD |
| `/sk collection move` | Move and resize the HUD (drag to move, scroll to resize) |
| `/sk collection price` | Switch the coin estimate: insta-sell → sell offer → NPC |
| `/sk collection inventory` | Also count items that come into your inventory (on / off) |
| `/sk collection shards` | Track attribute shards (on / off) |
| `/sk collection group <name>` | Show a group on the HUD |
| `/sk collection group all` | Show all items on the HUD |

**Collection tracker screen (`/sk collection`):**

- `<` / `>` switch between "All items" and your groups.
- **Create** / **Delete group**.
- **Price**: which price the coin estimate uses. **Shards**: track shards on / off.
- **Item name** box: type to filter the list (names starting with what you typed come first), then click
  **+ Group**, or **Add to group** for an item you haven't collected yet.
- **Set** / **This area** / **This island**: tie the group to a location.
- **Hide** / **Show** per item, **HUD on/off**, **Move HUD**, **Inventory on/off**.
- **Reset group** / **Reset data** (asks for a second click).

---

## Config files

Saved in `.minecraft/config/fallingsky/`:

- `chat_alerts.json`: lists, screen text, sound, volume, text position
- `collection_tracker.json`: tracked items and time, groups, hidden items, HUD position

## Download

- **Releases:** the jar for each version is on the [Releases page](../../releases).
- **Latest build:** every push is built on GitHub. Open the **Actions** tab, click the newest run,
  and download `fallingsky-jar` under **Artifacts** (you need to be signed in to GitHub).

Put the jar in your `mods` folder together with Fabric API and Fabric Language Kotlin.

To make a release, push a version tag: `git tag v1.0.0 && git push origin v1.0.0`.

## Building

Needs **Java 25**.

```sh
./gradlew build
```

The mod jar is written to `build/libs/`. Put it in your `mods` folder together with Fabric API and
Fabric Language Kotlin.
