# Changelog — Village Militia v2.4.0

**Target:** Minecraft `26.4.x` (`26.4` / `26.4.1`) | NeoForge `26.4+`

---

## New Features

### Village Druid Command GUI & Equipment
- **Druid Command GUI:** Empty-hand right-click a Village Druid to open a new `176×166` management screen.
- **Hiring & Modes (5 Emeralds):** Pay **5 Emeralds** to hire a Druid (fully refunded upon dismissal) and unlock **Idle / Follow / Guard / Patrol** modes plus a **Wolf Summon ON/OFF** toggle.
- **Food & Totem Hand Slots:** Equip hired Druids with **Food** and **Totems of Undying** in their main-hand and off-hand slots (with custom apple & totem empty-slot icons and smart Shift-click routing).
- **Druid Survival Behavior:** Druids automatically eat held food to heal and gain buffs, trigger Totems of Undying on lethal damage, keep their classic crossed-arms stance while carrying items, and drop hand items on death.

### Elder Druid Promotion
- **Spell Mastery Progression:** Druids track total spells cast across combat, support, and peaceful magic (`100+` display cap).
- **Optional Promotion at 60 Casts:** Hired Druids unlock a **Promote to Elder** button in their GUI once they reach 60 casts; unhired Druids have a chance to ascend naturally.
- **Elder Upgrades & Appearance:**
  - **24 Max Health** (`16 → 24`).
  - **3D Wooden Walking Cane:** Custom voxel wooden cane with a curved handle and moss collar (automatically hidden while casting, celebrating, eating, or invisible).
  - **Allay Companion:** Elder Druids summon a fluttering **Allay** companion while idle (protected from accidental item giving or duplication).
  - **Enhanced Support Magic:** `HEALING_LIGHT` splashes healing to up to 2 extra nearby injured allies, `NATURE_BLESSING` covers a wider radius and also buffs the owner, and peaceful crop blessing grows a `3×3` area.

### Militia Captain & Squad Polish
- **Optional Captain Promotion:** Hired Militia reaching 30+ kills now unlock a **Promote** button in their GUI instead of auto-promoting; unhired Militia have a chance to promote naturally. Kill counts above 100 display as `100+`.
- **Idle Squad Following:** Idle Militia naturally follow nearby idle Captains (capped at 4–5 followers per Captain).
- **Armor Layer Fix:** Automatically hides the Militia 3D outer coat when wearing a chestplate while preserving vanilla helmet alignment.
- **Ration Slot Icon:** Added a vanilla-style apple empty-slot sprite to the Militia Ration slot.

### Living Village Food Logistics
- **Ground Food Pickup:** Both Militia and Druids pick up safe dropped food from the ground (ignoring rotten flesh, spider eyes, poisonous potatoes, pufferfish, and chorus fruit).
- **Villager Resupply:** Adult **Farmers** (Bread) and **Butchers** (Cooked Meats) periodically toss food to nearby Militia and Druids running low on rations.

---

## Balance & Gameplay Tweaks
- **Druid Emergency Escape:** Reworked low-HP escape to be more responsive with tuned backward velocity, longer levitation, and invisibility ending cleanly at the apex.
- **Druid Wolf Count:** Reduced combat wolf summons to **2 wolves**.
- **Unified Militia Controls:** Removed redundant Shift+Right-Click emerald, forced dismount, and direct food feeding shortcuts in favor of the GUI.
- **Spawn Egg Textures:** Redesigned Militia and Druid spawn eggs into crisp `16×16` vanilla-style pixel art.

---

## Bug Fixes & Compatibility
- **Minecraft 26.4 / NeoForge 26.4 Support:** Ported client registries (`DependentDeferredRegister`), container slots (`Slot.Section`), GUI rendering (`GuiPipeline` & `EntityPortraitWidget`), and spawn egg registration to Minecraft `26.4.x` / NeoForge `26.4.1.5-beta`.
- **Multiplayer Ownership Security:** Switched Militia and Druid ownership checks to UUID-based `EntityReference` matching so offline or cross-dimension owners' units cannot be accessed, dismissed, looted, or bell-rallied by other players.
- **Mounted Cavalry Suffocation Fix:** Added 3-block headroom checks to bell rallies and horse mounting, plus automatic dismount protection if a mounted Militia starts suffocating in blocks.
- **NeoForge 26.3 Compatibility:** Removed unused `ModConfig.Type.LOCAL` registration that caused a `NoSuchFieldError` crash on older NeoForge `26.3.0.x` builds.
