#!/usr/bin/env bash
# 把 release APK 同步到 kids.lonecho.com/app/ 并写 version.json（App 自动更新用）
# 用法: tools/sync_release.sh <apk路径> <versionCode> <versionName> [notes]
set -euo pipefail
APK=${1:?apk}
VC=${2:?versionCode}
VN=${3:?versionName}
NOTES=${4:-"问题修复与优化"}
[ -f "$APK" ] || { echo "no apk: $APK" >&2; exit 1; }
SEC=/opt/opencode/workspace/.secrets/ssh-image-server.env
set -a; . "$SEC"; set +a
SSH="sshpass -p $SSH_PASS ssh -o StrictHostKeyChecking=accept-new -o ConnectTimeout=15 -p $SSH_PORT $SSH_USER@$SSH_HOST"
SCP="sshpass -p $SSH_PASS scp -o StrictHostKeyChecking=accept-new -P $SSH_PORT"
SHA=$(sha256sum "$APK" | awk '{print $1}')
TMP=$(mktemp -d)
python3 - "$TMP/version.json" "$VC" "$VN" "$NOTES" "$SHA" <<'PY'
import json, sys
path, vc, vn, notes, sha = sys.argv[1:6]
json.dump({"versionCode": int(vc), "versionName": vn,
           "apkUrl": "https://kids.lonecho.com/app/learn.apk",
           "notes": notes, "sha256": sha}, open(path, "w", encoding="utf-8"), ensure_ascii=False)
PY
$SSH 'mkdir -p /www/wwwroot/kids.lonecho.com/app'
$SCP "$APK" "$SSH_USER@$SSH_HOST:/www/wwwroot/kids.lonecho.com/app/learn.apk"
$SCP "$TMP/version.json" "$SSH_USER@$SSH_HOST:/www/wwwroot/kids.lonecho.com/app/version.json"
rm -rf "$TMP"
echo -n "version.json: "; curl -s -m 15 https://kids.lonecho.com/app/version.json; echo
