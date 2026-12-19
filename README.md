# Tin Golems

A storage mod for Minecraft 26.3 on NeoForge. Labeled tin chests, a tin golem that sorts items into them, and a
retrieval block that hands items back out from anywhere in range.

Tin itself comes from another mod. The recipes use the tags `c:ingots/tin` and `c:storage_blocks/tin`; while no mod
provides them, the tin recipes stay switched off and everything is in the Tin Golems creative tab.

## What is in it

**Tin chest and wireless tin chest.** 36 slots (a pair holds 72). Each has a frame on its front. Put an item in the
frame and the chest is labeled for that item; leave it empty and the chest is a drop-off chest. The label is set from
the outside only: sneak and right-click the frame with the item, and sneak and right-click it with an empty hand to
take the item back. A pair shares one label. Tin and wireless chests do not pair with each other. There are no locks:
the frame is the whole access rule.

Other mods and vanilla see tin chests as chests, because they are built on vanilla's own: the block is a chest block,
the menu is vanilla's chest menu and the screen is vanilla's chest screen, only laid out twelve slots wide. So mods that
add to chest screens (sort buttons, quick transfer) add to tin chests too. Hoppers and other mods' pipes and inventory
tools reach them the way they reach a vanilla chest (a pair counts as one inventory), they are in the `c:chests` tags,
and piglins guard them. Copper golems deliver into them and follow the labels: a labeled tin chest only takes its own
item, and an unlabeled one is treated like a plain chest.

**Tin golem.** Placing it puts down a flat home dock with the golem standing on it as a statue. A redstone signal
into the dock switches the golem on; when the signal stops it walks home and switches off. While on, it takes items
out of unlabeled tin chests and puts each into the chest labeled for it. Items with no labeled chest stay where they
are. With nothing to sort it wanders and looks into chests. It works within 48 blocks of its dock (16 up and down),
carries up to 4 stacks, plans its round so it walks the shortest way, and never climbs on chests. Breaking the dock
leaves the golem as a statue; breaking or killing the golem removes its dock and drops the golem item and its cargo.
Two quick hits break a statue.

**Retrieval block.** Shows everything in every wireless tin chest in range, stacked and sorted, with a search box.
Take items out with a click; nothing can be put in. It burns coal slowly (one coal lasts an hour, a coal block ten)
and reads nothing while out of fuel. Reach is a 16 block radius, or 32, 48 and 64 with a tier I, II or III range
card in its card slot. Plain tin chests never show up in it, so labeled chests and the golem still matter.

**With Dominion.** Golems and retrieval blocks keep to their owner's land: a golem only takes from and fills chests
on the land its dock stands on, and a retrieval block only lists chests on its own owner's land. In the wilderness
they use no chests at all. Allies trusted with your chests can open your retrieval block. Range card IV, which needs
Dominion, reaches every wireless tin chest on your land, outposts included, and burns coal 1.5 times as fast (one coal
lasts 40 minutes). Chests in unloaded chunks are listed as they were when last seen, and taking from one loads it for
a moment. Without Dominion, or where its claims don't apply, card IV works like card III.

Golems also keep their feet on the land their dock stands on: they never stand, stroll or path across a border, so a
chest that can only be reached from a neighbour's side is left alone. Only players who may use things on that land can
label or unlabel its chests or ask a golem for its cargo, and only the owner and their allies can knock a switched-off
golem loose. A retrieval screen closes the moment the land under the block changes hands or its owner stops trusting
the player looking at it.

This guards other players' storage, so it fails closed. If Dominion is installed but its API is a version Tin Golems
doesn't know, or a call into it fails, golems and retrieval blocks use nothing in the overworld and the log says why.
Tin Golems calls `rulesApply`, `ownerAt`, `mayBreak` and `mayUse` from Dominion's API version 1. `mayUse` is newer
than the rest, so with a Dominion from before it, the land owner checks and Dominion's own right-click rule do its job.

In a world that isn't a Dominion world, Tin Golems works as it does without Dominion. Dominion says so itself from
0.2.0-beta.60 on. Older builds said claim rules apply in every overworld, which made every such world one big
wilderness where nothing worked, so for those Tin Golems also asks Dominion whether the world is a Dominion world.

## Recipes

`T` tin ingot, `B` tin block.

| Result | Top | Middle | Bottom |
| --- | --- | --- | --- |
| Tin chest | T T T | T, any copper chest, T | T T T |
| Wireless tin chest | T, redstone torch, T | T, any copper chest, T | T, redstone block, T |
| Wireless tin chest (from a tin chest) | redstone torch | tin chest | redstone block |
| Tin golem | T T T | T, any copper golem statue, T | T, redstone torch, T |
| Retrieval block | B, lapis block, B | ender pearl, comparator, ender pearl | B, lapis block, B |
| Range card I | T, ender pearl, T | redstone, coal block, redstone | T, redstone, T |
| Range card II | T, eye of ender, T | gold block, card I, gold block | T, lapis lazuli, T |
| Range card III | redstone block, eye of ender, redstone block | lapis block, card II, lapis block | redstone block, quartz block, redstone block |
| Range card IV (Dominion only) | B, eye of ender, B | diamond block, card III, diamond block | B, nether star, B |

## Settings

`config/tingolems-synced.toml`: the golem's work radius, height, carried stacks and time per chest, how long one coal
burns, and the reach of the retrieval block with and without each card.

## Working on it

- `./gradlew build` builds the jar and runs the unit tests.
- `./gradlew runGameTestServer` runs the in-game tests (`TinGolemsGameTests`).
- `./gradlew runShowcase` starts a client, builds a scene for every block, the golem and each screen in a fresh flat
  world, saves pictures to `run/screenshots` and quits. Use it to check the look after changing textures, models or
  screens. Without a display: `SDL_VIDEO_FORCE_EGL=1 LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a ./gradlew runShowcase`, with
  `earlyWindowControl = false` in `run/config/fml.toml`.
- `python3 tools/make_textures.py <vanilla assets/minecraft folder>` redraws every texture. Most are vanilla copper
  textures recoloured as tin, so they need the vanilla ones to start from.
- `src/dev` is only part of development runs: stand-in tin tags (iron counts as tin) and the showcase. None of it is
  in the jar. It also has a stand-in for Dominion's API, so the game tests can claim land; with no test claims
  standing it changes nothing.
