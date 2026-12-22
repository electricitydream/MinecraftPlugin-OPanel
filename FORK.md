# OPanel fork

This repository is a fork of [opanel-mc/opanel](https://github.com/opanel-mc/opanel) maintained by ElectricityDream.

## Additions

- Velocity 4 proxy platform support (with the `aaa-opanel-bootstrap` companion plugin that loads OPanel first)
- Redis-backed cluster management (hub + sub-server nodes, MCP hub endpoint)
- Integrations sidebar (LuckPerms, Spark, Plan, LiteBans)
- Automated pre-releases published from every main-branch build

## Releases

Fork versions stay one patch above the corresponding upstream version (for example upstream `2.3.0-pre4` becomes `2.3.1-pre4`) and are published as GitHub pre-releases.
