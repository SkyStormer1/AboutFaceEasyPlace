package com.skystormer.aboutfaceeasyplace.test;

import net.fabricmc.api.ClientModInitializer;
//? if <26.4
import net.minecraft.SharedConstants;

/**
 * MaLiLib turns on Minecraft's IS_RUNNING_IN_IDE in any development environment, and the stricter
 * render checks that brings crash the test client on some graphics drivers. Test runs only.
 */
public class NotIde implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // 26.4 has no such switch.
        //? if <26.4
        SharedConstants.IS_RUNNING_IN_IDE = false;
    }
}
