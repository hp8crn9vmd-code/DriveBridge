package ru.drivedeck.headswap;

/** Tests visual invariants, not one particular display/slot split. */
public final class EmbeddedRenderProfileTest {
    private static void check(boolean condition) { if (!condition) throw new AssertionError(); }
    private static void near(double actual, double expected, double tolerance) {
        if (Math.abs(actual - expected) > tolerance) throw new AssertionError(actual + " != " + expected);
    }
    private static void rejects(Runnable operation) {
        try { operation.run(); throw new AssertionError("Unsupported geometry was silently accepted"); }
        catch (IllegalArgumentException expected) { }
    }
    private static EmbeddedRenderProfile.Geometry legacy(int w, int h, int parent, int base) {
        return EmbeddedRenderProfile.geometry(true, w, h, parent, base);
    }
    public static void main(String[] args) {
        for (String app : new String[]{"example.maps", "example.music", "example.any"}) {
            for (int dpi : new int[]{96, 128, 160, 200, 320, 640}) {
                EmbeddedRenderProfile.Geometry normal = EmbeddedRenderProfile.configured(600, 400, dpi,
                    EmbeddedRenderProfile.corrected(app, false, true));
                check(normal.width == 600 && normal.height == 400 && normal.density == dpi);
                EmbeddedRenderProfile.Geometry selected = EmbeddedRenderProfile.configured(600, 400, dpi,
                    EmbeddedRenderProfile.corrected(app, true, true));
                near(selected.width / (double) selected.density, 600. / dpi, .01);
                if (dpi < 320) check(selected.width > normal.width);
            }
            // Without a package-specific host answer no application is corrected by name.
            check(!EmbeddedRenderProfile.corrected(app, true, false));
        }
        check(!EmbeddedRenderProfile.corrected("", true, true));
        check(!EmbeddedRenderProfile.corrected(null, true, true));
        check(EmbeddedRenderProfile.configured(600,400,160,true).width == 1200);
        // Hosts without the render configuration endpoint get the pane's own size and DPI, unscaled.
        for (int parent : new int[]{96,128,160,200,320,640}) {
            EmbeddedRenderProfile.Geometry g = legacy(1000,600,parent,parent);
            check(g.width == 1000 && g.height == 600 && g.density == parent && g.parentDensity == parent);
            check(g.requestedScale == 1 && g.effectiveScale == 1);
        }
        EmbeddedRenderProfile.Geometry pane = legacy(1022,876,200,170);
        check(pane.width == 1022 && pane.height == 876 && pane.density == 170);
        // Repeated resize/resume never compounds.
        for (int i=0;i<100;i++) check(legacy(1022,876,200,170).sameAs(pane));
        EmbeddedRenderProfile.Geometry basic = EmbeddedRenderProfile.geometry(false,1022,876,160,136);
        check(basic.width == 1022 && basic.height == 876 && basic.density == 136);
        check(legacy(80,480,128,128).width == 128);
        for (int[] bad : new int[][]{{1921,1080,160},{1920,1081,160},{1280,720,95},{1280,720,641},
                {0,720,160},{1280,0,160},{Integer.MAX_VALUE,720,160}}) {
            rejects(() -> legacy(bad[0],bad[1],bad[2],160));
        }
        rejects(() -> legacy(1280,720,160,95));
        rejects(() -> legacy(1280,720,160,641));
        for (int[] bad : new int[][]{{1920,900,160},{1600,1080,160},{1280,720,96},{1280,720,640}}) {
            rejects(() -> EmbeddedRenderProfile.geometry(false,bad[0],bad[1],bad[2],160));
        }
        System.out.println("EmbeddedRenderProfile: selected-package correction, unscaled legacy panes, bounds PASS");
    }
}
