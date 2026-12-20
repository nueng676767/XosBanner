#!/data/data/com.termux/files/usr/bin/bash
# push.sh - ส่งโปรเจกต์ขึ้น GitHub แล้วรอ build จบ พร้อมให้ลิงก์ดาวน์โหลด
set -e
cd "$(dirname "$0")"
command -v gh >/dev/null || { echo "ต้องติดตั้ง gh ก่อน: pkg install gh"; exit 1; }

[ -d .git ] || git init -b main
git add -A
git -c user.name="${GIT_NAME:-xosbanner}" -c user.email="${GIT_EMAIL:-xosbanner@users.noreply.github.com}" \
    commit -m "update" || true

if ! gh repo view XosBanner >/dev/null 2>&1; then
  gh repo create XosBanner --public --source=. --remote=origin --push
else
  git remote get-url origin >/dev/null 2>&1 || git remote add origin "$(gh repo view XosBanner --json url -q .url).git"
  git push -u origin main
fi

echo "รอ GitHub Actions เริ่ม build..."
sleep 10
RID=$(gh run list -L 1 --json databaseId -q '.[0].databaseId')
gh run watch "$RID" --exit-status || { echo "build ไม่ผ่าน ดูล็อก: gh run view $RID --log-failed"; exit 1; }

echo
echo "ดาวน์โหลด APK:"
gh release view --json url -q .url
