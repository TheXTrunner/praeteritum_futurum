package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.IConfigurableModule;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFamily;

/**
 * Base class for logistics-family modules that provide utility through item, block, entity, signal,
 * or other world interaction. Logistics modules can have very different workflows, so this class
 * does not prescribe a common processing or routing model. It marks the module family and implements
 * {@link IConfigurableModule}; shared overlay and machine-grid behavior comes from
 * {@link GridModuleBase}.
 */
public abstract class LogisticsModuleItem extends GridModuleBase implements IConfigurableModule {
    /** Returns the family used to classify this module in shared module workflows.
     *
     * @return {@link ModuleFamily#LOGISTICS}
     */
    @Override
    public ModuleFamily getModuleFamily() {
        return ModuleFamily.LOGISTICS;
    }

    /**
     * Constructs a LogisticsModuleItem with the given properties.
     *
     * @param properties The item properties (stack size, rarity, etc.)
     */
    public LogisticsModuleItem(Properties properties) {
        super(properties);
    }
}