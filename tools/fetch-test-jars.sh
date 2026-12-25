#!/usr/bin/env bash
# The two libraries the JVM PDF suite needs, fetched rather than committed: 4.3 MB of jars is not
# something to put in the history for a test. Apache PDFBox 2.0.27 is the version tom_roush's Android
# port mirrors; the port itself cannot run on the JVM (it calls android.util.Log and loads its AFM
# resources through Android), which is why the suite builds against this one and the app against that.
set -eu
cd "$(dirname "$0")/.."
mkdir -p tests/lib
cd tests/lib
for u in \
  org/apache/pdfbox/pdfbox/2.0.27/pdfbox-2.0.27.jar \
  org/apache/pdfbox/fontbox/2.0.27/fontbox-2.0.27.jar \
  commons-logging/commons-logging/1.2/commons-logging-1.2.jar \
  org/json/json/20240303/json-20240303.jar
do
  [ -f "$(basename "$u")" ] && continue
  curl -sSLO "https://repo1.maven.org/maven2/$u"
done
ls -l
