# BE-03 owner review — pending implementation completion

Conversation: c3f6d5b8-fd4b-4fc4-99af-678de9a95883; CLI session19874. These findings concern the initial in-progress files, not a final verdict. Recheck against completed implementation before sending one refactor prompt.

- EncryptedChannel read/write/close currently synchronize on the same object. A blocked read prevents write and close; closing must interrupt blocked I/O promptly. Use independent reader/writer serialization and nonblocking socket close. Verify duplex and close-while-read using real loopback sockets with bounded cleanup.
- Handshake deadline currently only guards reads. Check the total deadline at every transition including crypto processing and final return; prevent success after deadline. Consider blocked writes and socket ownership. Preserve original SO_TIMEOUT on success so the remaining handshake timeout does not become the application idle timeout. Verify slow partial reads, not only a stalled peer.
- Client performHandshake receives an already-connected socket; provide a public connect API that validates missing/placeholder pin before opening a socket. Invalid pin in performHandshake currently occurs outside cleanup try and can leak its owned socket.
- Bootstrap currently overwrites an existing password file when the keystore is absent. Never overwrite existing user secrets/config, including partial setup and racing creates. Prefer CREATE_NEW/atomic publication, reuse validated existing password or fail safely. Windows File.setReadable is not reliable owner-only ACL enforcement; verify/restrict ACL or report honestly.
- ServerKeyManager validates RSA sizes but not matching private/public modulus; reject mismatched pairs. ClientKeyExchangeMaterial constructor stores caller arrays directly; defensive-copy mutable key material. Best-effort wiping is not guaranteed secure JVM erasure.
- Ensure tests cover tampered raw HELLO, valid-GCM wrong HMAC FINISHED/ACK, actual replay after a valid frame, header version/session/direction, inclusive request/response limits, close interruption, reconnect key isolation rather than only different session UUIDs.

Do not close BE-03 or unlock BE-04 until completed diff and independent tests pass. Existing BE-02 70-test accepted baseline remains authoritative.

## Loop 1 in-progress review (recheck after completion)

- HandshakeDeadlineGuard watchdog currently checks disarmed then closes separately; disarm can win after the check yet the watchdog still closes an established channel. Completion must be one synchronized/atomic checked state transition shared with expiry. Cancelled scheduled tasks should be removed; avoid global test hooks affecting simultaneous clients.
- ServerKeyBootstrap currently publishes via Files.move(..., ATOMIC_MOVE) and describes this as no replacement. Java explicitly leaves replacement of an existing target implementation-specific for ATOMIC_MOVE; use guaranteed exclusive publication or fail safely. See [Java 17 Files.move](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/nio/file/Files.html#move(java.nio.file.Path,java.nio.file.Path,java.nio.file.CopyOption...)). Preserve existing target if another actor creates it immediately before publish; concurrent agents both returning the final pin can hide an overwritten first key.
