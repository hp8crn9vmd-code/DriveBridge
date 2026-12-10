package com.headswap.desk.virtualguest;
import java.nio.file.*;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;

public final class GuestArm64FirstBootTest {
    private static int count;
    private static void pass(String name){count++;System.out.println("PASS "+name);}
    private interface Check{void run() throws Exception;}
    private static void reject(String name,Check c) throws Exception{
        try{c.run();}catch(IOException expected){pass(name);return;}
        throw new AssertionError("Accepted "+name);
    }
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("dbboot").toRealPath();
        try {
            Path files=Files.createDirectory(root.resolve("files"));
            Path cache=Files.createDirectory(root.resolve("cache"));
            Path seed=files.resolve("seed");
            Files.writeString(seed,"abc");
            String sha="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
            GuestArm64FirstBoot.verify(files,"seed",3,sha);pass("exact digest");
            reject("wrong size",()->GuestArm64FirstBoot.verify(files,"seed",4,sha));
            reject("wrong digest",()->GuestArm64FirstBoot.verify(files,"seed",3,"0".repeat(64)));
            Files.createSymbolicLink(files.resolve("link"),seed);
            reject("symlink input",()->GuestArm64FirstBoot.verify(files,"link",3,sha));
            reject("path traversal",()->GuestArm64FirstBoot.verify(files,"../files/seed",3,sha));
            reject("missing pinned inputs",()->GuestArm64FirstBoot.verifiedArguments(files,cache));
            String[] plan=GuestArm64FirstBoot.arguments(files,cache);
            var list=Arrays.asList(plan);
            if(!list.contains("2048") || !list.contains("cortex-a76") || !list.contains("virt,gic-version=3,highmem=off") || !list.contains("qube-qge") || !list.contains("tcg,thread=multi"))throw new AssertionError();
            pass("fixed ARM64 baseline");
            if(!list.contains("if=pflash,unit=0,format=raw,readonly=on,file="+files.resolve("uefi-code.fd")) || !list.contains("if=pflash,unit=1,format=raw,file="+files.resolve("uefi-vars.fd")))throw new AssertionError();
            pass("separate firmware code and variable store");
            if(!list.contains("-nic") || !list.contains("none") || list.contains("-vnc") || list.contains("-virtfs") || list.contains("-fsdev") || !list.contains("unix:"+cache.resolve("qmp.sock")+",server=on,wait=off"))throw new AssertionError();
            pass("private socket and no network or host share");
            if(!list.contains("-S"))throw new AssertionError("Guest CPUs must remain paused until QMP verification");
            pass("controlled initial CPU start");
            if(!list.contains("virtio-serial-pci,id=dbserial") ||
               !list.contains("null,id=dbguestconsole") ||
               !list.contains("virtconsole,bus=dbserial.0,nr=0,chardev=dbguestconsole") ||
               !list.contains("file,id=dbguestlog,path="+cache.resolve("guest-android-logcat.log")) ||
               !list.contains("virtconsole,bus=dbserial.0,nr=1,chardev=dbguestlog"))
                throw new AssertionError("Expected private hvc0/hvc1 ports");
            pass("private guest console ports");
            Files.createFile(cache.resolve("guest-android-logcat.log"));
            reject("stale Android log endpoint",()->GuestArm64FirstBoot.arguments(files,cache));
            Files.delete(cache.resolve("guest-android-logcat.log"));

            var diagnostic=Arrays.asList(GuestArm64FirstBoot.diagnosticArguments(files,cache));
            if(!diagnostic.contains("virt,gic-version=3,highmem=on") ||
                    !diagnostic.get(diagnostic.indexOf("-smp")+1).equals("4") ||
                    !diagnostic.get(diagnostic.indexOf("-m")+1).equals("4096") ||
                    !diagnostic.contains("tcg,thread=multi,tb-size=512") ||
                    !diagnostic.contains("-S") ||
                    !diagnostic.get(diagnostic.indexOf("-nic")+1).equals("none"))
                throw new AssertionError("Invalid diagnostic profile");
            if(!list.get(list.indexOf("-smp")+1).equals("2") ||
                    !list.get(list.indexOf("-m")+1).equals("2048"))
                throw new AssertionError("Baseline changed");
            pass("explicit diagnostic profile preserves baseline");
            if(!list.get(list.indexOf("-accel")+1).equals("tcg,thread=multi"))throw new AssertionError("Phone baseline changed");
            pass("diagnostic translation-cache experiment isolated from baseline");
            Files.createFile(cache.resolve("qmp.sock"));
            reject("stale socket",()->GuestArm64FirstBoot.arguments(files,cache));
            Files.delete(cache.resolve("qmp.sock"));
            Files.createFile(files.resolve("guest-uart.log"));
            reject("existing serial file",()->GuestArm64FirstBoot.arguments(files,cache));
            Path bad=Files.createDirectory(root.resolve("bad,path"));
            reject("comma in argument path",()->GuestArm64FirstBoot.arguments(files,bad));
            System.out.println("GUEST_ARM64_FIRST_BOOT_CONTRACTS "+count+"/17");
            if(count!=17)throw new AssertionError(count);
        }finally{
            try(var paths=Files.walk(root)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
