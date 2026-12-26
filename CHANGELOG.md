# Changelog

## 0.11.278

- Preparing the terrain's draws takes about a third of the time it did: 48 to 17 microseconds a frame when looking around, 30 to 10
  standing still, with sections being built meanwhile (measured outside the game with OptiFine's classes). Which sides of a section
  can be seen is worked out once per block the camera is in, not on every turn of the camera, and a section built again no longer
  makes every other one be looked up again. The same draws are made.

## 0.11.277

- The sky's colour is blended from up to 1681 blocks around you, again for each block you walk. The colours of blocks already known
  are now kept, so a step only works out the new row: about half the time in the slowest frame (42 to 21-26 microseconds, measured
  outside the game). The sky has the same colours.
- Checking whether the camera is inside a player no longer makes objects, and the key of the name tags' font is not put together
  again for every tag.

## 0.11.276

- OptiFine asks Forge about every entity, chest, sign and draw, and made an array with boxed numbers for each question. In a recording
  of a real game that was over 40% of the memory the game threw away. The values are now passed as they are. Where Java cannot leave
  the arrays out by itself, an entity's name events go from about 30 to 16 ns and a small draw from about 965 to 795 ns
  (measured outside the game).
- Time Changer no longer looks up Forge's sky methods on every frame.

## 0.11.275

- When you cross into another 16-block section, the sections in view are found by Corvid from the first frame. OptiFine used to
  search for them itself for three more frames each time. When crossings come right after each other it still does.
- Fixed: after the camera had been above or below the world, terrain built in the meantime could stay missing until you moved into
  another section.

## 0.11.274

- The rest of the hitch when you cross into another 16-block section, and the smaller one each time a few sections are built again
  (new terrain coming in, blocks changing): the lists of what is in view are made from kept tables instead of thousands of objects.
  Making them takes 0.8 ms rather than 1.3 ms after a crossing and 0.67 ms rather than 1.07 ms after rebuilds, at 16 chunks
  (measured outside the game with OptiFine's grid). The lists are the same, in the same order.

## 0.11.273

- Sliders can be told from buttons also when they are empty or full: they have a handle now, wider than the old mark and standing a
  little out of the box. It is light where it is clear of the words and in the accent color under them, so they stay readable.

## 0.11.272

- A shorter hitch when you cross from one 16-block section into the next: Corvid then looks up every section of the world that can
  be reached from yours, reading thousands of objects scattered over memory. It works out where they are instead: 1.2 ms rather than
  3.4 ms at 16 chunks (measured outside the game with OptiFine's grid). The same sections are found, in the same order.

## 0.11.271

- Sliders: long words such as "Anisotropic Filtering: OFF" no longer touch the slider's mark when it stands at either end, at any
  GUI scale. Words that do not fit between the two are drawn a little smaller.

## 0.11.270

- Menus, buttons and HUD backgrounds take less work to draw: the smoothed edges and soft shadows of rounded boxes, and the blur
  behind them, are written for the graphics card in one copy instead of number by number. Outlines take about half the time, soft
  edges a quarter and blurred backgrounds a third of it (measured outside the game with OptiFine). They look the same, to the byte.

## 0.11.269

- Whether an entity, a chest or a beacon beam is in view is worked out faster with OptiFine: from one corner of its box for each
  side of the view instead of up to eight. A test takes about a fifth less time (measured outside the game). The answers are the same.

## 0.11.268

- Less work to draw the terrain. For each region of the world, on every frame, a section, its buffer and its place in memory were
  read again only to tell OptiFine to draw squares; what is needed is kept from when the sections were found. Preparing the
  terrain's draws takes 9 to 29% less time (measured outside the game with OptiFine). The draws are the same.

## 0.11.267

- Everything Minecraft draws one vertex at a time (menus, panels, clouds, beacon beams, particles, other mods' overlays) is
  put together faster. For every position, colour and texture place the game searched two lists; they are plain arrays now. A
  vertex takes 4 to 27% less time, by its kind (measured outside the game with OptiFine). The bytes written are the same.

## 0.11.266

- Players no longer vanish when you walk into them. Since 0.11.252 a player around the camera was left out whole, as the inner
  sides of the skin covered the view. Now only those inner sides are left out: the view stays clear and the rest of the player
  is still there.
- The tab list slides down from the top of the screen when you hold the key and back up when you let it go. The old animation
  was too small to be seen, and there was none on the way out. Works with the Tab List module on; Options > Animations > "Tab
  List Slides In and Out" turns it off.

## 0.11.265

- Slightly less work for every entity and chest in view. Whether it is behind a wall, and its box, were looked up in a table
  on every frame; the answer is now kept in the entity or chest itself. With 300 of them in view the lookups take 3.6
  microseconds a frame instead of 5.0 (measured outside the game). What is drawn is the same.

## 0.11.264

- More FPS around players and mobs that stand still, as in lobbies. The body, legs and armor of a model that did not move were
  worked out again for every player in every frame; they are kept now until they turn. With 40 armored players standing, a
  frame of 419 microseconds takes 392 (measured outside the game). Running players take as long as before. The models are
  the same to the bit.

## 0.11.263

- OptiFine's terrain buffers keep their vertex layout in vertex array objects (OpenGL 3.0). Drawing from one took seven OpenGL
  calls before the draw itself and takes one now. With 36 buffers in view and the processor as the limit, a frame of 236
  microseconds takes 230 (measured outside the game). The picture is the same to the pixel. With OptiFine's shaders on,
  or without OpenGL 3.0, everything is drawn as before.

## 0.11.262

Less work when blocks change and when chunks are built. Measured outside the game, so not in FPS.

- After a block changed, every section in render distance was read again to find what to draw. Only the columns of the changed
  sections are now: a frame's search over 9,800 sections with changes in it takes 78 microseconds instead of 120. The lists are the same.
- OptiFine's block cache for building a section covered the 27 sections around it and was emptied for each one: 110,592 places,
  of which a section needs 8,000. It has 8,000 now. Nearly empty sections are read 20 to 50% faster; full ones take as long as before.
- Name tags are laid out about 15% faster: the letters' places are worked out once for both of a tag's passes.
- A section finished on a worker thread could be read just before it was in place, and be missing until something else changed.
  The search is told after now.

## 0.11.261

More FPS in lobbies and on maps of islands. In two recordings of full lobbies the things below took about a quarter of the
frame. All measured outside the game, so not in FPS.

- Names and holograms with struck or underlined text, scrambled letters or signs the Smooth Font lacks were still drawn one
  by one with the Smooth Font on (0.11.240 batched them only for Minecraft's own font). They are batched now: 40 of them took
  641 microseconds a frame and take 190. Each one looks the same to the pixel; only where two names overlap can one lie over
  the other differently.
- Invisible armor stands that wear and hold nothing, which holograms are made of, are drawn as their name alone. Their body
  was posed and their layers gone through every frame for nothing: 0.3 to 0.8 microseconds each. Stands that show anything,
  burn, or that another mod listens for are drawn as before.
- The list of terrain pieces to draw is kept while the sections in view and the block the camera is in stay the same, instead
  of worked out for every layer of every frame: 3.5 to 1 microseconds on a map of islands, about 50 to 5 to 12 with thousands
  of sections. The same pieces are drawn.
- An entity's flags (sneaking, burning, invisible, name shown) are read from one place instead of through four objects, and
  entities are asked whether they draw in Forge's first pass only when a mod has one that may not.
- 3D Skins no longer makes OptiFine build two events for every mob and armor stand each frame, only for players.

## 0.11.260

- The grey strip and thin grey lines flashing across the screen before Hypixel games are fixed. Players' names are scrambled there, with
  random letters in every frame. When a letter was one Smooth Font does not have (box lines such as a vertical bar), it was drawn
  blocks tall right through where you stand instead of on the name. Scrambled names are now drawn by the game itself.
- The check on the screenshot key from 0.11.259 is gone.

## 0.11.259

- The grey strip across the screen before Hypixel games is NOT fixed yet: 0.11.254 fixed a different case. To find what draws it, holding
  the screenshot key (F2) while something is right at the camera now writes to the log what it is. Nothing is sent anywhere, and nothing
  runs while the key is up.

## 0.11.258

- Corvid Options and Profiles: a click above or below the list no longer reaches a row or a card scrolled out of sight (it could load a
  profile or change a setting you did not see). Clicks while the window closes are ignored.
- HUD editor: a module placed over Reset, Modules or Done no longer takes their clicks.
- Friends: the text fields follow the theme and Rounded Corners, and the World tab's text no longer runs under its button.
- Friend invites: a connection that fails at the last step is closed instead of being left open.

In the launcher (1.0.12):

- Installing a mod again under the same file name in other capital letters no longer sets the new file aside.

## 0.11.257

- With Theme's Rounded Corners at the maximum, the three lines of the mod size button no longer touch its circle.
- Disabled, Reset, Cancel, the × on a profile and the light under the mouse in the left column follow Rounded Corners too; they stayed
  square.

## 0.11.256

- The loading screen's crow and wordmark are smooth: they are made at their exact size in your window instead of being shrunk by the
  video card, which left jagged edges. The text under the bar is in Corvid's font.
- The × on a saved profile asks "Sure?" and deletes at the second click.

In the launcher (1.0.11):

- The logo, the wordmark and the background picture are smooth: each is made at the size it is shown, on any Windows scaling.

In the launcher (1.0.10):

- Servers whose address points to another host or port (SRV records) show their players and ping, and Play joins them.
- A download that breaks off is tried three times before Play stops.
- Mods, packs and shaders from Modrinth and CurseForge are checked against the site's SHA-1.
- A newer version of a mod, from Browse or dropped on the window, sets the old jar aside as `.jar.old`: with both, Forge did not start.

## 0.11.255

A check of the whole project, line by line. Fixed in the client:

- Motion Blur came back off after F5, a respawn or a resource reload; it loads again by itself.
- Corvid's keys work at once when they are set to a mouse button.
- With "Move chat above hearts", links and Ctrl + click copy hit the line under the mouse again.
- Item Pickups no longer lists the whole inventory when you join a server or change worlds.
- Session Time in singleplayer no longer starts over in the Nether and the End.
- Ping no longer shows the last server's number on a new one.
- Mouse Strokes moves at the same speed at any FPS (at 1000 it hardly moved).
- Friends: text fields keep the cursor when the page changes, and the mouse wheel scrolls conversations and their list.
- Heads whose skin could not be looked up are tried again after 5 minutes. A failed read of the Corvid users list waits 30 seconds
  instead of trying every 2.
- Code nothing used any more is gone; the feature list and the site say what is there now (75 mods).

Fixed in the launcher (1.0.9):

- Removing an account no longer switches to another one, and signing in again in the background no longer changes the chosen one.
- A Microsoft account stays signed in when Microsoft does not send a new token.
- Uninstall removes the folder also after the launcher has updated itself.
- An install that failed can be tried again with Back.
- Browse shows only the results of the last search when you switch quickly between CurseForge and Modrinth.
- "Test" for Discord comes back in every language, "maximized" is right with Windows scaling, and Reset changes the look at once.

## 0.11.254

- 3D Skin: no more plain grey strip across the screen when another player's head, arm or leg is right at the camera. The cubes of
  a part less than 2.5 pixels of the skin away from the camera are left out; the rest of the player is drawn as before.

## 0.11.253

- The names of sneaking players no longer flash either when walking through them (0.11.252 did this for all other name tags).

## 0.11.252

- No more flash when walking through a name tag or hologram: Minecraft draws it over up to 70% of the screen just before it is
  passed. In first person, tags less than 0.8 blocks in front of the camera are left out.
- In first person, a player the camera is inside of (everyone on one spot in a waiting lobby) is not drawn, only the name: the
  inner sides of the skin covered the view in plain colours.

## 0.11.251

- New pictures in empty armour slots (helmet, chestplate, leggings, boots): sharp and light. Minecraft's are almost black and could
  not be seen on a dark resource pack.
- Fixed: with Rounded Chat, opening chat moved its text 3 pixels to the left, cutting the first letters at the screen's edge.
- Fixed: with the smooth font, letters such as g and p stuck out under the last line of chat.

## 0.11.250

- New arrows over a server's picture (join, move up, move down): sharp at any GUI scale, in the accent colour under the mouse, on
  a darker picture so they stand out.

## 0.11.249

- Fixed: the words of buttons that cannot be pressed, such as Open to LAN on a server, were lost over a bright sky. Those buttons
  and sliders are darker now, with lighter words.

## 0.11.248

- New icons in the server list, sharp at any GUI scale: the ping bars, which now go from green to red with the ping, the red cross
  of a server that does not answer, and Forge's marks under them (compatible, incompatible, Bukkit, vanilla, unknown, blocked).
- A menu closing to the game takes 160 ms instead of 280.

## 0.11.247

- Fixed: the mouse wheel barely moved Minecraft's lists (Controls, Language, worlds, servers, resource packs) with NineFix
  installed. NineFix smooths the same lists, and the two stopped each other: a notch was worth a few pixels, the more FPS the fewer.
- The animation of a menu closing to the game can be seen now: most of it was over in 60 ms. The blur behind the menu goes away
  with it instead of at once.
- Sliders are as full as the buttons: filled with the accent up to their value, the words in the middle and always on top.
- Resource Packs has more room at the bottom, as Controls: the buttons sit lower and away from the lists.
- The headless check runs with NineFix next to Corvid, as players have them.

## 0.11.246

- Sliders in the menus (Minecraft's, OptiFine's and Forge's): the words sit above a thin track with a round knob, so the knob never covers them. The dark letters on the knob are gone.
- One notch of the mouse wheel moves lists 60 pixels: it was 10 in Controls, 9 in Language, 18 in worlds, servers and resource packs, and 20 in Corvid's settings.
- "Reset to Default" and "Undo Changes" in mods' config pages have icons of their own and Corvid's button look; reset was a comet from the font.
- Controls has more room: rows of 24 pixels instead of 20, names level with their buttons, and space between the list, the options above and Done below.

## 0.11.245

- Closing the pause menu, an inventory or another menu to the game now plays a short animation: it shrinks and fades. You have
  the mouse and keys at once, as before. Off in Settings, Animations, Close Animation.
- Fixed: with Menu Blur, enchanted items in the hotbar filled their whole slot with purple while a menu was open. The blur left
  OpenGL's depth test off, and it is what keeps the glint on the item.
- Fixed: after deleting a crosshair preset, the word "Delete" stayed on the page once it was scrolled.
- The Glow button style is gone, with the settings only it used. Whoever had it gets the clean style in their own colours.
- The hotbar's selected slot has smooth round corners that follow the hotbar's, and a fine outline.
- Every setting checked: each is saved and read back, can be reached and changed on its page, and is used by the code. Mouse
  Strokes and Inventory no longer show Text color and Text shadow, which had nothing to change there.

## 0.11.244

- Marketplace: a shared profile brings its crosshair. One drawn on the canvas came out empty for whoever got the profile,
  and a saved preset came out as another crosshair, as pictures are kept as text and shared profiles carry none. The
  picture in use is sent now, checked on both ends to be a picture of at most 64x64 and nothing else. The drawing you had is
  kept in your presets. Everything else that is a switch, number, colour, choice or place was already shared; texts, keys,
  friends and other private modules still are not. Profiles shared before need sharing again.
- New icons in the mod list for CPS, Food Tooltip, Durability Tooltip, Hunger and Hit Sounds.

## 0.11.243

- Sliders: the white knob no longer hides the words under it. The letters it covers are drawn dark on it.
- Minecraft's lists (Controls, Language, worlds, servers, statistics) and Forge's mod list scroll smoothly instead of
  jumping, with the wheel, the scroll bar and a drag. Off with Menu animations in Theme.
- Controls no longer stutters: Minecraft drew every key of the list each frame, also those out of view, two buttons each.
  With 80 keys a frame of the list takes about 0.5 to 0.65 ms instead of 3 to 3.8, outside the game.
- Scoreboard: no more football in the middle of numbers ("88,7⚽12" on Hypixel). Servers hide characters in sidebar lines
  that Minecraft's font has no picture of; the Smooth Font drew them. Now it leaves out what Minecraft leaves out,
  everywhere there is text, and they take no room.

## 0.11.242

- Cheaper redraws of the HUD with the Smooth Font. The whole HUD (sidebar, chat, hotbar) is redrawn a set number of times a
  second, all in one frame, and in five profiles that took 170 to 960 microseconds. Text was the largest part of it, and
  each string was laid out again letter by letter. Its letters are now kept from the last time, as Minecraft's own font
  already had: 25 lines of sidebar and chat take about 34 to 50 microseconds instead of 90 to 120, outside the game. The
  same goes for Smooth Font text in menus. Every pixel is the same, checked on the graphics card for texts in many colours,
  styles and places. Text that moves or changes is still laid out when it does.

## 0.11.241

- Steadier frames while walking: each time you step onto another block, Forge blends the sky's colour from 1681 biomes, all
  in one frame. That took about 165 microseconds, half a frame at 3000 FPS. It is spread over ten frames now, about 11 in each.
  The colour is the same, checked over 6000 steps, and arrives ten frames later.
- Shorter game ticks, so the 20 frames a second that carry one are held up less. In four profiles these two were 220 to
  430 of a tick's 410 to 800 microseconds:
  - Each tick ten chunks get their light checked, and finding them went over the whole set of chunks twice. While the set
    stays the same, the search goes on where it stopped (64 to 3 microseconds outside the game, the same chunks in the same
    order).
  - Each tick a thousand random blocks around you may show particles (torches, water, portals). Air, stone and all others
    that never do are told by their id alone (27 to 7 microseconds in open air, 36 to 12 among torches). As many particles
    show, equally far away.

## 0.11.240

- More FPS where names and holograms have symbols (stars, hearts, ranks) or struck and underlined text, as most servers'
  do. One such character took the whole name out of Batched Name Tags, and Minecraft draws every struck or underlined
  letter's line by itself. They are batched now too: 40 of them took 3.2 ms a frame and take 0.2 ms, measured on the
  graphics card outside the game. The picture is the same (2 of 1.5 million pixels differ).
- Which chunk sections hold entities is worked out once a tick, not on every frame the camera moves.

## 0.11.239

- Crowded lobbies stutter less. Every tick in which any player walked into another chunk, the game added the thousand
  chunks around each player to one set, nearly all of them already in it. Only the missing ones are added now: with a
  hundred players at render distance 16 a tick's work went from about 1150 to 62 microseconds. The set is the same, in
  the same order, checked against the game's own code.
- Beacons whose beam is out of view are not drawn. Every beacon loaded was drawn on every frame, behind you too. In a
  profile of a full server beacons took 2.6% of the frame. Those in view look as before.

## 0.11.238

- On maps made of islands (Bed Wars, SkyWars, lobbies) the chunk sections in view are not looked for again on every frame
  the camera moves. They are found for a view two blocks wider on every side and kept while the camera's view stays inside
  it, for one tick at most. Finding them took 11 microseconds a frame and takes 0.6 to 1.8 now (6.6 in a
  very fast flick); a frame at 3000 FPS is 333. Measured without the game, along a walking and turning camera: no section, entity or chest
  in view is missing. Normal terrain, where more than about 500 sections are in view, works as before.

## 0.11.237

- Less terrain for the graphics card: the sides of blocks that face away from the camera are not sent to it any more. The
  card used to throw them away only after working out their corners. About a third fewer corners per frame, about 3% more
  FPS looking over normal terrain and 1 to 2% while turning. The threads that build chunks do the sorting. It works with
  VBOs and Render Regions on, and stays out of the way with shaders.
- Checked from 150 random places in a real world, underground too: no block side is missing.
- Correction: the comparison with OptiFine published with 0.11.236 ran OptiFine without the resource packs Corvid had. It
  is measured again with the same packs in both: 973 against 451 FPS with 100 mobs, 1730 against 1715 standing still, 1744
  against 1804 while turning. The site has the new numbers.

## 0.11.236

- Steadier frames with the theme's Pulse, Rainbow or Wave animation on (Pulse is the default): the window's icon was made
  again in the new colour on every tick, also while playing, and Windows takes about half a millisecond for it. The 1% low
  went from about 850 to 1340 FPS in the same scene. The icon now only follows the animation while a menu is open.
- About 6% more FPS looking over normal terrain: Corvid drew 1269 chunk sections where OptiFine draws 1093, mostly caves
  nobody sees. It now draws the ones OptiFine would (1097), and still does not search for them again on every frame.
- Forge asks every entity and tile entity in view a second time each frame, for see-through ones some mods draw. When no
  mod has any, that second round is over an empty list now. A mod that has them (`shouldRenderInPass`) is noticed when its
  class loads and gets the full round back.
- The site compares Corvid with OptiFine alone, measured in the same world with the same settings.

## 0.11.235

- Fixed a crash on the game over screen: a second click on "Title screen" in the same tick arrived after the world was gone (`NullPointerException` in `GuiGameOver`). It is ignored now.
- Shorter freeze when a world opens (joining a server, changing dimension) with VBOs and Render Regions on: OptiFine made a graphics buffer for every layer of every chunk section and deleted it right after, 69,732 of them at render distance 16. Only the 36 shared ones that are used are made.
- Every chunk section asked the graphics card for the same matrix whenever it was made or moved (121,968 calls when a world opens, and again for each row of sections while walking). It is asked for once.
- If drawing terrain through Corvid's list ever fails, one layer is missing for one frame and OptiFine's own list takes over, instead of the game stopping. The log says why.

## 0.11.234

- Handing the terrain to the graphics card takes about a third of the time on filled terrain: 46 to 16 microseconds a
  frame at render distance 16 (3 to 1.5 on a map of islands), graphics calls not counted. Where each chunk section's
  vertices are is kept until they are uploaded or moved, instead of looked up for every block layer of every frame. The
  draws are the same, in the same order.
- Only chunk sections marked for a rebuild are looked at for one each frame, not every section in view (6 to 2.4
  microseconds).
- A resource pack's custom sky is one draw per layer instead of six, with the same corners in the same order.
- All measured and compared outside the game, so not in FPS.

## 0.11.233

- Finding the chunk sections to draw, done on every frame the camera moves or turns, takes about half the time. Empty
  sections (most of what is in view on a Bed Wars map) are no longer tested and listed each frame. For 1000 camera
  angles at render distance 16: 98 to 53 microseconds a frame on filled terrain, 56 to 22 on a map of islands. The lists
  handed to OptiFine are the same, in the same order. Measured outside the game, so not in FPS.

## 0.11.232

- Singleplayer worlds fill in without freezing the built-in server: its block tick made every missing chunk around you
  at once, in one server tick, although Corvid already had them queued to be made a few at a time. In recorded
  profiles of new worlds that was 43 to 69% of the server's work. The tick now passes over a chunk until it is there.
  The queue may use 40 ms of each 50 ms tick, up from 30.
- Leaving chunks behind in singleplayer is cheaper: saving each one walked every pending block update of the world.
  100 chunks with 40,000 updates pending took 56 ms and now take 10 ms; the saved data is the same.
- `tools/check-headless.ps1` checks changes to the built-in server without starting the game.

## 0.11.231

- More FPS around players in armor: the pieces that share a texture go into one draw, and both layers of the
  enchantment glint are one draw too. With 40 armored players in view 1476 FPS became
  1527 in the same run. The picture is the same: no pixel of a player differs.
- Entity Culling no longer reads the system clock for every ray and every entity (two reads were most of a ray's
  time), and first tries the point an entity was seen by last time. What is hidden stays the same.

## 0.11.230

- More FPS once you have walked or been teleported away from where you joined: the world's sections are grouped by the buffer they are really in, so the terrain takes about 12 draws a frame instead of up to 300. With 40 armored players in view 1103 FPS became 1461 in the same run.
- A mod's settings page is smaller and tidier: the description beside the name, small rows, section names with an arrow and no line. The scrollbar can be clicked and dragged on every Corvid page.
- Reset Mod asks before it resets.
- Every mod's background is 50% opaque by default. Backgrounds you changed stay as you set them.
- The CPS mod has new settings: CPS Type, Show Decimal, Ignore Cancelled Clicks, Reverse Text and Remove CPS Text.
- Custom Crosshair has three tabs. Custom has the shape settings beside a picture of the crosshair, Preset has 36 ready-made crosshairs with Extra Scaling from -0.5 to 0.5, and Canvas lets you draw your own, mirrored horizontally, vertically or in all four quarters. You can save crosshairs and load them again.
- Block Outline is now called Block Overlay.
- Settings, Theme has "Corvid menu background opacity".
- The Mods page has a Friends button at the bottom left.
- The Corvid logo, its name and the icons are drawn smooth at every size. The slider knob in Minecraft's settings stays visible over white text.

## 0.11.229

- The mod menu has a button beside the search box, "Toggle Mod Square Sizes": 6 small squares in a row or 4 big ones. Corvid remembers the choice.
- Rounded corners is now a switch on everything with a background: Armor Status and the rest of the HUD, chat, scoreboard, tab list, and new for the F3 menu and nametags. Switching it on shows the Corner roundness slider. Your corners stay as you had them.
- Fixed: the F3 Menu mod did nothing, as modern189 drew the F3 text before it. Its colors, size, background and place work again.
- Players and mobs take a little less of the processor's time to draw: 1 to 5% less a frame with 40 armored players in view. On a PC where the graphics card is the limit the FPS stays the same.
- With a small render distance, finding the mobs in view takes less time.

## 0.11.228

- Much more FPS around players in enchanted armor: the glint of all four pieces is drawn at once instead of piece by piece. With 40 of them in view 654 FPS became 896-950, and 40 armored mobs went from 1420 to 1740; the picture is the same to the pixel. Sneaking players are drawn as before.
- Zoom has new settings: Corvid Zoom keybind (none by default with OptiFine) and Use OptiFine Zoom, which leaves only the two keybinds and lets OptiFine zoom with its own key (C). Default zoom moves in steps of 0.1 and mouse sensitivity in steps of 0.01. If you already zoomed with Corvid's key, it stays as it was.
- Every mod and category in the menu has its own icon, drawn for Corvid, instead of a Minecraft item.
- Sharper art: the panorama, the menu background, the crow emblem, the start picture and the badges beside names are drawn at 2 to 4 times the size, and stay smooth when shown small.
- 3D Skin does less work for each player in every frame.

## 0.11.227

- Fixed: with Corvid's font on, the names above players could go blank after about 5 seconds, leaving only the gray box behind them.
- Players and mobs in enchanted armor take 13-20% less of the processor's time to draw: the glint uses the armor's own shape instead of working it out again. It looks exactly the same. With 40 armored players in view that was between 1% and 11% more FPS, depending on the run and the modules switched on.

## 0.11.226

- Time Changer: Freeze time and the other time settings show only with the Default sky. With the Nether or End sky they hide, and the time is the server's.
- A mod's page no longer has the cut-off description beside its name; the question mark still shows all of it.
- Long choices such as Always Midnight are shown whole instead of ending in "...".

## 0.11.225

- Fixed: Mipmap Levels, Mipmap Type, Anisotropic Filtering and Antialiasing in OptiFine's Quality settings worked like buttons. They now drag like the other sliders, and textures reload once, when you let go, instead of at every step. Sliders of other mods that Corvid did not know now drag too.
- Tooltips are drawn in the theme everywhere: OptiFine's options, items, and other mods'. OptiFine's box is only as big as its text.
- New mod: Background Blur. One switch and one strength for the blur behind every background (HUD, scoreboard, chat, tab list, F3, name tags); a module with its own Background blur on keeps its own strength.
- Leaving a world no longer waits for it to be saved: the menu shows at once and the world is saved behind it. Opening the world list, another world or a server, or closing the game waits for the save if it is not done.
- Ranks by the name in the tab list and above players, seen by everyone who uses Corvid: dev, tester, legend and vip. Decoration only, and never sold. A license key goes in the launcher, under Settings, General; developers can also give ranks there. Developers and testers are listed on the site.

## 0.11.224

- Fixed: the player shown in your inventory could be see-through, with some resource packs or after another mod's drawing.
- Smooth Font (was Custom Font) now works on everything: name tags and holograms too, and letters it used to leave to Minecraft (ș, ț, ă, Cyrillic, hearts, stars, arrows). Text is sharper and evenly spaced.
- Every HUD module, the scoreboard, chat, tab list, F3 and name tags has its own Font: Global (the one picked in Settings, General), Minecraft, or any of the seven fonts. "Force vanilla font" in Chat and the two font switches in Tab List became this setting; what you had is kept.
- The Custom font file option is gone.
- CPS: Rounded corners is 3 where it had stayed at 0. The slider is now under General in every module; it shows with Background or Border on.
- Friends: messages, invites and join requests are sealed so only the friend they are for can read them. With a friend on an older version they go as before until that friend updates. Removing or blocking someone gives you a new friend code, sent to the friends you keep, so the one removed no longer sees you online.
- Friends, marketplace keys and chats are saved without a moment where a crash could lose them; a friends file that cannot be read is left alone.
- Friends' online status and Corvid badges use far fewer messages, so they no longer stop working after a few hours of play. A friend going online or offline can take a few minutes longer to show.
- Someone who left a group can be added again. Only the last Death waypoint is kept in each world. Getting a marketplace profile no longer replaces one of yours whose name differs only in capitals.

## 0.11.223

- Tab list: Rounded corners now rounds the whole list. The header, the players and the footer are one panel instead of three rounded ones, names and heads no longer stick out of the corners, and rounding also works with Soft edge shadow on.
- Its border goes once around the whole list instead of around each part.

## 0.11.222

- Liquid Glass is gone, everywhere: the setting in Theme, the one on each module, and its look on menus, inventories, the hotbar and the HUD.
- A mod's settings open inside the menu window instead of a panel of their own: a back arrow, the mod's name and what it does, its sections on the left (General, Color, Advanced), headings that fold, switches left of their names, and Reset Mod and Enabled at the bottom.
- The menu window has properly rounded corners, a little rounder than the buttons in it. Friends and the color picker too.
- Mods page: an icon beside each category, and a check or a cross on every switch.

## 0.11.221

- Fixed: after zooming in and letting go, the world around stayed missing until you moved. What is visible is now worked out again whenever the field of view changes.
- Brightness is now called Fullbright and starts at 100. A level you picked yourself is kept; one still at the old start of 50 becomes 100. It has a Toggle key, none at first, also in Settings, Controls.
- Rounded corners is a slider from 0 (square) to 10 on every HUD module, the chat and the tab list, instead of a switch. What was on or off looks the same as before.
- Scoreboard has Rounded corners too, 3 at first.
- Theme: the Rounded corners switch is gone; the slider of that name sets how round buttons, sliders and boxes are.

## 0.11.220

- Background blur, with Blur strength, on every module with a background: all the HUD modules, scoreboard, chat, tab list, F3 and name tags. It blurs the game behind the background, shows only while the background is on, and is off by default.
- Keystrokes no longer has Soft edge shadow.
- Frosted Liquid Glass uses the same, smoother blur.

## 0.11.219

- A new look for buttons, sliders, switches, text boxes, cards and panels, in Minecraft's menus and Corvid's own: see-through and dark, with a thin light outline and smooth corners. It is on for everyone; Button style in Theme brings the glowing one back. Liquid Glass, when on, still goes first.
- Theme has settings for it: button color, outline color and text color, the first two also under the mouse, outline width, corner size and text shadow. Sliders and switches fill with the accent color.

## 0.11.218

- Soft edge shadow: a new setting on every module with a background (all the HUD modules, Scoreboard, Chat, Tab List, Nametags and F3 Menu). The background fades out around its edge instead of ending in a line; Edge shadow size sets how far (2 to 20). Off by default. The profile look in Corvid Options, Profiles has it too, for all the HUD modules at once.
- With it on, the keys of Keystrokes share one background, and the F3 lines, the sidebar and the Tab list's header, players and footer each have one edge around the whole.

## 0.11.217

- The marketplace shows its profiles at once, even when ntfy.sh (where the newest ones come from) does not answer: it said "Read timed out" and showed nothing. ntfy.sh is asked a second time first.
- A profile shared while ntfy.sh is not answering can still be updated and deleted by you: its key is saved before it is sent.

## 0.11.216

- Marketplace: nobody else can take the place of a profile you shared. A new share under the same author and name needs the key of the one before, which Corvid sends by itself. A flood of posts no longer pushes older profiles out. Every author now says "(not verified)", as names are not checked.
- Joining a friend's world no longer fails with "both routers are strict" when the friend's answer takes more than 20 seconds.
- Getting a profile from the marketplace keeps your favourite mods.
- Letters such as ș and ț no longer break now and then in friends' messages.

## 0.11.215

- The Difficulty padlock in Options is drawn on whole screen pixels at every GUI scale: at scale 3 its pixels came out 1 and 2 wide, so the shackle looked uneven.

## 0.11.214

- Menus opened from the title screen (Options, Singleplayer, Multiplayer...) no longer look darker than the title screen. They drew a dark shade the title screen does not have with NineFix, and left out the light one it does.
- The panorama is drawn and blurred in a buffer of its own, cleared each time, the same way on the title screen and in every menu: Minecraft's blurred over leftovers of earlier frames.

## 0.11.213

- Controls' Reset Keys no longer resets Corvid's own keys (menu, zoom...), which are set in Corvid's settings and hidden from Controls.
- If the title screen's panorama clock cannot be reached (another mod's title screen), it is left alone instead of logging an error every frame.

## 0.11.212

- Container labels (Crafting, Inventory, Furnace...) turn light when the resource pack's inventory is dark, so they stay readable; vanilla-light packs keep the grey.

## 0.11.211

- The panorama turns on one clock in every menu: the title screen's own timer started over with each new title screen, so the panorama jumped when a menu opened or closed. It now carries on where it was.

## 0.11.210

- A switch that cannot be turned on (Override vanilla density with OptiFine's Fog off) is dimmed in its own rounded shape, instead of under a grey box larger than the switch.

## 0.11.209

- Fog Customizer: Override vanilla density can only be turned on while OptiFine's Fog is Fast or Fancy; with Fog off its switch is dimmed and does not turn on, in the menu too (before, it was only turned back off once in a world).
- The window icon starts in the theme's accent instead of the default red: it was recoloured on the art worker after the menu pictures, which took seconds.
- Sliders show as many decimals as their step: 1, 2, 3 for a step of 1; 0.9, 0.8 for a step of 0.1 (not 0.90); 0.25 for a step of 0.05.

## 0.11.208

- FPS: the background is black (#000000) at 50% alpha by default; Background and Reversed Order stay on by default. Settings already saved keep their values (Reset applies the new defaults).
- FPS settings: the Text colour row shows only its swatch, without the #RRGGBB code beside it.

## 0.11.207

- Fixed: a green pixel under the vanilla crosshair in a window with an odd width or height (for example after leaving fullscreen). The centring from 0.11.201 could move the crosshair by half a screen pixel, which picked up the green pixel under it in icons.png; it now moves by whole screen pixels only.

## 0.11.206

- Select a Preset (superflat worlds): more room between the text box and the lines above and below it, and the list of presets starts lower, away from "Alternatively, here's some we made earlier!".

## 0.11.205

- Fixed: on a new singleplayer world you could fall into the void and die before the ground appeared. Minecraft meant to hold the player still until its chunk arrives, but on the client it asked a check that is always true; with worlds that open before their terrain (0.11.136) the player fell through. The player now waits in place until its chunk is there (at most 10 s, for a server that never sends one).
- Create New World: more room between the buttons and the lines under them (Game Mode, Generate Structures, Allow Cheats, More World Options and Done).

## 0.11.204

- The theme colour no longer flashes back to the default red when the game starts or a world loads. Corvid's pictures (panorama, background, emblem, logo) are drawn in red and recoloured in the background; until that was done the red one showed. Now the panorama and background are recoloured as the game starts, and a picture that has never been recoloured is waited for (once) instead of shown in red.

## 0.11.203

- The game behind the see-through menus (pause menu, Options, Skin Customization, Music & Sounds, Video Settings, Chat Settings) is lightly blurred.

## 0.11.202

- From the main menu every menu (Options and its pages, Multiplayer, Singleplayer, Controls and the rest) shows the title screen's panorama, with lists over it see-through and cut off at their edges. In a world it stays as in 0.11.201.
- The panorama behind menus turns smoothly: its time was counted from 1970, too large a number for the turning to move more than every few seconds.
- The difficulty padlock is drawn as crisp pixel art (one screen pixel per dot at GUI scale 2), with an open shackle when unlocked.

## 0.11.201

- Pause menu, Options, Skin Customization, Music & Sounds, Video Settings (with OptiFine's pages) and Chat Settings no longer darken the game behind them.
- Language, Controls and Resource Packs show the title screen's panorama, in and out of a world; their lists leave it showing and cut rows off at the list's edges.
- A more detailed padlock on the difficulty lock: round shackle (raised and swung aside when unlocked), rounded body and keyhole.
- Corvid's keys are no longer in Minecraft's Controls; they have their own Controls page in Corvid Options. They are still saved with the game's keys.
- The vanilla crosshair sits in the exact middle of the screen: Minecraft drew it half a GUI pixel right of and below the middle.
- Mods are listed in alphabetical order: favourites first, then (with Enhanced Mod Sorting) the switched-on ones.

## 0.11.200

- Entity models: each box's 8 corners are moved and turned once instead of its 24 vertices one by one (each corner is shared by three faces). The player's and an armour model: 7.1 to 5.6 us, the same vertices to the last bit. Model drawing was the largest part of a frame with 40 armoured players around.

## 0.11.199

- The section search reads whether each column's chunk is loaded once a game tick instead of on every frame (chunks only load and unload in the tick): a fill went from 26.4 to 23.1 us with the camera turning, and drew no fewer sections than OptiFine's own search would.
- Self-test crowd scene (1616) can run uncapped with the camera turning, for profiles like a fight's.

## 0.11.198

- Toasts (friend online, FPS profile, copied from chat) are drawn into the HUD's picture in game, redrawn with it instead of on every frame; over an open screen they are still drawn on top every frame. With HD Font their letters took about a tenth of the frame while one showed: in a test, 63 draws over 2362 frames instead of 2362.

## 0.11.197

- Entity Culling keeps the answer for chests and unnamed entities until the next game tick, or until they or the camera move, instead of 30 ms: rays a frame 1.03 to 0.59 in a test. A mob stepping out from behind a wall is checked again as soon as it moves, where before it could wait up to 30 ms.

## 0.11.196

- The list of sections in view that hold entities is made from the world's entities (a few hundred) instead of asking every section in view (thousands), in the same order as before. 8821 lists compared in a test, none different; 7.2 to 6.0 us in a flat world, more where many sections are in view.

## 0.11.195

- The boss bar's name (Bed Wars servers show their bar with a wither) is built once a game tick instead of on every frame; Minecraft wrote the whole entity out as text each time. In a test, 44 builds over 4930 frames instead of 4930, and a renamed boss shows at once.

## 0.11.194

- Entity Culling checks players and named entities once a game tick instead of every frame: the check only reads positions and blocks, which change at ticks. Sooner when you or they are moved between ticks. In a test with 40 named entities behind a wall, rays a frame went from 367 to 4; in a Bed Wars profile these checks took about 7% of each frame.

## 0.11.193

- Faster sidebar and HD Font: each sidebar line was checked for being a score with a regular expression compiled every time (274 ns, now 7 ns by hand, same answers), and HD Font looked every character up in a 256-character string; letters, digits and signs now go straight to their slot.

## 0.11.192

- Lagback log: each time a server sets your position (a lagback or a teleport), the log gets a line with how far you were moved, your ping, your frame rate and the longest wait between game ticks just before, so a slow connection can be told from a slow game. It only reads; nothing is sent.
- No more "Error executing task" when a server spawns a player with no data (Minecraft 1.8 threw on it; the player was spawned anyway).
- Removed the second entity data lookup added in 0.11.191: Corvid already read entity data without a lock, so it did nothing more.

## 0.11.191

- Faster entity data reads: every read of an entity's data (name tags, sneaking, health, armor stands) took a lock and a map lookup; each entity now keeps what it found by id, which is how Minecraft answers too. Entity Culling reads a name only once per entity a frame, and the cheap check first.

## 0.11.190

- 3D Skins: the outer layer stands half a pixel off the skin instead of a whole one, so hats, sleeves and jackets look less blocky.

## 0.11.189

- Block hitting is on blocks only again, as in 1.7 and Badlion: clicking or holding attack while you block, eat or draw a bow no longer swings the arm when you look at the air. 0.11.188 made the held click swing in the air, and a single click already did; both are gone.

## 0.11.188

- Block hitting in the air: with Always Swing, holding attack while you block (or eat, or draw a bow) keeps the arm swinging when you look at the air too, not only at a block. Only your own screen; nothing is sent to the server.

## 0.11.187

- No more holes in the world in F5 and Perspective: the search for chunks in view starts at your eyes and stopped at walls, so a camera behind or in front of you (in a Bed Wars shop or under a bridge) saw sky where blocks were. In third person it now goes on through walls; first person is as before. Perspective also finds the chunks in view again when only the camera turns.

## 0.11.186

- Entity Culling no longer hides chests (and other block entities) you see from an angle, by an edge or through a gap: besides the box around the block, rays now also go to points on the faces turned to the camera. In random rubble, chests wrongly hidden went from 615 to 31 of 1093 in sight; hidden ones stay hidden.

## 0.11.185

- Bed Wars and other servers that send fewer chunks than your render distance: the section search skips whole columns whose chunk the server has not sent (nothing is in them), instead of testing every section of all of them each frame; the entity section list looks such a column up once, not once per section.

## 0.11.184

- Chests, ender chests, skulls, banners and signs now go through the same one-draw model batch as players, instead of one draw per model part: 7-21% more fps with 400 of them in view (same picture, to rounding).

## 0.11.183

- Faster section lists: grouping each render layer's sections by region looks each section's region up once (trying the last one first) and makes no new array each frame, so less garbage while you turn.

## 0.11.182

- Name tags show their names again with the custom font on: tags above players and mobs always use Minecraft's font, which servers' tags are made for. Menus, the HUD and chat keep the custom font.
- Custom Font is no longer in the mods list: turn it on and pick the font, bold and size in Settings > General > Mods.

## 0.11.181

- Animations: Always Swing no longer cuts your swing short on fast clicks. Every swing, including the ones while you block or eat, follows Minecraft's own rule: one past its half starts over, an earlier one finishes.

## 0.11.180

- Animations: Always Swing swings your arm again when you click while blocking, eating or drawing a bow, and while you hold attack on a block with an item in use. The click swing now comes from the click itself, not the next game tick: none is late, and quick clicks between ticks are no longer missed.

## 0.11.179

- Animations: Always Swing only takes the delay out: when the game swings, your arm starts the swing over at once instead of finishing half of the last one. It no longer swings on clicks the game does not swing for, or on its own while you use an item on a block.

## 0.11.178

- Title screen: the account box shows your own skin's face, asked for by your UUID from Mojang's session server (again each minute until it comes). It asked by name, which needs a running server, and gave up after one try: it showed the default head.

## 0.11.177

- Menus: a button or slider label wider than its button is drawn smaller so it stays inside; "Corvid Client 1.8.9" on the title screen is normal-sized text.
- Video Settings: OptiFine's version and "Minecraft 1.8.9" in the bottom corners are gone.
- Players online: the id the game posts is kept in the game folder, so a game started again counts once; self-tests post none.

## 0.11.176

- Menus: the title screen and the server list no longer make their buttons bigger on big windows; every menu's buttons have the size of the pause menu's and the options'. The title still grows with the window.

## 0.11.175

- The OptiFine Cape module is gone: it only opened OptiFine's cape editor, and the launcher's cape page does that. OptiFine's cape button stays out of Skin Customization.

## 0.11.174

- Corvid Users: while "Show others you use Corvid" is on, the game posts a random id made for this session (no account) to ntfy.sh every five minutes, so the launcher can show how many players are online.

## 0.11.173

- The vanilla crosshair shows again with GUI Pre Render on: the cached HUD picture wrote depth over the whole screen and the crosshair, drawn after it further back, was hidden behind it.
- Fishing rod line no longer flashes towards the corner of the world when a rod is cast quickly in F5: a spawned object kept its last-tick position at 0,0,0 until its first tick and was drawn between the two before it (a vanilla bug).

## 0.11.172

- Animations: Throwing is off by default.

## 0.11.171

- Resource Packs: the arrows over a hovered pack's icon are drawn in the theme colour.

## 0.11.170

- Entity Culling: rays read the raw block ids of a chunk section against a table of full opaque blocks made once, instead of looking up and asking each block: a ray costs about a fifth less (56 to 44 ns). From a profile on Hypixel, where culling was 9% of the client thread.
- Section search: a rebuilt section no longer makes the search read every section's render info again (a section keeps it for life), only the compiled chunks; while a server's world loads that happened every frame.

## 0.11.169

- Particles: the out-of-view check tests a sphere against the six view planes instead of eight box corners per plane, and dead particles are removed in one pass instead of looking each one up in the whole list. Same particles hidden; about 4% more FPS in a storm of 2000+ particles.

## 0.11.168

- Less garbage on every frame: handing the found chunk sections to OptiFine no longer copies each list into a new array first (about a fifth of what the client thread allocated while walking), and cached item models no longer make a new side list per item drawn.

## 0.11.167

- Entity Culling: players hidden behind blocks no longer draw their shadow, and each one is checked once per frame instead of twice.

## 0.11.166

- Entity Culling now covers players and entities whose name shows through walls. Behind solid blocks only their name tag is drawn, so names still show through walls as in vanilla. They are checked every frame, so someone stepping out from behind a wall shows on the next frame. With 40 named mobs behind a wall: about 10% more FPS.

## 0.11.165

- Fights with many armored players cost less CPU: each armor piece's texture was worked out again on every frame (about 5% of the client thread with 40 armored players in view). Armor whose mod keeps the normal texture lookup now reuses the first answer; modded armor with its own textures is worked out as before.
- The check for OptiFine shaders, asked once per model part, is now asked once per frame (about 2% with the same crowd).

## 0.11.164

- Walking costs less: every 4 blocks, Minecraft checked all ~17,000 chunk sections (at 16 chunks) to move the few that wrap around the view. Now only the columns whose position changed are checked. Same result; this was about 7% of the client thread in a real profile.

## 0.11.163

- Old Animations is now called Animations, with its settings in this order: Hitbox, No Shaking, Shaking Intensity (0-200, hidden while No Shaking is on), Inventory, Health Animation, Damage Animation, Sneaking, Old Enchant Glint, 1.8 Skins, Item Hold, Item Switch, Block Hit, Eat, Throwing, Fishing Rod, Bow Animation, Always Swing, then a separator and Left Handed. Short tooltips say where each one comes from.
- New 1.8 Skins switch: off shows every skin with 1.7's wide arms.
- Block Hit now covers swords and bows, plus the third-person sword blocking pose. Bow Animation is only the 1.7 bow pull.
- Always Swing restarts the hit animation on every click, with no delay.
- The hotbar, inventory, tab list, menu background and scoreboard animations moved to Corvid Options > Animations. They are no longer a mod in the list.

## 0.11.162

- Arrows in singleplayer: entity ids start at 1. The player was entity 0, and an arrow whose shooter has id 0 is sent without its speed, so our arrows appeared hanging a few blocks in front of us and dropped until the server moved them.

## 0.11.161

- Old Animations: a drawn bow stretches along its own length as in 1.7, instead of towards the camera (1.8 dropped the turns around the pull stretch), so it no longer looks huge and pressed against the screen.

## 0.11.160

- Faster chunk building with OptiFine: the three Forge calls it makes through reflection for every block and layer (canRenderInLayer, hasTileEntity, setRenderLayer) are now direct calls. In a recorded profile they took about a quarter of the chunk builder threads' time.

## 0.11.159

- Border Width counts screen pixels on every HUD module: 1 is a hairline and 10 is ten pixels, whatever the GUI scale and the size set in the HUD editor.
- Old Animations, checked against Sk1er's and Polyfrost's Old Animations mods:
  - Smooth sneaking as 1.7: the camera drops at once and rises closing 60% of the gap each tick (it eased both ways at half speed, which felt slow).
  - Blocking in third person holds the sword flat, as 1.7.
  - Punching while using an item restarts the swing halfway through it, Haste and Mining Fatigue included.

## 0.11.158

- FPS Border Width counts screen pixels: 1 is a hairline and 10 is ten pixels, whatever the GUI scale and the size set in the HUD editor. The border sits outside the background.

## 0.11.157

- FPS Text Size no longer changes the background: the box keeps the size set in the HUD editor and the text grows or shrinks about its middle.

## 0.11.156

- FPS module settings are now only: Rounded Corners, Reversed Order (off "FPS: 999", on "999 FPS"), Background, Background Border and Brackets (each with its colour on the same row while on), Text colour, Border Width (1-10) and Text Size (0.2-1.5, steps of 0.1).
- FPS Text Size changes only the text; the background keeps its padding around it.
- The border and brackets of the FPS module default to white.

## 0.11.155

- Setting names lose their long brackets: "Override vanilla fog values (ignore additional ...)" is now "Override vanilla fog values", and the bracket text shows only in the tooltip. Short units such as "(seconds)" stay.

## 0.11.154

- 3D Skin settings: the body parts (head, body, arms, legs) are grouped under their own Parts heading.

## 0.11.153

- Resting the mouse on a setting shows a tooltip: the full name when the row cuts it short, and what the setting does when the name does not say it (mod settings and Corvid Options).

## 0.11.152

- The multiplayer server list is as wide as the search box above it, with its scroll bar at the box's right end.

## 0.11.151

- More room between the bigger multiplayer screen's title and its search box; the server list starts under the box.

## 0.11.150

- The multiplayer screen is drawn bigger, as the title screen: its title, the search box and Minecraft's two rows of buttons; the server list ends above them. Buttons other mods add keep their places.

## 0.11.149

- The language button is gone from the title screen: Language is in Options. It is hidden, not removed, for mods that look for it.

## 0.11.148

- The title screen is drawn bigger, as on Badlion: the buttons, the emblem and wordmark, the splash line, your account card, Friends and the "Corvid Client 1.8.9" text bottom left (from 300 GUI pixels high, with themed buttons).

## 0.11.147

- Shaders: the sky no longer flashes between its day and night look. Since 0.11.144 Corvid skipped working out a shader
  pack's custom uniforms when it judged nothing had changed, but it did not watch everything they depend on (BSL's
  timeAngle follows the sun), so some frames drew the sky with an out-of-date time of day. That skipping is removed; it
  saved under 0.02 ms a frame.

## 0.11.146

- Shaders: the antialiasing picked in the shaders menu (FXAA 2x/4x) now takes effect when the menu closes. OptiFine
  put it in place only when a world was joined, and not while Menu Blur was showing, so it needed the world to be
  left and joined again. Switching it off takes it away at once too; Menu Blur and Motion Blur still come first.

## 0.11.145

- Shaders load faster: OptiFine ran its #ifdef pattern over every line of a pack once for each of its switches; each
  file is now read once for the names it tests. BSL's options are read in 0.8 s instead of 1.8 s, the same options
  as before, and OptiFine reads them twice when a pack is picked.

## 0.11.144

- Shaders: a pack's custom uniforms (dozens of expressions in BSL) were worked out each time OptiFine switched program,
  many times a frame. A program now keeps its values while nothing they are made from changed for it (the uniforms
  expressions can name, the matrices, the biome at the camera); about 30% less time in them in a small test world,
  more where programs switch often. A check that still works them out found no value that keeping would have left
  out of date.

## 0.11.143

- Shaders: BSL 10 and other packs that write `flat varying` in GLSL 1.20 shaders now load on AMD graphics instead of
  failing with "Invalid program gbuffers_basic". GLSL 1.20 has no `flat` (NVIDIA lets it through, AMD does not, even
  with GL_EXT_gpu_shader4), so the word is left out of such sources.
- Shaders: a seventh of each frame went into handing the frame's sections to each block layer again, twice per frame
  with a shadow pass; the lists the section search already keeps are now handed over as they are.
- Server list: the search box no longer goes dark while the hover text of a server's ping or players is shown.

## 0.11.142

- Faster game start: the table of neighbour states every block state gets (fire alone has 3072 states) is filled by
  index instead of copying and hashing a property map for every neighbour. Same states in the same order, checked
  on all 181,839 neighbours; the table building takes well under half the time it did.

## 0.11.141

- OptiFine's Quality page no longer freezes on every click: options that reload all resources (Connected Textures,
  Emissive Textures, Custom Items, Custom Entity Models, Mipmap, Anisotropic Filtering, Random Entities, ...) are applied
  with one reload when you leave the page, instead of one reload (up to 0.8 s) per click. Options that only rebuild
  chunks still apply at once.
- Resource reloads are faster: Forge rebuilt its list of allowed characters for every block model's progress text,
  and remade every model name at each comparison while sorting them; both are now done once.

## 0.11.140

- Resource packs apply faster again: textures that are 8-bit RGB, RGBA or palette PNGs (what packs are made of) are
  decoded by Corvid instead of ImageIO, about 2.7 times faster, with exactly the same pixels (checked on all 1655 PNGs
  of Minecraft, OptiFine and a test pack). Any other PNG still goes to ImageIO. A reload with a 128x pack went from
  about 1.2 s to 0.85 s.

## 0.11.139

- Resource packs apply faster: texture pixels are read straight from the decoded PNG instead of through Java's colour
  conversion per pixel, about 4 times faster for that step (600 textures at 128x: 200 ms down to 48 ms). The pixels are
  exactly the same; images that are not plain 8-bit sRGB or palette PNGs are read as before.

## 0.11.138

- Launcher: the Microsoft sign-in (five requests to Microsoft and Xbox) now runs while the update check and the game
  files are checked, instead of after them, so Play starts the game sooner. The refreshed sign-in is saved even if
  the game then fails to start.

## 0.11.137

- Fog Customizer: Override vanilla fog values is right from the first frame it is switched on with night vision already
  active; OptiFine's fog setting is looked up once instead of every frame.
- Marketplace: whether you can delete a profile is worked out once per entry instead of every frame, and reading the
  saved keys no longer races the share and delete threads.

## 0.11.136

- Singleplayer worlds open without waiting for terrain: the spawn area and the new chunks a joining player would see are
  made in the background between server ticks (30 ms of each), nearest the player first, instead of before you can play.
  A new world went from 3.6 s to 0.8 s until you play (the rest fills in over about 4 s); the spawn chunks are all loaded
  in the end as before, and anything that needs a chunk at once still gets it at once. The game also checks whether the
  world's server is up every 10 ms instead of every 200 ms.

## 0.11.135

- Forge Mods list: the Disable button no longer flashes when a mod is clicked; it is taken out of the screen's buttons
  instead of hidden every frame.

## 0.11.134

- Mod menu: a favourite's star shows filled in the accent color; it was drawn clockwise and culled, so it vanished.
- Esc in the Server List opened from the pause menu goes back to the pause menu, not the game.

## 0.11.133

- New module 3D Skin: the skin's outer layer (hat, jacket, sleeves, trousers) as a cube per pixel. Settings: Transparent
  pixels, Show others, Fancy compiling (fast builds only the faces that can be seen, fancy every face), Render distance
  0.5-16 chunks (default 4, step 0.1), and a switch for Head, Body, Left arm, Right arm, Left leg and Right leg.
  64x64 and 64x32 skins; larger HD skins keep the flat layer. Off the event bus while off.

## 0.11.132

- Fog Customizer now has only: Override vanilla density (only while OptiFine Fog is Fast or Fancy), Density 0-100 (shown
  with the override), Color, and Override vanilla fog values (ignore additional vanilla fog calculations like night vision).
  No fog at all, the fog distance and the Custom fog color switch are gone; the color follows vanilla fog brightness.
- OptiFine's Fog and Fog Start are back in Video Settings.
- Self-test runs of chosen steps skip the start menu checks.

## 0.11.131

- Mod menu favourites: the star moved to the card's bottom right corner with a bigger target, so module names are no
  longer cut short ("Armor St...", "Potion Ef...") and a near miss no longer opens the module's settings.
- Marketplace: Delete on profiles you shared. A share now carries the SHA-256 of a secret key kept on your computer
  (config/corvid-market-keys.json); only that key deletes it. Profiles shared before this can be deleted by their author.
  The market workflow applies deletes for good.
- Pause menu: the logo sits higher above the buttons.
- The Cape module is gone from the mod menu: the cape is chosen in the launcher (Accounts > Cape), which still switches it on.

## 0.11.130

- Pause menu title as on the title screen: the emblem centred over the CORVID wordmark.
- Loading screen in the theme's accent color: the crow, CORVID, the glow behind them and the progress bar, read from
  the saved settings before the mod loads (red when the theme is off or on its default).

## 0.11.129

- Menu window: Mods, Settings, Profiles and Theme switch without the window opening again (no jump), as Settings and
  Profiles already did: the new screen was made before the switch was marked.
- Pause menu: no Corvid button in the top left corner (Mods and Corvid Options are in the menu); Friends takes its place.
- Color picker: Hex right under Effect; Speed under Hex, only for an effect that moves, from 0.1 to 1 in steps of 0.1;
  the picker is shorter without it.
- Every "colour" in the menus is now "color" (Hit color, Glint Color, Outline color...); saved settings keep their ids.

## 0.11.128

- Item Physics: only a falling item spins (Rotate speed, 0 to 5 in steps of 0.1); lying on the ground or floating it stays still.
- Mods, Corvid Options and the Corvid corner button in the pause menu: Esc goes back to the game, not to the pause menu.
- Pause menu title: the emblem and a big CORVID, without "CLIENT".
- Mod menu: a star in each card's top right corner (shown on hover, always when starred) makes a module a favourite;
  favourites are listed first in every tab and are kept in the config and profiles.

## 0.11.127

- Pause menu rows: Back to Game; Mods (the Right Shift menu); Server List and Open to LAN; MC Options and Corvid Options;
  Save and Quit. Achievements, Statistics and Forge's Mod Options are hidden.
- The Corvid title in the pause menu is bigger and tighter: emblem, CORVID and CLIENT close together.
- Joining a server from the in-game Server List first leaves the world properly (the old server is told, a
  singleplayer world is saved and closed), the way Save and Quit and Disconnect do.

## 0.11.126

- Pause menu: "Save and Quit" instead of "Save and Quit to Title"; the buttons and the Corvid title sit lower, just below
  the middle of the screen (buttons other mods add move with them).
- Mods list (Mod Options): the Disable button is gone, so Corvid (or another mod) cannot be switched off from there by mistake.

## 0.11.125

- Fog is now Fog Customizer: "Override vanilla density" with a Density slider (0 = no fog, 100 = thick), shown only while
  there is fog; "Override vanilla fog values" keeps night vision from lifting the fog colour; the fog colour has no
  transparency (the picker hides it), and shows only with "Custom fog colour" on.
- Pause menu: the Corvid emblem and CORVID CLIENT instead of "Game menu"; Statistics is gone and Achievements takes the row.
- Colour settings can hide the transparency bar in the colour picker.

## 0.11.124

- Launcher: every text is translated into all 15 languages: progress and status lines, the Accounts page (skin, cape, Microsoft sign-in),
  Discord Rich Presence, launch options with the collector descriptions and argument warnings, the memory line, sign-in, skin, cape and
  Discord errors, and the Java and Minecraft download steps.

## 0.11.123

- Launcher, Home: the zoom on the picture is quicker (0.38 s) and settles softly instead of creeping in.
- Launcher: "Start with all of the memory" (-Xms = -Xmx) is on by default again, also for those who had it off since 0.11.115; it is in Settings → Advanced → Launch options. With it off, the game starts at 512 MB and grows as before.

## 0.11.122

- Launcher, Home: pointing at the picture behind Launch game moves the camera in a little, smoothly, and back out when you leave it.
- Launcher, Home: the account line shows only the name (no "Microsoft" or "offline").
- Launcher: player counts have a dot every three digits (29.346).
- Launcher, Settings: Allocated memory moved to Advanced, above Launch options; the line about removing Corvid Client from Windows Settings is gone; "Start with all of the memory" has a shorter label (it is in Advanced → Launch options, off by default since 0.11.115).

## 0.11.121

- Launcher, Home: a new Launch game button: bigger, LAUNCH GAME in capitals with a lighter top half and a fine edge, and under it the crow and the version ("Corvid 0.11.121 · Minecraft 1.8.9"), which was a separate line above it.

## 0.11.120

- Launcher, Home: the Servers column is wider in the smaller window, so server names fit instead of ending in "…"; the status reads "30428 · 12 ms" (players online, ping) so the ping is not cut off.

## 0.11.119

- Launcher: opens smaller (940 x 590, and never more than 85% of the screen), so it fits small screens.
- Launcher, Servers: the Play button no longer covers the player count and ping; long names and status lines end in "…" instead. The status shows players online and ping (the server's slot limit is gone).

## 0.11.118

- Less CPU with a custom or animated accent: the menu art is decoded once and recoloured from memory, instead of read from the PNG again for every new colour (an animated accent asks for one every tick; in a profile that background work came to a third of the game thread's time).

## 0.11.117

- Fix: after a world change or a new render distance, the entity list from 0.11.116 could be made from the old sections before the next search, and an error there turned the fast section search off until restart (less FPS). It now waits for the next search.

## 0.11.116

- More FPS: OptiFine's entity loop gets only the sections that hold entities, worked out again each tick, instead of every section of each chunk with entities (16 to a column, nearly all empty), which it went through on every frame. An entity that walks into a chunk or section shows by the next tick even with the camera still.

## 0.11.115

- Less RAM: the game no longer takes all of its memory at start (it took the whole memory setting, 8 GB for some, as soon as it opened). The heap starts at 512 MB and grows as needed; with ZGC it is kept near 3 GB unless the game needs more, and memory no longer used goes back to Windows after 30 s. "Start with all of the memory" in Settings → Advanced brings back the old way.

## 0.11.114

- More FPS while moving the camera: the section search keeps each section's render info and compiled chunk until it is rebuilt, and reads each column's chunk once per tick, instead of reading every section's object on every frame (about 16% less time in that search).
- Launcher, Accounts: the remove cross on an account row stays while you point at it (it vanished) and no longer shows a "Remove" box.
- Launcher: the Home picture's shade has rounded corners too, a little more room under the logo, bigger buttons.
- Launcher, Browse: the chosen source (CurseForge or Modrinth) is filled in the theme colour; categories are rounded chips that fit their names; "View more" no longer shows a box for a missing arrow.
- Launcher, Accounts: an "OptiFine cape editor" button opens OptiFine's cape page signed in as your account, as the game's OptiFine does.

## 0.11.113

- Mod menu: a mod's settings open and close at once, as switching between Mods, Settings and Profiles does; the zoom-and-fade sheet animation is gone.

## 0.11.112

- Launcher, Accounts: capes and skins are picked from pictures. The cape menu shows the Corvid cape, your uploaded cape, your OptiFine cape and every Minecraft cape the account owns, each as it looks; click one to wear it. The Corvid cape takes any colour.
- Launcher, Accounts: the skin menu shows your current skin and the skins you added, from the front; click one to wear it, right click to forget it.
- Cape: the Corvid cape has a colour setting, also set from the launcher.
- Launcher: rounder text fields, bigger buttons (no more small ones), bigger small text, more room.
- Launcher: removed the OptiFine file name on Home and the "Shaders need OptiFine" note; the ggmen neo pack is now described as a custom made 16x pack for this client.

## 0.11.111

- Launcher: larger text (small notes such as player counts and "Can't reach" most of all), more space between items and inside buttons, and a slightly bigger window to fit it.

## 0.11.110

- FPS, CPS, Ping, Armor and Toggle Sprint displays: their menus were missing Liquid Glass and Text shadow, so with a Liquid Glass theme their background was always glass and could not be made plain. Both options are back.

## 0.11.109

- Background FPS is back (Utility, on by default): the frame rate drops to the "Unfocused FPS Limit" (15 by default) while the game window is in the background. Since 0.11.15 that option in Options did nothing. It no longer changes the game's own frame rate setting, so the low limit can never be saved to options.txt.

## 0.11.108

- Auto Text: a key bound to another mod's client-side command now runs it, as typing it in chat does; it used to go to the server ("Unknown command").

## 0.11.107

- Scoreboard: with the red numbers hidden, sidebar lines that start in red (such as team lines in Bed Wars) were hidden too; now only the scores are.

## 0.11.106

- Durability Warning: after a worn item left your hand or armour slot, another worn item of the same kind put there got no warning.

## 0.11.105

- Nick Hider: messages with your name keep their clickable parts and hover text (Hypixel's party invite [ACCEPT] stopped working), and your name is only replaced as a whole word.
- CPS: clicks are no longer kept for the whole session when no CPS display is on.

## 0.11.104

- Chat Filter: "Hide join and leave messages" no longer hides what players write when it ends in "joined" or "left" (such as "<Steve> go left"); only the server's notices are hidden.
- Highlight Username In Chat: a message that names you keeps the colours its parts inherit (they turned white).

## 0.11.103

- Launcher: the Corvid jar and the modern189 package are checked against the release's size and SHA-256 before they are installed, as the launcher itself already was. A download cut short is thrown away instead of being installed (a broken jar used to stop the game from starting, and was never fetched again).
- Launcher: an installed Corvid jar of the right version but the wrong size is downloaded again.

## 0.11.102

- Settings could be lost: on Windows every save deleted corvid.json before moving the new file in, so a game closed or a PC switched off in between started with default settings. The new file now replaces the old one in one step (profiles, waypoints and NineFix options too); a save left half done is picked up on the next start.
- An unreadable corvid.json is kept as corvid.json.broken instead of being overwritten by the defaults.
- AutoGG no longer says gg in the next lobby or server when you leave a finished game before its delay is up.

## 0.11.101

- Fixed players and mobs that could stay invisible while the camera stood still: the entity pass only kept the sections that held an entity when the view was last searched, so one jumping or falling into another section was not drawn until the camera moved. Every section of a chunk with entities is walked again, as in OptiFine.
- Fixed the "Error executing task" NullPointerExceptions Hypixel causes by removing a scoreboard team or objective the client does not have (dozens of stack traces a session, each a small stutter): those removals are ignored.
- Self-test: Brightness and glass checks updated for the current modules.

## 0.11.100

- Faster mob and player rendering: the brightness Minecraft reads for every layer of every mob (armour, held item, head, cape) each frame is now looked up once per block per tick, like the light entities are drawn with. The picture is the same.

## 0.11.99

- Faster entity rendering with OptiFine: Corvid's own Name Distance listener no longer makes OptiFine build a Forge name tag event for every entity every frame. Hidden tags are answered before the event is built, and the event is skipped when no other mod listens. Without OptiFine the listener works as before.

## 0.11.98

- Perspective: a key press refused on a server without freelook no longer turns freelook on by itself after moving to another server, and no longer undoes an F5 press when the key is let go.
- Nametags: a tag the batch cannot draw (such as one with the health heart in Minecraft's font) is no longer laid out again every frame before being drawn the usual way.

## 0.11.97

- Nametags: with the Nametags module on, tags now go through Batched Name Tags too (one draw for all of a frame's tags instead of several per tag), with your size, height, background, text colour, shadow and through-walls choice. Tags that need another font page (such as the health heart) are still drawn one by one.

## 0.11.96

- Perspective: on servers that forbid freelook (Hypixel, Gamster) the key now does nothing and a toast says freelook is not allowed there.

## 0.11.95

- Fixed a crash while building chunks (`ArrayIndexOutOfBoundsException` in `RegionRenderCache`): connected textures on glass panes next to stairs looked up blocks past the edge of the region; those lookups now go to the world cache.
- Perspective: on servers that forbid freelook (Hypixel, Gamster) a toast says so once per server, and the key works like F5 (plain third person).
- Launcher: a switch that is on now has a dark knob when the accent is light (white, yellow), so on and off are easy to tell apart.

## 0.11.94

### Performance
- Player heads (placed or worn, like lobby NPCs): the skin texture's name is made once per texture and kept while the texture is loaded, instead of being made again from its URL on every frame for every head.

## 0.11.93

### Perspective
- Name tags, dropped items and other things that turn to the viewer now face the camera while you look around, not where your player looks.
- Smooth camera follows at the same speed at any FPS (at high FPS it used to be instant).
- New Invert pitch setting.
- On Hypixel, which does not allow freelook, the key gives third person only and now says so once.

### Performance
- Less garbage per frame: the section search keeps its sorting arrays, entity models reuse one matrix per nesting level, and Perspective no longer runs a regular expression every frame to check for Hypixel.

## 0.11.92

### Client
- FPS Profile also records where objects are made (sampled, at most 300 a second, so it stays light) and the garbage collector's pauses and stalls, to find what causes stutters in fights.

## 0.11.91

### Performance
- Name tags: each name's width is measured once and kept (for two seconds, per font) instead of every frame for every tag.

## 0.11.90

### Performance
- Lobbies and fights: checking whether each player is a spectator no longer searches the tab list on every call (servers fill it with UUIDs that share hash codes, making each search slow); a player's entry is kept until the tab list changes, so the answer is the same.
- Chests, signs and other tile entities: the lighting check reads its flags through method handles instead of reflection.

## 0.11.89

### Performance
- Entity models: each part keeps the sine and cosine of its last angles, so angles that did not change since the last frame (most of them, like a squid's tentacles on two of three axes) are not worked out again. The drawn vertices are the same to the last bit.

## 0.11.88

### Performance
- Near water with many squids or fish: water's push on mobs works out each block's flow once per tick instead of once per mob, on the client only. The push is exactly the same; players, the server and modded liquids keep the original path.

## 0.11.87

### Client
- Memory HUD shows what Task Manager shows: the game's private working set, read from Windows, out of the PC's RAM (it used to add up Java's own figures, which left out native memory). Other systems keep the old sum.

## 0.11.86

### Launcher
- Fixed: progress bar text (downloads, launcher update) was black on the dark track with a light theme colour; it now uses the page's text colour.

## 0.11.85

### Launcher
- Quick play servers can be edited: Edit turns the row into name and address fields; Done (or Enter) saves it and pings it again.

## 0.11.84

### Launcher
- Switching pages and tabs no longer jumps: cards only fade in (they used to push the layout down while rising), and the sidebar highlight no longer overshoots.
- The Windows title bar follows light mode.

## 0.11.83

### Launcher
- Fixed: the launcher did not update while another launcher window was still open from the previous update (it held the old file), and said nothing.
- Updates download in 8 pieces at once (about 14 s instead of 85 s) with a progress bar on Home; the Update button is no longer greyed out after Refresh.
- Two launchers open together no longer download the update over each other; update errors are shown.

## 0.11.82

### Launcher
- Light mode (Settings → General): light panels and dark text; the picture behind Launch keeps its light text.
- Text on the theme colour (Launch, Play, Install, Next, the chosen account) is black on a light colour and white on a dark one, so any colour picked stays readable. The picked colour is the accent everywhere, links included in light mode.

## 0.11.81

### Launcher
- Servers show their own icon, from the ping (a letter for servers without one).
- After an update the launcher says so in a toast ("✔ Launcher 0.11.81").
- Esc goes back to Home.

## 0.11.80

### Launcher
- Microsoft accounts show their skin's face (with the hat layer) on Accounts and next to the name on Home, fetched from Mojang's public profile; offline names keep their letter.

## 0.11.79

### Launcher
- Messages are toasts in the bottom-right corner: they slide up, stay six seconds and sink away. Errors and progress stay at the bottom as before.
- Server rows light up with a thin theme-coloured border on hover.
- Quick play: Enter in the address field adds the server.

## 0.11.78

### Launcher
- Browse: while results load, placeholder cards with a light sweeping across them instead of a spinner; Install turns into a spinner while installing and then "✔ Installed"; downloads read 45k or 1.2M instead of every digit.

## 0.11.77

### Launcher
- Settings tabs are words with a line under the chosen one that slides and stretches to the tab clicked.
- Mods, Resource packs and Shaders list their files as rows that light up on hover, with ✕ to remove; names without .jar or .zip.
- The drop area lights up in the theme colour and breathes while a file is dragged over the window.
- The Launch button fills up with the progress while the game gets ready.

## 0.11.76

### Launcher
- Smoother animations: hovers, switches and the Launch glow start fast and settle softly (ease-out, 0.18 s instead of a linear 0.08 s); the sidebar's highlight springs to the new page with a slight overshoot; when a page opens its cards come in one after another, fading in and rising a little.

## 0.11.75

### Launcher
- Accounts: each account is a row to click, with a letter avatar and its kind; the chosen one is in the theme colour, and ✕ to remove shows on hover. Microsoft sign-in comes right after the list, and the page scrolls.
- Servers show a coloured dot for the ping (pulsing while it is measured) instead of coloured text.
- The status line under the pages fades in, and fades out after eight seconds.

## 0.11.74

### Launcher
- Fixed: an update could leave a broken launcher. When Update now was pressed while the background update was downloading, both wrote the same file. Now one update runs at a time, and the download must match the release's size and SHA-256 before it takes the launcher's place.
- Restart now next to "ready, opens next time", to switch to the new launcher straight away.
- More animations: the picture behind Launch drifts slowly, buttons grow a little on hover, and the progress bar moves while working.

## 0.11.73

### Launcher
- Animations: the sidebar's highlight slides to the page you pick and hovered pages light up; pages and settings tabs fade and slide in; the Launch button glows on hover. Settings → Animations off turns them all off.
- Cleaner Home: the line under the logo is "Minecraft 1.8.9 · Corvid <version>" (the rest is on hover), only the newest release's notes are open in News (the others fold), and Copy is only on the Quick play page.
- Lock aspect ratio is gone from the resolution settings.

## 0.11.72

### Launcher
- The theme is a colour picker instead of seven swatches: any colour, applied as you pick. The taskbar icon, the logo and the picture behind Launch take its colour too (a grey or white theme turns them grey). Themes chosen before keep their colour.

## 0.11.71

### Nametags
- On a mostly opaque light background the name is drawn black: white on white vanished, leaving only the faint see-through copy.

### Launcher
- The sidebar has Mods, Resource packs and Shaders as pages of their own, and Browse (CurseForge and Modrinth) as another; Ctrl+1 to Ctrl+8 switch pages.
- The Screenshots, Mods, Resource packs and Get ggmen neo buttons under Launch are gone; ggmen neo is at the top of Browse.
- Quick play's copy button says Copy instead of an odd symbol.

## 0.11.70

### Video settings
- Alternate Blocks no longer shows twice on the main page (vanilla's and OptiFine's options share the name; the page's own one stays).
- Chunk Updates and Fast Render are out of the video settings. Chunk Updates keeps its value; Fast Render is kept off (it turned post shaders off and broke mods drawing with their own GL state).
- The shader screen's OpenGL line is short enough to stay under the shader packs instead of running across the options column.

### Modules
- OptiFine Cape: the cape editor that was the "OptiFine Cape..." button in Skin Customization (listed only with OptiFine).
- Memory counts the heap in use (as F3), plus code, classes and the buffers outside the heap, instead of only what was left after the last collection.
- Screenshot to Clipboard is gone.

### Friends
- The Groups tab's hint fits inside the panel.

### Launcher
- Updates download in the background while the launcher is open and take its place; the next start is the new launcher, with no wait and no restart.

## 0.11.69

### Launcher
- The launcher is 12.6 MB instead of 20.3 MB, so it downloads and updates faster: it draws with Direct3D 12 only (the Vulkan and OpenGL renderers it never used are gone) and is built for size. Turning hardware acceleration off still uses Direct3D 12's software renderer.

## 0.11.68

### Video settings
- OptiFine's Fog and Fog Start are out of Details: the Fog module stands for them (No fog at all turns OptiFine's fog off, otherwise its fancy fog is the one the module moves). If OptiFine's fog was off, the Fog module is switched on with No fog at all, once, so nothing changes on screen.

## 0.11.67

### Video settings
- The main video settings page is laid out again: Graphics, Render Distance, Smooth Lighting and its level, Max Framerate, GUI Scale, Chunk Updates, Fast Render, View Bobbing, Alternate Blocks, Fullscreen Resolution; then Shaders, Quality, Details, Animations. The Performance and Other pages are gone: what was useful in them is on the main page, the rest is kept by Corvid.
- Brightness is a module now (on by default): Level 0 is Moody, 50 Bright, 100 full brightness. It replaces both the video settings slider and Fullbright (same key, same settings).
- Time and Autosave (singleplayer only) and Advanced Tooltips (F3+H) are out of the video settings.

## 0.11.66

### Fixes
- Brightness no longer jumps back to an old value with Fullbright on: Fullbright gives menus the slider's value (so options.txt never keeps the raised one), but it kept the value from when it was switched on, so every change made with the slider since was undone at the next menu.

### Video settings
- Screenshot Size is out of the video settings and kept at 1x.
- The video settings pages have no empty rows: the page buttons and Done move up to the row after the last option.

## 0.11.65

### Fixes
- OptiFine's video settings sliders (render distance, max framerate, brightness...) can be dragged again: the themed buttons only knew Minecraft's own slider class, so OptiFine's (and the shader options' sliders) were drawn as plain buttons that never followed the mouse.

### Video settings
- Dynamic FOV is always on and out of the video settings: Static FOV is the module that keeps the field of view still.
- Dynamic Lights is a module now (Visual; off by default, Fast or Fancy) instead of a video setting.
- Weather (singleplayer only) moved from Other to Details, beside Rain & Snow.

## 0.11.64

### Launcher
- Updates were found late. The launcher asks GitHub's API at every start and every Play (up to four calls), and GitHub answers only 60 calls an hour for each address. Past that, the update check failed quietly until the hour was over. GitHub's answers are now kept: for a minute they are reused without a call (GitHub caches its answers that long anyway), then asked for again with their ETag. When GitHub refuses, the kept answer stands in.
- A launcher left open checks for a new launcher every ten minutes, not only when it starts.

## 0.11.63

### FPS
- Seven more OptiFine options are kept and taken out of the video settings pages: Debug Profiler, Show GL Errors, Show FPS (Corvid has its own FPS display) and Lagometer off; Dynamic Updates on; Smooth World off and Lazy Chunk Loading on (both only change singleplayer). An option the game will not switch to the kept value is left alone instead of being switched every second.

## 0.11.62

### FPS
- VBOs, and with OptiFine Render Regions, Fast Math and Smart Animations, are always on and Smooth FPS always off. The Optimized Video Settings option is gone, and these buttons are taken out of the video settings pages (the other options move up into their places). Whatever switches one of them back (an old options file, another mod) is undone within a second.

## 0.11.61

### FPS
- Invisible armour stands (the holograms and decorations of server lobbies) are no longer checked on the client every tick for water, lava and being inside a block: nothing of those shows for them, and the server decides when they burn or take damage. Their tick takes half the time (743 to 360 ns). Visible armour stands and every other entity are checked as before.

## 0.11.60

### FPS
- Optimized Video Settings is on by default and now keeps its settings: VBOs, and with OptiFine Render Regions, Fast Math and Smart Animations on, plus Smooth FPS off (it waits for the graphics card at the end of every frame). Whatever is switched away from them (the video settings screen, another mod) is switched back within a second. Turning Optimized Video Settings off still puts your earlier values back.

## 0.11.59

### FPS
- Tile entities no longer look up their chunk once each to check it is loaded (OptiFine's check, a hash lookup per tile entity, about 1.2% of a frame in a lobby): tile entities come chunk by chunk, so the answer for the last chunk is kept within the frame.

## 0.11.58

### FPS
- Text drawn from the kept layout (name tags, tab list, scoreboard, chat, HUD lines that do not change) goes down as whole vertex data instead of vertex by vertex: 2.7x faster to draw, the same pixels. With OptiFine shaders on it stays as before.

## 0.11.57

### FPS
- Tile entities (chests, signs, skulls, banners...) no longer set up item lighting again for each one: Forge did it every time with the same eight glLight calls (about 2% of a frame in a lobby). It is set up again only when something changed it.
- Item frames read their item once per drawing instead of three times (each a locked read; about 1.3% of a frame with many frames).

## 0.11.56

### Modules
- A shorter mod list, closer to Lunar's and Badlion's: Entity Count, Light Level, Frame Graph, Health, Bow Charge, Block Info and Death Position are gone (debug screens or things the vanilla HUD already shows). Their saved settings are ignored; everything else stays as it was.

## 0.11.55

The last three findings of the code review.

### Your world and friends
- A cracked friend joining over P2P no longer leaves your world open to any name: the world goes offline only for that friend's join, lets in just that name coming through the P2P tunnel, and Mojang checks everyone again once they are in (or after two minutes). Nobody else may join under the host's name.
- P2P joins hold data back when the game reads slower than it arrives, instead of keeping all of it in memory.

### Profile marketplace
- Profiles shared through the live feed show "(not verified)" next to the author, since anyone can type any name there; they can no longer replace a checked profile of the same author and name.

## 0.11.54

Fixes from a full code review.

### Corvid Users
- Badge colours are read together with the friends inbox (one request every 8 s) instead of a separate read every 10 s, which went over ntfy's limit after about 40 minutes and stopped friends and badges alike (HTTP 429). Without friends, a separate read runs every 30 s.
- A colour being dragged in the picker is announced once, after it stays the same for 5 s, not every 2 s.

### Friends
- A message can no longer change a friend's code: every friend knows your inbox, so one friend could take over another's name. A friend with a new code shows up as a request to add back.
- Group messages from names that are not in the group are dropped.
- Joining an invite that was just dismissed or blocked no longer crashes the game.

### Other
- Perspective (freelook) is off on Hypixel, which does not allow it.
- One unreadable value in corvid.json no longer resets every module after it (and the next save no longer writes those defaults over your settings).

### Launcher
- With your own -Xmx in the extra JVM arguments, the launcher no longer adds an -Xms above it (Java refused to start).

## 0.11.53

### Launcher
- **Theme colour in game**: picking a launcher theme also sets Corvid's accent colour in game (within two seconds, even while playing), so your Corvid badge in the tab list and on name tags takes that colour.

### Corvid Users
- Badge colours update for everyone within about ten seconds of a change: between the full reads every five minutes the client now fetches only the new announcements every ten seconds.

## 0.11.52

### Launcher
- **Themes**: Settings → General has seven colours (red, blue, green, purple, orange, pink, cyan). The launcher's accent, the Corvid logo, the sidebar icon and the window icon take the chosen colour; it is kept between starts.

## 0.11.51

### Performance
- **Tile entities ask Forge directly whether they have a fast renderer**: with OptiFine, every sign, skull, chest and banner drawn asked TileEntity.hasFastRenderer through Java reflection, twice a frame each (about 1.5% of the client thread in a profile). OptiFine's call there is now a direct one, like its other Forge calls Corvid already replaced.

## 0.11.50

### Performance
- **View tests worked out once per column**: each section in a column partly in view was tested against the view's planes with its x and z worked out again, though every section of a column shares them (the plane tests were about 10% of the client thread in a profile). The x and z part is now worked out once per column, and each section adds only its height. The plane tests alone: 120 us before, 90 us after for 17,000 sections; the same answers in 1,000,000 random cases.

## 0.11.49

### Performance
- **Sections in view no longer marked with the frame**: the section search wrote the frame number into every section in view each frame, as OptiFine's own walk does to remember where it has been. Only that walk reads the mark, and Corvid's search runs in its place, so the write only cost a trip to memory for each section (4% of the client thread in a profile). Render distance 32, camera turning, ticks taking turns: 177 us a frame marked, 171 us not.

### Launcher
- The ggmen neo pack is saved under its own name, `§5!     §b§lggmen neo §7§l[§8§l16x§7§l]§0.zip`.

## 0.11.48

### Launcher
- **Get ggmen neo**: a button on Home downloads seby's 16x PvP resource pack (credits in its list.txt) into Resource Packs, checked against its SHA-1. It is not switched on: pick it in Options → Resource Packs.

## 0.11.47

### Performance
- **Animated textures gathered once per section**: with OptiFine's Smart Animations, every frame read the animated sprite set of every section in view (water, lava, fire, portal) and merged them, about 3% of the client thread in a profile. The sets are now merged only when a section shows new blocks, and the merged set is started over every second, so a texture that left the view stops animating within a second.

### Self-test
- `region-groups` checks that the kept sets hold every animated sprite of the frame's sections; fewer screenshots.

## 0.11.46

### Performance
- **Translucent sections handed over at once**: water, glass and ice sections were still added to the renderer one by one every frame, each merging its animated textures into OptiFine's Smart Animations set (about 4% of the client thread in a profile). They now go in with one copy, in the same far-to-near order, like the solid and cutout layers already did.
- **Map squares in item frames not rebuilt**: once a map's square is in its display list, its four vertices are no longer built and thrown away for every map on every frame. 100 maps in frames: 716 fps (970 us CPU a frame) before, 806 fps (746 us) after; the frames look the same.

### Build
- javac reads the source list from a file, so the build works in folders with long paths.

## 0.11.45

### Performance
- **Section search reads each compiled chunk once**: for every section in view, the search asked the section's compiled chunk every frame whether it is empty, has tile entities and which layers it holds. Each compiled chunk is a separate object in memory, and waiting for those reads was most of the search (a profile with exact lines put 16% of the client thread on the first reads of each section). A compiled chunk does not change once set, so the answers are kept per section with the compiled chunk they came from, and read again only when the section gets a new one. Render distance 32, camera turning, ticks taking turns in the same run: 191 us a frame before, 118 us after.

### Self-test
- `compiled-bits` measures both ways; `-Dcorvid.selftest.distance=N` sets the render distance of the turning-camera scene.

## 0.11.44

### Performance
- **Tile entity render boxes kept**: with OptiFine, Forge's TileEntity.getRenderBoundingBox read the block twice from the world for every sign, skull and other tile entity on every frame (3.4% of the client thread in a profile with exact lines). The box only changes with the block, so it is kept, and all kept boxes are dropped every second so a changed block is boxed again within a second. A skull's box 500,000 times each way: 89 ns worked out, 25 ns kept, the same box.

### Self-test
- `tile-boxes` times both ways and checks the box.

## 0.11.43

### Performance
- **Framed maps keep their drawer and bind their texture by id** (part of Cached Item Models). In the first FPS profiles with exact lines, a map wall spent 24% of the client thread in item frames. Two hash map lookups per map per frame stood out: finding the map's drawer by the map's name (2.6%) and finding its texture by name among all the game's textures (about 2%). Now:
  - a framed map's drawer is kept by map number until the maps are cleared;
  - its texture is bound by its OpenGL id; with OptiFine shaders, by name as before.

  Measured with 200 item frames, 100 of them with drawn maps, same run, uncapped: 169 fps (5866 us CPU a frame) without Cached Item Models, 833 fps (854 us) with it. Screenshots are identical, the maps' pixels included.

### Self-test
- `frame-cache`: its maps now have pixels, and it checks that the drawers are kept.

## 0.11.42

### Performance
- **Entity data read by id**: every read of an entity's data (sneaking, burning, a framed item...) boxed the id and looked it up in a hash map, 2.6% of the client thread in a profile of a map wall. Entries are never replaced, only their values, so each one is kept in an array by id the first time it is read. A sneak flag and a framed item read 1,000,000 times each way: 52.8 ns before, 44.1 ns after; a changed item reads back right. Client thread only, as the lock-free reads since 0.10.25.

### Self-test
- `entity-data` times both ways and checks a changed framed item.

## 0.11.41

### Performance
- **Maps in item frames are found by number** (part of Cached Item Models): each framed map built the text "map_" + its number and looked it up by that new string, every frame (1.4% of the client thread in a profile of a map wall). A loaded map stays the same object for the world, so it is kept by number: 80 ns down to 26 ns a lookup, the same map returned.

### Self-test
- `map-lookup` times both lookups and checks the map is the same.

## 0.11.40

### Performance
- **Map squares from a display list** (part of Cached Item Models): every map in an item frame built its 128x128 square vertex by vertex and drew it on its own, every frame (2.6% of the client thread in a profile of a map wall). The square is the same for every map, so it is built once and replayed; only the map's texture changes. 200 item frames, 100 of them with maps, same run, uncapped: 179 fps (5599 us CPU a frame) without the cache, 764 fps (723 us) with it; screenshots identical. Off with OptiFine shaders.

## 0.11.39

### Performance
- **Maps that did not change are not redrawn**: servers send marker-only map packets every few ticks, and each one recoloured all 16384 pixels and uploaded the texture again (2.4% of the client thread in a profile of a map wall, upload alone). A map whose pixels are those already in its texture is now skipped: 0.4 us instead of 53 us per update; a changed pixel is still redrawn.

## 0.11.38

### Launcher
- **Precise FPS profiles**: the game starts with `-XX:+DebugNonSafepoints`, so the in-game FPS Profile names the line that costs time instead of the nearest call. Three profiles put 15-18% of the client thread on `ArrayList.grow` in the chunk search; the lists keep their size from frame to frame (checked with a log), so that time belongs to the search loop around it and could not be pinned down. The flag adds debug information only; compiled code is unchanged.

## 0.11.37

### Performance
- **Map updates ten times cheaper**: each map packet recoloured all 16384 pixels with three divisions each. Every map colour and shade is now worked out once. 400 updates: the vanilla colour loop took 477 us each, the whole update with the table 49 us (texture upload included). Colours checked identical for every pixel.
- **Item frames with items**: a new item entity was created for every framed item, every frame. With Cached Item Models one is kept and given the stack. 200 frames with items, same run, uncapped: 164 fps (5925 us CPU a frame) before, 757 fps (834 us) after, together with the frame model cache; screenshots identical.

### Self-test
- `map-colours` times map texture updates and checks every pixel's colour; `frame-cache` now puts items in its frames.

## 0.11.36

### Performance
- **Cached item frames** (part of Cached Item Models): an item frame's wooden frame was built vertex by vertex and drawn on its own every frame, half of the client thread in a profile of a lobby with map walls. Each block model drawn this way (BlockModelRenderer.renderModelBrightnessColor) is now built once into a display list and replayed. 200 item frames, same run, uncapped: 208 fps (4720 us CPU a frame) before, 1748 fps (474 us) after; screenshots identical. Off with OptiFine shaders.

### Self-test
- `frame-cache` measures 200 item frames with the cache off and on.

## 0.11.35

### Fixes
- **See-through scoreboard text:** Minecraft draws the sidebar's lines in 0x20FFFFFF, white only while blending is off; with Liquid Glass or GUI Pre Render they came out nearly transparent. They are drawn solid now.

### Scoreboard
- New options: *Text colour*, *Title colour*, *Number colour* and *Background colour* (the background's opacity stays a separate slider).

### Performance (from a profile with OptiFine)
- **Section search:** a column's chunk is kept from frame to frame while it stays loaded, instead of being looked up in the world every frame (about a twelfth of the client thread in the profile).
- **Sections added one by one** (OptiFine's renderBlockLayer): the container's list gets its size at once instead of growing step by step each frame (about a thirtieth).

### Self-test
- `scoreboard-colours` (solid, chosen colours with Liquid Glass on) and `chunk-reuse`.

## 0.11.34

### New mod
- **Nametags:** the names above players and holograms your way: *Size* (50–200%), *Height*, *Background* colour and opacity (fully clear hides it), *Text shadow*, *Seen through walls*, and *Players' health* after the name (green, yellow, red). While on it draws the tags itself in place of Batched Name Tags.

### Self-test
- `nametags` draws a player's tag at 150% with shadow and health.

## 0.11.33

### Capes
- **Cape** mod: four sources now: *Corvid*, *Yours (from the launcher)*, *OptiFine* (your OptiFine cape, downloaded from OptiFine's server and laid out as OptiFine does) and *Minecraft* (Corvid leaves your Minecraft cape as it is).
- **Launcher, Accounts → Skin and cape → Cape in game:** pick Corvid, yours or OptiFine; the game switches to it (and turns the Cape mod on). *Minecraft capes...* lists the capes your account owns (Migrator, Pan...): click one to wear it at Mojang, or *None*.

### Liquid Glass
- **Frosted** glass style (Theme → Glass style): HUD glass blurs the game behind it, like visionOS panels. The game is copied once a frame into a mipmapped texture and each pane draws a small level of it.

### Self-test
- `cape-choice` (a choice left by the launcher is applied, OptiFine's layout) and `frosted-glass`.

## 0.11.32

### Performance (works with OptiFine)
- **Name Tag Distance** (Settings, Graphics): name tags and holograms farther than the chosen distance are not drawn. 150 players 20–38 blocks away: 355 fps with every tag, 985 fps with tags only within 16 blocks (same run, uncapped). Off by default (64).
- **Particle Distance:** particles spawned farther than the chosen distance are dropped before they are updated or drawn. Off by default (16, Minecraft's own range).

### Self-test
- `name-distance` measures FPS and CPU per frame with every tag and with near tags only; `particle-distance` checks a far particle is dropped and a near one kept.

## 0.11.31

### More options in existing mods
- **Stopwatch:** *Hundredths of a second* and *Hide when reset*.
- **Player Count:** *Count* the player list, players near you, or both.
- **Block Info:** *Block coordinates* after the block's name.

## 0.11.30

### Menu
- **Mods, Settings and Profiles switch in place:** clicking a header tab no longer closes and reopens the window (fade, zoom, dimming); it stays open and the highlight slides to the tab, as between Settings and Profiles.

### More options in existing mods
- **Session Time:** *Seconds*.
- **Light Level:** *Sky light* and *Red where mobs can spawn* (block light 7 and below).
- **Hunger:** *Show* food and saturation, saturation only, or food only.

### Self-test
- `tab-switch` / `tab-back` click the header tabs; `hud-options` covers the new options.

## 0.11.29

### More options in existing mods
- **Combo Counter:** *Shown from (hits)* and *Best combo this session*.
- **Reach Display:** *Decimals* (1–3) and *Shown for (seconds)*.
- **Speed:** *Unit* (m/s, km/h, blocks/tick) and *Count falling and jumping*.
- **Health:** *In hearts* and *Show the maximum*.
- **Day Counter:** *Time of day* (Minecraft time as a clock).
- **Memory:** *Show* percent and MB, percent only, or MB only.

### Self-test
- `hud-options` switches the new options and checks each HUD's text.

## 0.11.28

### Launcher
- **Ping colours:** a server's line is green under 120 ms, yellow under 250 ms and red above.
- **Copy address:** each server has a button that copies its address.
- **Live server list:** player counts and pings refresh every minute on their own.

## 0.11.27

### Launcher
- **Rejoin:** the home page has a button to join the server you last joined from the launcher.
- **Folder shortcuts:** Screenshots, Mods and Resource packs open from the home page.
- **Page hotkeys:** Ctrl+1 to Ctrl+5 switch between Home, Servers, Mods, Accounts and Settings.

## 0.11.26

### Launcher
- **Crash reason:** when the game crashes, the launcher says why (the crash report's description and cause, or the last exception in the log) instead of only an exit code.
- **Play time:** the home page shows how long you have played in all.
- **Enter to play:** pressing Enter on the home page launches the game.

## 0.11.25

### Fixes
- **Purple hearts, hunger and hotbar (NVIDIA):** every HUD element now starts from real white. Minecraft sets white before each one but skips it when it believes the colour is white already, while on some drivers OpenGL is still on a text or glint colour.

### New mods
- **Item Pickups:** "+3 Iron Ingot" with the item's icon for a few seconds when items come into your inventory; the same item adds up on one line.
- **Kill Effects:** a sound (level up, orb, anvil, wither, thunder) and lightning when a player you hit in the last 4 seconds dies; *Mobs too* optional. Only you see and hear it.

## 0.11.24

### Fixes
- **The whole hotbar purple (NVIDIA):** text and vertex-coloured drawing can leave OpenGL on its last colour (the slot numbers' accent, a glint's purple) while Minecraft still believes it set white, so its "white" before the hotbar picture was skipped and the bar came out tinted. The hotbar now makes Minecraft forget the colour and sets white for real, before it draws and after its numbers.

### Self-test
- `hotbar-white` sets a purple colour behind Minecraft's back, draws the plain hotbar and checks OpenGL is white again.

## 0.11.23

### Fixes
- **Purple items in the hotbar (NVIDIA):** Cached Item Models replays each item from an OpenGL display list, which ended on its last vertex's colour (an enchantment glint's purple) without Minecraft knowing, so the next items were tinted. OpenGL now gets back the colour Minecraft remembers after each cached item, and no colour is compiled into the lists any more (one taken while compiling was replayed every time).

### Self-test
- `glint-colour-leak` draws enchanted items and checks OpenGL's colour against Minecraft's.

## 0.11.22

### Skins and capes in the launcher
- **Accounts → Skin and cape** (Microsoft accounts): *Upload skin...* sets your skin at Mojang (classic or slim arms), so everyone on every server sees it. *Upload cape...* shares any PNG as your cape with Corvid players: a cape texture as it is, any other picture on both sides of a dark cape. *Remove cape* takes it away.
- A shared cape shows for Corvid players within about half an hour. It is signed with the key pair Mojang gives your account, and the market workflow keeps it only if both Mojang's and your signature hold, so nobody can put a cape on someone else.
- In game, **Corvid Users → Capes Corvid players shared** (on by default) puts those capes on players; each file is checked against its SHA-256 first.
- The Cape module no longer has the file picker: its choice is Corvid's cape or yours from the launcher.

### Fixes
- **Hotbar slot numbers** left their text colour set, which tinted the hotbar's items and enchantment glint purple on some graphics cards (NVIDIA). The colour is reset after them.

## 0.11.21

### Self-test
- `glint-size` waits a second before its screenshot, so the held sword (150%, coloured glint) is in it; the frame counter it used is gone.

## 0.11.20

### New mods
- **Glint Colour:** the enchantment glint on items and armour in a colour of your own, also breathing, rainbow or chroma.
- **Item Size:** the item in your hand (and the empty hand) from 40 to 160%, and moved left or right, up or down, nearer or farther.

## 0.11.19

### Liquid Glass
- **Glass shine (%)**: 0 to 200, how bright the highlight, rims and lit sides are.
- **Shadow under glass**: the soft shadow under panes can be switched off.
- **Light follows the mouse**: the glow under the pointer and the click ripple can be switched off.

## 0.11.18

### Liquid Glass by part
- Theme settings, under Liquid Glass: **Glass on menus and buttons**, **Glass on inventories and lists** and **Glass on the hotbar**, each on by default. Keep glass inventories with plain menus, or a glass hotbar only.
- Mods set to *As the theme* follow Liquid Glass itself, whatever these three say.

## 0.11.17

### Liquid Glass per mod
- Every HUD mod, plus Scoreboard, Tab List, Boss Bar, Rounded Chat and Chat Animations, has its own **Liquid Glass** choice: *As the theme* (as before), *On* or *Off*. Glass on just your FPS counter, or everywhere but the chat.

## 0.11.16

### Launcher
- **Microsoft sign-in is approved by Mojang**, so offline names now play only when a Microsoft account that owns Minecraft is added in Accounts (Mojang's rule for approved launchers).

### Mods
- **Pack Display** shows the pack's icon and its name.
- **Memory** shows what stays in use after the last collection (plus code and classes), so it holds steady like Task Manager instead of climbing and dropping like F3.
- **Cape:** *Choose an image...* opens a file picker; any picture works. A 2:1 cape texture is used as it is, anything else (a logo, a photo) is put on both sides of a dark cape.

## 0.11.15

### Fewer, tidier mods
- **Removed:** Inventory Search, Weather Changer, and Background FPS (already in Settings).
- **Discord presence is launcher-only now:** the in-game module is gone; the launcher's Discord switch and text stay as they were.
- **Clean Screen** takes in two former mods: *Lower fire by (%)* (was Low Fire) and *Achievement pop-ups* (was Hide Achievements). Its boss health bar option is gone; the Boss Bar mod covers it.
- Server Address has a new icon (a Nether star instead of a command block).

## 0.11.14

### Fixes
- **No crosshair behind menus:** with the inventory, a chest, the pause menu or any other screen open, the crosshair is no longer drawn behind it (chat keeps it).
- **The Difficulty lock** (Options, in a world) is drawn as the theme's button with a drawn padlock, open or closed, instead of Minecraft's grey picture next to a themed button.
- **Dark text on Liquid Glass:** grey labels and hints (Filter, Search 83 mods..., and the like) are lifted halfway to white on glass, so they no longer look like black text on black.

### Hotbar
- **Hotbar slot numbers** (Theme settings, off by default): 1 to 9 small in each slot's corner, the selected one in your accent colour.

## 0.11.13

### Performance
- **No freeze on server switches:** Minecraft forced a full garbage collection (`System.gc()`) on every world change, from a lobby to a game and back, stopping the game for hundreds of milliseconds each time (the "lag between lobbies" long reported with OptiFine on 1.8.9). It is skipped; the collector frees the old world by itself, without the pause. `-XX:+DisableExplicitGC` is still not used, since Minecraft's out-of-memory recovery needs its own collection.

### Fixes
- Long labels in the options sidebar (Profile Settings) are drawn smaller instead of running out of their highlight.
- Friends: a friend's name and status stop short of the row's buttons instead of running under Message.

### Animations
- The mods menu and Corvid Options open more gently: the window over 420 ms, the content over 340 ms, and the mod cards one after another a little slower.

### Self-test
- `world-gc` counts the collections skipped on world changes.

## 0.11.12

### Liquid Glass
- **Chests and the inventory** are glass panes in Liquid Glass: a dark frame under each slot, light labels instead of Minecraft's grey, and in the inventory a dark well behind your player and a drawn arrow for crafting. Other containers (furnace, brewing stand, anvil...) keep Minecraft's look, since their progress bars are part of its picture.

### Self-test
- `container-glass` opens a chest and the survival inventory in Liquid Glass (`corvid-glass-chest.png`, `corvid-glass-inventory.png`).

## 0.11.11

### Liquid Glass
- **Lists** (multiplayer servers, resource packs, worlds, languages and the like): the dirt bands above and below are dark glass bars with a lit rim, and the dirt behind the list is a dimming, so the menu or the game shows through.

## 0.11.10

### Liquid Glass
- **Server screens** (Add Server, Edit Server, Direct Connect): text boxes, the preview and the close button are glass; the main action is tinted glass in your accent, the others clear glass.
- **Title screen:** the account card (your head and name, top right) is glass.
- **Server search** box in the multiplayer list is glass.

### Self-test
- In a run with `-Dcorvid.selftest.only`, the game is unpaused before Save and Quit's check (a chosen step could leave a menu open, and the race it checks needs the server running).

## 0.11.9

### Friends
- Opens and closes as an iOS sheet: from 96% as its glass rims grow in; Escape or Done lets it shrink back and fade before it goes.
- In Liquid Glass its text fields are glass panes instead of Minecraft's black boxes (darker while you type).

### HUD editor
- In Liquid Glass its small buttons are glass, and the help line at the bottom is a glass capsule that glides wider or narrower as its text changes.

### Self-test
- `sheet-close` opens Friends in Liquid Glass (screenshot `corvid-glass-friends.png`), closes it and checks it went on after its closing.

## 0.11.8

### A module's settings
- The panel opens and closes as an iOS sheet: from 96% about its middle, its glass rims growing in; Escape or Done lets it shrink back and fade before it goes (input is ignored meanwhile).
- In Liquid Glass, the row under the mouse is a glass pane, and slider knobs swell into clear lenses while held or under the mouse.

## 0.11.7

### Liquid Glass
- **Pointer pull**, as iPadOS's pointer effect: glass buttons and mod cards under the mouse lean a couple of pixels towards it and glide back when it leaves.

## 0.11.6

### Animations
- **Windows close the Apple way:** Escape or × no longer makes the mods menu or Corvid Options vanish: the window shrinks back into the button it came from (or its middle), its glass and the dimming fade, then it goes, in about 170 ms. Clicks and keys during that are ignored.

### Self-test
- `window-close` closes the mods menu and checks it went back after its closing.

## 0.11.5

### Liquid Glass
- **Glass style** (Theme settings), Apple's variants: **Regular** (a little frosted, as before), **Clear** (lets nearly everything through) and **Tinted** (coloured glass in your accent).
- **Boss bar:** a glass capsule around it.

## 0.11.4

### Liquid Glass
- **Scoreboard:** the sidebar is one glass pane: its lines keep their backgrounds (so text stays readable), with Liquid Glass's light and rims over the whole of it.
- **Windows materialize:** as a Corvid window opens, its glass rims grow out from the middle, like the buttons'.
- **Tooltip morph:** moving between mod cards, the description bubble glides to the new card instead of jumping.

## 0.11.3

### Liquid Glass
- The search box is a glass field that darkens a little while you type in it.
- Scrollbars are white glass capsules.
- The chat's input bar gets the glass light and rims.

### Self-test
- `glass-cost` draws the mods menu 40 times with and without Liquid Glass: 0.80 ms against 0.60 ms a draw.

## 0.11.2

### Liquid Glass everywhere in Corvid's windows
- The header's tabs, the close button and the side buttons (Theme, Edit HUD) are glass panes, lit under the pointer.
- Profile cards and marketplace rows are glass.
- **Hotbar:** the selected slot is a drop of tinted glass that stretches as it moves between slots.

## 0.11.1

### Liquid Glass
- **Click ripple:** clicking glass energizes it: a light spreads from under the pointer across the pane and fades.
- **Hover lift:** glass buttons lift a touch under the mouse, then swell when pressed.
- **Glass mod cards** in the mods menu, lit under the pointer.
- **Tooltip bubble:** the mods menu's description pops out of the pointer as a dark glass bubble.
- The pointer's light now lands under the mouse inside Corvid's windows too (it was off by the window's corner).

## 0.11.0

### Liquid Glass motion
- **Windows pop out of the button that opened them:** the mods menu and Corvid Options grow from the pressed button (from 82%), as Liquid Glass menus open from their button; opened by a key, they still open as a sheet from the middle.
- **Switches:** on the way across, the knob lifts into a clear glass lens bigger than the track and lands solid again.
- **Sliders:** under the mouse, the knob swells into a clear lens.
- **Scroll edge:** mod cards passing under the window's top and bottom edges shrink and dissolve into them.

## 0.10.99

### Liquid Glass, closer to Apple's
- **Light from the pointer:** glass under the mouse lights up from within where the pointer is, and the top rim's highlight gathers above it.
- **Lensing and shadow:** the sides of each pane catch light like thick glass, and a soft shadow sits under it, deeper when it is lifted.
- **Materializing:** as buttons appear, their rims grow out from the middle instead of only fading in.
- **Gel press:** pressed, a glass button swells and wobbles back on a spring when let go (a plain theme still sinks a little).
- **Liquid highlight:** the selected tab in the header and in the sidebars moves like a drop: its front runs ahead, its back follows, it stretches and thins on the way and draws together when it lands. In Liquid Glass it is a tinted drop of glass.

### Self-test
- `-Dcorvid.selftest.only` now runs only the world's setup, the chosen steps and Save and Quit (about 20 seconds for one feature).
- `glass-motion` checks the press spring and the stretching highlight frame by frame.

## 0.10.98

### Loading screen
- **Corvid's own loading screen** replaces the still, off-centre picture shown while the game starts: the crow and the wordmark in the middle with a soft red light behind, a thin bar with how far loading is (a light runs along it), and what is loading now. Each of Forge's loading steps draws a new frame on the game's own thread (no second thread, so none of the crashes Forge's own screen can have on some drivers), and the window keeps answering.

### Liquid Glass
- Also on the HUD's backgrounds, the tab list and the chat (with your background colour as the glass's tint, so text stays readable), and on the switches: a clear track filling with the accent and a white pill lit from above.

### Animations
- Corvid's windows open like an iOS sheet: from 96% to full size as they fade in.
- The mods menu's descriptions fade in after the mouse rests a moment.

### Profiles
- Delete moved to an × in the card's corner, away from Share; Load, Copy and Share have more room.

### Self-test
- The run puts back the setup it started with when it ends (it switches every module off along the way).
- `loading-screen` counts its frames and keeps one as `corvid-loading.png`.

## 0.10.97

### Profiles
- **Default profile:** Corvid comes with a "Default" profile (how it starts), so you can always go back.
- **Profile Marketplace** (Profiles → Marketplace): share your profiles and get other players'. Share on a profile's card posts it; Get saves one to your profiles and loads it. Newest first, with who shared it and when.
- A shared profile carries only the look: modules on or off, HUD places and sizes, and number settings, and only what differs from the defaults. It never carries text (auto messages, chat filters, custom text) or private modules (friends, invites, waypoints, Nick Hider, Discord, Auto GG, reconnect), and getting one never changes yours. Everything is checked again when it arrives.
- Shared profiles show at once (from ntfy) and are kept for good on the repository's `market` branch by a workflow that runs every 30 minutes (`tools/market.py`).
- The profile in use is marked "In use".

### Theme
- **Liquid Glass** (Theme → Liquid Glass): buttons, sliders, panels, the hotbar and Corvid's windows become clear glass lit from above (a soft highlight, a bright top rim), over the world blurred behind menus.

### Animations
- Every eased animation follows Apple's curve, cubic-bezier(0.32, 0.72, 0, 1): quick to start, long soft landing.
- Buttons fade in from 35% instead of from nothing, and sink a little while pressed.

### Self-test
- `marketplace`: a profile shared and got back offline (no private module or text in it, yours kept); `marketplace-online`: the market read; `liquid-glass` with screenshots.

## 0.10.96

### Animations
- **Buttons appear the Apple way:** when a screen opens, its buttons fade in while rising only 4 pixels (was 12, without a fade), over 320 ms, top ones a little first. The whole button fades: box, frame, glow and text.

### Self-test
- `corvid-buttons-appearing.png`: the pause menu one tick after it opens.

## 0.10.95

### Animations
- **Menu background fades in:** the dimming over the game fades in over 160 ms when you open a menu (pause, inventory, chat-less screens), not when you go from one menu to another (Animations → Menu background fades in).
- **Crosshair spread on hit:** the gap opens by 3 when your hit lands and closes over 250 ms (Crosshair → Spread on hit).
- **Combo counter pop:** each new hit makes the counter grow to 125% and settle back.

### Self-test
- `background-fade` checks the pause menu's dimming faded in.

## 0.10.94

### Animations
- **Scoreboard** slides in from the right when it appears; the **boss bar** drops in from the top. Neither replays when a server rebuilds them for a moment (only after half a second unseen).
- **Title screen:** the crow and the wordmark rise and fade in, then the crow floats gently.
- **Friends:** the rows slide in one after another when you change tab.
- Animations → "Scoreboard, boss bar and title screen slide in" turns these off (on by default).

## 0.10.93

### Animations
- **Smooth scrolling** in the mods menu, Corvid Options and each mod's settings: the list glides to where the wheel sends it; clicks follow what you see.
- **Header:** the Mods / Settings / Profiles highlight slides from the page you left to the one you open; the tabs, the close button and the search box's frame fade on hover and focus.
- **Tab list drop-down:** the list unfolds from the top when you press Tab (Animations → Tab list drop-down, on by default).

## 0.10.92

### Animations
- **Minecraft's buttons** (title screen, pause menu, options, every themed button) rise into place when a screen opens, top ones first, and their hover fades in and out instead of switching.
- **Corvid Options and the mods menu:** the selected page or tab's highlight glides to it, hovered entries fade and nudge, and a page's rows slide in when you switch to it. Cards in the mods menu pop in one after another when you change tab.
- **Sliders** glide to their new value; the marker under a choice glides to the chosen one.
- **Toasts:** when one leaves, the ones below glide up to their new place instead of jumping.
- All follow Menu Animations and Menu Animation Speed in the theme settings.

## 0.10.91

### Performance
- **Batched Name Tags now work with Minecraft's own font**, not only with the HD font. Each tag is laid out once by the font as vanilla would, its letter quads kept (refreshed every 5 s), and all tags of the frame drawn in three draws. Tags whose letters span more than one font picture (unicode), use §k, or need anything the batch cannot do are left to vanilla. In a lobby with 80 holograms in view, drawing the entities went from 0.82 to 0.58 ms a frame.

### Self-test
- `lobby` runs with Minecraft's font, turns Batched Name Tags and Entity Culling on itself, and waits until the stands are drawn before measuring.

## 0.10.90

### Fixes
- **Fixed: Save and Quit could freeze the game for good.** Leaving tells the integrated server the player left, then asks it to log the players out and waits for that. When the request was queued just after the server had run its queued tasks for that tick, the leaving stopped the server in the same tick and nothing ever ran the request: the game waited forever (Windows then closed it as not responding). The freeze watchdog from 0.10.86 caught it. The wait now ends once the server thread is gone; stopping, the server saved and removed the players itself.

### Performance
- **Entity pass:** only sections that hold entities are handed to it. A chunk is marked as having entities once any entity was ever in it, and every section of it went to the entity pass, which walked each one. With tall builds beside 40 mobs: 30 sections down to 14, the same entities drawn.

### Self-test
- `save-quit` makes the race certain (the server's queued tasks held 300 ms while the player leaves) and passes only when the wait was given up and the game left.
- `entity-sections`: entities drawn compared both ways, and the sections handed to the entity pass counted.

## 0.10.89

### Performance
- **Model batch 1.37x faster** (a player's model and an armour model: 8.6 to 6.3 us). Its meshes were kept in a WeakHashMap, which swept its dead keys on every lookup (about 1.5% of a lobby frame); they are now looked up by identity and dropped on a resource reload. A quad's normal is turned once instead of once per corner (the four corners share it). The vertices made are the same, number for number.

### Self-test
- `model-batch-speed`: the player's model and an armour model 5000 times both ways, timed with drawing, and every vertex compared.

## 0.10.88

### Item Physics
- **Fixed: flat items flickering into the ground (z-fighting).** A stack is drawn as copies 3/64 of a block apart going down, so from two items up the lower copies sat at or under the block's top and fought it for the same depth. The stack now starts higher so its lowest copy rests clear of the ground; a single item sits a little higher too.

### Performance
- **Section search:** a column whose sections are all in view is taken whole, without testing its sections one by one (12% less time for that part of the frame at render distance 12: 29.9 to 26.2 us).

### Self-test
- `-Dcorvid.selftest.only=a-b,c-d` runs only those steps after the world is made, plus the closing ones: a test of about a minute instead of most of an hour.
- A screenshot of item stacks lying on the ground with Item Physics on (`corvid-item-physics.png`), taken once frames with them have been drawn.

## 0.10.87

### Performance
- **Text is laid out once.** Name tags and HUD lines are the same text in the same place every frame, but Minecraft's font worked each one out letter by letter every time (a seventh of a lobby frame in a player's profile). A string drawn before is now drawn from its kept letters in one go: 1.3x faster per string (5.5 to 4.1 us), pixel for pixel the same. Strings with random letters (§k), underline or strikethrough, and Corvid's HD font, are drawn as before; the kept strings are dropped when resources reload.

### Self-test
- `text-kept`: 16,200 strings like a lobby's name tags timed both ways (GPU included), and two names drawn both ways compared pixel by pixel.

## 0.10.86

### Theme
- **The window icon follows the accent as the menus draw it**, animation included (rainbow, breathing, hue shifts), not only the colour picked. The icon pictures are read once instead of on every change.

### Stability
- **Freeze watchdog:** if the game stops answering for 15 s, every thread's stack is written to the log once, so a freeze (which leaves no crash report) can be traced. A freeze after Save and Quit was reported; it did not happen again in the test below.

### Self-test
- `save-quit`: Save and Quit with the world open to LAN and a P2P join that finds no path, timed, with the watchdog watching.

## 0.10.85

### Friend Invites
- **Fixed: P2P joins failed between two homes** with "no direct path". The game hosting the world started reading its UDP socket before asking the STUN server for its public address, so the reading thread swallowed the answer and the host sent only its home network addresses. The friend outside could never reach it. Both sides now ask STUN first.

## 0.10.84

### Friend Invites
- **Fixed: Join over P2P never answered.** The host expected the join request to have one word more than it has, so it threw every request away and the guest got "did not answer".
- **Fixed: a friend whose code changed** (a new install, or the per-account file from 0.10.83) was cut off: everything they sent was dropped as a wrong code, and what you sent went to an inbox nobody reads. Their new code is now taken from their next post in your inbox (only someone who knows your inbox can post there). Adding a friend again by name also refreshes them instead of saying they are already your friend.

### Self-test
- `mob-models`: 26 mobs, among them wolves tame, sitting, angry, young, dying, hurt, begging and shaking, drawn with the model batch off and on, and compared pixel by pixel.
- Waits for the inbox and the group no longer share one counter.

## 0.10.83

### Friend Invites
- **P2P instead of UPnP**: friends join your singleplayer world straight from your PC to theirs, with no port forwarding and no server. Both games learn their public address from a STUN server, swap addresses through the friends inboxes, and punch through the routers. The game connection then runs over that path with its own ordering and resending, and holds up with 10% of packets lost in the test. It fails with a clear message only when both routers are strict (symmetric NAT). UPnP is gone.
- **Cracked friends** can join your world: when a friend without a Microsoft account joins, the world stops asking Mojang to check names. Only friends get a path in.
- **Fixed**: two accounts playing from one game folder (a cracked alt and a Microsoft account) shared one friend code and key pair, so each overwrote the other's requests and answers. Each account now has its own friends and chats file; the old shared one goes to the first account that is not on its own lists.
- **Nothing in chat anymore**: friends, invites, messages and groups show only in the Friends menu and as notices. The `/cfriend`, `/cinvite`, `/corvidjoin`, `/cmsg`, `/cgroup` and `/cg` commands are gone, and so are the host's messages to guests.

## 0.10.82

### Friend Invites
- **No more friend codes**: friends are added by their Minecraft name only. The code, its Copy button and the Code box are gone from the Friends menu, and `/cfriend code` is gone. The code still works in the background as each player's private inbox, so nothing changes for friends you already have.
- "Requests by name" is now called **Friend requests**.

## 0.10.81

### Friend Invites
- **Fixed**: after a few minutes ntfy.sh refused Friends with "too many requests" (HTTP 429), and messages, requests and statuses stopped arriving. Friends made a separate request for the inbox, your name, your friends' status and each round of groups, about 25 a minute when ntfy.sh allows about 12. Now it makes one request a round for all of them.
- **Mute** a group: its messages stay in Messages, with no notice and nothing in chat.
- **Last seen**: offline friends show when they were last online ("last seen 3 h ago"), kept across restarts.
- **Clear** a conversation in Messages (asks once more before it forgets it).

### Self-test
- `corvid-users` no longer fails every run: its ntfy check started in a step that is skipped outside performance runs, so the result was always empty.

## 0.10.80

### Friend Invites
- **Ask to join**: when a friend plays in singleplayer, **Ask** sends them a request to invite you. They get a notice, an [Invite] in chat and a row in Requests with **Invite** and **Ignore**.
- **Add to a group**: **Add** on a group (with friends typed in the Friends box) or `/cgroup add <group> <friends...>`. The new members get the room, and everyone's member list updates.
- Friends who are online show first.
- The saved chat file is compacted when it grows, so it keeps only what is shown (the last 200 messages of each conversation).

## 0.10.79

### Friend Invites
- **Messages tab**: your friends and groups on the left (with how many messages you have not read), the conversation on the right and a box to type in; Enter sends. It works from the title screen too, not only in a world.
- **Saved conversations**: messages with friends and groups are kept in `config/corvid-chats.txt` (the last 200 of each).
- **Join**: when a friend plays on a server, a **Join** button takes you there.
- **Message** on a friend and **Chat** on a group now open their conversation in the Messages tab.
- The Friends button counts unread messages too, and the Messages and Requests tabs show their own counts.
- **Notification sound** can be turned off in the settings, and the notices stay.

## 0.10.78

### Friend Invites
- **New Friends menu with tabs**: Friends, Requests, Groups and World, with **DND** beside them. The Friends button shows how many requests and invites are waiting.
  - **Friends**: your code, add by name or code, each friend with where they play, **Message**, **Invite** and **Remove**.
  - **Requests**: invites (**Join**, **Ignore**), requests (**Accept** or **Add back**, **Block**), blocked players (**Unblock**) and the "Requests by name" switch.
  - **Groups**: make a group from your friends, then **Chat** and **Leave**; the last message shows under each group.
  - **World**: everyone in your opened world, with their game mode (click to change: survival, creative, adventure, spectator), **Give op / Take op** (commands) and **Kick**.
- **Group chats**: `/cgroup create <name> <friends...>`, `/cg <group> <text>`, `/cgroup leave`, `/cgroup list`. Each group is a secret room that only its members know; messages show in chat as [Group] with **[Reply]** and as notices.
- **Only friends can join your world** (on by default): anyone else who joins your opened world is turned away, since UPnP opens it to the whole internet. You get a notice when someone joins or is turned away.
- **Cracked accounts**: friend requests by name work with offline accounts too. Mojang cannot vouch for them, so the request is let through and the friend shows as "not verified" in the list.

## 0.10.77

### Friend Invites
- **Friend requests by name**, no code needed (the code still works too): type a name in Friends and press Add, or `/cfriend add <name>`. They get a request with **Accept** and **Block**; when they accept, you are friends both ways.
  - Your code never travels in the open: the answer carries it encrypted for the asker's key (EC P-256, AES-GCM).
  - Who sent a request is checked with Mojang's session server, as servers check players. Requests from offline accounts, or read long after they were sent, show as "not verified", and an answer that is not verified is added only if you say so.
- **Block**: on any request, or `/cfriend block <name>` (`unblock` to undo). Nothing from a blocked player gets through, and they stop being a friend.
- **Requests off**: the "Friend requests by name" setting.
- **Do not disturb**: the **DND** button in Friends, `/cfriend dnd`, or the setting. No notices, sounds or chat lines; requests and invites still wait in the Friends menu.
- **Online status**: friends show in green with where they play ("on mc.hypixel.net", "in singleplayer", "online"), and you get a notice when one comes online. Turn off "Show friends where you play" to stop sharing yours.
- **Messages**: click a friend's name in Friends, or `/cmsg <friend> <text>`. A message shows in chat with **[Reply]** and as a notice.

## 0.10.76

### Friend Invites
- **Friends menu**: a **Friends** button in the pause menu and on the title screen, and an "Open friends" key (unbound by default, set it in Controls). It shows your friend code with **Copy**, adds a friend by name and code, lists friend requests (**Add back**) and invites (**Join**), and your friends with **Invite** and **Remove**.
- **Notifications**: an invite stays on screen for 15 seconds and a friend request for 10, with a sound. They also show in menus.
- The friend code and list are kept in `config/corvid-friends.properties`, so resetting settings or loading a profile no longer changes your code or empties your friends.

## 0.10.75

### New mods
- **Friend Invites** (Utility, on by default): friends and world invites, like Essential, with no Corvid server.
  - `/cfriend code` copies your friend code. A friend adds you with `/cfriend add <your name> <code>`, and you get a **[Add back]** button.
  - `/cinvite <friend>` in singleplayer opens your world to the internet: it opens it to LAN and forwards the port on your router with UPnP. The friend gets a toast and a **[Join]** button in chat. On a server, `/cinvite` sends them that server's address.
  - `/cfriend list` shows your friends with an **[Invite]** button; `/cfriend remove <name>` removes one.
  - Invites travel through ntfy.sh, to a topic named after the friend's secret code. Only people who know your code can write to you, and invites from anyone not in your list are dropped. An invite to your world contains your public IP address, which only the friend you invite reads.
  - Needs UPnP on the router. If the internet provider shares one address between many homes (CGNAT), friends cannot reach the world, and Corvid says so.

## 0.10.74

### Removed
- **2D Items**: OptiFine already does it (Video Settings, Details, Dropped Items: Fast).

## 0.10.73

### New mods
- **2D Items** (Visual): dropped items face you and stay still, as flat pictures. Item Physics wins when both are on.
- **Clear Glass** (Visual settings): plain glass and glass panes are left out, so you see straight through them. Stained (team coloured) glass stays.

## 0.10.72

### New mods
- **Inventory Search** (Utility, on by default): a search box under inventories and chests. Items whose name or lore lacks the text go dark. The box only takes keys after you click it, so E and the number keys keep working. Off in the creative inventory, which has its own search.
- **Mouse Strokes** (HUD): a dot that follows how you turn the camera, with a fading trail.

## 0.10.71

### New mods
- **Shiny Pots** (Visual): potions in the inventory and hotbar glow over their whole slot, as in 1.7. The glow colour can be changed, and it can cover every enchanted item too.

### Performance
- Looking for the sections in view no longer calls OptiFine's frustum test for sections at the edge of the screen: the same test is done in place, with the same float steps. In the Bed Wars profile that call was about a fifth of the frame. 0 sections differ from OptiFine's search over 1470 frames; the search went from 24.5 to 21.4 µs a frame at render distance 12.

## 0.10.70

### New mods
- **AutoGG** (Chat): says gg when a game ends. A server line with one of the end words starts it (1st Killer, Winner, VICTORY, Reward Summary and others, editable); players' own chat never does. Message and delay can be changed.
- **Auto Text** (Chat): five keys (Controls, Corvid) that each send a message or a command, like `/play bedwars_eight_one`. At most one every half second, so servers do not kick for spam.
- **Chunk Borders** (Visual): the corners of the chunk you stand in, a grid on its sides and the corners of the chunks around. Its key (Controls, Corvid) switches it.
- **Cooldowns** (HUD): seconds until you can throw an ender pearl (15 s) or eat a golden apple again. Minecraft 1.8 has no cooldowns of its own and servers do not send theirs, so the lengths are set to match your server.

### Other
- Record FPS Profile now also says the average FPS and the lowest second when it is done (toast and log).
- Self-test: the frame rate comparisons are left out unless asked for (`-Dcorvid.selftest.perf=true`); instead every module is run with each setting at its low end, its high end and its default. The test takes about a minute.

## 0.10.69

### Launcher
- Settings → Advanced no longer has the CurseForge API key and Discord application ID fields: the launcher's own are built in.

### Fixes
- The theme setting "Theme Minecraft's buttons and sliders" was cut off; it is now "Theme buttons and sliders".

### Site
- Corvid has a website: https://sebyaka864.github.io/corvid-client/ (in `site/`, published by GitHub Pages on every push to it).

## 0.10.68

### Launcher
- CurseForge works out of the box: the launcher has its own CurseForge API key, so mods, resource packs and shaders from CurseForge show up without setting one in Settings → Advanced.

## 0.10.67

### Fixes
- Entity Culling: chests and other block entities no longer vanish for a moment when the camera turns back to them. When the culling checks were out of time, an answer up to a second old kept them hidden; now only one from the last 100 ms does.

## 0.10.66

### Performance
- Looking for the sections in view skips whole columns out of view instead of testing each section in them: 29.2 → 25.7 µs a frame at render distance 12 (same run, ticks taking turns).

### Fixes
- The Corvid Users setting "Let other Corvid players see you use Corvid" was cut off; it is now "Show others you use Corvid".

## 0.10.65

### Launcher
- Sign in with Microsoft is on: the launcher has its own Azure application (Corvid Launcher), sent to Mojang for approval. Until Mojang approves it, signing in stops at the Minecraft step with "Invalid app registration".
- The Microsoft app ID setting is gone (Settings → Advanced): the launcher's own is built in.
- Offline names need a Microsoft account once a Microsoft sign-in has worked here (Mojang's rule: the game starts only for someone who owns it); until then they work as before.

## 0.10.64

### Launcher
- Following Mojang's rules for launchers that sign in with Microsoft (the game starts only for someone who owns it): once a Microsoft app ID is set, offline names can be added and played only next to a signed-in Microsoft account, whose sign-in checks it owns Minecraft: Java Edition. Without an app ID (as in this release) nothing changes.

## 0.10.63

### Changes
- Corvid Users: each player's badge is in the colour of their own theme (the accent colour they picked), posted with their UUIDs and posted again when it changes; older posts without a colour show Corvid's red.
- Developers get "(dev)" after their name, on name tags and in the tab list, next to the gold badge.

## 0.10.62

### New
- Corvid Users (Visual, on by default): a badge next to players who use Corvid, in the tab list and on name tags; Corvid's developers get a gold one. There is no Corvid server: each client posts its account's UUIDs to a public ntfy.sh topic every 6 hours and reads the last 12 hours every 5 minutes. "Let other Corvid players see you use Corvid" turns the posting off.

### Fixes
- Sidebars with symbols like ✔ and ✘ (Bed Wars team rows on BlocksMC, Gamster and others) showed random symbols and a stray §. A unicode letter's picture was bound where the batched font did not see it, so the row's letters were drawn from the wrong picture; and drawing Corvid's font letters made Minecraft forget the text colour, so those symbols came out white. Both fixed; the self-test draws such a sidebar with and without batching and they match.
- Corvid's keys (toggle sprint, perspective, zoom, waypoints...) went back to their defaults after a restart: options.txt is read before Corvid's keys exist, and the game then saved the defaults over your choice when it closed. They are now read from options.txt when Corvid adds them.

## 0.10.61

### Fixes (diagnostics)
- Sidebar lines with odd formatting (obfuscated text, a § with no known code after it, or one at the end) are written to the log once each, with every character outside ASCII as \uXXXX. On some servers (gamster.org Bed Wars) the team rows show random symbols and a stray §; the log shows exactly what the server sent, so it can be fixed.

## 0.10.60

### Performance
- The world border (close by on Bed Wars maps) was built from one quad per block along every wall in view: thousands of vertices a frame, about 30% of the client thread in a real Bed Wars profile. Each wall is now one quad from end to end, with the same plane and the same texture coordinates (they run straight along the wall), so it looks the same. Self-test, border 12 blocks ahead, same run: 1709 fps block by block, 1849 fps with one quad a wall (+8%; more where the CPU is the limit).

## 0.10.59

### Performance
- OpenGlHelper chose the client texture unit with an OpenGL call every time, even when it was already chosen: twice for every vertex upload and once for every terrain layer. It now remembers the unit and skips the repeat calls (forgotten once a frame, so nothing from another thread lingers). Self-test: 160 calls a frame skipped. The FPS rise first reported here was not from this change: in that run the test player stood elsewhere and saw fewer entities. A later run in the same spot shows no measurable FPS change.

## 0.10.58

### Performance
- Mobs and players are drawn in one draw per model instead of one per body part. Before, each part (head, body, arms, legs, the skin's second layer, each armour piece) cost a push, a move, up to three turns, a display list and a pop. Now the parts are turned and moved on the CPU into one buffer, which is drawn before anything else touches OpenGL, so it is drawn with the same texture, colour and state. Parts from OptiFine's custom entity models, and everything while shaders are on, are drawn the old way. Self-test, 100 players, half in enchanted armour: 513 fps before, 680 fps after (+33%). The screenshots before and after differ only at the edges of the models and in the moving glint.

## 0.10.57

### Performance
- Players the tab list does not have (lobby NPCs) were looked up in it several times a frame each (for their skin and model). They are now looked up at most once a tick until they show up there. Self-test, 100 such players: 980,376 lookups skipped, 1468 to 1487 fps.

## 0.10.56

### Performance
- Drawing the world: for the solid and cutout layers, OptiFine went over every section in view one at a time each frame, checked it again and added it to the draw list. Corvid already has each layer's sections, so they are now handed over in one copy, with the animated textures they show (Smart Animations keeps working). Self-test, same paused view: 2095 fps before, 2395 fps after (+14%).

## 0.10.55

### Performance
- Resource packs with custom sky and fog colours (OptiFine colormaps): the colour, an average over the 7x7 columns around the camera, was worked out several times every frame. It is now kept for the rest of the world tick while the camera stays in the same block; in the self-test 708,916 of 714,390 lookups were reused.

## 0.10.54

### Interface
- The resource pack screen no longer shows "(Place resource pack files here)" under its buttons.

## 0.10.53

### Fixes
- Item Physics: dropped items now keep turning while they lie on the ground or float in water, as fast as vanilla items spin times the Rotate speed (0 keeps them still). Before, they only moved while falling.

### Development
- `-Dcorvid.glcount=true` counts every OpenGL call per call site during the self-test and logs the top ones a frame (empty world about 1,850, 20 armoured zombies about 4,800, a 1,000 armour stand lobby about 11,900).

## 0.10.52

### Performance
- Moves that change nothing (translate by 0, scale by 1, rotate by 0 degrees) no longer reach OpenGL. OptiFine moves every model part by its offset before and after drawing it, and that offset is almost always 0, so each part, armour piece and glint pass had two calls that did nothing. Self-test with 30 mobs, paused: 3847 fps before, 3919 fps after (about 290 calls skipped per frame). The picture is unchanged.

## 0.10.51

### Performance
- Text in Minecraft's own font (Custom Font off) is drawn one string at a time instead of one letter at a time. Before, every letter was its own glBegin/glEnd, about ten OpenGL calls, and AMD's driver pays for each when the frame is sent. Nametags, signs, the scoreboard and the tab list redraw every frame. The letters keep the same vertices, texture and colour. They are drawn before an underline, a strikethrough, a texture change or the end of the string, so nothing changes order. Self-test: screenshots with and without are the same except for values that change (FPS, memory); 101611 letters in 16144 draws.

## 0.10.50

### Performance
- Solid and cutout blocks: sections of one OptiFine render region (256 blocks square) are drawn together. OptiFine sends a draw to the GPU each time the next section is in another region, and sorting by distance mixed regions up, so the same region was drawn many times a frame. Translucent blocks keep their far-to-near order. Self-test, same paused scene: 2240 fps before, 2545 fps grouped.

## 0.10.49

### Performance
- Each block layer (solid, cutout, translucent...) goes over only the sections that have something in it. Before, every frame went over every section in view once per layer to look for them: about 7% of the client thread in the recorded server profile. The section search makes these lists as it finds the sections, in the same order. If a section is rebuilt later in the frame, that frame goes over every section as before. The self-test compares the lists with the frame's sections on every checked frame: no difference.

## 0.10.48

### Added
- Unstacked Items (Options, FPS Boost; off by default): a dropped stack is drawn as one item instead of up to five copies of its model, as in Patcher. This helps at Bedwars and Skywars generators. Item Physics follows it.

### Fixed
- The self-test's sign now faces the player, so its picture shows the text (checked: coloured lines as before).

## 0.10.47

### Performance
- Particles out of view are no longer drawn. Minecraft and OptiFine draw every particle, even those behind you (hit and critical particles in a fight, explosions, generators). The test is the frame's own view with 4 blocks to spare, more than the biggest particle reaches, so nothing on screen changes. Particles flying into you when you pick up an item are always drawn. In the self-test, 42178 of 88700 particle draws were out of view and skipped.
- Sign text is worked out once per line instead of on every frame for every sign in view: splitting to the sign's width and building the coloured text were 2% of the client thread in the recorded server profile (lobbies are full of signs). Lines are kept for at most a second, so a sign or font that changes shows within a second.

## 0.10.46

### Performance
- The chunk section search no longer starts over when a section is rebuilt with other open sides (a chunk arriving from the server, a wall broken). It goes on from that section, and the sections it adds are sorted in by distance, so see-through blocks still draw back to front. A side that closed leaves the sections behind it in the list until the camera moves to another section; they are drawn hidden behind the blocks in front. In the self-test, full walks went from 50 to 4 (873 times it went on from a rebuilt section instead), with no section missing next to OptiFine's own search. The walk was 17% of the client thread in the recorded server profile.

## 0.10.45

### Performance
- The chunk section search's per-frame pass is cheaper: it took 29% of the client thread in the recorded server profile.
  - A section that clearly passes OptiFine's view test is kept without running it (OptiFine's test still decides at the edges of the view).
  - A whole column of sections outside the view is skipped with one test.
  - Each column's chunk is looked up once per frame instead of once per section.
  - The self-test still finds no section missing next to OptiFine's own search.

## 0.10.44

### Fixed
- Zoom from Corvid works whenever the Zoom module is on. The "Use OptiFine zoom" setting turned it off without a sign, and with Corvid's zoom key unbound nothing zoomed. The setting is gone: with Zoom on, Corvid zooms and OptiFine's zoom key is set aside; an unbound Corvid zoom key takes OptiFine's key (C). With Zoom off, OptiFine's zoom gets its key back, even after a restart.
- Opening and closing the inventory fast while moving the mouse no longer turns the view by itself (fixed in modern189 1.0.9, which the launcher installs).

## 0.10.43

### Fixed
- The purple tint on the hearts, hunger and XP bar is gone for good. After a draw with per-vertex colours (an enchanted armour piece's glint in the Armor HUD, for one), OpenGL kept the last vertex's colour, and those bars, which draw without setting a colour, took it. 0.10.41 only made the client forget its remembered colour, which did not help them. The remembered colour is now given back to OpenGL after each such draw. A self-test draws a quad in the glint's purple and checks OpenGL is white after it.
- Typing E in the creative inventory's search closed the inventory (fixed in modern189 1.0.8, which the launcher installs).

### Performance
- OptiFine's Custom Items (a resource pack's CIT rules) are matched once per item per tick instead of for every armour piece and held item of every player on every frame. That was 16% of the frame in the recorded server profile. A changed item shows from the next tick; reloading resource packs starts over.
- The chunk section search kept since 0.10.41 finds sections by position instead of a hash lookup (3% of the frame on a server), and is redone only when a section's open sides change, not after every rebuild.
## 0.10.42

### Added
- Perspective: its key can be set from the module's own settings (the same key as in Controls).

### Performance
- The name over each player's and mob's head is built once per tick instead of every frame. For a player this was Forge's name event, the team prefix and suffix and a new NBT tag for the hover text, per player in view, per frame (about 2% of the frame in the recorded server profile). A changed name shows from the next tick (50 ms).
## 0.10.41

### Fixed
- A purple flash on the hearts and the experience bar: after any draw with per-vertex colours, OpenGL keeps the last vertex's colour as the current one (on NVIDIA), and the next thing drawn without its own colour picked it up. The colour is now reset after every Tessellator draw, as vanilla already did after terrain.

### Performance
- With OptiFine, the search for which chunk sections to draw (it ran on every frame the camera turned, so on every frame of a fight, and was the largest cost in the recorded profiles: up to 70% of the client thread at high render distance) is now done once per camera section and kept: each frame only checks which of the found sections are in view, with OptiFine's own tests. It is done again whenever a section is built or moved, and OptiFine's search runs as before until the world has settled. The self-test checks it against OptiFine's search frame by frame: 0 sections missing in 1565 frames.
## 0.10.40

### Performance
- Text in the Custom Font (HUD, chat, scoreboard, menus) puts each letter into the batch with one copy instead of sixteen vertex-builder calls; the bytes are the same (checked against the old path).
- Reading the current text colour for each letter is now a direct field read the JIT can inline, instead of a call through non-constant method handles.

## 0.10.39

### Performance
- Name tags (players' names, holograms, the score under names) are laid out by the font once and reused: each frame their letters are copied into the batch in one go, instead of the text being parsed and every letter built twice. In the recorded profile with many players, name tags were about 6% of the frame. The tags look exactly the same (checked byte for byte against the old path); obfuscated (§k) text is still drawn fresh every frame.

## 0.10.38

### Performance
- The light that entities, particles and tile entities (chests, signs, skulls, banners) are drawn with is looked up once per block per tick instead of once per thing per frame. In the recorded profiles these lookups were about 7% of the frame on a server lobby full of tile entities, and about 7% with many particles. The picture is the same; a light change shows from the next tick (50 ms).

## 0.10.37

### Fixed
- The white Mojang screen still showed at startup with OptiFine: OptiFine replaces any texture named "logo" with Mojang's logo. Corvid's startup picture now goes by its own name, so the black crow screen shows.

## 0.10.36

### Fixed
- The screen shown while the game starts was white instead of Corvid's black crow screen: modern189's dark Mojang screen filter, made for Mojang's white logo, turned Corvid's black background white. Corvid's startup picture is now read as it is drawn.

## 0.10.35

### Added
- The theme's accent colour now recolours Corvid's art: the title screen panorama, the menu and loading background, the crow emblem (title screen, menus, inventory), the CORVID wordmark and the window icon. Only the red parts change: greys, black, white and the stars stay as they are. Pictures are recoloured in the background and swap in when ready, so dragging the colour picker does not stutter. With the default red, or the theme off, the art is unchanged.

## 0.10.34

### Added
- Lazy Chunk Loading (Settings, FPS Boost): Off, Quality, Balance or Performance. With OptiFine, every built chunk was sent to the graphics card in the frame it was ready (up to 100 ms), so loading many chunks at once stuttered. Now each frame sends chunks for at most 6, 3 or 1 ms, and the rest follow in the next frames. At least one chunk goes each frame, so loading never stops. Off keeps the old behaviour.

## 0.10.33

### Performance
- The search for visible chunks no longer runs every frame just because some chunks wait to be built. At high render distances some chunks always wait, so the search ran even standing still. In the render distance 45 profile it took 73% of the frame. It now runs when the camera moves or when a chunk is actually built, the two things that can change what is visible.
- The client no longer rebuilds its set of chunks around the players every tick. At render distance 45 that was 8281 new objects 20 times a second, about 12% of the client thread. The set is rebuilt only when a player moves to another chunk, the render distance changes, or the world changes.

## 0.10.32

### Changed
- Theme: the accent colour is picked directly with the colour picker, instead of with hue and saturation sliders. Your current colour is kept.
- Theme: Pulse, Rainbow and Wave now animate the accent colour itself, so they show everywhere it is used: menus, buttons, switches, sliders, outlines, the hotbar, the compass and waypoints. Pulse breathes the colour, and Wave sways its hue to either side.

### Fixed
- Duplicate settings removed. The Theme page no longer repeats the Menus and Animations options from the page before it. "Hide stuck arrows" is now only under Visuals (it was also in Hitbox).

## 0.10.31

### Fixed
- Armor Status: with the durability above or below the items, every item and its text are centred in the panel, instead of each lining up with its own text from the left edge.

## 0.10.30

### Added
- Animations (Visual), each switch on its own:
  - The hotbar selection glides smoothly between slots.
  - The newly selected item gives a small bounce.
  - Inventories and chests spring open, growing from 90% with a soft overshoot.
  - The hotbar animations work with the themed hotbar and with Minecraft's own.
- Key settings: a module's keys can be set in its own settings, not only in Controls. Click the key, then press a key or mouse button; Escape clears it.

### Changed
- Toggle Sprint: the toggle sprint, fly boost and toggle sneak keys are in its settings.

## 0.10.29

### Fixed
- Armor Status has the Border setting again, with its colour and width.
- Switching Locked mode off no longer scatters the items. Each one stays where it was in the group and looks the same (one background, corners and border around the whole list), and can then be moved on its own. Items that were never moved are put back together once.

## 0.10.28

### Added
- Hit Color: the colour (and opacity) entities flash when hurt. Default red at 30%.
- F3 Menu: scale (Auto, Small, Medium, Large) with a fine adjustment, drawn over mods, its own key (default F3, hold or toggle), background and text colours, text shadow.
- Hitbox: hide arrows stuck in players, plus a colour and line width for the main hitbox and for each kind (players, passive mobs, item drops, XP orbs, arrows, projectiles, fireballs, wither skulls, snowballs, fireworks, item frames), each with its own switch.
- Item Physics: dropped items lie flat on the ground and tumble while they fall, at an adjustable speed.
- Perspective: hold (or toggle) Alt to look around your player in third person while it keeps facing ahead. Starts from behind or in front, with optional smooth camera, and can be added to the F5 cycle.

### Changed
- HUD mods: a "Rounded corners" switch replaces the corner radius. The background opacity is now the background colour's own alpha. Border, brackets and text each have a colour. FPS, CPS, Ping and Armor Status list only their own settings, in a set order.
- CPS: choose LMB, RMB or both, with a separator colour.
- Ping: optional "Ping:" prefix with its own colon colour. It can measure the ping itself instead of using the server's.
- Armor Status: colours for the background, item names and each durability level.
- Block Overlay: Outline and Fill switches, each with its own colour, replace the mode.
- Chat: 24-hour and bold timestamps with their own colour, anti-spam (hides repeated messages), history of 10 to 500 lines or infinite, background colour, and highlighting your name (bold, underline, italic, colour, sound). Also vanilla font, chat above the hearts, keep the chat open, smooth chat speed, the 1.11 message length on Hypixel and very long messages in singleplayer.
- Crosshair: 9 shapes, width, height, gap, thickness, outline, centre dot, size multiplier, health colour shift and target colours (players, hostile, passive). Can be shown with F3, in spectator, with F1 and in third person.
- Tab List: drawn by Corvid with 19 settings, including no header, footer or heads, ping as numbers with colours, text shadows, fonts, yourself on top, your name highlighted, scale, rounded corners and colours for background, border and rows.
- Toggle Sprint: its own keys for sprint, sneak and fly boost (unbound uses the game's keys), editable status texts and a creative fly speed.
- Zoom: toggle zoom, scroll to zoom farther at an adjustable speed, default zoom 1 to 20, mouse sensitivity while zoomed, smooth zoom. With OptiFine, its zoom key is turned off unless "Use OptiFine zoom" is on.

### Fixed
- The HUD no longer flashes purple at random. After an enchanted item's glint was drawn, the HUD could inherit its colour.

### Performance
- The chunk update queue is no longer copied every frame. At high render distances, thousands of chunks waiting to be rebuilt were copied into a new set each frame; now only the chunks seen that frame move to the front, in the same order as before.

## 0.10.27

### Fixed
- Saving a singleplayer world no longer slows down with the render distance. To save each chunk, the server walked every pending block update in the world. At render distance 45, saving took 88 seconds and the server fell behind, so blocks did not break. Now, while a save runs, the updates are walked once and split by chunk.
- The 16-chunk cap on the singleplayer server from 0.10.26 is gone, so the server again loads what the render distance asks for.

## 0.10.26

### Fixed
- Singleplayer no longer falls behind at big render distances. The built-in server loaded as many chunks as the render distance asked for, and saving each one scans every pending block update. At 45 chunks, saving took 88 seconds, joining was slow, and blocks did not break. The server now loads at most vanilla's 16.
- The account card on the title screen shows your own head again. It asked the old `skins.minecraft.net` address, which no longer exists, so it always fell back to the default skin. It now looks the skin up through Mojang off the client thread, like player heads.

## 0.10.25

### Performance
- Armour no longer builds its texture names on every frame: Forge formatted the name of each worn piece with `String.format` every frame. The names are now reused, and Forge's hook for mods' own armour textures still runs each time. Armour drawing takes about a quarter less client time.
- Entity flags (sneaking, invisible, burning...) are read without a lock on the client thread. Minecraft took a read lock for every one of these reads, many per entity each frame. Only the client thread changes a client entity's data, so the lock guarded nothing there. Other threads and the singleplayer server still take it.
- OptiFine no longer builds Forge events that nobody listens to. It built four render events for every entity each frame. When a mod listens to one of them, it is built and posted as before.
- Mobs and armour stands without a custom name skip the Dinnerbone check. Minecraft translated each one's type name and stripped its colours on every frame only to see whether it was "Dinnerbone" or "Grumm". Named mobs and players are still turned upside down as before.

### Fixed
- **Open log** and Settings → **Log** open the log again. Its path had a `/` that Explorer does not accept.

## 0.10.24

### Added
- **Open log** next to the launcher's error when the game stops with an error, so a crash's log is one click away.

### Fixed
- ReplayMod and 3D Skin Layers start with Corvid again, through modern189 1.0.5 and 1.0.6, which the launcher installs.

## 0.10.23

### Fixed
- HUD text flickered with Xaero's Minimap and GUI Pre Render on. The minimap binds the screen back after drawing its map, so the rest of the HUD skipped the picture. Binds back to the screen now stay in the picture while it is drawn.
- Clean Screen hid Xaero's Minimap: it cancelled the whole helmet layer, where the minimap draws. It now hides that layer only while you wear a pumpkin, and after other mods have drawn.

## 0.10.22

### Fixed

- Text on the HUD, in chat and on the scoreboard had a see-through rim with GUI Pre Render on. Minecraft sets blending
  in a way that GlStateManager does not keep track of, so the picture sometimes got the wrong alpha and the letters' soft
  edges cut holes into what was under them. While the picture is drawn, every blend now reaches the graphics card.
- The enchantment glint on items in the hotbar and on the HUD could leave a dark square around the item: the glint
  adds light, and in the picture it also made the pixels it touched opaque. It now only adds light, as it does
  without GUI Pre Render.

### Changed

- Less work for the processor in singleplayer while you move or look around. On every such frame, OptiFine scanned a
  quarter of the chunks around you for the highest one with something in it, and had the answer only after four frames.
  The four scans are now made at once, and the answer is kept for 50 ms while you stay in the same chunk: about 40 times
  fewer scans. In the self-test that is 10 to 25% less processor time per frame on the game's main thread. More FPS when the
  processor is what holds the game back (worlds still being generated); none when the graphics card is.

## 0.10.21

### Fixed

- In singleplayer, standing still could redo OptiFine's search for visible chunks on every frame for a while after each
  move: 0.10.19 slowed OptiFine's highest-chunk scan, and OptiFine redoes the search until that scan finishes. The scan
  runs as OptiFine wrote it again.
- The crosshair was still drawn one rectangle at a time; 0.10.16 meant to draw it in one go and now does.

### Changed

- The block outline draws its 12 edges in one draw instead of Minecraft's three.

## 0.10.20

### Changed

- Faster on servers that send fewer chunks than your render distance: for every section past the edge, OptiFine looked
  the empty chunk up in the world again on every frame (about 4% of a frame at render distance 12). The empty chunk is
  now kept until the next chunk arrives from the server.

### Fixed

- Launcher: the home page showed the Corvid and modern189 versions from before an update until the game was closed.

## 0.10.19

### Changed

- OptiFine's chunk checks made cheaper: whether a chunk has entities (asked for every chunk in view, every frame) and
  where rain stops (every column of rain or snow) are read directly instead of through reflection, and so is Forge's
  event bus for every event OptiFine posts.
- OptiFine's highest-visible-chunk scan, which went over a quarter of the chunks in view on every frame, runs at most
  every 4 ms while you stay in the same chunk. A block placed above everything else shows at most 16 ms later; below
  250 FPS nothing changes.

## 0.10.18

### Changed

- More of OptiFine's per-frame reflection made direct: the held item's and every item's camera transform, the fog
  hooks, and the Forge events OptiFine creates every frame and for every entity's name tag (fog colours, living
  entity name tags) are now built through cached method handles instead of Constructor.newInstance.

## 0.10.17

### Changed

- Faster with OptiFine: OptiFine calls Forge through Java reflection on every draw, entity, tile entity and event
  (vertex format setup, render pass checks, tile entity bounds, the block highlight event, the event bus). Those calls
  are now direct, which took the reflection's share of a frame from about 7% to about 3%. Arguments of an unexpected
  shape, or a Forge without one of the methods, still go through OptiFine's own path, and errors behave as before.

## 0.10.16

### Changed

- Faster crosshair, panel glows and outlines (toasts, menus, HUD borders): their rectangles go to the graphics card in
  one draw instead of one draw each (a crosshair with outline was up to 10 draws a frame, a toast over 20).

## 0.10.15

### Added

- Biome Blend (Settings → Graphics): how far grass, leaves and water colours blend across biome borders, as a radius in
  blocks from 0 (hard edges) to 7 (15 × 15, as newer Minecraft's highest). Minecraft 1.8.9 and OptiFine's Smooth
  Biomes always use 1 (3 × 3); the default here is 2 (5 × 5). Works with and without OptiFine's Custom Colors.

### Fixed

- Thrown eggs, snowballs, ender pearls and splash potions were invisible with Old Animations' 1.7 projectiles: the
  flat 1.7 sprite faced away from the camera.
- The loading screen's background is black instead of dark grey.
- Launcher: Mods → Browse laid its filters out side by side over each other and pushed the results off the window.

## 0.10.14

### Fixed

- GUI Pre Render did nothing with the game's framebuffers off (Use Framebuffers off, or OptiFine's Fast Render), so
  the whole HUD (chat, scoreboard) was drawn every frame: half the frame in a profile sent in. Its picture is now a
  framebuffer of its own and works either way (with them off: 265 pictures drawn for 7501 frames).
- Frame Graph draws its 100 bars in one draw instead of 100.

## 0.10.13

### Fixed

- HUD borders on round-cornered modules (Keystrokes' keys, every module with a corner radius) follow the round corners
  instead of staying square.

## 0.10.12

### Added

- Batched Name Tags (Settings → Graphics → FPS Boost, on by default): name tags, holograms and the scores under
  players' names are collected while entities are drawn and drawn together at the end, three draw calls in all instead
  of several per tag. They look the same. Needs the Custom Font (text it cannot draw, and shaders, stay vanilla). A
  lobby with 1000 armour stands and 80 holograms in view: entities take 0.46 ms a frame instead of 0.65.

## 0.10.11

### Fixed

- Freezes near player heads: Minecraft 1.8.9 looks up a worn or placed head's skin from Mojang on the render thread
  and waits for the answer. The lookup now runs on a thread of its own; the head shows the default skin for a moment,
  then its own.

## 0.10.10

### Fixed

- Entity Culling made big servers lag: every 10 ms it checked every loaded entity and tile entity, behind the camera
  too, and at low frame rates it did so every frame (90% of the frame on a lobby with many armour stands, signs and
  heads). Now it checks only what the renderer is about to draw, keeps each answer for 30 ms and spends at most a fifth
  of the time on it. 1000 armour stands: 775 fps with Entity Culling, 508 without.

## 0.10.9

### Changed

- GUI Pre Render now covers the whole in-game HUD: hotbar, health, chat, scoreboard, tab list and F3, not only
  Corvid's modules. The vignette and the crosshair stay live, drawn every frame. With the HUD on: 2405 to 3285 fps
  (3336 with no HUD at all).
- Hide Block Particles (was Hide Block Break Particles) hides every block particle: breaking, hitting, sprinting and
  landing.

## 0.10.8

### Added

- Cached Item Models (Settings → Graphics → FPS Boost, on by default): each item model is built once into a display
  list and replayed after, instead of being rebuilt vertex by vertex every time it is drawn (dropped items, up to five
  copies per stack; hotbar; inventory). Colours that come from the item (dyed leather, potions) are kept apart. 100
  dropped stacks in view: 1260 to 2000 fps (2469 with none).

## 0.10.7

### Added

- Single Pass Armor Glint (Settings → Graphics → FPS Boost, off by default): the enchantment shine on armour is drawn
  once instead of twice, a little fainter. 20 mobs in enchanted diamond armour: about 1446 to 1587 fps.
- Record FPS Profile (Controls → Corvid, no key by default): 20 seconds of where the frame time goes, saved to
  `corvid/profiles` in the game folder, to find what costs frames in a real game. Nothing is sent anywhere.

### Fixed

- Hide Stuck Arrows' hook matched any layer with the same method, so it could also have caught the armour layer.

## 0.10.6

### Changed

- Fast Entity Shadows reads blocks through the chunk at hand, looks up each block's light once instead of twice and
  writes the shadow squares straight into the buffer. 60 slimes in view: 1601 to 1764 fps (1413 with vanilla shadows;
  2435 with no slimes).
- Model Bobbing Only calls Minecraft's view bobbing through a method handle instead of reflection every frame.

## 0.10.5

### Added

- Entity Culling (on by default): mobs, items and tile entities (chests, signs, ...) that full blocks hide from you are
  not drawn; Minecraft 1.8 draws everything in view, walls or not. Players and entities whose name shows through walls
  are always drawn. In the self-test, 60 slimes behind a wall: 1601 fps without it, 2442 with it (2474 with no slimes).
- Fast Entity Shadows (on by default): the same shadows as vanilla, collected and drawn in one go instead of one draw
  per entity. 60 slimes in view: 1310 to 1601 fps.

## 0.10.4

### Added

- Optimized Video Settings (Settings → Graphics → FPS Boost): switches on VBOs and, with OptiFine, Render Regions, Fast
  Math and Smart Animations; switching it off puts your earlier values back. Fast Render is left alone, since it turns
  off post shaders (menu blur, Motion Blur).

### Fixed

- With OptiFine's Fast Render on, GUI Pre Render sent everything drawn after the HUD (chat, tab list, screens) into a
  picture that never reached the screen.

## 0.10.3

### Fixed

- Forge's sky colour cache never matched (it stored the position's height where the Z belongs), so the sky colour was
  blended from the surrounding biomes again on every call; it is now worked out once per position as Forge meant.
- HD Font reads the text colour through method handles instead of reflection for each letter.

## 0.10.2

### Changed

- HD Font draws all the letters of a piece of text at once instead of one by one, and reads the blending state from
  Minecraft instead of asking the graphics card, which made it wait. In the self-test with every HUD module on and
  GUI Pre Render off: 1412 to 1588 fps; with GUI Pre Render 2245, against 2251 with no HUD at all.

## 0.10.1

### Added

- FPS Boost (Settings → Graphics): GUI Pre Render (on by default; the HUD is drawn into a picture at its refresh rate,
  60 a second by default, and only the picture every frame: 1757 to 2363 fps in the self-test with every HUD module
  on), entity and tile entity render distance, and a particle limit.

### Fixed

- In the creative inventory the "CORVID CLIENT" logo sat on the tabs; it now goes above or under them.

## 0.10.0

### Added

- Corvid's emblem on a dark background while the game starts, in place of Forge's loading screen and Mojang's logo
  (`-Dcorvid.splash=forge` keeps Forge's).
- "CORVID CLIENT" in your inventory, above it, under it or in the bottom right corner (Settings, General).
- Raw Mouse Input (on by default) and Model Bobbing Only (the hand bobs, the camera stays still).
- NineFix's switches in Settings → Menus when NineFix is installed (they apply after a restart).
- HUD editor: over a module, a settings button (bottom left) and a switch-off button (bottom right); drag a corner to
  resize it. Scrolling no longer resizes.
- Every HUD module: border colour and width (1 to 10). Text modules: bracket colour and text size (0.2 to 1.5).
- Armor Status: display mode (durability, bar or both), vertical or horizontal, durability left, right, top or
  bottom, locked mode (unlocked, each item is placed on its own in the editor), max durability, percentage, item names,
  colours for item names and for durability above 40%, at 40%, 10% and 0%, a switch per slot, total inventory count
  and hiding durability on unbreakable items.
- CPS: LMB, RMB or both, RMB first, without the "CPS" text, separator colour. FPS: "60 FPS" or "FPS: 60".
- Motion Blur: Corvid or Accumulation, strength 0 to 100 (needs OptiFine's Fast Render off).
- Block Outline: outline, fill or both, a colour for each, focused side only, accurate block model, thickness 1 to 10.
- Fullbright: level 50 to 100 and a Toggle Fullbright key (Controls, Corvid; none by default).
- Time Changer: Nether or End sky in the overworld, time speed 0 to 20 or frozen time with presets (day, night,
  midnight, sunset).

### Changed

- Theme settings are a Settings page (Theme) and the Theme button opens it; Theme and HUD are no longer in Mods.
- Forge's mod list uses Corvid's background instead of dirt.
- Mod Text Shadow (Settings, General) now applies to every HUD module.

## 0.9.9

### Fixed

- The close button of the Right Shift menu and Corvid Options did nothing, and clicks on the right side of the window
  missed: clicks were placed by the whole screen's width instead of the window's.

### Removed

- The button that made mod squares small.

## 0.9.8

### Fixed

- Switches in the menus stuck halfway or slid back, so changed settings looked unchanged: the animation's clock lost
  its milliseconds.

## 0.9.7

### Fixed

- Text in Corvid's font was off-centre with OptiFine (title screen buttons, the splash, Keystrokes letters, notes next
  to settings): OptiFine measures text with its own widths, and now uses the font's.
- A server's title (big text mid-screen) no longer stays on screen after you leave for singleplayer.

### Changed

- The Right Shift menu and Corvid Options sit in a window with room above and below.
- Switches slide and fade, and mod cards light up smoothly on hover.
- Rounded Chat is square on the left and rounded on the right.
- The hotbar has no glow and a thin edge; the selected slot is framed inside its own square.
- Settings hold only settings now; mods stay in the Mods tab. New settings: Disable Scroll Wheel, Mod Text Shadow,
  Centered Potion Inventory, and on the Graphics page hiding tall grass, double tall grass, flowers, double tall
  flowers, fences and walls, fence gates, skulls, armor stands, item frames, maps in item frames, stuck arrows, ground
  arrows, the mob in spawners, lava particles and block break particles. All only on your own screen.

### Removed

- The Titles option of Old Animations.

## 0.9.6

### Changed

- **Add Server, Edit Server Info and Direct Connect** in Corvid's style: a title and a close button, labels over
  wide fields, the resource pack choice, Cancel and an accent Done or Join Server. Direct Connect shows the server
  (icon, message, players, ping) once you stop typing its address. Saving and joining stay Minecraft's.
- The multiplayer list no longer shows "Scanning for games on your local network" and its dots.

## 0.9.5

### Added

- **Server search** on the multiplayer screen: a box under the title (or just start typing) narrows the list to the
  servers whose name or address has the text. Esc clears it. Deleting and moving servers wait until the search is
  cleared, since they go by a server's place in the full list. With Corvid's menus on.

## 0.9.4

### Changed

- The mod menu's squares show a Minecraft item that fits each module instead of its initials.

## 0.9.3

### Fixed

- Discord presence shows the Corvid logo without any art uploaded to the Discord application (it is linked from
  this repository).

## 0.9.2

### Fixed

- Discord presence only started once you were in a world, and stayed on the last server after you left: it now shows
  from the menus on and follows you back to them. The game log says what it showed ("Discord presence shown").

## 0.9.1

### Fixed

- The Breathing colour effect did nothing in most places: it faded only the colour's opacity, which text and HUD
  backgrounds leave out. It now fades the colour itself (towards black, or towards white for a dark colour).

## 0.9.0

### Added

- **Chat Animations** (in Chat): new messages rise in with a little spring while the older ones slide up, the chat
  bar slides up when it opens, typed letters pop in, the caret glides and softly blinks, and an empty bar says
  "Message". Each part can be turned off, with a speed setting. Messages need Rounded Chat.
- **Speed (0 to 1)** for animated colours (Breathing, Rainbow, Chroma) in the colour picker.

### Fixed

- **Discord presence** now comes from the game: it works however the game is started (Prism too), and follows you
  from the menus to singleplayer or a server. The launcher hands it its texts. Turn it off with the Discord Presence
  module or in the launcher.

## 0.8.0

### Changed

- **The Right Shift menu** looks like Corvid Options: Mods, Settings and Profiles tabs, categories on the left, and
  modules as squares with a switch; the lines button beside the search makes the squares small.
- **A colour picker for every colour setting**, with opacity, ready colours, hex, and the Static, Breathing, Rainbow
  and Chroma effects. Colours you picked before carry over.
- **Title screen**: no version lines or copyright, just "Corvid Client 1.8.9"; the logo sits closer to the buttons
  and the top-left button is gone.
- Loading a world shows Corvid's background instead of dirt; buttons drop Minecraft's trailing "...".

### Fixed

- Keystrokes: W (and other wide letters) sit in the middle of their key.

## 0.7.0

### Changed

- **A new title screen**: the crow emblem, the CORVID wordmark and a splash line, then Singleplayer, Multiplayer,
  Corvid Options beside Mods, Options beside Quit; a menu button top left and your head and name top right. The
  panorama stays, and buttons other mods add keep their places.
- **Corvid Options**: Settings (General, Graphics, Menus, with search) and Profiles (cards to load, copy or delete,
  New Profile, Open Folder, and Profile Settings for the look of every HUD module at once).
- **Enhanced mod sorting**: switched-on modules first in the mod menu (Menus page).
- **Menu animations** on or off, and their speed.

### Fixed

- The O in the CORVID logo was wider than the other letters.

## 0.6.0

### Changed

- **Every HUD module has its own look**: text colour and shadow, background on or off, background colour, opacity and
  corner radius (round corners by default), an accent border, and brackets for one-line modules. Settings that only
  matter with the background on are hidden without it. An existing setup keeps its old shared look.
- **Old Animations, complete**: 1.7 item and fishing rod positions, block hitting, swinging while eating or drawing a
  bow, always swing, 1.7 item switching (no re-equip when only the stack's count or lore changes), the third-person
  sword blocking pose, 1.7 thrown potions, pearls and snowballs, hit tint on armour, the old enchant glint colour, smooth
  sneaking, 1.7 hitboxes, a centered inventory with effects, 1.7 heart blinking, titles normal, small or hidden, items
  in the left hand, and hurt shake: off, or 0 to 200% (the slider hides when "No hurt shake" is on).
- **Hurt Cam is gone**: its shake setting is in Old Animations.

### Fixed

- The main menu's CORVID title sat 18 pixels right of centre.
- Wide letters (W, M) were cut off on their side in the custom font.
- Chat text could run past the chat's background (with timestamps or "(x2)" added after a line was fitted).
- Keystrokes' letters were a pixel off centre.

## 0.5.3

### Changed

- **New launcher icon**: a raven with a red eye in a crimson ring, in the window, the taskbar and the sidebar.

## 0.5.2

### Changed

- **Discord Rich Presence works out of the box**: the launcher comes with Corvid's Discord application, and its logo
  (`launcher/art/discord-logo.png`, drawn by `tools/DiscordLogo.java`).
- Keys left empty in the settings (Discord, CurseForge, Microsoft) take the ones built into the launcher.

## 0.5.1

### Changed

- **Discord Rich Presence is customizable** in the launcher: both lines (in the menus and on a server, with
  `{server}`, `{name}`, `{version}`), the server, time played and logo each on or off, the logo's tooltip and a button
  with a link; a preview and a 15 second test.
- **Launcher art**: a blood moon over the mountains behind the installer and the Launch game card.

## 0.5.0

### Changed

- **A new launcher**: an installer at the first start (language, installation folder, then it installs and downloads
  everything), and a sidebar with Home, Quick play, Mods, Accounts and Settings. 15 languages.
- **Home**: Launch game, news and changelog, and a servers widget with the player count; Play joins a server directly.
- **Quick play**: add and remove servers.
- **Mods**: drag and drop mods, resource packs and shaders, or search Modrinth and CurseForge (1.8.9 only, by category,
  sorted by popularity, downloads or date) and install with one click.
- **Settings**: game resolution with presets, fullscreen, maximized and aspect lock; hide or keep the launcher open
  while playing, quit or show it when the game closes; hardware acceleration, animations, automatic updates for the
  launcher and the game, Discord Rich Presence, reset all settings.

## 0.4.0

### Changed

- **One Chat module**: Rounded Chat, Chat Timestamps, Compact Chat, Chat Mentions, Chat Filter, Toggle Chat and Chat
  Copy are now parts of a single **Chat** module, each a switch with its options under it. Their settings start
  from the defaults again.
- **Old Animations**: besides the block hit, swinging while eating, drinking and drawing a bow, and armour that
  turns red when you are hurt, each a switch.
- **Tab List**: background opacity (0 to 200%), and the server's header and footer can be hidden.

### Fixed

- Chat text no longer runs past the chat: lines are split again when the font or its size changes.

## 0.3.3

### Fixed

- **Rounded Chat** is rounded now: its corners were drawn the wrong way round.
- **Custom Font**: text Minecraft draws almost transparent and counts on showing solid (the scoreboard's) was faint
  since 0.3.2; it is solid again.
- **Scoreboard** is easy to read: a darker background by default (160%, up to 300%) and a text shadow (a new setting).
  Corvid's HUD is now drawn before the scoreboard, chat and tab list, so a HUD module placed where they are no longer
  covers them.
- **Theme**: every button and slider in the settings is themed, Forge's included (mod options, sliders), and any
  other button drawn the usual way.

### Added

- **Themed hotbar**: the hotbar on a theme panel, the selected slot framed in the accent colour (Theme → Themed
  hotbar).
- **The launcher adds OptiFine by itself**: press **Get OptiFine**, download OptiFine for 1.8.9 on its page, and the
  launcher sees it in Downloads and puts it in the mods folder. It still cannot download it for you (OptiFine's
  license).

## 0.3.2

### Fixed

- **Custom Font**: text drawn by parts of Minecraft that turn blending off (the HUD after the tab list, for one) came
  out bold and pixelated. The font now draws every string smoothly and puts the game's drawing state back after.

### Changed

- The launcher shows OptiFine on the Play tab: the jar added, or **Add OptiFine**, which leads to Settings → OptiFine.

## 0.3.1

### Changed

- **HD Font is now Custom Font**: Corvid comes with its own font by default, Montserrat, a clean rounded sans in the
  style of other PvP clients (SIL Open Font License, included in the jar). Pick **Custom** to use any font: a `.ttf` or
  `.otf` you put in `config/corvid/fonts` (the folder is made for you), or the name of a font installed on your
  computer. Turn the module off for Minecraft's pixel font.

## 0.3.0

### Install

Already have Corvid: the client updates at the next **Play**. The launcher does not update itself before this
release: download `corvid-launcher.exe` below once, start it and press **Install** in the bar at the top. From now on
it updates itself.

### Added

- **HD Font**: smooth, sharp text everywhere Minecraft writes, in a font from your computer (Segoe UI by default;
  Arial, Verdana, Tahoma, Calibri, Consolas, Dialog), bold and size settings. On by default; turn it off for
  Minecraft's pixel font.
- **Rounded Chat**: chat sits on one panel with rounded corners; opacity, corner size, padding, an accent line, text
  shadow. On by default.
- **Theme**: panel opacity, and button and slider opacity.
- **The launcher installs as a program**: Start menu and desktop shortcuts, an entry in Windows Settings → Apps to
  remove it (your worlds and settings stay). No administrator needed.
- **The launcher updates itself**: it says when a new one is out, and **Update now** swaps it and restarts.
- **OptiFine in the launcher**: Settings → OptiFine opens OptiFine's page; the jar you download is added to the mods
  folder with one click (or by dropping it on the window) and removed the same way. OptiFine's license does not let
  Corvid include it or download it for you. Not tested with modern189 and Java 25.

### Changed

- **Time Changer** is a slider: any time of day, in quarter hours, instead of five choices. A time picked before
  goes back to noon.

## 0.2.0

### Install

Already have Corvid: the launcher updates it at the next **Play**. New: download `corvid-launcher.exe` below and start
it. It uses modern189 1.0.0, the base's first stable release.

### Added

- **Old Animations**: 1.7's block hit, your sword keeps swinging while you block. Only the look changes; nothing more
  is sent to the server.

- **Scoreboard**: hide the sidebar or only its red numbers, change its size and background.
- **Tab List**: change the player list's size or move it down.
- **Boss Bar**: hide, resize or move the boss bar.
- **Low Fire**: the fire on your screen sits lower when you burn.
- **Cape**: a cape on yourself, Corvid's or your own picture; only you see it.
- **Hide Achievements**: no achievement pop-ups.

### Changed

- A new logo on the title screen: CORVID in rounded red letters, with a shadowy black crow inside the O, backlit in
  red, its eye glowing. The Mods list shows it too.
- The window is called Corvid Client 1.8.9 and has a crow icon; the title screen has Corvid's own splash texts.

Ping in milliseconds in the tab list and an inventory that stays centred with potion effects are not added: modern189's
NineFix already does both (`pingNumbers`, `noPotionShift`).

## 0.1.1

### Install

Already have Corvid: the launcher updates it at the next **Play**. New: download `corvid-launcher.exe` below and start it.

### Changed

- Minecraft's sliders (options, sounds, world settings) and the language button use the theme too. Sliders move as
  before; only their look is Corvid's.
- Menus have Corvid's art: a night panorama with a red moon and the CORVID logo on the title screen, a background
  picture instead of dirt in menus outside a world, a dark weave behind lists. Theme → "Corvid panorama, logo and menu
  backgrounds" switches it off.

### Fixed

- Controls crashed when scrolled to the bottom: modern189 up to 0.12.1 left the Twitch keys' category with no keys,
  an empty row. Fixed in modern189 0.12.2, and Corvid tidies the list itself for older versions.

## 0.1.0

### Install

Download `corvid-launcher.exe` below, start it, add a name under **Accounts**, press **Play**. It downloads modern189
(the base), the client, Minecraft 1.8.9 and, if missing, Java 25, and keeps them updated. In game, **Right Shift** opens
the menu.

### The client

67 modules (`corvid-0.1.0.jar`, on modern189):

- **HUD**: FPS, CPS, keystrokes, armour status, potion effects, coordinates, ping, clock, server address, combo
  counter, reach display, speed, memory, item counter, compass, inventory, bow charge, hunger, session time,
  stopwatch, day counter, pack display, block info, player count, custom text, light level, entity count, frame graph, health; shared style (colour, background, shadow,
  brackets).
- **Theme**: black with a glowing red outline, a gradient and a pulse by default; accent colour, background,
  gradient, glow, outline, animation (pulse, rainbow, wave) and rounded corners are all settings. Minecraft's own
  buttons can use it too.
- **HUD editor**: drag, snap to edges and centre, scroll to resize, right-click for options.
- **Menu** (Right Shift): tabs by category, search, every module and its options (switches, choices, colours,
  sliders, text), scrolling, an opening animation.
- **Toggle sprint** (and sneak), **zoom** (scroll to zoom further), **static FOV**, **fullbright**, **custom
  crosshair**, **block outline**, **clean screen** (fire, pumpkin and other overlays), **chat timestamps**, **compact
  chat**, **chat mentions**, **durability tooltips**, **screenshots to the clipboard**, **time** and **weather
  changer**, **hit particles**, **nick hider**, **death position**, **background FPS**, **menu blur**, **motion blur**, **damage tint**, **TNT timer**,
  **chat filter**, **toggle chat**, **share coordinates**, **waypoints**, **fog** (less, none or tinted), **hurt
  cam** (less or no shake), **hit sounds**, **sound filter** (rain, thunder, explosions, mobs ...), **friends** (a
  mark in chat), **own nametag** in third person, **reconnect** button, **durability warning**, **food tooltips**, **chat copy** (Ctrl + click a line).
- **Profiles**: save every module, HUD place and option under a name and load it back (PvP, Bedwars, building ...).
- **Toasts**: short notices in the corner (waypoints, profiles, a module that switched itself off).
- A **Corvid** button in the main menu and the pause menu opens the menu too.
- **Compact chat** lives here now (on by default): modern189's NineFix no longer has it.
- Visual and client side only; a module that fails switches itself off instead of crashing the game.
- Self test: `-Dcorvid.selftest=true`.

### The launcher

- **First-start setup**: shows the computer's memory (total, in use, free), recommends the game's memory (2 to 4 GB
  for 1.8.9, never more than is free), finds Java 25 or downloads Eclipse Temurin 25 (JRE) on the spot, asks for a
  name. Run it again from Settings.
- **Launch options** in Settings: garbage collector (ZGC by default, Shenandoah, G1), compact object headers, string
  deduplication, start with all of the memory; defaults `-XX:+UseZGC -XX:+UseCompactObjectHeaders
  -XX:+UseStringDeduplication` with `-Xms` = `-Xmx` (small start on computers with little free memory). Extra
  arguments win where they overlap; harmful flags get a warning; the exact flags are shown. **Back to recommended**.
- Tabs: Play, Accounts (several offline names and Microsoft accounts), Settings (memory, Java, JVM arguments,
  Microsoft application ID, close on start), News.
- Installs and updates modern189 from its releases and the client from this project's.
- Microsoft sign-in saves the new refresh token after every start; access tokens are never written to disk.
  It needs an Azure application approved by Mojang: see docs/LAUNCHER.md.
