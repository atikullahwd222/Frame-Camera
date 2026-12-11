#!/bin/zsh
set -eu
cd "${0:A:h}"
mkdir -p app/src/main/java/personal/framecamera app/src/main/assets app/src/main/res libs gradle/wrapper
cp -R res/. app/src/main/res/
[ -d src/personal/framecamera ] && cp src/personal/framecamera/*.java app/src/main/java/personal/framecamera/
[ -f build.command ] && sed -i '' 's#src/personal/framecamera/\*.java#app/src/main/java/personal/framecamera/*.java#' build.command

cat > settings.gradle <<'EOF'
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = 'FrameCamera'
include ':app'
EOF

cat > build.gradle <<'EOF'
plugins { id 'com.android.application' version '8.5.2' apply false }
EOF

cat > gradle.properties <<'EOF'
org.gradle.jvmargs=-Xmx2g
android.nonTransitiveRClass=true
EOF

cat > gradle/wrapper/gradle-wrapper.properties <<'EOF'
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\://services.gradle.org/distributions/gradle-8.7-bin.zip
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists
EOF

curl -fsSL "https://raw.githubusercontent.com/gradle/gradle/v8.7.0/gradle/wrapper/gradle-wrapper.jar" -o gradle/wrapper/gradle-wrapper.jar
curl -fsSL "https://raw.githubusercontent.com/gradle/gradle/v8.7.0/gradlew" -o gradlew
chmod +x gradlew

curl -fsSL "https://repo1.maven.org/maven2/de/robv/android/xposed/api/82/api-82.jar" -o libs/xposed-api-82.jar \
  || echo "warn: xposed api jar download failed, will use maven coordinate"

cat > app/build.gradle <<'EOF'
plugins { id 'com.android.application' }

android {
    namespace 'personal.framecamera'
    compileSdk 35
    defaultConfig {
        applicationId 'personal.framecamera'
        minSdk 28
        targetSdk 32
        versionCode 2
        versionName '1.1'
    }
    compileOptions {
        sourceCompatibility JavaVersion.VERSION_1_8
        targetCompatibility JavaVersion.VERSION_1_8
    }
    signingConfigs {
        local {
            storeFile file(System.getProperty('user.home') + '/.android/framecamera-debug.keystore')
            storePassword 'android'
            keyAlias 'framecamera'
            keyPassword 'android'
        }
    }
    buildTypes {
        debug { signingConfig signingConfigs.local }
    }
}

dependencies {
    if (file('libs/xposed-api-82.jar').exists()) compileOnly files('libs/xposed-api-82.jar')
    else compileOnly 'de.robv.android.xposed:api:82'
}
EOF

cat > app/src/main/assets/xposed_init <<'EOF'
personal.framecamera.FrameHook
EOF

cat > .gitignore <<'EOF'
.gradle/
build/
app/build/
local.properties
*.iml
.idea/
.DS_Store
EOF

echo "scaffold done"
