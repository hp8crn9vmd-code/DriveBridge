package com.headswap.desk.virtualguest;

/** Strict, independently testable envelope for the read-only QGE LAB pixel buffer. */
public final class GuestFrameHeader {
    private GuestFrameHeader() {}
    public static boolean hasFrame(int status) {
        if(status != 0 && status != 1) throw new IllegalArgumentException("Unknown frame status");
        return status == 1;
    }
    public static void validate(long previous,long next,int width,int height,int stride,long bytes) {
        validate(previous, next, width, height, stride, bytes, false);
    }
    public static void validate(long previous,long next,int width,int height,int stride,long bytes,
                                boolean includeCurrent) {
        if(previous < 0 || next <= 0 || next < previous || (!includeCurrent && next == previous) ||
           width < 1 || width > 2048 ||
           height < 1 || height > 2048 || stride != (long)width*4L ||
           bytes != (long)stride*height || bytes > 16L*1024*1024)
            throw new IllegalArgumentException("Invalid QGE frame envelope");
    }
}
