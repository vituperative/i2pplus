# build-paths.sh - the scratch roots the ant build and the test harness share.
#
# Sourced, not run. ant defaults build.root and test.base.root to
# ${java.io.tmpdir}/build-i2p/ and ${java.io.tmpdir}/test-i2p/, and the JDK
# fixes java.io.tmpdir at /tmp without reading TMPDIR. The scripts here build
# their own scratch paths from TMPDIR, so with TMPDIR set the two sides name
# different trees: a module's classes go under $TMPDIR/build-i2p while
# jbigi.jar, the reports and pkg-temp/lib - which the ant targets and
# check-changes.sh both read out of build.root - stay under /tmp/build-i2p, and
# a classpath assembled from the second one comes back empty.
#
# Source this from a bash script, then pass ${ANT_SCRATCH_PROPS} on every ant
# call: the build files' defaults become fallbacks, and one pair of variables
# names every directory the scripts read or write. Set I2P_SCRATCH_ROOT to move
# the whole thing for one run.

SCRATCH_ROOT="${I2P_SCRATCH_ROOT:-${TMPDIR:-/tmp}}"
BUILD_ROOT="${SCRATCH_ROOT}/build-i2p"
TEST_ROOT="${SCRATCH_ROOT}/test-i2p"
ANT_SCRATCH_PROPS="-Dbuild.root=${BUILD_ROOT}/ -Dtest.base.root=${TEST_ROOT}/"
