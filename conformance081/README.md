# Flix 0.81 conformance gate

Run `./gradlew -p conformance081 check` alongside the unchanged `conformance` gate.
It resolves the published timestamped snapshot `0.81.0-20261129.204855-1` with
SHA-256 verification for data, runner and plugin, and projects all fixtures through
real PSI. The accepted identities are unchanged from the 0.80 full gate, bound to
fixture revision `f2bbe194d7c2a09e2f6d16cba3a66040ef6d2b081deb5a8b3bdac2d72396411f`.
The 63% structure and 65% recovery floors are unchanged. This is a snapshot,
not a stable release claim.
