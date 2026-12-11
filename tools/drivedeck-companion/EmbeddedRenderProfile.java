package ru.drivedeck.headswap;

import com.headswap.desk.shared.DesktopRenderPolicy;

/** Geometry for the surface consumer. Correction applies only to a package the host selected
 * explicitly; no application is corrected by name, including on older hosts. */
public final class EmbeddedRenderProfile {
    private EmbeddedRenderProfile() {}

    public static final class Geometry {
        public final int width, height, density, parentDensity;
        public final double requestedScale, effectiveScale;
        Geometry(int width, int height, int density, int parentDensity, double requestedScale, double effectiveScale) {
            this.width = width; this.height = height; this.density = density;
            this.parentDensity = parentDensity;
            this.requestedScale = requestedScale; this.effectiveScale = effectiveScale;
        }
        public boolean sameAs(Geometry other) {
            return other != null && width == other.width && height == other.height && density == other.density;
        }
    }

    public static boolean corrected(String pkg, boolean hostFlag, boolean exactPackageConfig) {
        return pkg != null && !pkg.isEmpty() && hostFlag && exactPackageConfig;
    }

    public static Geometry configured(int width, int height, int parentDpi, boolean correctThisPackage) {
        int[] pixels = DesktopRenderPolicy.geometry(width, height, parentDpi, correctThisPackage);
        double scale = pixels[0] / (double) Math.max(128, width);
        return new Geometry(pixels[0], pixels[1], pixels[2], parentDpi, scale, scale);
    }

    /** Hosts without a render configuration endpoint: the pane's own size and DPI, unscaled. */
    public static Geometry geometry(boolean extendedGeometrySupported,
                                    int layoutWidth, int layoutHeight, int parentDensity, int baseDensity) {
        int maximumWidth = extendedGeometrySupported ? 1920 : 1600;
        int maximumHeight = extendedGeometrySupported ? 1080 : 900;
        int minimumDensity = extendedGeometrySupported ? 96 : 120;
        int maximumDensity = extendedGeometrySupported ? 640 : 320;
        if (layoutWidth <= 0 || layoutHeight <= 0 || layoutWidth > maximumWidth || layoutHeight > maximumHeight
                || parentDensity < minimumDensity || parentDensity > maximumDensity
                || baseDensity < minimumDensity || baseDensity > maximumDensity) {
            throw new IllegalArgumentException(extendedGeometrySupported
                    ? "Window dimensions or DPI out of range: up to 1920×1080, 96 to 640 DPI"
                    : "Update HeadSwap for this window size or DPI (older version: up to 1600×900, 120–320 DPI)");
        }
        int width = Math.max(128, layoutWidth);
        int height = Math.max(128, layoutHeight);
        return new Geometry(width, height, baseDensity, parentDensity, 1, 1);
    }
}
