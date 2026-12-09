package com.headswap.desk.virtualguest;

public final class GuestFrameHeaderTest {
    static int n;
    static void pass(String name){ n++; System.out.println("PASS "+name); }
    static void reject(String name, Runnable r){
        try { r.run(); } catch(IllegalArgumentException expected){pass(name);return;}
        throw new AssertionError("Accepted "+name);
    }
    public static void main(String[] args){
        if(GuestFrameHeader.hasFrame(0) || !GuestFrameHeader.hasFrame(1)) throw new AssertionError();
        pass("exact status values");
        reject("unknown status",()->GuestFrameHeader.hasFrame(2));
        GuestFrameHeader.validate(0,1,1280,800,5120,4096000L);
        GuestFrameHeader.validate(1,2,2048,2048,8192,16777216L);
        pass("valid native dimensions and maximum frame");
        reject("stale sequence",()->GuestFrameHeader.validate(4,4,1,1,4,4));
        reject("decreasing sequence",()->GuestFrameHeader.validate(4,3,1,1,4,4));
        reject("negative previous sequence",()->GuestFrameHeader.validate(-1,1,1,1,4,4));
        reject("zero dimension",()->GuestFrameHeader.validate(0,1,0,1,0,0));
        reject("oversized dimension",()->GuestFrameHeader.validate(0,1,2049,1,8196,8196));
        reject("padded or wrong stride",()->GuestFrameHeader.validate(0,1,1,1,8,8));
        reject("truncated buffer",()->GuestFrameHeader.validate(0,1,1280,800,5120,4095999L));
        reject("oversized buffer",()->GuestFrameHeader.validate(0,1,2048,2048,8192,16777217L));
        reject("overflow attempt",()->GuestFrameHeader.validate(0,1,Integer.MAX_VALUE,Integer.MAX_VALUE,-4,4));
        GuestFrameHeader.validate(4,4,1,1,4,4,true);
        pass("explicit current frame");
        reject("current frame request cannot rewind",()->GuestFrameHeader.validate(4,3,1,1,4,4,true));
        reject("current frame request rejects zero sequence",()->GuestFrameHeader.validate(0,0,1,1,4,4,true));
        System.out.println("GUEST_FRAME_HEADER_TESTS "+n+"/15");
        if(n!=15)throw new AssertionError(n);
    }
}
