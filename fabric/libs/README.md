# fabric/libs (compile-only, not committed)

The weapon code compiles against Player Animation Library. Its jars are not on a Maven repo we use, so they sit here
locally and are git-ignored (mochafloats has no stated license, so they are not redistributed):

- `PlayerAnimationLibMerged-1.2.8+mc.26.1.jar` — from Modrinth (or `D:\ModrinthData\profiles\Voxyris (1)\mods\`)
- `mochafloats-5.0.0.jar`, `services-1.2.8.jar` — nested inside that jar under `META-INF/jars/` (unzip them out)

They are never bundled: the modpack installs PAL itself.
