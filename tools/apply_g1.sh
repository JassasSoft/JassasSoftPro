#!/data/data/com.termux/files/usr/bin/bash
set -e

# --- 1) الهوية: الاسم العربي الموحد ---
mkdir -p app/src/main/res/values
cat > app/src/main/res/values/strings.xml <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">استديو جساس برو</string>
</resources>
EOF

# --- 2) الإصدار الموحد + applicationId ---
sed -i 's/versionName = "1.0.0"/versionName = "2.0.0"/' app/build.gradle.kts
sed -i 's/versionCode = 1/versionCode = 2/' app/build.gradle.kts
sed -i 's/applicationId = "com.jassas.softpro"/applicationId = "com.jassas.studiopro"/' app/build.gradle.kts

# --- 3) رفع targetSdk للقالب (مع إصلاح arsc أدناه ضروري) ---
sed -i 's/targetSdk = 29/targetSdk = 34/' webtemplate/build.gradle.kts

# --- 4) إصلاح القنبلة: resources.arsc STORED في WebApkBuilder ---
python3 - <<'PY' 2>/dev/null || sed -i 's/zout.putNextEntry(ZipEntry("resources.arsc"))/run { val e = ZipEntry("resources.arsc"); e.method = ZipEntry.STORED; e.size = arsc.size.toLong(); e.compressedSize = arsc.size.toLong(); e.crc = java.util.zip.CRC32().apply { update(arsc) }.value; zout.putNextEntry(e) }/' app/src/main/java/com/jassas/softpro/WebApkBuilder.kt
import re,io
p="app/src/main/java/com/jassas/softpro/WebApkBuilder.kt"
s=open(p,encoding="utf-8").read()
old='entry("resources.arsc", arsc)'
new='''run {
                            val e = ZipEntry("resources.arsc")
                            e.method = ZipEntry.STORED
                            e.size = arsc.size.toLong()
                            e.compressedSize = arsc.size.toLong()
                            e.crc = java.util.zip.CRC32().apply { update(arsc) }.value
                            zout.putNextEntry(e); zout.write(arsc); zout.closeEntry()
                        }'''
if old in s:
    s=s.replace(old,new); open(p,"w",encoding="utf-8").write(s); print("✅ arsc patched")
else:
    print("⚠️ لم يجد النمط — أرسل لي محتوى WebApkBuilder.kt")
PY

# --- 5) CI محسّن ---
mkdir -p .github/workflows
cat > .github/workflows/build.yml <<'EOF'
name: Build Jassas Studio Pro
on: { push: { branches: [main] }, workflow_dispatch: {} }
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '17' }
      - uses: gradle/actions/setup-gradle@v4
        with: { gradle-version: '8.13' }
      - run: |
          SDKMGR="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
          yes | "$SDKMGR" --licenses >/dev/null 2>&1 || true
          "$SDKMGR" "platforms;android-35" "build-tools;35.0.0" >/dev/null 2>&1 || true
      - run: gradle wrapper --gradle-version 8.13
      - run: ./gradlew :app:assembleDebug --no-daemon --stacktrace
      - uses: actions/upload-artifact@v4
        with: { name: JassasStudioPro-APK, path: app/build/outputs/apk/debug/app-debug.apk }
EOF

# --- 6) تنظيف APK المتتبع ---
git rm --cached app-debug.apk 2>/dev/null || true

git add -A
git commit -m "G1: unify identity + fix resources.arsc STORED + targetSdk 34 + CI"
echo "✅ جاهز — نفّذ: git push"
