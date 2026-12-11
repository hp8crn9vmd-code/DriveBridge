package com.headswap.desk;

import com.headswap.desk.dex.ManualAccessLauncher;

/** Shell entry point in the HSD installation. */
public final class Activate {
    private Activate() {}

    public static void main(String[] args) {
        ManualAccessLauncher.main(args);
    }
}
