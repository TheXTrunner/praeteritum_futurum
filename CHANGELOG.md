# Changelog

All notable changes to Praeteritum Futurum will be documented in this file.

## [0.1.2] - 2026-11-15

### Added
- **Piston-compatible Machine Framework:** pistons can push the machine and sticky pistons can pull it while preserving modules, internal inventory, and public/private settings. Also works with slime/honey blocks. See [piston test scenarios](docs/PISTON_TEST_SCENARIOS.md) and [troubleshooting notes](docs/PISTON_TROUBLESHOOTING.md).
- **Public/Private toggle** for anti-grief protection: set a machine to private to prevent other players from using or interacting with it. Private machines are also protected from piston movement, blocking all pistons (including the owner's own).
- **Blueprint system for copying machine configurations**
- Blacklist mode for Filter Module
- **Brewing Module** for automated potion brewing
  - Custom recipe map for fast brewing stand lookups
  - Ingredient slot limit of 1 item for proper brewing ingredient queuing
- **Cartography Module** for using cartography table recipes
- **Anvil Module** for using anvil recipes with text input UI
- **Module API** for third-party module development
  - Public constructors and interfaces for creating custom modules
  - Network packet system for client-server synchronization
  - See [Module API Guide](docs/MODULE-API-GUIDE.md) for getting started
- **Title screen splash texts** for the mod loader main screen
- **Config system** added for runtime-tunable mod settings (Config-driven structure spawn rate is read on world creation only)
  - IO transfer tick rate configuration
  - Yool rotation toggle configuration
  - Anvil Module max repair cost: override the "Too Expensive" limit (0 = no limit)

### Changed
- SlotMode enum extended for new module types
- Various internal logic improvements to machine and module behavior

### Deferred
- **Block Manipulator Module** has been deferred to post-0.1.2 for continued development
  - The module is fully implemented locally but held back from this release
  - Will be included in a future release (0.1.3+)

## [0.1.1] - 2025-XX-XX

### Added
- Machine Framework block entity with 27-slot modular grid
- Inventory Module for internal item storage
- IO Module with directional input/output configuration
- Filter Module with whitelist/blacklist mode
- Smelting, Stonecutter, Composter, and Grindstone processing modules
- Blueprint system for copying machine configurations
- Anomaly Compass for locating Ruined Outpost structures
- Salvage Cutter and Yool wrench tools
- Config-driven structure spawn rate
- IO transfer tick rate configuration
- Yool rotation toggle configuration

### Changed
- Improved code quality with named constants and proper imports
- Added packet validation with distance checks for security
- Enhanced CI/CD pipeline with build artifacts and automated releases
- Resolved license inconsistency (now MIT)

### Fixed
- Deprecated API usage in block rotation
- Inline developer comments cleaned up
