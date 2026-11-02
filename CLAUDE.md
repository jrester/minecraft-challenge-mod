# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

A server-side-only Fabric mod ("challenge", GPL-3) that adds configurable challenges to a Minecraft dedicated server (hardcore, slay ender dragon/wither/warden, scrambled/random drops, etc.). Managed in-game via `/challenge config|start|stop|pause|resume`. Minecraft/Fabric versions and `mod_version` live in `gradle.properties`.

## Commands

- Build: `./gradlew build` (jar lands in `build/libs/`, same as CI)
- Run a dev server: `./gradlew runServer` (Loom task; working dir is `run/`)
- Format: `nix fmt` (google-java-format plus misc hooks via pre-commit), or enter the dev shell with `nix develop`
- There are no tests.

Requires Java 25 (compile release 25, JDK 25 in CI).

## Architecture

Entry point is `com.challenge.ChallengeMod` (`server` entrypoint in `fabric.mod.json`, `DedicatedServerModInitializer`). On `SERVER_STARTED` it instantiates every challenge, injects the `MinecraftServer` and a finished-callback via setters (challenges deliberately have no constructors), and adds them to a `ChallengeCollection`.

The layers, from vanilla up:

1. **Mixins** (`mixin/`, registered in `src/main/resources/challenge.mixins.json`): inject into vanilla classes and do nothing but fire custom events. Adding a mixin requires adding its class name to `challenge.mixins.json`.
2. **Events** (`events/`): Fabric `EventFactory.createArrayBacked` events fired by the mixins. Callbacks return `true` to mark the event consumed (which usually makes the mixin cancel vanilla behavior, e.g. suppress the default loot drop).
3. **Challenges** (`challenges/`): extend `BaseChallenge`. Lifecycle is enabled (selected in config) vs. active (challenge running). `registerEventHandlers()` is called lazily on first `start()` and only once per instance; since Fabric events cannot be unregistered, every handler must first check `this.isActive()`. Abstract intermediates (`AbstractMobDropsChallenge`, `AbstractBlockDropsChallenge`, `AbstractMobsOnDamageChallenge`) hold the event wiring; concrete subclasses only supply the replacement item/mob. Win/lose challenges call `challengeFinished(success)`, which stops the whole run through the callback.

**Config UI**: `ChallengeCollection` implements vanilla `Container` and backs a `GENERIC_9x6` chest menu (`ChallengeConfigManager` / `ChallengeSlot`). Each slot shows a challenge's indicator `ItemStack` (`getIndicatorItemStack()`, green/enchanted = enabled); clicking a slot goes through `removeItem` and toggles the challenge. There is no client code and no config file.

**Randomizer vs. Scrambler** (`utils/`): both wrap a `Selector<T>` (`CategorizedItemSelector` for items, `MobSelector` for mobs). `Randomizer` picks a fresh random element each call; `Scrambler` derives a deterministic modifier per player so the same input always maps to the same output for that player. This distinction is user-facing (see README) and mirrored in the challenge class names.

**Timer**: `ChallengeTimeController` tracks elapsed time and displays it to players; `ChallengeMod` starts/pauses/stops it alongside the challenges.

## Gotchas

- The `/challenge` command registration needs a `.requires(...)` permission check; removing it breaks mod init on the prod server (see comment in `ChallengeMod`). It requires `COMMANDS_GAMEMASTER`, so only ops see the command. The dev server in `run/` runs with `online-mode=false`, where players get offline UUIDs that don't match `ops.json` entries from online mode; `op <name>` in the server console fixes it.
- `fabric.mod.json` has `"${version}"` expanded by `processResources` from `mod_version` in `gradle.properties`; bump the version there.
- `remappedSrc/` and `bin/` are build leftovers, not sources; the real code is only under `src/main/java`.
