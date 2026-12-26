#!/usr/bin/env bash
# Rule cases, run by test-rules.sh inside the database emulator. A rejected write is 401 over REST,
# a failed `.validate` included. User tokens are unsigned JWTs (the emulator accepts them) passed as
# `auth=`; `Authorization: Bearer owner` is the emulator's admin, standing in for the daemon.
fail=0
B="http://127.0.0.1:9411"; NS="ns=demo-otto-default-rtdb"
tok() { python3 - "$1" <<'P'
import base64,json,sys,time
e=lambda d: base64.urlsafe_b64encode(json.dumps(d).encode()).rstrip(b'=').decode()
n=int(time.time())
print(e({"alg":"none","typ":"JWT"})+"."+e({"sub":sys.argv[1],"user_id":sys.argv[1],"iss":"https://securetoken.google.com/demo-otto","aud":"demo-otto","iat":n,"exp":n+3600,"auth_time":n})+".")
P
}
OWN=$(tok owner-uid); OTH=$(tok other-uid); NEW=$(tok new-uid)
req() { # name expected method path auth body
  local code; local q="$NS"; local h=(); if [ "$5" = owner ]; then h=(-H "Authorization: Bearer owner"); elif [ -n "$5" ]; then q="$q&auth=$5"; fi
  code=$(curl -s -o /dev/null -w '%{http_code}' -X "$3" "$B$4.json?$q" "${h[@]}" ${6:+-d "$6"})
  [ "$code" = "$2" ] && echo "ok   $1 ($code)" || { echo "FAIL $1: got $code want $2"; fail=1; }
}
ADM=owner
NOW=$(python3 -c 'import time;print(int(time.time()*1000))')
req "seed owner (admin)" 200 PUT /owner $ADM '"owner-uid"'
req "seed inbox (admin)" 200 PUT /inbox/d1/m1 $ADM '{"kind":"stop","title":"t","text":"x"}'
req "seed ask (admin)" 200 PUT /asks/a1 $ADM "{\"kind\":\"permission\",\"title\":\"t\",\"expiresAt\":$((NOW+600000))}"
req "seed text ask (admin)" 200 PUT /asks/a2 $ADM "{\"kind\":\"text\",\"title\":\"t\",\"expiresAt\":$((NOW+600000))}"
req "seed question ask (admin)" 200 PUT /asks/a3 $ADM "{\"kind\":\"question\",\"title\":\"t\",\"expiresAt\":$((NOW+600000))}"
req "seed expired ask (admin)" 200 PUT /asks/a4 $ADM "{\"kind\":\"text\",\"title\":\"t\",\"expiresAt\":$((NOW-60000))}"
req "seed result (admin)" 200 PUT /results/c0 $ADM '{"state":"done"}'
req "seed mac (admin)" 200 PUT /macs/m1 $ADM '{"name":"MacBook Pro","aliases":{"personal":"acc-1"},"startedAt":1,"lastSeenAt":1}'
req "seed device (admin)" 200 PUT /devices/d1 $ADM '{"name":"Pixel","platform":"android","fcmToken":"f","publicKey":"k","pairedAt":1,"lastSeenAt":1}'
req "seed pairing (admin)" 200 PUT /pairing/p1 $ADM "{\"createdAt\":$NOW,\"expiresAt\":$((NOW+300000))}"
req "seed expired pairing (admin)" 200 PUT /pairing/p2 $ADM "{\"createdAt\":$((NOW-600000)),\"expiresAt\":$((NOW-300000))}"
req "anon read live" 401 GET /live ""
req "other read live" 401 GET /live $OTH
req "owner read live" 200 GET /live $OWN
req "anon read limits" 401 GET /limits ""
req "other read limits" 401 GET /limits $OTH
req "owner read limits" 200 GET /limits $OWN
req "seed resources (admin)" 200 PUT /resources/m1 $ADM '{"build":{"waiting":1},"updatedAt":1}'
req "anon read resources" 401 GET /resources ""
req "other read resources" 401 GET /resources $OTH
req "owner read resources" 200 GET /resources $OWN
req "anon read a Mac's resources" 401 GET /resources/m1 ""
req "other read a Mac's resources" 401 GET /resources/m1 $OTH
req "owner read a Mac's resources" 200 GET /resources/m1 $OWN
req "seed agreement (admin)" 200 PUT /agreements/phoneTests $ADM '{"on":"m1","by":"m1","at":1}'
req "anon read agreements" 401 GET /agreements ""
req "other read agreements" 401 GET /agreements $OTH
req "owner read agreements" 200 GET /agreements $OWN
req "owner writes an agreement" 401 PUT /agreements/phoneTests $OWN '{"on":"m2","by":"m1","at":2}'
req "seed archive (admin)" 200 PUT /archive/m1/s1 $ADM '{"name":"Push routes","closed":1}'
req "anon read the archive" 401 GET /archive ""
req "other read the archive" 401 GET /archive $OTH
req "owner read the archive" 200 GET /archive/m1 $OWN
req "owner write the archive" 401 PUT /archive/m1/s1 $OWN '{"closed":2}'
req "anon read assistant" 401 GET /assistant ""
req "other read assistant" 401 GET /assistant $OTH
req "owner read assistant" 200 GET /assistant $OWN
req "owner write assistant" 401 PUT /assistant $OWN '{"state":"idle"}'
req "seed a computer's assistant (admin)" 200 PUT /assistant/m1 $ADM '{"macId":"m1","state":"idle","updatedAt":1}'
req "anon read a computer's assistant" 401 GET /assistant/m1 ""
req "other read a computer's assistant" 401 GET /assistant/m1 $OTH
req "owner read a computer's assistant" 200 GET /assistant/m1 $OWN
req "owner write a computer's assistant" 401 PUT /assistant/m1 $OWN '{"state":"idle"}'
req "owner delete a computer's assistant" 401 DELETE /assistant/m1 $OWN
req "other read tasks" 401 GET /tasks $OTH
req "owner read tasks" 200 GET /tasks $OWN
req "owner write tasks" 401 PUT /tasks/t1 $OWN '{"title":"x"}'
req "owner read relay" 401 GET /relay $OWN
req "owner write relay" 401 PUT /relay/m1/r1 $OWN '{"text":"x"}'
req "owner read root" 401 GET "/" $OWN
req "owner read owner" 200 GET /owner $OWN
req "owner read macs" 200 GET /macs $OWN
req "other read macs" 401 GET /macs $OTH
req "owner write mac" 401 PUT /macs/m2 $OWN '{"name":"x","aliases":{},"startedAt":1,"lastSeenAt":1}'
req "owner rename mac" 401 PUT /macs/m1/name $OWN '"x"'
req "seed a computer's test phone (admin)" 200 PUT /macs/m1/testPhone $ADM '"Pixel 7a"'
req "owner sets a computer's test phone" 401 PUT /macs/m1/testPhone $OWN '"x"'
req "owner write inbox" 401 PUT /inbox/d1/m2 $OWN '{"kind":"stop"}'
req "owner read inbox" 200 GET /inbox/d1 $OWN
req "owner delete inbox msg" 200 DELETE /inbox/d1/m1 $OWN
req "owner writes an ask's answer: it goes by a signed command" 401 PUT /asks/a1/answer $OWN "{\"deviceId\":\"d1\",\"optionId\":\"allow\",\"answeredAt\":$NOW}"
req "owner edit ask" 401 PUT /asks/a1/title $OWN '"x"'
CMD() { echo "{\"macId\":\"${4:-m1}\",\"deviceId\":\"$1\",\"name\":\"retry\",\"args\":{\"s\":1},\"issuedAt\":$2,\"expiresAt\":$3,\"signature\":\"sig\"}"; }
req "owner command" 200 PUT /commands/m1/c1 $OWN "$(CMD d1 $NOW $((NOW+300000)))"
req "command overwrite" 401 PUT /commands/m1/c1 $OWN "$(CMD d1 $NOW $((NOW+300000)))"
req "command without args" 200 PUT /commands/m1/c8 $OWN "{\"macId\":\"m1\",\"deviceId\":\"d1\",\"name\":\"macStatus\",\"args\":{},\"issuedAt\":$NOW,\"expiresAt\":$((NOW+300000)),\"signature\":\"sig\"}"
req "command unknown device" 401 PUT /commands/m1/c2 $OWN "$(CMD dX $NOW $((NOW+300000)))"
req "command long expiry" 401 PUT /commands/m1/c3 $OWN "$(CMD d1 $NOW $((NOW+300001)))"
req "command old issuedAt" 401 PUT /commands/m1/c4 $OWN "$(CMD d1 $((NOW-120000)) $NOW)"
req "command for an unknown Mac" 401 PUT /commands/m9/c5 $OWN "$(CMD d1 $NOW $((NOW+300000)) m9)"
req "command naming another Mac" 401 PUT /commands/m1/c6 $OWN "$(CMD d1 $NOW $((NOW+300000)) m2)"
req "command without a Mac" 401 PUT /commands/c7 $OWN "$(CMD d1 $NOW $((NOW+300000)))"
req "owner read commands" 401 GET /commands $OWN
req "other withdraws a command" 401 DELETE /commands/m1/c1 $OTH
req "owner withdraws a command" 200 DELETE /commands/m1/c1 $OWN
req "owner withdraws a taken command" 200 DELETE /commands/m1/c1 $OWN
AUD() { echo "{\"deviceId\":\"$1\",\"mime\":\"$2\",\"data\":\"$3\",\"durationMs\":$4,\"createdAt\":$NOW}"; }
req "owner records" 200 PUT /audio/m1/r1 $OWN "$(AUD d1 audio/mp4 AAAA 41000)"
req "recording overwrite" 401 PUT /audio/m1/r1 $OWN "$(AUD d1 audio/mp4 BBBB 41000)"
req "recording of an unknown device" 401 PUT /audio/m1/r2 $OWN "$(AUD dX audio/mp4 AAAA 41000)"
req "recording for an unknown Mac" 401 PUT /audio/m9/r3 $OWN "$(AUD d1 audio/mp4 AAAA 41000)"
req "recording of another type" 401 PUT /audio/m1/r4 $OWN "$(AUD d1 video/mp4 AAAA 41000)"
req "recording too long" 401 PUT /audio/m1/r5 $OWN "$(AUD d1 audio/ogg AAAA 600001)"
AUD d1 audio/mp4 "$(head -c 3000003 /dev/zero | base64 | tr -d '\n')" 41000 > big.json   # over ARG_MAX as an argument
req "recording too big" 401 PUT /audio/m1/r6 $OWN @big.json
req "other records" 401 PUT /audio/m1/r7 $OTH "$(AUD d1 audio/mp4 AAAA 41000)"
req "owner reads a recording" 401 GET /audio/m1/r1 $OWN
UPL() { echo "{\"deviceId\":\"$1\",\"name\":\"p.jpg\",\"mime\":\"$2\",\"data\":\"$3\",\"createdAt\":$NOW}"; }
req "owner sends a photo" 200 PUT /uploads/m1/u1 $OWN "$(UPL d1 image/jpeg AAAA)"
req "photo overwrite" 401 PUT /uploads/m1/u1 $OWN "$(UPL d1 image/jpeg BBBB)"
req "photo of an unknown device" 401 PUT /uploads/m1/u2 $OWN "$(UPL dX image/jpeg AAAA)"
req "photo for an unknown Mac" 401 PUT /uploads/m9/u3 $OWN "$(UPL d1 image/jpeg AAAA)"
req "a zip in the node as a photo" 401 PUT /uploads/m1/u4 $OWN "$(UPL d1 application/zip AAAA)"
UPL d1 image/jpeg "$(head -c 3000003 /dev/zero | base64 | tr -d '\n')" > bigphoto.json
req "photo too big" 401 PUT /uploads/m1/u5 $OWN @bigphoto.json
SHA=$(printf 'a%.0s' $(seq 64))
FIL() { echo "{\"deviceId\":\"$1\",\"name\":\"a.zip\",\"mime\":\"application/zip\",\"size\":$2,\"chunkCount\":$3,\"sha256\":\"$SHA\",\"createdAt\":$NOW}"; }
req "owner sends a file" 200 PUT /uploads/m1/f1 $OWN "$(FIL d1 1048576 4)"
req "file of exactly 20 MB" 200 PUT /uploads/m1/f2 $OWN "$(FIL d1 20971520 80)"
req "file over 20 MB" 401 PUT /uploads/m1/f3 $OWN "$(FIL d1 20971521 81)"
req "file of no size" 401 PUT /uploads/m1/f4 $OWN "$(FIL d1 0 0)"
req "file with too few chunks" 401 PUT /uploads/m1/f5 $OWN "$(FIL d1 1048576 3)"
req "file with too many chunks" 401 PUT /uploads/m1/f6 $OWN "$(FIL d1 1048576 5)"
req "file with data too" 401 PUT /uploads/m1/f7 $OWN "$(FIL d1 5 1 | sed 's/"size"/"data":"AAAA","size"/')"
req "file with a short checksum" 401 PUT /uploads/m1/f8 $OWN "$(FIL d1 5 1 | sed 's/"sha256":"a*"/"sha256":"abc"/')"
req "photo with a size" 401 PUT /uploads/m1/f9 $OWN "$(UPL d1 image/jpeg AAAA | sed 's/"data"/"size":5,"data"/')"
req "other sends a file" 401 PUT /uploads/m1/f10 $OTH "$(FIL d1 5 1)"
req "owner sends a chunk" 200 PUT /uploads/m1/f1/chunks/000 $OWN '"AAAA"'
req "owner resends a chunk" 200 PUT /uploads/m1/f1/chunks/000 $OWN '"BBBB"'
req "the last chunk of 20 MB" 200 PUT /uploads/m1/f2/chunks/079 $OWN '"AAAA"'
req "chunk 080" 401 PUT /uploads/m1/f1/chunks/080 $OWN '"AAAA"'
req "chunk with a plain name" 401 PUT /uploads/m1/f1/chunks/x $OWN '"AAAA"'
req "chunk that is not a string" 401 PUT /uploads/m1/f1/chunks/001 $OWN '5'
python3 -c 'print("\"" + "A" * 350001 + "\"")' > bigchunk.json
req "chunk over 350000 characters" 401 PUT /uploads/m1/f1/chunks/002 $OWN @bigchunk.json
req "chunk of no upload" 401 PUT /uploads/m1/nope/chunks/000 $OWN '"AAAA"'
req "other sends a chunk" 401 PUT /uploads/m1/f1/chunks/003 $OTH '"AAAA"'
req "owner reads a chunk" 401 GET /uploads/m1/f1/chunks/000 $OWN
req "owner deletes the file" 200 DELETE /uploads/m1/f1 $OWN
req "other sends a photo" 401 PUT /uploads/m1/u6 $OTH "$(UPL d1 image/jpeg AAAA)"
req "owner reads a photo" 401 GET /uploads/m1/u1 $OWN
req "other withdraws a recording" 401 DELETE /audio/m1/r1 $OTH
req "owner withdraws a recording" 200 DELETE /audio/m1/r1 $OWN
req "seed file (admin)" 200 PUT /files/f1 $ADM '{"name":"a.md","size":3,"chunks":1}'
req "seed file data (admin)" 200 PUT /fileData/f1 $ADM '{"0":"YWJj","1":"ZGVm"}'
req "seed second file (admin)" 200 PUT /files/f2 $ADM '{"name":"b.md","size":3,"chunks":1}'
req "seed second file data (admin)" 200 PUT /fileData/f2 $ADM '{"0":"YWJj"}'
req "anon read files" 401 GET /files ""
req "other read files" 401 GET /files $OTH
req "owner read files" 200 GET /files $OWN
req "other read file data" 401 GET /fileData/f1/0 $OTH
req "owner read a chunk" 200 GET /fileData/f1/0 $OWN
req "owner read all files' data" 401 GET /fileData $OWN
req "owner write a file" 401 PUT /files/f3 $OWN '{"name":"x.md"}'
req "owner overwrite a file" 401 PUT /files/f1/name $OWN '"y.md"'
req "owner write file data" 401 PUT /fileData/f3/0 $OWN '"YWJj"'
req "owner overwrite a chunk" 401 PUT /fileData/f1/0 $OWN '"eHl6"'
req "owner delete one chunk" 401 DELETE /fileData/f1/0 $OWN
req "other delete a file" 401 DELETE /files/f1 $OTH
req "other delete file data" 401 DELETE /fileData/f1 $OTH
req "owner take a file: node and data at once" 200 PATCH / $OWN '{"files/f1":null,"fileData/f1":null}'
req "owner delete a file" 200 DELETE /files/f2 $OWN
req "owner delete its data" 200 DELETE /fileData/f2 $OWN
req "owner take a file already gone" 200 PATCH / $OWN '{"files/f2":null,"fileData/f2":null}'
req "owner delete result" 200 DELETE /results/c0 $OWN
req "owner write result" 401 PUT /results/c9 $OWN '{"state":"done"}'
req "owner write live" 401 PUT /live/m1/s1 $OWN '{"state":"idle"}'
req "owner read events" 200 GET /events $OWN
req "other read events" 401 GET /events $OTH
req "owner write events" 401 PUT /events/m1 $OWN '{"kind":"ready"}'
req "owner read screens" 200 GET /screens $OWN
req "other read screens" 401 GET /screens $OTH
req "owner write screens" 401 PUT /screens/m1/s1 $OWN '{"text":"x"}'
req "owner read load" 200 GET /load $OWN
req "other read load" 401 GET /load $OTH
req "owner write load" 401 PUT /load/m1 $OWN '{"budget":99}'
req "owner write limits" 401 PUT /limits/a1 $OWN '{"updatedAt":1}'
req "owner write resources" 401 PUT /resources/m1 $OWN '{"updatedAt":1}'
req "owner register device" 401 PUT /devices/d2 $OWN '{"name":"Pixel","platform":"android","fcmToken":"f","publicKey":"k","pairedAt":1,"lastSeenAt":1}'
req "owner refresh fcm token" 200 PUT /devices/d1/fcmToken $OWN '"f2"'
req "owner fcm token of unpaired device" 401 PUT /devices/d9/fcmToken $OWN '"f2"'
req "daemon clears a dead fcm token (admin)" 200 PUT /devices/d1/fcmToken $ADM '""'
req "owner replaces a cleared fcm token" 200 PUT /devices/d1/fcmToken $OWN '"f2"'
req "owner renames a phone" 200 PUT /devices/d1/name $OWN '"Kitchen phone"'
req "owner marks it chosen" 200 PUT /devices/d1/named $OWN '"chosen"'
req "owner renames in one write" 200 PATCH / $OWN '{"devices/d1/name":"Hall phone","devices/d1/named":"chosen"}'
req "owner renames to 40 characters" 200 PUT /devices/d1/name $OWN "\"$(printf 'x%.0s' $(seq 40))\""
req "owner renames to 41 characters" 401 PUT /devices/d1/name $OWN "\"$(printf 'x%.0s' $(seq 41))\""
req "owner renames to nothing" 401 PUT /devices/d1/name $OWN '""'
req "owner renames to a number" 401 PUT /devices/d1/name $OWN '5'
req "owner renames with a space around" 401 PUT /devices/d1/name $OWN '" Hall"'
req "owner renames with a control character" 401 PUT /devices/d1/name $OWN '"Hall\u0007"'
req "owner renames with a newline" 401 PUT /devices/d1/name $OWN '"Hall\nphone"'
req "owner renames an unpaired phone" 401 PUT /devices/d9/name $OWN '"Ghost"'
req "owner marks a name something else" 401 PUT /devices/d1/named $OWN '"maybe"'
req "owner marks an unpaired phone" 401 PUT /devices/d9/named $OWN '"chosen"'
req "owner writes its platform" 401 PUT /devices/d1/platform $OWN '"ios"'
req "owner writes its public key" 401 PUT /devices/d1/publicKey $OWN '"k2"'
req "owner writes its model" 401 PUT /devices/d1/model $OWN '"Pixel 10"'
req "seed desktop device (admin)" 200 PUT /devices/dk1 $ADM '{"name":"Desk","named":"chosen","platform":"desktop","publicKey":"k","pairedAt":1,"lastSeenAt":1}'
req "owner reads a desktop device" 200 GET /devices/dk1 $OWN
req "other reads a desktop device" 401 GET /devices/dk1 $OTH
req "owner renames a desktop" 200 PUT /devices/dk1/name $OWN '"Studio desk"'
req "owner touches a desktop's last seen" 200 PUT /devices/dk1/lastSeenAt $OWN '12'
req "owner gives a desktop a push token" 401 PUT /devices/dk1/fcmToken $OWN '"f"'
req "owner turns a desktop into a phone" 401 PUT /devices/dk1/platform $OWN '"android"'
req "owner registers a desktop" 401 PUT /devices/dk2 $OWN '{"name":"Desk","platform":"desktop","publicKey":"k","pairedAt":1,"lastSeenAt":1}'
req "other registers a desktop" 401 PUT /devices/dk2 $OTH '{"name":"Desk","platform":"desktop","publicKey":"k","pairedAt":1,"lastSeenAt":1}'
req "claim as a desktop" 401 PUT /pairing/p1/claim $NEW "{\"uid\":\"new-uid\",\"deviceId\":\"d5\",\"name\":\"Desk\",\"platform\":\"desktop\",\"fcmToken\":\"f\",\"publicKey\":\"k\",\"claimedAt\":$NOW,\"proof\":\"p\"}"
req "other renames a phone" 401 PUT /devices/d1/name $OTH '"Mine"'
req "other marks a phone" 401 PUT /devices/d1/named $OTH '"chosen"'
req "owner renames a computer" 401 PUT /macs/m1/name $OWN '"x"'
req "other refresh fcm token" 401 PUT /devices/d1/fcmToken $OTH '"f3"'
req "claim for another uid" 401 PUT /pairing/p1/claim $NEW "{\"uid\":\"owner-uid\",\"deviceId\":\"d5\",\"name\":\"Pixel\",\"platform\":\"android\",\"fcmToken\":\"f\",\"publicKey\":\"k\",\"claimedAt\":$NOW,\"proof\":\"p\"}"
req "claim bad platform" 401 PUT /pairing/p1/claim $NEW "{\"uid\":\"new-uid\",\"deviceId\":\"d5\",\"name\":\"Pixel\",\"platform\":\"web\",\"fcmToken\":\"f\",\"publicKey\":\"k\",\"claimedAt\":$NOW,\"proof\":\"p\"}"
req "new user claims pairing" 200 PUT /pairing/p1/claim $NEW "{\"uid\":\"new-uid\",\"deviceId\":\"d5\",\"name\":\"Pixel\",\"platform\":\"android\",\"fcmToken\":\"f\",\"publicKey\":\"k\",\"claimedAt\":$NOW,\"proof\":\"p\"}"
req "claim twice" 401 PUT /pairing/p1/claim $OTH "{\"uid\":\"other-uid\",\"deviceId\":\"d6\",\"name\":\"Pixel\",\"platform\":\"android\",\"fcmToken\":\"f\",\"publicKey\":\"k\",\"claimedAt\":$NOW,\"proof\":\"p\"}"
req "claim expired pairing" 401 PUT /pairing/p2/claim $NEW "{\"uid\":\"new-uid\",\"deviceId\":\"d5\",\"name\":\"Pixel\",\"platform\":\"android\",\"fcmToken\":\"f\",\"publicKey\":\"k\",\"claimedAt\":$NOW,\"proof\":\"p\"}"
req "claim unknown code" 401 PUT /pairing/p3/claim $NEW "{\"uid\":\"new-uid\",\"deviceId\":\"d5\",\"name\":\"Pixel\",\"platform\":\"android\",\"fcmToken\":\"f\",\"publicKey\":\"k\",\"claimedAt\":$NOW,\"proof\":\"p\"}"
req "claimant reads pairing" 200 GET /pairing/p1 $NEW
req "other reads pairing" 401 GET /pairing/p1 $OTH
req "list pairings" 401 GET /pairing $NEW
req "claimant writes pairing state" 401 PUT /pairing/p1/state $NEW '"paired"'
# Size caps, and the upload window checked on create only.
LATE=$(python3 -c 'import time;print(int(time.time()*1000)-59500)')
req "owner sends a file just inside the window" 200 PUT /uploads/m1/g1 $OWN "{\"deviceId\":\"d1\",\"name\":\"a.zip\",\"mime\":\"application/zip\",\"size\":1048576,\"chunkCount\":4,\"sha256\":\"$SHA\",\"createdAt\":$LATE}"
req "chunk at once" 200 PUT /uploads/m1/g1/chunks/000 $OWN '"AAAA"'
sleep 3   # the node is now older than 60 s
req "chunk after the node is over 60 s old" 200 PUT /uploads/m1/g1/chunks/001 $OWN '"AAAA"'
SENT=$(python3 -c 'import time;print(int(time.time()*1000))')
req "owner says when the last chunk went" 200 PUT /uploads/m1/g1/lastChunkAt $OWN "$SENT"
req "a chunk after lastChunkAt" 200 PUT /uploads/m1/g1/chunks/002 $OWN '"AAAA"'
req "lastChunkAt with its chunk in one write" 200 PATCH /uploads/m1/g1 $OWN "{\"chunks/003\":\"AAAA\",\"lastChunkAt\":$SENT}"
req "lastChunkAt that is old" 401 PUT /uploads/m1/g1/lastChunkAt $OWN "$((SENT-120000))"
req "lastChunkAt ahead of the clock" 401 PUT /uploads/m1/g1/lastChunkAt $OWN "$((SENT+120000))"
req "lastChunkAt that is no number" 401 PUT /uploads/m1/g1/lastChunkAt $OWN '"now"'
req "lastChunkAt removed" 401 DELETE /uploads/m1/g1/lastChunkAt $OWN
req "lastChunkAt of no upload" 401 PUT /uploads/m1/nope/lastChunkAt $OWN "$SENT"
req "other says when the last chunk went" 401 PUT /uploads/m1/g1/lastChunkAt $OTH "$SENT"
req "a new file with an old createdAt" 401 PUT /uploads/m1/g2 $OWN "{\"deviceId\":\"d1\",\"name\":\"a.zip\",\"mime\":\"application/zip\",\"size\":1048576,\"chunkCount\":4,\"sha256\":\"$SHA\",\"createdAt\":$((NOW-120000))}"
BIG=$(head -c 4097 /dev/zero | tr '\0' 'x'); OK4=$(head -c 4096 /dev/zero | tr '\0' 'x')
req "oversized fcm token" 401 PUT /devices/d1/fcmToken $OWN "\"$BIG\""
req "fcm token of 4096 characters" 200 PUT /devices/d1/fcmToken $OWN "\"$OK4\""
req "command with a long name" 401 PUT /commands/m1/c9 $OWN "$(CMD d1 $NOW $((NOW+300000)) | sed "s/\"retry\"/\"$(head -c 65 /dev/zero | tr '\0' 'n')\"/")"
echo "{\"macId\":\"m1\",\"deviceId\":\"d1\",\"name\":\"retry\",\"args\":{\"s\":\"$(head -c 65537 /dev/zero | tr '\0' 'x')\"},\"issuedAt\":$NOW,\"expiresAt\":$((NOW+300000)),\"signature\":\"sig\"}" > bigarg.json
req "command with an argument over 64 KB" 401 PUT /commands/m1/c10 $OWN @bigarg.json
req "seed pairing p4 (admin)" 200 PUT /pairing/p4 $ADM "{\"createdAt\":$NOW,\"expiresAt\":$((NOW+300000))}"
req "claim with an oversized fcm token" 401 PUT /pairing/p4/claim $NEW "{\"uid\":\"new-uid\",\"deviceId\":\"d7\",\"name\":\"Pixel\",\"platform\":\"android\",\"fcmToken\":\"$BIG\",\"publicKey\":\"k\",\"claimedAt\":$NOW,\"proof\":\"p\"}"
CLM() { echo "{\"uid\":\"new-uid\",\"deviceId\":\"d7\",\"name\":\"Pixel\",\"platform\":\"android\",\"fcmToken\":\"f\",\"publicKey\":\"k\",$1\"claimedAt\":$NOW,\"proof\":\"p\"}"; }
req "claim without a proof" 401 PUT /pairing/p4/claim $NEW "$(CLM | sed 's/,"proof":"p"//')"
req "claim with a field of its own" 401 PUT /pairing/p4/claim $NEW "$(CLM '"extra":"x",')"
req "claim with an oversized model" 401 PUT /pairing/p4/claim $NEW "$(CLM "\"model\":\"$BIG\",")"
req "claim as the app writes it" 200 PUT /pairing/p4/claim $NEW "$(CLM '"named":"default","model":"Pixel 9",' | sed "s/\"claimedAt\":$NOW/\"claimedAt\":{\".sv\":\"timestamp\"}/")"
# Commands, recordings and uploads hold what the app and the daemon write, and nothing else.
CM() { echo "{\"macId\":\"m1\",\"deviceId\":\"d1\",\"name\":\"askAnswer\",\"args\":$1,\"issuedAt\":$NOW,\"expiresAt\":$((NOW+300000)),\"signature\":\"sig\"$2}"; }
req "command with an ask's answers" 200 PUT /commands/m1/s1a $OWN "$(CM '{"askId":"a","answers":["Only the branch","dev, prod"]}')"
req "command with answers nested twice" 401 PUT /commands/m1/s1b $OWN "$(CM '{"answers":[{"a":"b"}]}')"
req "command with a number argument" 200 PUT /commands/m1/s2 $OWN "$(CM '{"limit":30}')"
req "command with a field of its own" 401 PUT /commands/m1/s3 $OWN "$(CM '{"a":"b"}' ',"extra":"x"')"
req "command with arguments that are a string" 401 PUT /commands/m1/s4 $OWN "$(CM '"x"')"
req "command with a nested argument" 401 PUT /commands/m1/s5 $OWN "$(CM '{"text":{"a":"b"}}')"
req "command with an odd argument name" 401 PUT /commands/m1/s7 $OWN "$(CM "{\"$(head -c 33 /dev/zero | tr '\0' 'k')\":\"v\"}")"
req "command with an oversized signature" 401 PUT /commands/m1/s8 $OWN "$(CM '{"a":"b"}' | sed "s/\"sig\"/\"$(head -c 513 /dev/zero | tr '\0' 's')\"/")"
req "recording with a field of its own" 401 PUT /audio/m1/s1 $OWN "$(AUD d1 audio/mp4 AAAA 41000 | sed "s/\"createdAt\":$NOW/\"createdAt\":$(python3 -c 'import time;print(int(time.time()*1000))'),\"extra\":\"x\"/")"
FRESH=$(python3 -c 'import time;print(int(time.time()*1000))')
req "recording as the app writes it" 200 PUT /audio/m1/s2 $OWN "{\"deviceId\":\"d1\",\"mime\":\"audio/mp4\",\"data\":\"AAAA\",\"durationMs\":1,\"createdAt\":$FRESH}"
PHO() { echo "{\"deviceId\":\"d1\",\"name\":\"p.jpg\",\"mime\":\"image/jpeg\",\"data\":\"AAAA\",\"createdAt\":$FRESH$1}"; }
req "photo with a field of its own" 401 PUT /uploads/m1/s1 $OWN "$(PHO ',"extra":"x"')"
req "photo as the app writes it" 200 PUT /uploads/m1/s2 $OWN "$(PHO '')"
req "file with chunks that are a string" 401 PUT /uploads/m1/s3 $OWN "{\"deviceId\":\"d1\",\"name\":\"a.zip\",\"mime\":\"application/zip\",\"size\":5,\"chunkCount\":1,\"sha256\":\"$SHA\",\"createdAt\":$FRESH,\"chunks\":\"x\"}"
req "a field of its own added to a file" 401 PUT /uploads/m1/g1/extra $OWN '"x"'
# People: who holds the link reads the invitation, and one person, once in, asks one computer and reads their own answers.
GST=$(tok guest-uid); GS2=$(tok guest-two)
INV() { echo "{\"macId\":\"m1\",\"mac\":\"Home-Mac\",\"personId\":\"$1\",\"createdAt\":$NOW,\"expiresAt\":$2,\"token\":\"t\"}"; }
ICL() { echo "{\"personId\":\"$1\",\"name\":\"Mira\",\"macId\":\"g1\",\"publicKey\":\"k\",\"claimedAt\":$NOW,\"proof\":\"p\"$2}"; }
NOW=$(python3 -c 'import time;print(int(time.time()*1000))')
req "seed an invitation (admin)" 200 PUT /invitations/i1 $ADM "$(INV guest-uid $((NOW+3600000)))"
req "seed an expired invitation (admin)" 200 PUT /invitations/i2 $ADM "$(INV guest-uid $((NOW-1000)))"
req "the link's holder reads its invitation, not signed in" 200 GET /invitations/i1 ""
req "an expired invitation is not read" 401 GET /invitations/i2 ""
req "invitations are not listed" 401 GET /invitations ""
req "the owner does not list them either" 401 GET /invitations $OWN
req "an invitation is not written by its holder" 401 PUT /invitations/i1/state $GST '"joined"'
req "a claim not signed in" 401 PUT /invitations/i1/claim "" "$(ICL guest-uid)"
req "a claim by someone else" 401 PUT /invitations/i1/claim $GS2 "$(ICL guest-two)"
req "a claim of an expired invitation" 401 PUT /invitations/i2/claim $GST "$(ICL guest-uid)"
req "a claim with a field of its own" 401 PUT /invitations/i1/claim $GST "$(ICL guest-uid ',"x":1')"
req "a claim" 200 PUT /invitations/i1/claim $GST "$(ICL guest-uid)"
req "a second claim" 401 PUT /invitations/i1/claim $GST "$(ICL guest-uid)"
GRQ() { echo "{\"id\":\"$1\",\"personId\":\"$2\",\"toMacId\":\"m1\",\"command\":\"build-shopfront\",\"words\":\"Build it.\",\"params\":{\"branch\":\"main\"},\"createdAt\":$NOW,\"signature\":\"sig\"}"; }
req "a request from no one" 401 PUT /guestRequests/m1/r1 $GST "$(GRQ r1 guest-uid)"
req "seed a person who asks to join (admin)" 200 PUT /people/guest-uid $ADM "{\"macId\":\"m1\",\"name\":\"Mira\",\"state\":\"asks\",\"askedAt\":$NOW}"
req "a request before the owner agreed" 401 PUT /guestRequests/m1/r1 $GST "$(GRQ r1 guest-uid)"
req "the person is in (admin)" 200 PUT /people/guest-uid/state $ADM '"in"'
req "a request of a person who is in" 200 PUT /guestRequests/m1/r1 $GST "$(GRQ r1 guest-uid)"
req "a request written over" 401 PUT /guestRequests/m1/r1 $GST "$(GRQ r1 guest-uid)"
req "a request withdrawn by the person" 401 DELETE /guestRequests/m1/r1 $GST
req "a request to another computer" 401 PUT /guestRequests/m2/r2 $GST "$(GRQ r2 guest-uid | sed 's/"m1"/"m2"/')"
req "a request in another's name" 401 PUT /guestRequests/m1/r3 $GST "$(GRQ r3 guest-two)"
req "a request under another id" 401 PUT /guestRequests/m1/r4 $GST "$(GRQ r5 guest-uid)"
req "a request with an odd command" 401 PUT /guestRequests/m1/r6 $GST "$(GRQ r6 guest-uid | sed 's/build-shopfront/Build it; now/')"
req "a request with an odd value's name" 401 PUT /guestRequests/m1/r7 $GST "$(GRQ r7 guest-uid | sed 's/"branch"/"a b"/')"
req "a request with a nested value" 401 PUT /guestRequests/m1/r8 $GST "$(GRQ r8 guest-uid | sed 's/{"branch":"main"}/{"branch":{"a":"b"}}/')"
req "a request with a field of its own" 401 PUT /guestRequests/m1/r9 $GST "$(GRQ r9 guest-uid | sed 's/}$/,"x":1}/')"
req "requests are not read by the person" 401 GET /guestRequests/m1 $GST
req "seed the owner's copy (admin)" 200 PUT /requests/r1 $ADM '{"state":"asks"}'
req "the owner reads the requests" 200 GET /requests $OWN
req "the owner does not write one" 401 PUT /requests/r1/state $OWN '"running"'
req "the person does not read the owner's copy" 401 GET /requests/r1 $GST
req "the owner reads the people" 200 GET /people $OWN
req "the owner does not write a person" 401 PUT /people/guest-uid/state $OWN '"asks"'
req "the person does not read the people" 401 GET /people $GST
req "the person does not write themselves" 401 PUT /people/guest-uid/macId $GST '"m2"'
req "seed the answers (admin)" 200 PUT /guestAnswers $ADM '{"guest-uid":{"r1":{"state":"done"}},"guest-two":{"r9":{"state":"done"}}}'
req "seed the files (admin)" 200 PUT /guestFiles $ADM '{"guest-uid":{"r1":{"0":"AAAA"}},"guest-two":{"r9":{"0":"AAAA"}}}'
req "the person reads their answers" 200 GET /guestAnswers/guest-uid $GST
req "the person reads their file" 200 GET /guestFiles/guest-uid/r1 $GST
req "the person does not read another's answers" 401 GET /guestAnswers/guest-two $GST
req "the person does not read another's file" 401 GET /guestFiles/guest-two/r9 $GST
req "the person does not write an answer" 401 PUT /guestAnswers/guest-uid/r2 $GST '{"state":"done"}'
for node in owner macs devices live asks archive events limits load screens resources agreements assistant tasks files results inbox/d1 commands/m1 relay/m1; do
  req "the person does not read /$node" 401 GET /$node $GST
done
req "the person sends no command" 401 PUT /commands/m1/g1 $GST "$(CM '{"a":"b"}')"
req "the person hands no recording" 401 PUT /audio/m1/g1 $GST "{\"deviceId\":\"d1\",\"mime\":\"audio/mp4\",\"data\":\"AAAA\",\"durationMs\":1,\"createdAt\":$NOW}"
req "the person takes their file away" 200 DELETE /guestFiles/guest-uid/r1 $GST
req "the person is removed (admin)" 200 DELETE /people/guest-uid $ADM
req "a person removed reads no answer" 401 GET /guestAnswers/guest-uid $GST
req "a person removed asks nothing" 401 PUT /guestRequests/m1/r10 $GST "$(GRQ r10 guest-uid)"
exit $fail
