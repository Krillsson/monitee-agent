package com.krillsson.sysapi.storagepool.zfs

// zpool output for the parser tests. Tabs are significant.
object ZpoolFixtures {
    // Real output of zpool status -p -P -L (2.4.1): two raidz1 pools, one mid-scrub, one never scrubbed
    val TWO_RAIDZ_STATUS = """
  pool: hdd-data2
 state: ONLINE
config:

	NAME           STATE     READ WRITE CKSUM
	hdd-data2      ONLINE       0     0     0
	  raidz1-0     ONLINE       0     0     0
	    /dev/sdc2  ONLINE       0     0     0
	    /dev/sdd2  ONLINE       0     0     0
	    /dev/sde2  ONLINE       0     0     0

errors: No known data errors

  pool: hdd-raidz
 state: ONLINE
  scan: scrub in progress since Fri Dec 11 07:33:07 2026
	26.3T / 30.7T scanned at 508M/s, 24.3T / 30.7T issued at 468M/s
	0B repaired, 79.05% done, 04:00:15 to go
expand: expanded raidz1-0 copied 30.7T in 1 days 14:10:06, on Fri Dec 11 07:33:07 2026
config:

	NAME           STATE     READ WRITE CKSUM
	hdd-raidz      ONLINE       0     0     0
	  raidz1-0     ONLINE       0     0     0
	    /dev/sdc1  ONLINE       0     0     0
	    /dev/sdd1  ONLINE       0     0     0
	    /dev/sdb1  ONLINE       0     0     0
	    /dev/sde1  ONLINE       0     0     0

errors: No known data errors
""".trimEnd('\n')

    // Real output of zpool list -v -H -p -P -L -o name,size,alloc,free for the same pools
    val TWO_RAIDZ_LIST = """
hdd-data2	18622978195456	1718161678336	16904816517120
	raidz1-0	18622978195456	1718161678336	16904816517120
	/dev/sdc2	6209447657472	-	-
	/dev/sdd2	6209447657472	-	-
	/dev/sde2	6209447657472	-	-
hdd-raidz	79147657330688	35383054360576	43764602970112
	raidz1-0	79147657330688	35383054360576	43764602970112
	/dev/sdc1	19791209299968	-	-
	/dev/sdd1	19791209299968	-	-
	/dev/sdb1	19791209299968	-	-
	/dev/sde1	19791209299968	-	-
""".trimEnd('\n')

    // Made up in the same layout: a mirror being resilvered, with log, cache and spare devices
    val DEGRADED_STATUS = """
  pool: tank
 state: DEGRADED
status: One or more devices is currently being resilvered.  The pool will
	continue to function, possibly in a degraded state.
action: Wait for the resilver to complete.
  scan: resilver in progress since Mon Dec  1 10:00:00 2025
	1.20T / 2.00T scanned at 400M/s, 1.00T / 2.00T issued at 350M/s
	250G resilvered, 50.00% done, 00:50:00 to go
config:

	NAME               STATE     READ WRITE CKSUM
	tank               DEGRADED     0     0     0
	  mirror-0         DEGRADED     0     0     0
	    /dev/sda1      ONLINE       0     0     0
	    replacing-1    DEGRADED     0     0     0
	      /dev/sdb1    FAULTED      0    12     0  too many errors
	      /dev/sdf1    ONLINE       0     0     0  (resilvering)
	  mirror-1         ONLINE       0     0     0
	    /dev/sdc1      ONLINE       0     0     0
	    9876543210123  UNAVAIL      0     0     0  was /dev/sdd1
	logs
	  /dev/nvme0n1p4   ONLINE       0     0     0
	cache
	  /dev/nvme0n1p5   ONLINE       0     0     0
	spares
	  /dev/sde1        AVAIL

errors: No known data errors
""".trimEnd('\n')
}
