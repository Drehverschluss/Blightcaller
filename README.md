<p align="center">
  <img src="docs/images/0.1.0/00-banner.png" alt="Blightcaller (RPG Series Plus)">
</p>

# Blightcaller (RPG Series Plus)

Blightcaller (RPG Series Plus) is a curse class of the soul school for Spell Engine and the RPG Series: eight spells that deal damage over time, weaken enemies and let curses move on from enemy to enemy, with its own robes from tier 1 to 4, wands, grimoires and a spell book.

Version 0.2.0 gives the class its own look and sound: a sign for every curse on the mob, short moments, own sounds and quiet effects on the tier 4 robes. No values have changed since the first version. Bug reports and feedback are welcome on the [issue tracker](https://github.com/Drehverschluss/Blightcaller/issues).

Blightcaller is a standalone class mod for Spell Engine and the RPG Series by Daedelus, not an addon for Wizards, and it does not need Wizards. It is not made by or affiliated with the original author.

- Minecraft 1.21.1 / NeoForge
- Install it on both client and server.

<p align="center">
  <img src="docs/images/0.2.0/01-kampfbild.png" alt="A Blightcaller in battle">
</p>

## Looks and sound

- **One sign per curse on the mob**: Soulburn lets sculk souls rise, Soul Rot drips and smokes, Enfeeble circles the head with runes, Gravebind holds with chains, Soul Rend tears off pale shreds and Pestilence clouds the legs with spores. You can tell every curse apart without the icons.
- **Moments**: Last Rites pulls the curses into its targets and bursts with their signs over a ritual circle of hex embers, a ring of hex embers closes above the icons at curse level 3, Pestilence sends a spore swarm to the next carrier, and cursed enemies shed the signs of their curses when they die.
- **Own sounds**: every spell has its own sounds while it is cast and when it is released, and the Last Rites burst, curse level 3, Enfeeble, the Pestilence jump and the death of a cursed enemy have sounds of their own, all layered from vanilla sounds and with their own subtitles.
- **Casting** shows small particles at the tip of the wand or grimoire, and the tier 4 robes have quiet effects: the Blightspore Robe sheds spores, the brow eye of the Hexbinder Robe glows brighter while your curses lie on enemies nearby.

<p align="center">
  <img src="docs/images/0.2.0/15-zeichen-je-fluch.png" alt="One sign per curse on the mob">
</p>

## Required

- [Spell Engine](https://www.curseforge.com/minecraft/mc-mods/spell-engine)
- [Spell Power Attributes](https://www.curseforge.com/minecraft/mc-mods/spell-power)
- [Runes](https://www.curseforge.com/minecraft/mc-mods/rune-crafting)
- [Armor Model API](https://www.curseforge.com/minecraft/mc-mods/armor-model-api)

## Recommended

- [RunelessRPG](https://www.curseforge.com/minecraft/mc-mods/runelessrpg) – cast with mana instead of Soul Runes
- [Better Combat](https://www.curseforge.com/minecraft/mc-mods/better-combat-by-daedelus) – proper attacks with the wands

## Optional

- [Skill Tree (RPG Series)](https://www.curseforge.com/minecraft/mc-mods/skill-tree) – the Blightcaller branch in the Class Skills tab and Hex Bolt and Blight Burst nodes in the Weapon Skills tab
- [Curios API](https://www.curseforge.com/minecraft/mc-mods/curios) – rings, amulets and relics
- [Jade](https://www.curseforge.com/minecraft/mc-mods/jade) – curse level and every curse with its remaining time when you look at a mob
- [Health Bars](https://www.curseforge.com/minecraft/mc-mods/health-bars) – a row of curses with their seconds at the health bar box
- [BetterEnd: New Dawn](https://www.curseforge.com/minecraft/mc-mods/betterend-neoforge) – the Dragonbone Blight Wand and Grimoire of tier 4
- [Wizards (RPG Series)](https://www.curseforge.com/minecraft/mc-mods/wizards) – Blightcaller offers at the Wizard Merchant

## Configuration and customization

- Curses, Pestilence, Soul Migration, merchant offers and the skill tree options are in `blightcaller-server.toml`; robes, weapons and jewelry in `config/blightcaller/`; spell values in the spell files (datapack).
- Every player can change what they see in `blightcaller-client.toml` or the mod's config screen, among others the new options `casting.weapon_particles`, `moments.death_rot`, `robes.blightspore_spores` and `robes.hexbinder_eye`.
- Blightcaller's own particles (`blightcaller:rot_smoke`, `rot_drip`, `spore`, `hex_ember`, `rune`, `soul_shred` and more) can be used in spell files and with `/particle`, with their own colour, size and glow.
- Its sounds are built from vanilla sounds in `sounds.json` and layered in `sound_layers.json`; resource packs can change both.

Details are in the [wiki](https://github.com/Drehverschluss/Blightcaller/wiki), especially [Configuration](https://github.com/Drehverschluss/Blightcaller/wiki/Configuration) and [Particles and sounds](https://github.com/Drehverschluss/Blightcaller/wiki/Particles-and-Sounds).

## Links

- Wiki: https://github.com/Drehverschluss/Blightcaller/wiki
- Issues: https://github.com/Drehverschluss/Blightcaller/issues
- CurseForge: https://www.curseforge.com/minecraft/mc-mods/blightcaller-rpg-series-plus

## License

MIT, see [LICENSE](LICENSE). Credits for dependencies and integrations are in [CREDITS.md](CREDITS.md).
