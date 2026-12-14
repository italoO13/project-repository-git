#!/usr/bin/env bash
# Descobre versões disponíveis (diagnóstico de compatibilidade).
mkdir -p ci-out; OUT=ci-out/versions.txt; : > $OUT
meta() { echo "== $1" >> $OUT; curl -sL "$2" | grep -o '<version>[^<]*</version>' | sed 's/<[^>]*>//g' | tail -${3:-40} | tr '\n' ' ' >> $OUT; echo >> $OUT; }
meta litertlm-android https://dl.google.com/android/maven2/com/google/ai/edge/litertlm/litertlm-android/maven-metadata.xml 60
meta agp https://dl.google.com/android/maven2/com/android/tools/build/gradle/maven-metadata.xml 40
meta kotlin-gradle-plugin https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/maven-metadata.xml 40
echo "== bytecode por versão do litertlm (major 61=Java17, 65=Java21, 69=Java25) e kotlin_module" >> $OUT
for v in $(curl -sL https://dl.google.com/android/maven2/com/google/ai/edge/litertlm/litertlm-android/maven-metadata.xml | grep -o '<version>[^<]*</version>' | sed 's/<[^>]*>//g'); do
  d=$(mktemp -d); curl -sL -o $d/a.aar "https://dl.google.com/android/maven2/com/google/ai/edge/litertlm/litertlm-android/$v/litertlm-android-$v.aar"
  (cd $d && unzip -qo a.aar classes.jar 2>/dev/null && unzip -qo classes.jar 2>/dev/null)
  c=$(find $d -name 'Engine.class' | head -1)
  major=$( [ -n "$c" ] && od -An -j6 -N2 -tu1 "$c" | awk '{print $1*256+$2}')
  deps=$(curl -sL "https://dl.google.com/android/maven2/com/google/ai/edge/litertlm/litertlm-android/$v/litertlm-android-$v.pom" | tr -d '\n ' | grep -o 'kotlin-stdlib</artifactId><version>[^<]*' | sed 's/.*<version>//')
  echo "$v major=$major stdlib=$deps" >> $OUT
  rm -rf $d
done
cat $OUT
