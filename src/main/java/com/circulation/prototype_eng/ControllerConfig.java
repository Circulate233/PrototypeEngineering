package com.circulation.prototype_eng;

import net.minecraftforge.common.config.Configuration;

import java.io.File;

/**
 * Server default for ordinary controllers without an explicit network requirement.
 */
public final class ControllerConfig {
    private static boolean defaultRequiresNetwork;

    private static boolean probeParallelController = true;
    private static boolean probeDecimalProgress = true;

    private ControllerConfig() {
    }

    public static void load(File directory) {
        var config = new Configuration(new File(directory, Tags.MOD_ID + "/controllers.cfg"));
        config.load();
        defaultRequiresNetwork = config.getBoolean("defaultRequiresNetwork", "network", false,
            "Require a logical team network for ordinary controllers unless their declaration overrides it.");
        probeParallelController = config.getBoolean("showParallelController", "probe", true, "Display parallel controller settings.");
        probeDecimalProgress = config.getBoolean("decimalProgress", "probe", true, "Show two decimal places for recipes lasting at least a minute.");
        if (config.hasChanged()) config.save();
    }

    public static boolean probeParallelController() {
        return probeParallelController;
    }

    public static boolean probeDecimalProgress() {
        return probeDecimalProgress;
    }

    public static boolean defaultRequiresNetwork() {
        return defaultRequiresNetwork;
    }
}
