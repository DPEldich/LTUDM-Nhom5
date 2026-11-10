# Operation schemas v1

Normative supplement to PROTOCOL_V1.md, revision 2026-10-07 and Trial access rules (see [user guide](../HUONG_DAN_SU_DUNG.md)). All payloads are objects. Unknown fields are errors. UUIDs are canonical UUID strings; timestamps ISO-8601 UTC, dates ISO local date. Required fields cannot be absent/null unless specified. Without an authenticated principal after encrypted handshake, only PING, AUTH_REGISTER, AUTH_LOGIN, and the five USE-TRIAL operations (GRAPH_VALIDATE, CPU_VALIDATE, GRAPH_SOLVE, CPU_SCHEDULE, DATASET_LIST - restricted strictly to PUBLIC visibility without exposing private counts or records) are permitted. All other operations strictly require an authenticated principal (requiresPrincipal = true) and return UNAUTHENTICATED error otherwise.

## Common payloads

GraphInput: algorithm required Dijkstra/A*, mode required Directed/Undirected, source/destination required strings, nodes required string list, edges required list of exact [u,v,integerWeight] tuples. File parser can accept alternative input forms, but must convert to this single wire form. Public min 10 vertices; no isolated vertices, weight >=0. IDs assigned from input edge order preserving parallel edges. Graph trace options optional object with maxVertices/maxEdges/maxFrames positive integers capped at server ceilings 40/120/2000; caller cannot raise server budgets.

CpuInput: algorithm required FCFS/SJF/Priority/RR/SRTF/MLFQ; processes required list {name:string,arrival:int>=0,burst:int>0,priority:int}. Priority required for Priority and Compare; for other algorithms missing priority defaults to 1. At least 4 processes, maximum 1000. quantum optional int (default 3), priorityMode optional enum (default Lower number = higher priority), mlfqQ0/Q1/Q2/Boost optional ints default 2/4/8/20. Applicable values must be positive. Compare accepts same fields except algorithm is omitted and always runs all six. Snapshot preserves all configuration fields, including values unused by the selected algorithm; do not discard them during dataset round-trip.

PublicProfile: userId UUID, username string, fullName string, gender enum Nam/Nữ/Khác/Chưa cập nhật, dob nullable date. Never password/hash/salt. Register fullName required 1..100; gender optional defaults Chưa cập nhật, dob optional/null. Username/password constraints per protocol.

DatasetSummary: id, ownerId nullable for system seed, ownerUsername nullable for system seed, isOwner bool, type GRAPH/CPU, title, description, visibility PRIVATE/PUBLIC, version positive int, usageCount nonnegative long, createdAt/updatedAt timestamps, starCount nonnegative long and starredByMe boolean relative to the requester. Star fields default to 0/false when absent for compatibility. Detail adds canonicalData (JSON string <=2MiB) and configMetadata object. The server validates the parsed canonicalData and merged metadata as GraphInput/CpuInput. Require consistent overlapping fields, reject conflicting mode/query/config; cannot bypass validation by metadata. Config whitelist is Graph algorithm/mode/source/destination, or CPU algorithm/quantum/priorityMode/mlfqQ0/mlfqQ1/mlfqQ2/mlfqBoost. System seed content is readonly, but authenticated users may star visible system datasets; no owner is inferred from client fields.

## Exact operation payload/response table

