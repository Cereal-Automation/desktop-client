# What can the client read about the machine's memory on each OS?

Research for [#401](https://github.com/Cereal-Automation/desktop-client/issues/401), part of the map [#399](https://github.com/Cereal-Automation/desktop-client/issues/399).
Measured 2026-12-26 on an Apple Silicon Mac (24 GiB, 12 cores, Darwin 25.6.0) in normal use.

## Answer

- **Installed RAM and CPU count support a limit on every OS.** Both are stable values from the JDK.
- **"Free memory" from the JDK supports a reacting limit only on Windows.** There it means "available". On macOS and Linux it leaves out reclaimable file cache, so it reads far too low on a healthy machine.
- **A reacting limit is still possible without a new dependency**, using a different source on two of the three: `/proc/meminfo` `MemAvailable` on Linux (a file read) and the kernel's pressure values on macOS (through JNA, which we already ship). That is three OS-specific signals with different meanings, not one number.
- **`com.sun.management.OperatingSystemMXBean` is not in our packaged runtime today.** Our `modules(...)` list lacks `jdk.management`. Using the bean needs that one line; the image grows by less than 0.2 MB. It would work in `./gradlew run`, which uses a full JDK, and fail only in the packaged app.
- **ProGuard needs no new rule** for the bean, as far as a small probe with our rule files shows.

Which formula to use is ticket #403; this file does not choose one.

## Per OS

"Bean" is `com.sun.management.OperatingSystemMXBean` in JDK 21.

| | macOS | Windows | Linux |
|---|---|---|---|
| `getTotalMemorySize` | `sysctl hw.memsize`: installed RAM [1] | `ullTotalPhys`: RAM the OS can use, can be a little under installed [2][5] | `_SC_PHYS_PAGES` (`MemTotal`, RAM minus kernel reservations), or the cgroup limit if set [1][3][8] |
| `getFreeMemorySize` | `free_count` × page size [1]: free + speculative pages [6] | `ullAvailPhys` [2]: standby + free + zero lists [4] | `_SC_AVPHYS_PAGES` [1] = `sysinfo.freeram` [9] = `MemFree` |
| Does "free" include reclaimable cache? | **No**, apart from speculative pages | **Yes** (standby list) | **No.** With a cgroup limit it is `limit - memory.current`, and that usage also counts cache [3][10] |
| `getTotal/FreeSwapSpaceSize` | `vm.swapusage`; the total is what is allocated now, since swap grows on demand | Not swap: `ullTotalPageFile` / `ullAvailPageFile`, the commit limit and what this process can still commit [2][4] | `sysinfo` swap, or the cgroup swap limit [1][3] |
| Better "available" value | No single official number. `kern.memorystatus_level` (percent) or a sum from `host_statistics64` | The bean's value is already it | `MemAvailable`: "how much memory is available for starting new applications, without swapping" [8] |
| Memory pressure | `kern.memorystatus_vm_pressure_level`: 1 normal, 2 warning, 4 critical [7] | `CreateMemoryResourceNotification` (low / high) [11]. JNA, not in the JDK | `/proc/pressure/memory` (PSI) [12], when the kernel has it enabled |
| `availableProcessors()` | logical CPUs (`HW_NCPU`): performance and efficiency cores alike [13] | logical CPUs. By default limited to one processor group, which matters above 64 [13] | CPUs in the affinity mask, or the cgroup CPU quota [13] |
| Needs `jdk.management`? | total, free | total, free | No: `/proc/meminfo` has everything |

`availableProcessors()` is in `java.base` and always works.

### How far to trust each value

- **Installed RAM: high.** It does not change while the app runs. "8 GB" on Windows and Linux can read slightly below 8 GiB, so compare with a margin, not with equality.
- **CPU count: high**, but it says nothing about core speed or current load.
- **macOS free: do not use.** In the 45-second run it moved between 0.10 and 1.20 GiB on a 24 GiB Mac while the kernel reported normal pressure throughout. A limit based on it would hold back nearly every Chrome.
- **macOS percentage: coarse and undocumented.** `kern.memorystatus_level` is the kernel's available page count over total pages [7], and is what `memory_pressure` prints as "free percentage". It read 57% while about 11.8 GiB of swap was in use. The pressure level is the clearer stop signal and it does react: it was 1 for the whole 45-second run (level 42–65%, 5–9 GiB in the compressor) and 2, warning, in a later reading (level 35%, about 10 GiB in the compressor). It only says "too much", not how much room is left. Apple documents the pressure event through Dispatch, not these sysctls; I found them only in the kernel source and in Apple's own tool.
- **Windows available: good for physical RAM**, but it ignores commit. Chrome can fail to allocate when the commit limit is reached even with RAM available, so `ullAvailPageFile` is worth reading next to it. (That consequence is my inference from the field definitions.)
- **Linux `MemAvailable`: good**, and explicitly an estimate. It is host-wide, so inside a container with a memory limit it is too high; there the bean's total respects the limit.
- **Every "available" value lags.** A Chrome that has just started has not reached its full size. Any reacting rule reads a value that does not yet include the Chromes it just allowed.

## Our runtime

- Toolchain: `jvmToolchain(21)`. CI builds with Zulu 21, patch not pinned (`.github/actions/setup-build-environment`).
- `cereal-client.gradle.kts` lists `java.compiler, java.instrument, java.management, java.naming, java.security.jgss, java.sql, jdk.httpserver, jdk.unsupported`. The Compose 1.13.0 plugin adds `java.base, java.desktop, java.logging, jdk.crypto.ec` [14]. No module in the resulting image pulls in `jdk.management`.
- Without it, `ManagementFactory.getOperatingSystemMXBean()` still returns a bean, but the plain `sun.management.BaseOperatingSystemImpl`, and touching the `com.sun.management` type throws `NoClassDefFoundError`. That is an `Error`, not a `RuntimeException`.
- ProGuard: the Compose plugin passes every jmod of the build JDK as `-libraryjars` [14], so `com.sun.management` resolves although `cereal-client.pro` names only two jmods. JDK classes are library classes and are not renamed.
- JNA 5.19.1 is already a dependency (Discord, `MacFileSwap`) with keep rules in `jna.pro`, which also cover new `Library` interfaces. `jna-platform` (ready-made Win32 and macOS bindings) and OSHI are not declared; both would be new dependencies.

## Checks

### 1. The bean in three runtimes

Temurin 21.0.9+10. `img-ours` is a `jlink` image with exactly our module list; `img-plus` adds `jdk.management`.

```
== FULL
Eclipse Adoptium 21.0.9+10-LTS Mac OS X aarch64
jdk.management present: true
availableProcessors: 12
bean class: com.sun.management.internal.OperatingSystemImpl
total: 24.00 GiB (25769803776)
free:  0.51 GiB (545275904)
swap total/free: 13.00 GiB (13958643712) / 1.50 GiB (1612316672)
== img-ours
Eclipse Adoptium 21.0.9+10-LTS Mac OS X aarch64
jdk.management present: false
availableProcessors: 12
bean class: sun.management.BaseOperatingSystemImpl
FAIL java.lang.NoClassDefFoundError: com/sun/management/OperatingSystemMXBean
== img-plus
Eclipse Adoptium 21.0.9+10-LTS Mac OS X aarch64
jdk.management present: true
availableProcessors: 12
bean class: com.sun.management.internal.OperatingSystemImpl
total: 24.00 GiB (25769803776)
free:  0.21 GiB (229277696)
swap total/free: 13.00 GiB (13958643712) / 1.50 GiB (1612316672)
== image size (KB)
83580	img-ours
83760	img-plus
== OS tools
Mach Virtual Memory Statistics: (page size of 16384 bytes)
Pages free:                                     4060.
Pages inactive:                               261005.
Pages speculative:                             10021.
Pages purgeable:                                  14.
File-backed pages:                            200480.
Pages occupied by compressor:                 665042.
The system has 25769803776 (1572864 pages with a page size of 16384).
System-wide memory free percentage: 35%
hw.memsize: 25769803776
hw.ncpu: 12
vm.swapusage: total = 13312.00M  used = 11774.38M  free = 1537.62M  (encrypted)
kern.memorystatus_level: 35
kern.memorystatus_vm_pressure_level: 2
```

The bean's total equals `hw.memsize`. Its free value tracks `Pages free` + `Pages speculative`; the commands ran one after another, so they do not match to the page.

### 2. macOS over 45 seconds, through JNA, on `img-ours`

This also shows that JNA reads these values without `jdk.management`. Another process was running Chrome measurements at the time, so the swings are real load.

```
jdk.management present: false, hw.memsize=25769803776
t_s  free_GiB  file+free+purgeable_GiB  compressor_GiB  level_%  pressure(1/2/4)
  0  0.32  3.82  5.10  63  1
  5  0.15  4.08  4.85  65  1
 10  0.60  4.73  5.88  59  1
 15  0.18  4.23  8.38  44  1
 20  0.19  4.02  8.72  42  1
 25  1.20  4.85  9.02  43  1
 30  1.01  4.56  8.67  44  1
 35  0.15  3.73  8.79  43  1
 40  0.10  3.75  8.66  43  1
 45  0.11  3.83  8.50  48  1
```

### 3. ProGuard

ProGuard 7.10.0 with all 13 of our rule files and every JDK jmod as library, run on `MemProbe` alone (moved to package `com.cereal`, so our `main` keep rule applies). Exit 0. The nested class was renamed to `MemProbe$a`; the bean calls survived. The output ran correctly on `img-plus` and failed on `img-ours` with the same `NoClassDefFoundError` as above.

### 4. Linux

No Linux JDK was available locally, so this checks the kernel values the JDK reads, not the bean. Docker Desktop VM, kernel 7.0.12-linuxkit, image `mysql:8.4`, no network.

| | No limit | `--memory 512m --cpus 2`, after writing and reading a 200 MB file |
|---|---|---|
| `MemTotal` | 24,569,884 kB | 24,569,884 kB (still the host) |
| `MemFree` | 20,826,620 kB | 20,611,780 kB |
| `MemAvailable` | 21,816,660 kB | 21,799,900 kB |
| `_SC_AVPHYS_PAGES` | 20,826,448 kB | 20,611,780 kB: `MemFree`, not `MemAvailable` |
| `memory.max` | `max` | 536,870,912 |
| `memory.current` | 4,198,400 | 210,063,360, of which 200,015,872 is file cache |

So under a limit the bean would call 200 MB of reclaimable cache "used".

## Not verified

- **Windows: nothing was run.** Everything about it comes from the JDK source and Microsoft's docs.
- **Linux: the bean itself was not run**, only its inputs. Not tried on a real desktop, with our AppImage, or under a systemd slice with a memory limit.
- **ProGuard on the real client jar.** Only a probe was processed; no release build was made.
- **Zulu 21.** The probe used Temurin 21; I expect the same because both build from OpenJDK 21.
- **Intel Mac.** Only Apple Silicon was measured.
- **macOS pressure level 4 was never seen**, and level 2 only once. How quickly the level changes was not measured. The meanings come from the source, and xnu `main` may differ from the kernel that ran here.
- **OSHI and `jna-platform`** were checked in the version catalog and `THIRD-PARTY.md`, not in the fully resolved dependency graph.

## Probe code

`MemProbe.java`:

```java
import java.lang.management.ManagementFactory;
public class MemProbe {
  static String gb(long b){ return String.format(java.util.Locale.ROOT,"%.2f GiB (%d)", b/1073741824.0, b); }
  public static void main(String[] a) throws Exception {
    System.out.println(System.getProperty("java.vendor")+" "+Runtime.version()+" "+System.getProperty("os.name")+" "+System.getProperty("os.arch"));
    System.out.println("jdk.management present: "+ModuleLayer.boot().findModule("jdk.management").isPresent());
    System.out.println("availableProcessors: "+Runtime.getRuntime().availableProcessors());
    var os = ManagementFactory.getOperatingSystemMXBean();
    System.out.println("bean class: "+os.getClass().getName());
    try { Sun.print(os); } catch (Throwable t) { System.out.println("FAIL "+t); }
  }
  static class Sun { static void print(Object os) {
      var s=(com.sun.management.OperatingSystemMXBean) os;
      System.out.println("total: "+gb(s.getTotalMemorySize()));
      System.out.println("free:  "+gb(s.getFreeMemorySize()));
      System.out.println("swap total/free: "+gb(s.getTotalSwapSpaceSize())+" / "+gb(s.getFreeSwapSpaceSize()));
  } }
}
```

`JnaProbe.java`:

```java
import com.sun.jna.*; import com.sun.jna.ptr.*;
public class JnaProbe {
  public interface C extends Library {
    int sysctlbyname(String n, Pointer out, LongByReference len, Pointer in, NativeLong inLen);
    int mach_host_self();
    int host_statistics64(int host, int flavor, Pointer info, IntByReference count);
  }
  static final C c = Native.load("c", C.class);
  static long ctl(String n){ var m=new Memory(8); m.clear(); var l=new LongByReference(8);
    if(c.sysctlbyname(n,m,l,null,new NativeLong(0))!=0) return -1; return l.getValue()==4? m.getInt(0): m.getLong(0); }
  public static void main(String[] a) throws Exception {
    int secs=Integer.parseInt(a[0]); long pg=ctl("hw.pagesize"); int host=c.mach_host_self();
    System.out.println("jdk.management present: "+ModuleLayer.boot().findModule("jdk.management").isPresent()+", hw.memsize="+ctl("hw.memsize"));
    System.out.println("t_s  free_GiB  file+free+purgeable_GiB  compressor_GiB  level_%  pressure(1/2/4)");
    for(int t=0;t<=secs;t+=5){
      var m=new Memory(256); m.clear(); var n=new IntByReference(38); // HOST_VM_INFO64=4, 38 ints (rev1)
      int r=c.host_statistics64(host,4,m,n); if(r!=0) throw new Error("kr="+r);
      long free=m.getInt(0)&0xffffffffL, purge=m.getInt(88)&0xffffffffL, spec=m.getInt(92)&0xffffffffL, comp=m.getInt(128)&0xffffffffL, ext=m.getInt(136)&0xffffffffL;
      double g=pg/1073741824.0;
      System.out.printf(java.util.Locale.ROOT,"%3d  %.2f  %.2f  %.2f  %d  %d%n",t,free*g,(free-spec+ext+purge)*g,comp*g,ctl("kern.memorystatus_level"),ctl("kern.memorystatus_vm_pressure_level"));
      if(t<secs) Thread.sleep(5000);
    }
  }
}
```

Images (`J` is the JDK 21 home):

```bash
OURS=java.base,java.desktop,java.logging,jdk.crypto.ec,java.compiler,java.instrument,java.management,java.naming,java.security.jgss,java.sql,jdk.httpserver,jdk.unsupported
$J/bin/jlink --add-modules $OURS --strip-debug --no-header-files --no-man-pages --output img-ours
$J/bin/jlink --add-modules $OURS,jdk.management --strip-debug --no-header-files --no-man-pages --output img-plus
```

The plugin also strips native commands and fonts; that does not affect which modules are present.

## Sources

JDK links are pinned to the tag of the JDK that ran the probe.

1. [Unix `OperatingSystemImpl.c`](https://github.com/adoptium/jdk21u/blob/jdk-21.0.9%2B10/src/jdk.management/unix/native/libmanagement_ext/OperatingSystemImpl.c)
2. [Windows `OperatingSystemImpl.c`](https://github.com/adoptium/jdk21u/blob/jdk-21.0.9%2B10/src/jdk.management/windows/native/libmanagement_ext/OperatingSystemImpl.c)
3. [Unix `OperatingSystemImpl.java`](https://github.com/adoptium/jdk21u/blob/jdk-21.0.9%2B10/src/jdk.management/unix/classes/com/sun/management/internal/OperatingSystemImpl.java) (container limits) and [`CgroupV2Subsystem.java`](https://github.com/adoptium/jdk21u/blob/jdk-21.0.9%2B10/src/java.base/linux/classes/jdk/internal/platform/cgroupv2/CgroupV2Subsystem.java)
4. [Microsoft: `MEMORYSTATUSEX`](https://learn.microsoft.com/en-us/windows/win32/api/sysinfoapi/ns-sysinfoapi-memorystatusex)
5. [Microsoft: `GetPhysicallyInstalledSystemMemory`](https://learn.microsoft.com/en-us/windows/win32/api/sysinfoapi/nf-sysinfoapi-getphysicallyinstalledsystemmemory)
6. Apple xnu [`host.c`](https://github.com/apple-oss-distributions/xnu/blob/f6217f891ac0bb64f3d375211650a4c1ff8ca1ea/osfmk/kern/host.c) (`free_count = vm_page_free_count + speculative_count`) and [`vm_statistics.h`](https://github.com/apple-oss-distributions/xnu/blob/f6217f891ac0bb64f3d375211650a4c1ff8ca1ea/osfmk/mach/vm_statistics.h)
7. Apple xnu [`vm_pageout.c`](https://github.com/apple-oss-distributions/xnu/blob/f6217f891ac0bb64f3d375211650a4c1ff8ca1ea/osfmk/vm/vm_pageout.c) (`vm_pressure_response`), [`event_private.h`](https://github.com/apple-oss-distributions/xnu/blob/f6217f891ac0bb64f3d375211650a4c1ff8ca1ea/bsd/sys/event_private.h) (values 1, 2, 4), and Apple's [`memory_pressure.c`](https://github.com/apple-oss-distributions/system_cmds/blob/408bba7453608006b89772db185defbac8fe2fd0/memory_pressure/memory_pressure.c), which reads the same sysctl. Apple's user-level description: [Activity Monitor guide](https://support.apple.com/guide/activity-monitor/view-memory-usage-actmntr1004/mac)
8. [Linux `proc.rst`](https://github.com/torvalds/linux/blob/master/Documentation/filesystems/proc.rst) (`MemTotal`, `MemFree`, `MemAvailable`)
9. [glibc `getsysstats.c`](https://github.com/bminor/glibc/blob/master/sysdeps/unix/sysv/linux/getsysstats.c) and [Linux `show_mem.c`](https://github.com/torvalds/linux/blob/master/mm/show_mem.c) (`freeram` = `NR_FREE_PAGES`)
10. [Linux `cgroup-v2.rst`](https://github.com/torvalds/linux/blob/master/Documentation/admin-guide/cgroup-v2.rst) (`memory.current`), confirmed by check 4
11. [Microsoft: `CreateMemoryResourceNotification`](https://learn.microsoft.com/en-us/windows/win32/api/memoryapi/nf-memoryapi-creatememoryresourcenotification)
12. [Linux `psi.rst`](https://github.com/torvalds/linux/blob/master/Documentation/accounting/psi.rst)
13. HotSpot `os::active_processor_count`: [macOS](https://github.com/adoptium/jdk21u/blob/jdk-21.0.9%2B10/src/hotspot/os/bsd/os_bsd.cpp), [Windows](https://github.com/adoptium/jdk21u/blob/jdk-21.0.9%2B10/src/hotspot/os/windows/os_windows.cpp) (`UseAllWindowsProcessorGroups` defaults to false), [Linux](https://github.com/adoptium/jdk21u/blob/jdk-21.0.9%2B10/src/hotspot/os/linux/os_linux.cpp)
14. Compose Multiplatform 1.13.0 Gradle plugin: `JvmApplicationDistributions.kt` (`DEFAULT_RUNTIME_MODULES`) and `AbstractProguardTask.kt`, read from the published sources jar
