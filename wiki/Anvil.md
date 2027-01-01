# Anvil Module

![anvil-module.png](images/anvil-module.png)

The Anvil Module applies vanilla anvil operations to items in linked Inventory Modules. It supports repairs, renaming, and compatible enchantment combinations.

## Inventory and XP links

- Configure one or more adjacent Inventory Modules as `INPUT` for the items being combined.
- Configure an adjacent Inventory Module as `OUTPUT` for the result.
- Configure an adjacent Tank Module as `INPUT` to provide experience fluid. Adjacent compatible Tanks form one shared bank, so the Anvil can draw from their combined stored XP.

![anvil-tank.png](images/anvil-tank.png)

The Anvil charges the exact level cost calculated by Minecraft's 1.21.1 `AnvilMenu`, at **20 mB of experience fluid per level**. This is the operation's XP price, separate from the item's accumulated prior-work `REPAIR_COST`. By default, the vanilla `Too Expensive!` cost ceiling is bypassed, but the full calculated price must still be available in the linked Tank bank. The machine's `AnvilMaxRepairCost` setting can impose a separate repair-cost threshold when configured above zero.

If the Tank bank cannot cover the full XP price, or the result cannot fit in a configured output Inventory Module, the Anvil leaves its inputs and XP unchanged and waits. It does not partially charge for an operation that cannot complete.

A boundary Observer pulses when an Anvil operation completes successfully. Insufficient Tank XP, blocked output, or an invalid operation does not pulse it.

See [[Tank]] for fluid bank behavior, capacity, and XP-fluid interoperability.