| Operation | Payload | Successful data | Auth Required |
|---|---|---|---|
| PING | {} | {status:READY,serverTime:timestamp,protocolVersion:1}; no false DB readiness | No |
| AUTH_REGISTER | username,password,fullName; gender/dob optional | {profile:PublicProfile}; register does not implicitly login | No |
| AUTH_LOGIN | username,password | {profile:PublicProfile}; binds principal to this connection | No |
| AUTH_ME | {} | {profile:PublicProfile} | Yes |
| AUTH_LOGOUT | {} | {success:true}, then graceful close/invalidate | Yes |
| PROFILE_UPDATE | fullName,gender,dob nullable | {profile:PublicProfile}; username immutable | Yes |
| EMAIL_LINK_SEND | candidateEmail,currentPassword | {success:true,maskedEmail,cooldownSeconds} | Yes |
| EMAIL_LINK_VERIFY | code | {success:true,maskedEmail}; links the address once | Yes |
| PASSWORD_CHANGE_OTP_SEND | {} | {success:true,maskedEmail,cooldownSeconds}; email from account | Yes |
| PASSWORD_CHANGE_OTP_VERIFY | code | {success:true,grant,expiresInSeconds} | Yes |
| PASSWORD_VERIFY | currentPassword | {success:true}; read-only | Yes |
| PASSWORD_CHANGE | currentPassword,newPassword,grant | {success:true}; consume grant, invalidate other sessions, retain current | Yes |
| GRAPH_VALIDATE | GraphInput | {valid:boolean,diagnostics:list}; each diagnostic field,severity,message | No (Trial) |
| CPU_VALIDATE | CpuInput | {valid:boolean,diagnostics:list} | No (Trial) |
| GRAPH_SOLVE | GraphInput | Graph result including nodes, edges with IDs, algorithm,mode,source,destination,status,path,pathEdgeIds,totalCost,message | No (Trial) |
| CPU_SCHEDULE | CpuInput | CpuResponse metrics,segments,averages,makespan,throughput per shared DTO | No (Trial) |
| CPU_COMPARE | CpuInput minus algorithm | all six entries, ranking/best sets and configuration snapshot; preserve current competition ties | Yes |
| GRAPH_TRACE | GraphInput plus optional options | solveResult,frames,options; full GraphTrace domain data mapped losslessly | Yes |
| CPU_TRACE | CpuInput | snapshot,frames,checkpoints,response and bounded counters; full CpuSimulationTrace domain data | Yes |
| DATASET_LIST | optional type ALL/GRAPH/CPU default ALL,visibility ALL/PRIVATE/PUBLIC default ALL,search<=100 default empty,page>=1 default1,pageSize1..100 default10,sort DEFAULT/TOP_STAR/STARED default DEFAULT (STARRED alias accepted) | items:DatasetSummary[],total:long,page,pageSize; authenticated sees own or public datasets; unauthenticated sees PUBLIC only, with totals/search scoped to public data; PRIVATE filter yields empty results | No (Trial, Public Only) |
| DATASET_GET | datasetId | DatasetDetail; preview never increments usage | Yes |
| DATASET_LOAD | datasetId,idempotencyKey1..64 | DatasetDetail originally loaded, subject to current access check; one usage increment | Yes |
| DATASET_CREATE | idempotencyKey,type,title1..100,description0..1000,visibility,canonicalData,configMetadata | DatasetDetail; owner from principal | Yes |
| DATASET_UPDATE | idempotencyKey,datasetId,version,title,description,visibility,canonicalData,configMetadata | DatasetDetail at next version; type immutable | Yes |
| DATASET_DELETE | datasetId | {success:true}; owner only; no blind auto retry | Yes |
| DATASET_SET_VISIBILITY | datasetId,version,visibility | DatasetSummary at next version; owner only; no blind auto retry | Yes |
| DATASET_SET_STAR | datasetId UUID,starred boolean (both required) | {datasetId,starred:boolean,starCount:nonnegative long}; explicit idempotent SET for the authenticated user on a visible dataset | Yes |

The OTP payload is a string of exactly six ASCII digits, including any leading zero. A code is bound to its purpose, account and session. The grant is a short-lived secret issued after successful verification. Requests with an absent, invalid or expired grant receive `OTP_REQUIRED` before changing any password. `EMAIL_LINK_REQUIRED` identifies accounts that need to link an email before requesting a password-change code.

## Compatibility and implementation checks

Existing pure domain data classes are the authoritative semantic source for trace enums, field meaning, sentinel values and replay; move them to protocol where appropriate or map with explicit round-trip tests. Document wire differences, do not fabricate enum values or change checkpoint cadence. GraphResult source=destination must preserve current engine status semantics and cost 0. Nested DTO field names can map explicitly to domain accessors; no engine method runs on client to rebuild data.

CPU compare ranking/BEST ties must be tested with existing hand fixtures; rank does not resolve equal waiting time by eliminating ties. Deadline uses monotonic elapsed time (System.nanoTime), not wall-clock jumps. Closing client socket does not itself guarantee prompt server cancellation: server reader/cancellation design and bounded compute deadline are covered by server lifecycle and algorithm integration tests.

Crypto follows PROTOCOL_V1 exact H/K transcript and OAEP/GCM parameters. Domain labels are ASCII bytes. Decoder validates the complete frame length inclusive of AAD/header/tag before allocation. All syntax and public DTO binding checks precede core validators. Errors require encrypted response when channel is established and safely parseable; malformed crypto/framing closes connection.

This supplement removes ambiguities found during owner review; it does not claim any backend code or DB integration has been implemented.


## Dataset Star semantics (DATASET-STAR-01)

Each `(dataset_id,user_id)` has at most one record, enforced by the V3 primary key. Repeated SET true or false does not duplicate stars; unstar then star is permitted. The server locks the dataset row before checking visibility and writing, serializing concurrent stars and revocation/deletion. Stars do not change content, version, updatedAt, or usageCount. Revoking visibility retains stars but hides the dataset from other users and forbids their mutations; deleting a user or dataset cascades its stars.

Listing applies visibility, type and search first, then sorts before pagination. TOP_STAR orders by starCount descending including zeros. STARED places the current user's starred datasets first and retains all other visible datasets. Both break ties by createdAt descending then id descending, matching DEFAULT. Unauthenticated list results always have starredByMe=false; STARED falls back to DEFAULT without a principal. The desktop locks the personal Stared control until login. Lists and DATASET_SET_STAR provide current star state; idempotent content/load replays preserve their original content snapshot and do not provide live star state. Update client/server together: older strict decoders do not accept the added fields/operation.
